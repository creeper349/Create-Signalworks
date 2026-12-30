package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class ConduitTests {
    static void click(ServerPlayer player,BlockPos block,Vec3 point) {
        player.getMainHandItem().useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(point,Direction.NORTH,block,false)));
    }
    static void click(ServerPlayer player,BlockPos block) { click(player,block,block.getCenter()); }

    @GameTest(batch="household",template = "empty_lab", timeoutTicks = 140)
    public static void homePowerAndFibre(GameTestHelper test) {
        var world = test.getLevel();
        var source = test.absolutePos(new BlockPos(2,2,2));
        var hub = source.east(4);
        var pc = hub.south(4);
        var corner = source.south(2);
        var power = SignalworksUpgradeTests.power(world,source);
        SignalworksUpgradeTests.place(world,hub,DeviceKind.SWITCH);
        SignalworksUpgradeTests.place(world,pc,DeviceKind.COMPUTER);
        world.setBlockAndUpdate(corner,Blocks.BRICKS.defaultBlockState());
        var network = SignalNetwork.level(world);
        var player = LineTests.engineer(world);
        player.setPos(source.getCenter());
        var reel = new ItemStack(Signalworks.INSTALLER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,reel);
        var grid = InfrastructureSavedData.load(world);
        var wires = network.index.hidden;
        test.runAfterDelay(6, () -> {
            power.voltage = 220;
            click(player,source);
            click(player,corner);
            click(player,hub);
            click(player,source);
            click(player,pc);
            test.assertTrue(wires.all().size() == 4 && reel.getDamageValue() > 19,"Double conductors must charge both lengths");
            reel.use(world,player,InteractionHand.MAIN_HAND);
            reel.use(world,player,InteractionHand.MAIN_HAND);
            click(player,hub);
            click(player,corner);
            click(player,pc);
            test.assertTrue(network.index.concealed.size() == 1 && network.visibleFibers(source).stream().noneMatch(f -> f.touches(hub.asLong()) || f.concealed()), "Concealed fibre leaked into public visual sync");
        });
        test.runAfterDelay(42, () -> {
            var load = (MachineEntity)world.getBlockEntity(pc);
            test.assertTrue(load.powered() && Math.abs(load.supply().watts()-16)<.1,"Concealed CEE supply failed: " + load.supply());
            var route = network.graph().routeAt(hub.asLong());
            test.assertTrue(route != FiberGraph.DISCONNECTED && route == network.graph().routeAt(pc.asLong()),"Hidden fibre did not carry data");
            var wire = wires.all().iterator().next();
            double r = grid.ticker.lastResults.circuitBuilder.getConnectionProperties(wire.a,wire.b).resistance();
            test.assertTrue(Math.abs(r-CEEWireTypes.STANDARD.get().getResistance()*wire.length)<1e-8 && wire.length>5,"Incorrect conductor loss");
            var snapshot = network.index.save(new CompoundTag(),world.registryAccess());
            var clone = NetworkIndex.load(snapshot,world.registryAccess());
            test.assertTrue(clone.hidden.all().size() == 4 && clone.concealed.size() == 1
                    && clone.concealed.iterator().next().bends().equals(List.of(corner)), "Saved hidden routes incomplete");
            var view = ConduitView.inspect(player,network);
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),world.registryAccess());
            ConduitView.CODEC.encode(buffer,view);
            test.assertTrue(view.traces().size()==5 && view.equals(ConduitView.CODEC.decode(buffer)),"Inspection did not round-trip");
            buffer.release();
            player.setShiftKeyDown(true);
            click(player,pc);
            test.assertTrue(network.index.concealed.isEmpty(),"Cannot cut concealed fibre");
            world.removeBlock(hub,false);
        });
        test.runAfterDelay(69, () -> {
            test.assertTrue(wires.all().size() == 2 && world.getBlockState(corner).is(Blocks.BRICKS),"Removing endpoint damaged other circuits or the wall");
            test.succeed();
        });
    }

    @GameTest(batch="protection",template = "empty_lab", timeoutTicks = 120)
    public static void homeBreaker(GameTestHelper test) {
        var world = test.getLevel();
        var source = test.absolutePos(new BlockPos(1,1,1));
        var box = source.east(4);
        var grid = InfrastructureSavedData.load(world);
        var power = SignalworksUpgradeTests.power(world,source);
        world.setBlockAndUpdate(box,Signalworks.utility(UtilityBlock.Style.SERVICE_BOX).defaultBlockState());
        var network = SignalNetwork.level(world);
        var a = new InWorldNode(0,source);
        var b = new InWorldNode(0,box);
        var n = new InWorldNode(1,source);
        var player = LineTests.engineer(world);
        var wire = new HiddenPower.Wire(a,b,List.of(),4,player.getUUID());
        test.runAfterDelay(5, () -> {
            power.voltage = 26;
            test.assertTrue(network.index.hidden.install(grid,List.of(wire)).equals("conduit_ok"),"Circuit not created");
            grid.connect(b,n,CEEWireTypes.COPPER.get());
        });
        test.runAfterDelay(22, () -> {
            test.assertTrue(wire.tripped,"Overload did not disconnect the branch, heat " + wire.heat);
            if (grid.isConnected(b,n)) grid.removeConnectionNoDrops(new InWorldNodeConnection(b,n));
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Signalworks.DIAGNOSTIC.get()));
            click(player,box);
        });
        test.runAfterDelay(44, () -> {
            test.assertTrue(!wire.tripped && grid.ticker.lastResults.circuitBuilder.getConnectionProperties(a,b)!=null,"Reset failed, tripped=" + wire.tripped + ", heat=" + wire.heat + ", skipped=" + wire.bypassed);
            test.succeed();
        });
    }
}
