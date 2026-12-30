package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class SignalworksGameTests {
    private static final String ROOM = "empty_lab";

    @GameTest(template = ROOM)
    public static void topology(GameTestHelper test) {
        long computer = at(0, 0, 0), fiberA = at(1, 0, 0), fiberB = at(2, 0, 0),
                tower = at(3, 0, 0), camera = at(45, 2, 0), far = at(700, 0, 0);
        Map<Long, DeviceKind> parts = Map.of(computer, DeviceKind.COMPUTER, fiberA, DeviceKind.FIBER,
                fiberB, DeviceKind.FIBER, tower, DeviceKind.BASE_STATION, camera, DeviceKind.WIRELESS_CAMERA);
        FiberGraph graph = FiberGraph.build(parts, Set.of(tower));
        long route = graph.routeAt(computer);
        test.assertTrue(route != FiberGraph.DISCONNECTED && route == RadioCoverage.sample(graph.towers(), BlockPos.of(camera), null).route(), "Powered base station must bridge the fiber and radio segments");
        test.assertTrue(RadioCoverage.sample(graph.towers(), BlockPos.of(far), null).strength() == 0, "Radio must respect the 512-block range");
        test.assertTrue(FiberGraph.build(parts, Set.of()).towers().isEmpty(), "Unpowered tower must stop advertising");
        FiberGraph cut = FiberGraph.build(Map.of(computer, DeviceKind.COMPUTER, fiberA, DeviceKind.FIBER,
                tower, DeviceKind.BASE_STATION, camera, DeviceKind.WIRELESS_CAMERA), Set.of(tower));
        test.assertTrue(cut.towers().isEmpty(), "Removing the fiber uplink must disconnect the wireless camera");
        test.succeed();
    }

    @GameTest(batch="native_circuit", template = ROOM, timeoutTicks = 200)
    public static void ceeNetworkAndDevices(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos source = new BlockPos(6, 1, 6);
        BlockPos computer = new BlockPos(1, 1, 2);
        BlockPos relay = new BlockPos(5, 1, 2);
        BlockPos tower = new BlockPos(3, 1, 3);
        BlockPos printer = new BlockPos(4, 1, 3);
        BlockPos dock = new BlockPos(6, 1, 4);
        BlockPos camera = new BlockPos(3, 1, 6);
        test.setBlock(source, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("electroenergetics:creative_battery")));
        test.setBlock(computer, Signalworks.block(DeviceKind.COMPUTER));
        test.setBlock(relay, Signalworks.block(DeviceKind.REDSTONE_CONTROLLER));
        test.setBlock(tower, Signalworks.block(DeviceKind.BASE_STATION));
        test.setBlock(printer, Signalworks.block(DeviceKind.PRINTER));
        test.setBlock(dock, Signalworks.block(DeviceKind.CHARGER));
        test.setBlock(camera, Signalworks.block(DeviceKind.WIRELESS_CAMERA));
        for (int x = 2; x <= 4; x++) test.setBlock(x, 1, 2, Signalworks.block(DeviceKind.FIBER));
        BlockPos sourceAbsolute = test.absolutePos(source);
        BlockPos printerAbsolute = test.absolutePos(printer);
        BlockPos relayAbsolute = test.absolutePos(relay);
        MachineEntity relayEntity = test.getBlockEntity(relay);
        MachineEntity printerEntity = test.getBlockEntity(printer);
        var author = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "LabTechnician"),
                ClientInformation.createDefault()) {
            @Override
            public void displayClientMessage(Component message, boolean overlay) { }
        };

        test.runAfterDelay(5, () -> {
            CreativeBatteryDevice battery = DevicesSavedData.load(level).getDevice(sourceAbsolute, CreativeBatteryDevice.class);
            test.assertTrue(battery != null, "The CEE creative battery must register its simulated device");
            battery.voltage = 120;
            InfrastructureSavedData grid = InfrastructureSavedData.load(level);
            for (BlockPos machine : new BlockPos[]{computer, relay, tower, printer, dock, camera}) {
                BlockPos absolute = test.absolutePos(machine);
                for (int terminal = 0; terminal <= 1; terminal++) {
                    grid.connect(new InWorldNode(terminal, sourceAbsolute), new InWorldNode(terminal, absolute), CEEWireTypes.COPPER.get());
                }
            }
        });

        test.runAfterDelay(40, () -> {
            ElectricalLoad load = DevicesSavedData.load(level).getDevice(relayAbsolute, ElectricalLoad.class);
            test.assertTrue(load != null && load.supply().online(), "Real CEE voltage and current failed to power the redstone controller");
            test.assertTrue(Math.abs(load.supply().watts() - DeviceKind.REDSTONE_CONTROLLER.watts) < 0.15, "Controller must draw its configured wattage at 120 V");
            test.assertTrue(relayEntity.getBlockState().getValue(MachineBlock.LIT), "Powered machine must light up");
            for (BlockPos pos : new BlockPos[]{computer, tower, printer, dock, camera}) {
                test.assertTrue(((MachineEntity) test.getBlockEntity(pos)).powered(), "CEE did not power the machine at " + pos);
            }
            WorldNetwork world = SignalNetwork.level(level);
            test.assertTrue(world.ready(), "Routing worker did not publish the world topology");
            long route = world.graph().routeAt(test.absolutePos(computer).asLong());
            test.assertTrue(route != FiberGraph.DISCONNECTED && route == RadioCoverage.sample(world.graph().towers(), test.absolutePos(camera), null).route(),
                    "Live base station must link the computer and wireless camera");
            relayEntity.setOutput(12);
            Direction front = relayEntity.getBlockState().getValue(MachineBlock.FACING);
            test.assertTrue(level.getSignal(relayAbsolute, front.getOpposite()) == 12 && level.getSignal(relayAbsolute, front) == 0,
                    "Controller must emit the requested redstone level on its front only");

            var input = level.getCapability(Capabilities.ItemHandler.BLOCK, printerAbsolute, Direction.UP);
            test.assertTrue(input != null && input.insertItem(0, new ItemStack(Items.PAPER), false).isEmpty(), "Printer failed to accept paper through its top");
            test.assertTrue(input.insertItem(1, new ItemStack(Items.BOOK), false).isEmpty(), "Printer failed to accept a blank book");
            test.assertTrue(printerEntity.queuePrint(author, "光纤测试", false).equals("print_queued"), "The printer did not queue a note");

            ItemStack phone = new ItemStack(Signalworks.HANDSET.get());
            ((MachineEntity) test.getBlockEntity(dock)).chargeHandset(phone, author);
            test.assertTrue(HandsetItem.charge(phone) >= 30, "The dock must transfer joules from the CEE circuit");

            MachineEntity fixture = test.getBlockEntity(camera);
            var feed = new NativeCameraFeed(new ChunkPos(fixture.getBlockPos()));
            var scene = feed.scene(level, fixture, 92, 20);
            test.assertTrue(feed.area().size() == 25 && scene.camera() == fixture.getBlockPos().asLong()
                    && (scene.flags() & CameraRig.VIDEO) != 0, "Camera must provide a 5 by 5 native scene");
            test.assertTrue(scene.interval() > NativeCameraFeed.interval(100) && scene.delay() > NativeCameraFeed.delay(100),
                    "A weak radio signal must lower frame rate and increase latency");
        });

        test.runAfterDelay(68, () -> {
            var output = level.getCapability(Capabilities.ItemHandler.BLOCK, printerAbsolute, Direction.DOWN);
            ItemStack result = output.extractItem(0, 1, false);
            test.assertTrue(result.is(Signalworks.NOTE.get()), "The printer did not output a printed note");
            test.assertTrue(result.get(DataComponents.CUSTOM_DATA).copyTag().getString("Text").equals("光纤测试"), "Printed note lost its text");
            test.assertTrue(printerEntity.queuePrint(author, "Field manual\nSet output to 12.", true).equals("print_queued"), "The printer did not queue a book");
        });

        test.runAfterDelay(115, () -> {
            var output = level.getCapability(Capabilities.ItemHandler.BLOCK, printerAbsolute, Direction.DOWN);
            ItemStack result = output.extractItem(0, 1, false);
            test.assertTrue(result.is(Items.WRITTEN_BOOK), "The printer did not output a written book");
            test.assertTrue(result.get(DataComponents.WRITTEN_BOOK_CONTENT).pages().getFirst().raw().getString().contains("Set output to 12."),
                    "Written book lost its content");
            test.setBlock(source, Blocks.AIR);
        });

        test.runAfterDelay(140, () -> {
            test.assertTrue(!relayEntity.powered() && relayEntity.output() == 0, "Circuit power loss must shut off redstone output");
            test.assertTrue(relayEntity.setpoint() == 12, "The configured output must survive power loss");
            test.succeed();
        });
    }

    @GameTest(template = ROOM, timeoutTicks = 900)
    public static void cameraTicketLifecycle(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos distant = test.absolutePos(new BlockPos(640, 1, 640));
        ChunkPos chunk = new ChunkPos(distant);
        test.assertTrue(level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null, "The camera test target must start unloaded");
        WorldNetwork world = SignalNetwork.level(level);
        test.assertTrue(world.retainCamera(distant.asLong()) && world.retainCamera(distant.asLong()), "Could not lease camera tickets");
        var area = world.video(distant.asLong()).area();
        test.startSequence().thenWaitUntil(() -> test.assertTrue(area.stream().allMatch(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z) != null),
                "Camera ticket failed to load all 25 chunks"))
                .thenExecute(() -> {
                    test.assertTrue(level.players().isEmpty(), "Monitoring did not need to create a player");
                    world.releaseCamera(distant.asLong());
                })
                .thenIdle(25)
                .thenExecute(() -> {
                    test.assertTrue(level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null, "Closing one viewer released another viewer’s ticket");
                    world.releaseCamera(distant.asLong());
                })
                .thenWaitUntil(() -> test.assertTrue(area.stream().noneMatch(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z) != null),
                        "The monitored chunks did not unload after the last viewer closed"))
                .thenSucceed();
    }

    private static long at(int x, int y, int z) { return BlockPos.asLong(x, y, z); }
}
