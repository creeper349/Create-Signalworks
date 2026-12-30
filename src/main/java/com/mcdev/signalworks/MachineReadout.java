package com.mcdev.signalworks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

record MachineReadout(long session, long position, CompoundTag fields) implements CustomPacketPayload {
    static final Type<MachineReadout> TYPE = new Type<>(Signalworks.id("readout"));
    static final StreamCodec<RegistryFriendlyByteBuf, MachineReadout> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeLong(p.session).writeLong(p.position);
        buf.writeNbt(p.fields);
    }, buf -> new MachineReadout(buf.readLong(), buf.readLong(), buf.readNbt()));
    @Override public Type<MachineReadout> type() { return TYPE; }

    static CompoundTag measure(MachineEntity machine) {
        var t = new CompoundTag();
        var supply = machine.supply();
        t.putInt("V", (int) Math.round(supply.voltage() * 10));
        t.putInt("mA", (int) Math.round(supply.current() * 1000));
        t.putInt("W", (int) Math.round(supply.watts()));
        if (machine.rack() != null) machine.rack().measure(t);
        if (machine.automation() != null) machine.automation().measure(t);
        var furnace = machine.furnace();
        if (furnace != null) {
            t.putInt("TotalW", (int)Math.round(furnace.totalWatts()));
            t.putInt("ETA", furnace.eta());
            t.putBoolean("Enabled", furnace.enabled());
            t.putInt("Mode", furnace.mode());
            t.putInt("Limit", furnace.limit());
            t.putInt("Members", furnace.members());
            t.putInt("Engaged", furnace.engaged());
            t.putInt("Progress", furnace.progress());
            t.putLong("Joules", Math.round(furnace.energy()));
            t.putLong("Produced", furnace.produced());
            t.putInt("Remaining", furnace.remaining());
            t.putInt("Input", furnace.count(false));
            t.putInt("Output", furnace.count(true));
            t.putString("Product", furnace.itemName());
            t.putString("Filter", furnace.filter());
            t.putBoolean("Blocked", furnace.blocked());
        }
        return t;
    }
}
