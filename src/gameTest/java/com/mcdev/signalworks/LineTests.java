package com.mcdev.signalworks;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class LineTests {
    static ServerPlayer engineer(ServerLevel level) {
        return new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"LineTech"),ClientInformation.createDefault()) {
            @Override public void displayClientMessage(Component text, boolean overlay) { Signalworks.LOGGER.info("SW_PLACEMENT {}",text.getString()); }
            @Override public void sendSystemMessage(Component text) { }
        };
    }

    @GameTest(batch="fittings", template = "empty_lab", timeoutTicks = 80)
    public static void placeWholePole(GameTestHelper test) {
        var world = test.getLevel();
        var foot = test.absolutePos(new BlockPos(4,6,4));
        var player = engineer(world);
        var plan = new LinePlan(0,foot,Direction.NORTH);
        var tool = new ItemStack(Signalworks.LINE_BUILDER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);
        int slot = 1;
        for (var entry : plan.materials().entrySet()) player.getInventory().setItem(slot++,new ItemStack(entry.getKey(),entry.getValue()));
        tool.use(world,player,InteractionHand.MAIN_HAND);
        test.assertTrue(tool.hasFoil() && player.getInventory().getItem(1).isEmpty(), "Boxing did not reserve the pole components");
        var hit = new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(foot.below().getCenter(),Direction.UP,foot.below(),false));
        world.setBlockAndUpdate(foot.above(8),Blocks.STONE.defaultBlockState());
        tool.useOn(hit);
        test.assertTrue(tool.hasFoil() && world.isEmptyBlock(foot), "An obstruction must keep the entire kit in the tool");
        world.removeBlock(foot.above(8),false);
        tool.useOn(hit);
        test.assertTrue(!tool.hasFoil() && plan.parts.entrySet().stream().allMatch(e -> world.getBlockState(e.getKey()).is(e.getValue().getBlock())),
                "Multiblock construction did not place all components " + plan.parts.keySet().stream().map(p -> world.getBlockState(p).toString()).toList());
        var network = SignalNetwork.level(world);
        test.assertTrue(network.index.at(foot.above(5).asLong()).sockets()==3, "The two fibre clamps were not registered");
        test.runAfterDelay(6, () -> {
            var grid = InfrastructureSavedData.load(world);
            test.assertTrue(grid.getNodesAt(foot.above(7)).size()==4 && grid.getNodesAt(foot.above(9)).size()==3, "CEE crossarm terminal count wrong");
            test.succeed();
        });
    }

    @GameTest(batch="fittings", template = "empty_lab", timeoutTicks = 86)
    public static void passiveEndpoints(GameTestHelper test) {
        var world = test.getLevel();
        var source = test.absolutePos(new BlockPos(2,2,2));
        var box = source.east(3);
        var relay = box.south(3);
        var frame = box.above(2);
        var grid = InfrastructureSavedData.load(world);
        var network = SignalNetwork.level(world);
        var battery = SignalworksUpgradeTests.power(world,source);
        test.runAfterDelay(5,() -> battery.voltage = 220);
        world.setBlockAndUpdate(box,Signalworks.utility(UtilityBlock.Style.SERVICE_BOX).defaultBlockState());
        world.setBlockAndUpdate(frame,Signalworks.fixture(FixtureBlock.Style.FIBER_CROSSARM).defaultBlockState());
        SignalworksUpgradeTests.place(world,relay,DeviceKind.REDSTONE_CONTROLLER);
        SignalworksUpgradeTests.connectPower(world,source,box);
        SignalworksUpgradeTests.connectPower(world,box,relay);
        var a = new FiberLink.Socket(box,0);
        var b = new FiberLink.Socket(frame,1);
        var begin = FiberSpoolItem.point(world.getBlockState(box),box,0);
        var end = FiberSpoolItem.point(world.getBlockState(frame),frame,1);
        test.assertTrue(network.connect(new FiberLink(a,b,begin,end)).equals("fiber_connected"),"Could not attach optical drop");
        var node = new InWorldNode(0,box);
        var contact = grid.getNodePosition(node);
        test.runAfterDelay(18, () -> {
            test.assertTrue(((MachineEntity)world.getBlockEntity(relay)).powered(),"Supply did not pass through CEE terminals: " + ((MachineEntity)world.getBlockEntity(relay)).supply());
            world.setBlockAndUpdate(box,world.getBlockState(box).rotate(Rotation.CLOCKWISE_90));
            world.setBlockAndUpdate(frame,world.getBlockState(frame).rotate(Rotation.CLOCKWISE_90));
        });
        test.runAfterDelay(34, () -> {
            var updated = network.index.atPosition(box.asLong()).iterator().next();
            test.assertTrue(!contact.equals(grid.getNodePosition(node)) && !updated.first().equals(begin) && !updated.second().equals(end)
                && ((MachineEntity)world.getBlockEntity(relay)).powered(),"Rotating hardware lost a lead or left a floating plug");
            world.removeBlock(box,false);
        });
        test.runAfterDelay(55, () -> {
            test.assertTrue(network.index.atPosition(frame.asLong()).isEmpty() && !grid.hasNode(node)
                && !((MachineEntity)world.getBlockEntity(relay)).powered(),"Leads survived after box was removed");
            test.succeed();
        });
    }
}
