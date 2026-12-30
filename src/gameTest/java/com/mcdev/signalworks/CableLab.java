package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.wire.SendWireConnectionsPacket;
import com.george_vi.electroenergetics.foundation.nodes.DirectionalInWorldNodeConnection;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.createmod.catnip.data.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;

final class CableLab {
    private final ServerLevel level;
    private final InfrastructureSavedData grid;
    private final WorldNetwork network;
    private final List<Pair<DirectionalInWorldNodeConnection,WireData>> leads = new ArrayList<>();
    private final boolean concealed, bent;

    CableLab(ServerLevel level, String mode) {
        this.level = level;
        network = SignalNetwork.level(level);
        grid = InfrastructureSavedData.load(level);
        concealed = mode.startsWith("hidden");
        bent = mode.endsWith("bent");
    }

    private void feeder(BlockPos a, BlockPos b, List<BlockPos> bends) {
        for (int id=0;id<2;id++) {
            var n1 = new InWorldNode(id,a);
            var n2 = new InWorldNode(id,b);
            if (concealed) {
                var path = new CablePath(grid.getNodePosition(n1),grid.getNodePosition(n2),bends);
                network.index.hidden.install(grid,List.of(new HiddenPower.Wire(n1,n2,bends,path.length(),null)));
            } else {
                grid.connect(n1,n2,CEEWireTypes.STANDARD.get());
                leads.add(Pair.of(new DirectionalInWorldNodeConnection(n1,n2),grid.getConnectionData(new InWorldNodeConnection(n1,n2))));
            }
        }
    }

    private void data(BlockPos a,int port,BlockPos b,List<BlockPos> bends) {
        var link = new FiberLink(new FiberLink.Socket(a,port),new FiberLink.Socket(b,0),
            FiberSpoolItem.point(level.getBlockState(a),a,port),FiberSpoolItem.point(level.getBlockState(b),b,0),concealed ? bends : null);
        String result = network.connect(link);
        if (!"fiber_connected".equals(result)) throw new IllegalStateException(result);
    }

    List<MachineEntity> setup(BlockPos origin) {
        var hub = origin.south(2);
        OpticsLab.battery(level,origin);
        SignalworksUpgradeTests.place(level,hub,DeviceKind.CORE_SWITCH);
        feeder(origin,hub,List.of());
        var devices = new ArrayList<MachineEntity>();
        for (int i=0;i<24;i++) {
            var pos = origin.offset(i%12-6,i/12,11);
            SignalworksUpgradeTests.place(level,pos,DeviceKind.REDSTONE_CONTROLLER);
            devices.add((MachineEntity)level.getBlockEntity(pos));
            var bends = bent ? List.of(pos.north(7),pos.north(3)) : List.<BlockPos>of();
            if (concealed || !bent) {
                feeder(origin,pos,bends);
                data(hub,i,pos,bends);
            } else {
                var prev = origin;
                var entry = hub;
                int id = i;
                for (var point : bends) {
                    level.setBlockAndUpdate(point,Signalworks.utility(UtilityBlock.Style.SERVICE_BOX).defaultBlockState());
                    feeder(prev,point,List.of()); prev=point;
                    data(entry,id,point,List.of()); entry=point; id=0;
                }
                feeder(prev,pos,List.of());
                data(entry,0,pos,List.of());
            }
        }
        return devices;
    }

    void run(GameTestHelper test) {
        var origin = test.absolutePos(new BlockPos(5,2,1));
        var devices = setup(origin);
        var hub = origin.south(2);
        var timing = new TestClock();
        test.runAfterDelay(7,() -> OpticsLab.power(level,origin));
        for (int i=0;i<750;i++) test.runAfterDelay(400+i,timing::collect);
        test.runAfterDelay(1155,() -> {
            long route = network.graph().routeAt(hub.asLong());
            test.assertTrue(route!=FiberGraph.DISCONNECTED && devices.stream().allMatch(m -> m.powered() && network.graph().routeAt(m.getBlockPos().asLong())==route),"Disconnected load");
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),level.registryAccess());
            var fibres = network.visibleFibers(origin);
            var packet = new SignalPackets.Fibers(level.dimension().location().toString(),fibres);
            SignalPackets.Fibers.CODEC.encode(buffer,packet);
            int bytes = buffer.writerIndex();
            buffer.clear();
            if (!leads.isEmpty()) SendWireConnectionsPacket.STREAM_CODEC.encode(buffer,new SendWireConnectionsPacket(leads));
            int powerBytes = buffer.writerIndex();
            buffer.clear();
            var observer = LineTests.engineer(level);
            observer.setPos(origin.getCenter());
            if (concealed) ConduitView.CODEC.encode(buffer,ConduitView.inspect(observer,network));
            int inspectBytes=buffer.writerIndex();
            buffer.release();
            int quads = fibres.stream().mapToInt(line -> 4*Math.max(4,(int)Math.ceil(line.first().distanceTo(line.second())/2.5))).sum();
            Signalworks.LOGGER.info("SW_CABLE hidden={} bent={} V={} nodes={} power_wires={} fibre_runs={} power_bytes={} fibre_bytes={} service_bytes={} fibre_quads={} {}",
                    concealed,bent,devices.getFirst().supply().voltage(),grid.ticker.lastStats.totalNodes,leads.size(),fibres.size(),powerBytes,bytes,inspectBytes,quads,timing.report());
            test.succeed();
        });
    }
}
