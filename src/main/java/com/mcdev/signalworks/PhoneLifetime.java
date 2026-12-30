package com.mcdev.signalworks;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

public final class PhoneLifetime {
    private static final Map<MinecraftServer, PhoneLifetime> BOUND = new IdentityHashMap<>();
    private final Map<UUID, Stamp> held = new HashMap<>();
    private final Map<UUID, BlockEntity> containers = new HashMap<>();
    private final Map<UUID, RobotEntity> carriers = new HashMap<>();
    private final Map<UUID, Set<UUID>> drops = new HashMap<>();
    private final Map<UUID, Integer> removedDrops = new HashMap<>();
    private int ticks;

    static PhoneLifetime of(MinecraftServer server) { return BOUND.computeIfAbsent(server, ignored -> new PhoneLifetime()); }

    static void stopping(ServerStoppingEvent event) { BOUND.remove(event.getServer()); }

    static void join(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ItemEntity item)) return;
        if (!relevant(item.getItem())) return;
        Set<UUID> ids = new HashSet<>();
        collect(item.getItem(), ids);
        if (ids.isEmpty() && !item.getItem().is(Signalworks.HANDSET.get())) return;
        level.getServer().execute(() -> {
            if (item.isRemoved()) return;
            if (item.getItem().is(Signalworks.HANDSET.get())) {
                ids.clear();
                ids.add(HandsetItem.identity(MailStore.of(level.getServer()), item.getItem(), ""));
            }
            PhoneLifetime tracker = of(level.getServer());
            tracker.drops.put(item.getUUID(), ids);
            for (UUID id : ids) {
                tracker.outsidePlayer(id);
                tracker.containers.remove(id);
                tracker.carriers.remove(id);
                MailStore.of(level.getServer()).register(id, "");
            }
        });
    }

    static void pickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer player) of(player.server).drops.remove(event.getItemEntity().getUUID());
    }

    static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ItemEntity item)) return;
        PhoneLifetime tracker = BOUND.get(level.getServer());
        if (tracker == null) return;
        Set<UUID> ids = tracker.drops.remove(item.getUUID());
        if (ids != null && item.getRemovalReason() != null && item.getRemovalReason().shouldDestroy()) {
            for (UUID id : ids) if (!tracker.containers.containsKey(id) && !tracker.carriers.containsKey(id))
                tracker.removedDrops.put(id, tracker.ticks + 10);
        }
    }

    static void closeContainer(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) of(player.server).observeMenu(player, event.getContainer());
    }

    private static boolean relevant(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Signalworks.HANDSET.get()) || stack.has(DataComponents.CONTAINER) || stack.has(DataComponents.BUNDLE_CONTENTS));
    }

    public static void stored(BlockEntity container, ItemStack stack) {
        if (container.getLevel() instanceof ServerLevel level && relevant(stack) && level.getServer().isSameThread())
            of(level.getServer()).record(level, stack, container, null);
    }

    static void stored(RobotEntity bot, ItemStack stack) {
        if (bot.level() instanceof ServerLevel level && relevant(stack) && level.getServer().isSameThread())
            of(level.getServer()).record(level, stack, null, bot);
    }

    private void record(ServerLevel level, ItemStack stack, BlockEntity container, RobotEntity carrier) {
        Set<UUID> ids = new HashSet<>();
        if (stack.is(Signalworks.HANDSET.get())) ids.add(HandsetItem.identity(MailStore.of(level.getServer()), stack, ""));
        else collect(stack, ids);
        for (UUID id : ids) {
            outsidePlayer(id);
            if (carrier != null) {
                containers.remove(id);
                carriers.put(id, carrier);
            } else {
                carriers.remove(id);
                containers.put(id, container);
            }
            MailStore.of(level.getServer()).register(id, "");
        }
    }

    private void outsidePlayer(UUID id) { held.remove(id); removedDrops.remove(id); }

    private void observeMenu(ServerPlayer player, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        for (var slot : menu.slots) {
            if (slot.container == player.getInventory() || slot instanceof ResultSlot) continue;
            ItemStack stack = slot.getItem();
            if (!relevant(stack)) continue;
            if (slot.container instanceof BlockEntity container) {
                stored(container, stack);
                continue;
            }
            Set<UUID> ids = new HashSet<>();
            if (stack.is(Signalworks.HANDSET.get())) ids.add(HandsetItem.identity(MailStore.of(player.server), stack, ""));
            else collect(stack, ids);
            for (UUID id : ids) {
                outsidePlayer(id);
                MailStore.of(player.server).register(id, "");
            }
        }
    }

    void tick(MinecraftServer server) {
        ticks++;
        if (ticks % 5 != 0 || server.overworld() == null) return;
        MailStore store = MailStore.of(server);
        Set<UUID> seen = new HashSet<>();
        Map<UUID, ItemStack> liveStack = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) observeItem(player, player.getInventory().getItem(i), true, seen, liveStack);
            var ender = player.getEnderChestInventory();
            for (int i = 0; i < ender.getContainerSize(); i++) observeItem(player, ender.getItem(i), false, seen, liveStack);
            observeItem(player, player.containerMenu.getCarried(), true, seen, liveStack);
            observeMenu(player, player.containerMenu);
        }
        if (ticks % 20 == 0) inspectContainers();
        for (Iterator<Map.Entry<UUID, Stamp>> iter = held.entrySet().iterator(); iter.hasNext();) {
            var entry = iter.next();
            if (seen.contains(entry.getKey())) continue;
            Stamp stamp = entry.getValue();
            if (server.getPlayerList().getPlayer(stamp.player) == null) {
                iter.remove();
            } else if (ticks - stamp.tick >= 40) {
                store.remove(entry.getKey());
                iter.remove();
            }
        }
        removedDrops.entrySet().removeIf(entry -> {
            if (seen.contains(entry.getKey())) return true;
            if (ticks < entry.getValue()) return false;
            store.remove(entry.getKey());
            return true;
        });
    }

    private void inspectContainers() {
        carriers.entrySet().removeIf(entry -> {
            var bot = entry.getValue();
            if (bot.isRemoved() && !bot.getRemovalReason().shouldDestroy()) return true;
            if (!bot.isRemoved() && contains(bot, entry.getKey())) return false;
            removedDrops.put(entry.getKey(), ticks + 40);
            return true;
        });
        Iterator<Map.Entry<UUID, BlockEntity>> iter = containers.entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            BlockEntity block = entry.getValue();
            if (!(block.getLevel() instanceof ServerLevel level) || !level.hasChunkAt(block.getBlockPos())) { iter.remove(); continue; }
            if (level.getBlockEntity(block.getBlockPos()) == block && block instanceof Container inventory && contains(inventory, entry.getKey())) continue;
            iter.remove();
            removedDrops.put(entry.getKey(), ticks + 40);
        }
    }

    private static boolean contains(Container inventory, UUID id) {
        for (int i = 0; i < inventory.getContainerSize(); i++) if (contains(inventory.getItem(i), id)) return true;
        return false;
    }

    private static boolean contains(RobotEntity bot, UUID id) {
        for (int i = 0; i < bot.cargo.getSlots(); i++) if (contains(bot.cargo.getStackInSlot(i), id)) return true;
        for (var item : bot.getHandSlots()) if (contains(item, id)) return true;
        return false;
    }

    private static boolean contains(ItemStack item, UUID id) {
        if (!relevant(item)) return false;
        if (item.is(Signalworks.HANDSET.get())) return id.equals(HandsetItem.existingIdentity(item));
        Set<UUID> ids = new HashSet<>();
        collect(item,ids);
        return ids.contains(id);
    }

    private void observeItem(ServerPlayer player, ItemStack item, boolean inInventory, Set<UUID> seen, Map<UUID, ItemStack> copies) {
        if (item.is(Signalworks.HANDSET.get())) {

            String name = item.has(DataComponents.CUSTOM_NAME) ? item.getHoverName().getString() : player.getGameProfile().getName();
            MailStore store = MailStore.of(player.server);
            UUID id = HandsetItem.identity(store, item, name);
            ItemStack previous = copies.putIfAbsent(id, item);
            if (previous != null && previous != item) {
                id = HandsetItem.reissue(store, item, name);
                copies.put(id, item);
            }
            seen.add(id);
            carriers.remove(id);
            containers.remove(id);
            removedDrops.remove(id);
            if (inInventory) held.put(id, new Stamp(player.getUUID(), ticks));
            else held.remove(id);
            return;
        }
        if (!item.has(DataComponents.CONTAINER) && !item.has(DataComponents.BUNDLE_CONTENTS)) return;
        Set<UUID> nested = new HashSet<>();
        collect(item, nested);
        for (UUID id : nested) {
            seen.add(id);
            carriers.remove(id);
            containers.remove(id);
            removedDrops.remove(id);
            if (inInventory) held.put(id, new Stamp(player.getUUID(), ticks));
            else held.remove(id);
        }
    }

    private static void collect(ItemStack item, Set<UUID> ids) {
        if (item.isEmpty()) return;
        if (item.is(Signalworks.HANDSET.get())) {
            UUID id = HandsetItem.existingIdentity(item);
            if (id != null) ids.add(id);
        }
        var contents = item.get(DataComponents.CONTAINER);
        if (contents != null) contents.nonEmptyItems().forEach(nested -> collect(nested, ids));
        var bundle = item.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) bundle.items().forEach(nested -> collect(nested, ids));
    }

    static void observeChunk(net.minecraft.world.level.chunk.LevelChunk chunk) {
        for (BlockEntity entity : chunk.getBlockEntities().values()) {
            if (entity instanceof net.minecraft.world.RandomizableContainer randomized && randomized.getLootTable() != null) continue;
            if (entity instanceof Container container) {
                for (int slot = 0; slot < container.getContainerSize(); slot++) stored(entity, container.getItem(slot));
            }
        }
    }

    private record Stamp(UUID player, int tick) { }
}
