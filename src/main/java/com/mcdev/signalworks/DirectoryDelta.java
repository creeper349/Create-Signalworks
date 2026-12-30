package com.mcdev.signalworks;

import com.mcdev.signalworks.SignalPackets.Device;
import com.mcdev.signalworks.SignalPackets.Message;
import com.mcdev.signalworks.SignalPackets.View;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

record DirectoryDelta(long session, int link, int battery, int signal, long tower, List<Device> changed,
                      List<Long> removed, List<Message> chat, boolean last) implements CustomPacketPayload {
    static final int BATCH = 48;
    static final Type<DirectoryDelta> TYPE = new Type<>(Signalworks.id("view"));
    static final StreamCodec<RegistryFriendlyByteBuf, DirectoryDelta> CODEC = StreamCodec.of((buf, packet) -> {
        buf.writeLong(packet.session).writeByte(packet.link).writeByte(packet.battery).writeByte(packet.signal);
        buf.writeLong(packet.tower).writeBoolean(packet.last);
        buf.writeCollection(packet.changed, (b, device) -> device.write(buf));
        buf.writeCollection(packet.removed, (b, pos) -> b.writeLong(pos));
        buf.writeBoolean(packet.chat != null);
        if (packet.chat != null) buf.writeCollection(packet.chat, (b, message) -> message.write(buf));
    }, buf -> {
        long id = buf.readLong();
        int link = buf.readUnsignedByte(), battery = buf.readByte(), signal = buf.readUnsignedByte();
        long tower = buf.readLong();
        boolean last = buf.readBoolean();
        return new DirectoryDelta(id, link, battery, signal, tower,
                buf.readCollection(ArrayList::new, b -> Device.read(buf)),
                buf.readCollection(ArrayList::new, b -> b.readLong()),
                buf.readBoolean() ? buf.readCollection(ArrayList::new, b -> Message.read(buf)) : null, last);
    });

    @Override public Type<DirectoryDelta> type() { return TYPE; }

    static final class Sender {
        private View previous;
        private final Map<Long, Device> known = new HashMap<>();

        void publish(View next, Consumer<DirectoryDelta> send) {
            if (next.equals(previous)) return;
            List<Message> chat = previous == null || !previous.messages().equals(next.messages()) ? next.messages() : null;
            List<Device> changes = new ArrayList<>();
            for (var item : next.devices()) if (!item.equals(known.remove(item.position()))) changes.add(item);
            var removed = List.copyOf(known.keySet());
            known.clear();
            for (var item : next.devices()) known.put(item.position(), item);
            previous = next;
            int total = Math.max(changes.size(), removed.size());
            for (int i = 0; i < Math.max(1, total); i += BATCH) {
                boolean end = i + BATCH >= total;
                send.accept(new DirectoryDelta(next.session(), next.link(), next.battery(), next.signal(), next.tower(),
                        slice(changes, i), slice(removed, i), end ? chat : null, end));
            }
        }

        private static <T> List<T> slice(List<T> list, int from) {
            return from >= list.size() ? List.of() : list.subList(from, Math.min(from + BATCH, list.size()));
        }
    }

    static final class Receiver {
        private final Map<Long, Device> devices = new HashMap<>();
        private List<Message> messages = List.of();
        private List<Device> ordered = List.of();
        private boolean changed;
        private BlockPos origin;

        View apply(DirectoryDelta patch, BlockPos player) {
            for (long pos : patch.removed) devices.remove(pos);
            for (Device device : patch.changed) devices.put(device.position(), device);
            changed |= !patch.removed.isEmpty() || !patch.changed.isEmpty();
            if (!patch.last) return null;
            if (patch.chat != null) messages = patch.chat;
            if (changed || origin == null || origin.distSqr(player) > 64) {
                origin = player;
                ordered = devices.values().stream().sorted(Comparator.comparingDouble((Device d) ->
                        BlockPos.of(d.position()).distSqr(player)).thenComparingLong(Device::position)).toList();
                changed = false;
            }
            return new View(patch.session, patch.link, patch.battery, patch.signal, patch.tower, ordered, messages);
        }
    }
}
