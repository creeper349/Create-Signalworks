package com.mcdev.signalworks;

import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

record ConduitView(String dimension, List<Trace> traces) implements CustomPacketPayload {
    static final int FIBRE = 0, LIVE = 1, RETURN = 2, TRIP = 3, SKIPPED = 4;
    private static final int LIMIT = 384;
    record Trace(int type,CablePath route) { }
    static final Type<ConduitView> TYPE = new Type<>(Signalworks.id("conduits"));
    static final StreamCodec<RegistryFriendlyByteBuf,ConduitView> CODEC = StreamCodec.of((buf,packet) -> {
        buf.writeUtf(packet.dimension);
        buf.writeCollection(packet.traces,(b,t) -> { b.writeByte(t.type); t.route.write(b); });
    },buf -> new ConduitView(buf.readUtf(),buf.readList(b -> new Trace(b.readByte(),CablePath.read(b)))));

    @Override public Type<ConduitView> type() { return TYPE; }

    static ConduitView inspect(ServerPlayer player, WorldNetwork world) {
        var index = world.index;
        var grid = InfrastructureSavedData.load(world.level);
        var eye = player.position();
        var result = new ArrayList<Trace>();
        for (var wire : index.hidden.all()) {
            if (result.size() >= LIMIT) break;
            if (!wire.mayEdit(player) || !wire.a.sourcePos().closerThan(player.blockPosition(),100)) continue;
            var path = wire.path(grid);
            if (path.nearby(eye)) result.add(new Trace(wire.tripped ? TRIP : wire.bypassed ? SKIPPED : wire.a.id() == 1 ? RETURN : LIVE, path));
        }
        for (var link : index.concealed) {
            if (result.size() >= LIMIT) break;
            var path = link.path();
            if (!path.nearby(eye)) continue;
            var a = index.at(link.a().position());
            var b = index.at(link.b().position());
            if (a != null && a.visibleTo(player) && b != null && b.visibleTo(player)) result.add(new Trace(FIBRE,path));
        }
        return new ConduitView(world.level.dimension().location().toString(),result);
    }
}
