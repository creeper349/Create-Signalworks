package com.mcdev.signalworks;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

final class RoomWiring {
    final ServerLevel level;
    final InfrastructureSavedData grid;
    final WorldNetwork network;

    RoomWiring(ServerLevel level) {
        this.level = level;
        grid = InfrastructureSavedData.load(level);
        network = SignalNetwork.level(level);
    }

    MachineEntity unit(BlockPos pos, DeviceKind kind, Direction dir, String label) {
        level.setBlockAndUpdate(pos, Signalworks.block(kind).defaultBlockState().setValue(MachineBlock.FACING,dir));
        var m = (MachineEntity)level.getBlockEntity(pos);
        m.setIdentity(null,label);
        return m;
    }

    void power(BlockPos a, BlockPos b, BlockPos... corners) {
        var wires = new ArrayList<HiddenPower.Wire>();
        for (int id=0;id<2;id++) wires.add(conductor(a,id,b,id,corners));
        connect(wires);
    }

    void powerPin(BlockPos a,int pin,BlockPos b,int pin2,BlockPos... corners) {
        connect(List.of(conductor(a,pin,b,pin2,corners)));
    }

    private HiddenPower.Wire conductor(BlockPos a,int pin,BlockPos b,int pin2,BlockPos... corners) {
        var n1 = new InWorldNode(pin,a);
        var n2 = new InWorldNode(pin2,b);
        var path = new CablePath(grid.getNodePosition(n1),grid.getNodePosition(n2),List.of(corners));
        return new HiddenPower.Wire(n1,n2,path.bends(),path.length(),null);
    }

    private void connect(List<HiddenPower.Wire> set) {
        var result = network.index.hidden.install(grid,set);
        if (!result.equals("conduit_ok")) throw new IllegalStateException(result + " " + set.getFirst().pair);
    }

    void data(BlockPos a,int pin,BlockPos b,BlockPos... corners) { fibre(a,pin,b,0,corners); }

    void fibre(BlockPos a,int pin,BlockPos b,int pin2,BlockPos... corners) {
        var line = new FiberLink(new FiberLink.Socket(a,pin),new FiberLink.Socket(b,pin2),
            FiberSpoolItem.point(level.getBlockState(a),a,pin),FiberSpoolItem.point(level.getBlockState(b),b,pin2),List.of(corners));
        if (line.path().length() > CablePath.MAX_LENGTH) throw new IllegalStateException("Exceeded room cable length " + line);
        String result = network.connect(line);
        if (!"fiber_connected".equals(result)) throw new IllegalStateException(result+" "+line);
    }
}
