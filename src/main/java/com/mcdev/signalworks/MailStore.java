package com.mcdev.signalworks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

final class MailStore extends SavedData {
    private static final Factory<MailStore> FACTORY = new Factory<>(MailStore::new, MailStore::load);
    private static final int MAX_MESSAGES = 1024;
    private final Map<UUID, Terminal> terminals = new HashMap<>();
    private final Map<UUID, Group> groups = new HashMap<>();
    private final LinkedHashMap<Long, Letter> messages = new LinkedHashMap<>();
    private long next;
    private long revision;

    static MailStore of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "signalworks_mail");
    }

    long revision() { return revision; }

    boolean authentic(UUID id, UUID key) {
        Terminal terminal = terminals.get(id);
        return terminal != null && terminal.key != null && terminal.key.equals(key);
    }

    void registerHandset(UUID id, UUID key, String label) {
        register(id, label);
        terminals.get(id).key = key;
        dirty();
    }

    void register(UUID id, String label) {
        Terminal terminal = terminals.get(id);
        String name = MachineEntity.limit(label, 48);
        if (terminal == null) {
            terminals.put(id, new Terminal(name));
            dirty();
        } else if (!name.isBlank() && !terminal.name.equals(name)) {
            terminal.name = name;
            dirty();
        }
    }

    void remove(UUID id) {
        Terminal removed = terminals.remove(id);
        if (removed == null) return;
        for (long message : removed.inbox) unreference(message);
        for (Group group : groups.values()) group.members.remove(id);
        groups.values().removeIf(group -> group.members.size() < 2);
        dirty();
    }

    private void unreference(long id) {
        Letter letter = messages.get(id);
        if (letter != null && --letter.references == 0) messages.remove(id);
    }

    void pair(UUID terminal, String device, boolean paired) {
        Terminal entry = terminals.get(terminal);
        if (entry == null) return;
        if (paired ? entry.paired.size() < 128 && entry.paired.add(device) : entry.paired.remove(device)) dirty();
    }

    boolean paired(UUID terminal, String device) {
        Terminal entry = terminals.get(terminal);
        return entry != null && entry.paired.contains(device);
    }

    UUID createGroup(UUID sender, String name, Set<UUID> selected) {
        Set<UUID> members = new LinkedHashSet<>(selected);
        members.retainAll(terminals.keySet());
        members.add(sender);
        if (members.size() < 2 || members.size() > 24 || groups.values().stream().filter(group -> group.members.contains(sender)).count() >= 32) return null;
        UUID id = UUID.randomUUID();
        groups.put(id, new Group(MachineEntity.limit(name, 40), members));
        dirty();
        return id;
    }

    boolean send(UUID sender, UUID target, MailPackets.Kind kind, String text, byte[] bytes) {
        Terminal origin = terminals.get(sender);
        if (origin == null) return false;
        Set<UUID> recipients;
        String channel;
        Group group = groups.get(target);
        if (target.equals(MailPackets.EVERYONE)) {
            recipients = new HashSet<>(terminals.keySet());
            channel = "";
        } else if (group != null) {
            if (!group.members.contains(sender)) return false;
            recipients = new HashSet<>(group.members);
            channel = group.name;
        } else {
            Terminal address = terminals.get(target);
            if (address == null) return false;
            recipients = new HashSet<>();
            recipients.add(target);
            channel = address.name;
        }
        recipients.add(sender);
        long id = ++next;
        MailPackets.Header header = new MailPackets.Header(id, sender, origin.name, target, channel, kind, text, System.currentTimeMillis());
        Letter letter = new Letter(header, bytes);
        messages.put(id, letter);
        for (UUID recipient : recipients) {
            Terminal entry = terminals.get(recipient);
            if (entry == null) continue;
            if (entry.inbox.size() == MailPackets.HISTORY) unreference(entry.inbox.removeFirst());
            entry.inbox.addLast(id);
            letter.references++;
        }
        if (messages.size() > MAX_MESSAGES) {
            long oldest = messages.pollFirstEntry().getKey();
            terminals.values().forEach(entry -> entry.inbox.remove(oldest));
        }
        dirty();
        return true;
    }

    MailPackets.Media media(long session, UUID address, long id) {
        Terminal entry = terminals.get(address);
        Letter letter = messages.get(id);
        if (entry == null || letter == null || !entry.inbox.contains(id) || letter.bytes.length == 0) return null;
        return new MailPackets.Media(session, id, letter.header.kind(), letter.bytes);
    }

    MailPackets.Inbox inbox(long session, UUID address) {
        List<MailPackets.Address> contacts = new ArrayList<>();
        groups.forEach((id, group) -> {
            if (group.members.contains(address)) contacts.add(new MailPackets.Address(id, group.name, true));
        });
        terminals.entrySet().stream().filter(entry -> !entry.getKey().equals(address))
                .sorted(Comparator.comparing(entry -> entry.getValue().name, String.CASE_INSENSITIVE_ORDER))
                .limit(160).forEach(entry -> contacts.add(new MailPackets.Address(entry.getKey(), entry.getValue().name, false)));
        List<MailPackets.Header> inbox = new ArrayList<>();
        Terminal entry = terminals.get(address);
        if (entry != null) {
            for (long id : entry.inbox) {
                Letter letter = messages.get(id);
                if (letter != null) inbox.add(letter.header);
            }
        }
        return new MailPackets.Inbox(session, address, contacts, inbox);
    }

    private void dirty() { revision++; setDirty(); }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("Next", next);
        ListTag addresses = new ListTag();
        terminals.forEach((id, terminal) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", id);
            entry.putString("Name", terminal.name);
            if (terminal.key != null) entry.putUUID("Key", terminal.key);
            entry.putLongArray("Inbox", terminal.inbox.stream().mapToLong(Long::longValue).toArray());
            ListTag pairs = new ListTag();
            terminal.paired.forEach(device -> pairs.add(net.minecraft.nbt.StringTag.valueOf(device)));
            entry.put("Pairs", pairs);
            addresses.add(entry);
        });
        tag.put("Addresses", addresses);
        ListTag memberships = new ListTag();
        groups.forEach((id, group) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", id);
            entry.putString("Name", group.name);
            ListTag members = new ListTag();
            group.members.forEach(member -> {
                CompoundTag ref = new CompoundTag();
                ref.putUUID("Id", member);
                members.add(ref);
            });
            entry.put("Members", members);
            memberships.add(entry);
        });
        tag.put("Groups", memberships);
        ListTag letters = new ListTag();
        messages.values().forEach(letter -> {
            var header = letter.header;
            CompoundTag entry = new CompoundTag();
            entry.putLong("Id", header.id());
            entry.putUUID("Sender", header.sender());
            entry.putString("Name", header.name());
            entry.putUUID("Target", header.target());
            entry.putString("Channel", header.channel());
            entry.putString("Kind", header.kind().name());
            entry.putString("Text", header.text());
            entry.putLong("Time", header.time());
            if (letter.bytes.length != 0) entry.putByteArray("Media", letter.bytes);
            letters.add(entry);
        });
        tag.put("Letters", letters);
        return tag;
    }

    private static MailStore load(CompoundTag tag, HolderLookup.Provider registries) {
        MailStore store = new MailStore();
        store.next = tag.getLong("Next");
        for (Tag value : tag.getList("Letters", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            var header = new MailPackets.Header(entry.getLong("Id"), entry.getUUID("Sender"), entry.getString("Name"), entry.getUUID("Target"),
                    entry.getString("Channel"), MailPackets.Kind.valueOf(entry.getString("Kind")), entry.getString("Text"), entry.getLong("Time"));
            store.messages.put(header.id(), new Letter(header, entry.getByteArray("Media")));
        }
        for (Tag value : tag.getList("Addresses", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            Terminal terminal = new Terminal(entry.getString("Name"));
            if (entry.hasUUID("Key")) terminal.key = entry.getUUID("Key");
            for (long id : entry.getLongArray("Inbox")) {
                Letter letter = store.messages.get(id);
                if (letter != null) { letter.references++; terminal.inbox.addLast(id); }
            }
            for (Tag pair : entry.getList("Pairs", Tag.TAG_STRING)) terminal.paired.add(pair.getAsString());
            store.terminals.put(entry.getUUID("Id"), terminal);
        }
        store.messages.values().removeIf(letter -> letter.references == 0);
        for (Tag value : tag.getList("Groups", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            Set<UUID> members = new LinkedHashSet<>();
            for (Tag member : entry.getList("Members", Tag.TAG_COMPOUND)) members.add(((CompoundTag) member).getUUID("Id"));
            store.groups.put(entry.getUUID("Id"), new Group(entry.getString("Name"), members));
        }
        return store;
    }

    private static final class Terminal {
        String name;
        UUID key;
        final ArrayDeque<Long> inbox = new ArrayDeque<>();
        final Set<String> paired = new HashSet<>();
        Terminal(String name) { this.name = name; }
    }

    private static final class Letter {
        final MailPackets.Header header;
        final byte[] bytes;
        int references;

        Letter(MailPackets.Header header, byte[] bytes) { this.header = header; this.bytes = bytes; }
    }

    private record Group(String name, Set<UUID> members) { }
}
