package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryBlock;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.mojang.authlib.GameProfile;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class SignalworksUpgradeTests {
    private static final String LAB = "empty_lab";

    @GameTest(template = LAB, timeoutTicks = 230)
    public static void constantPowerRange(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos source = test.absolutePos(new BlockPos(2, 1, 2));
        BlockPos endpoint = test.absolutePos(new BlockPos(4, 1, 2));
        var meter = new VoltageWindow();
        for (double voltage : new double[]{109.99,110,250,250.01,-110,-250,0}) {
            meter.update(voltage);
            meter.update(voltage);
            double result = meter.update(voltage);
            test.assertTrue(Math.abs(result-Math.abs(voltage)) < .00001 &&
                    ElectricalLoad.inRange(result) == (result == 110 || result == 250), "DC limit " + voltage);
        }
        CreativeBatteryDevice battery = power(level, source);
        place(level, endpoint, DeviceKind.SWITCH);
        connectPower(level, source, endpoint);
        test.runAfterDelay(5, () -> battery.voltage = 118);
        verifyPower(test, endpoint, 118, 24);
        test.runAfterDelay(31, () -> battery.voltage = 181);
        verifyPower(test, endpoint, 181, 53);
        test.runAfterDelay(61, () -> battery.voltage = 247);
        verifyPower(test, endpoint, 247, 83);
        test.runAfterDelay(91, () -> battery.voltage = 105);
        test.runAfterDelay(115, () -> verifyCutoff(test, endpoint));
        test.runAfterDelay(124, () -> battery.voltage = 258);
        test.runAfterDelay(149, () -> verifyCutoff(test, endpoint));
        test.runAfterDelay(158, () -> battery.voltage = 131);
        verifyPower(test, endpoint, 131, 181);
        test.runAfterDelay(190, test::succeed);
    }

    @GameTest(template = LAB)
    public static void spoolAndSocketIsolation(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos left = test.absolutePos(new BlockPos(1, 1, 2));
        BlockPos jack = test.absolutePos(new BlockPos(3, 1, 2));
        BlockPos right = test.absolutePos(new BlockPos(5, 1, 2));
        BlockPos extra = test.absolutePos(new BlockPos(7, 1, 2));
        place(level, left, DeviceKind.COMPUTER);
        var singleStud = Signalworks.block(DeviceKind.FIBER_JACK).defaultBlockState();
        for (int port = 1; port < FiberJackBlock.PORTS.length; port++) singleStud = singleStud.setValue(FiberJackBlock.PORTS[port], false);
        level.setBlockAndUpdate(jack, singleStud);
        place(level, right, DeviceKind.CAMERA);
        place(level, extra, DeviceKind.PRINTER);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "FiberTech"), ClientInformation.createDefault()) {
            @Override public void displayClientMessage(Component text, boolean overlay) { }
        };
        ItemStack spool = new ItemStack(Signalworks.FIBER_SPOOL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, spool);
        click(spool, player, left, 0);
        click(spool, player, jack, 0);
        click(spool, player, jack, 0);
        click(spool, player, right, 0);
        var world = SignalNetwork.level(level);
        test.assertTrue(world.index.links().stream().filter(link -> link.touches(jack.asLong())).count() == 2, "Spool must create two separate physical spans");
        click(spool, player, jack, 0);
        click(spool, player, extra, 0);
        test.assertTrue(world.index.links().stream().noneMatch(link -> link.touches(extra.asLong())), "A passive socket must reject a third fiber");
        player.setShiftKeyDown(true);
        click(spool, player, extra, 0);
        player.setShiftKeyDown(false);
        var secondStud = new ItemStack(Signalworks.block(DeviceKind.FIBER_JACK));
        player.setItemInHand(InteractionHand.MAIN_HAND, secondStud);
        click(secondStud, player, jack, 1);
        test.assertTrue(FiberJackBlock.mask(level.getBlockState(jack)) == 3 && secondStud.isEmpty(), "The second stud must be installed independently");
        player.setItemInHand(InteractionHand.MAIN_HAND, spool);
        click(spool, player, jack, 1);
        click(spool, player, extra, 0);
        test.assertTrue(world.index.links().stream().anyMatch(link -> link.touches(extra.asLong())), "An adjacent socket in the same block must accept its own cable");
        var graph = FiberGraph.build(world.index.topology(), Set.of(), Set.copyOf(world.index.links()));
        test.assertTrue(graph.routeAt(left.asLong()) == graph.routeAt(right.asLong())
                        && graph.routeAt(left.asLong()) != graph.routeAt(extra.asLong()), "Patch panel sockets must be independent and passive");
        test.assertTrue(graph.routeAt(jack.asLong()) == FiberGraph.DISCONNECTED, "Patch panel must have no logical route entry");
        level.removeBlock(jack, false);
        test.assertTrue(world.index.links().stream().noneMatch(link -> link.touches(jack.asLong())), "Removing the socket block must clear its links");
        test.succeed();
    }

    @GameTest(template = LAB, timeoutTicks = 900)
    public static void switchAndTowerBeyondLoadedChunks(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        ChunkPos far = new ChunkPos(test.absolutePos(new BlockPos(1600, 1, 1120)));
        BlockPos switchPos = new BlockPos(far.getMinBlockX() + 7, test.absolutePos(new BlockPos(0, 2, 0)).getY(), far.getMinBlockZ() + 7);
        BlockPos source = switchPos.offset(0, 0, 3);
        BlockPos tower = switchPos.offset(-3, 0, 0);
        BlockPos computer = switchPos.offset(3, 0, 0);
        WorldNetwork world = SignalNetwork.level(level);
        test.assertTrue(world.retainCamera(switchPos.asLong()), "Could not load a remote test chunk");
        level.getChunk(far.x, far.z);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.getChunkSource().getChunkNow(far.x, far.z) != null, "Remote fixture did not load"))
                .thenExecute(() -> {
                    power(level, source);
                    place(level, switchPos, DeviceKind.SWITCH);
                    place(level, tower, DeviceKind.BASE_STATION_MEDIUM);
                    place(level, computer, DeviceKind.COMPUTER);
                    connectPower(level, source, switchPos);
                    connectPower(level, source, tower);
                    connectPower(level, source, computer);
                    SignalworksLab.wire(level, switchPos, 1, computer, 0);
                    SignalworksLab.wire(level, switchPos, 6, tower, 0);
                    var split = FiberGraph.build(world.index.topology(), Set.of(tower.asLong()), Set.copyOf(world.index.links()));
                    test.assertTrue(split.routeAt(computer.asLong()) == FiberGraph.DISCONNECTED && split.routeAt(tower.asLong()) == FiberGraph.DISCONNECTED
                            && split.towers().stream().noneMatch(radio -> radio.block().equals(tower)), "An unpowered switch must drop both uplinks");
                })
                .thenIdle(6)
                .thenExecute(() -> DevicesSavedData.load(level).getDevice(source, CreativeBatteryDevice.class).voltage = 140)
                .thenWaitUntil(() -> {
                    test.assertTrue(world.ready() && world.graph().routeAt(computer.asLong()) == world.graph().routeAt(tower.asLong())
                            && world.graph().routeAt(computer.asLong()) != FiberGraph.DISCONNECTED, "Powered switch did not bridge its ports");
                })
                .thenExecute(() -> world.releaseCamera(switchPos.asLong()))
                .thenWaitUntil(() -> test.assertTrue(level.getChunkSource().getChunkNow(far.x, far.z) == null, "Remote switch chunk did not unload"))
                .thenIdle(35)
                .thenExecute(() -> {
                    var load = DevicesSavedData.load(level).getDevice(switchPos, ElectricalLoad.class);
                    long route = world.graph().routeAt(computer.asLong());
                    test.assertTrue(world.machine(switchPos.asLong()) == null && load != null && load.supply().online(),
                            "Unloaded switch must retain native CEE power: " + (load == null ? "missing device" : load.supply()));
                    test.assertTrue(route == world.graph().routeAt(tower.asLong()) && route != FiberGraph.DISCONNECTED, "Switch stopped routing after unload");
                    test.assertTrue(world.graph().towers().stream().anyMatch(radio -> radio.block().equals(tower) && radio.route() == route),
                            "Unloaded tower stopped broadcasting");
                })
                .thenSucceed();
    }

    @GameTest(template = LAB)
    public static void radioStrengthAndObstacles(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos source = test.absolutePos(new BlockPos(1, 2, 4));
        BlockPos target = test.absolutePos(new BlockPos(8, 2, 4));
        BlockPos second = source.north(2);
        var first = new FiberGraph.Tower(source, 1, DeviceKind.BASE_STATION);
        var two = new FiberGraph.Tower(second, 1, DeviceKind.BASE_STATION);
        var terrain = TerrainEvents.obtain(level);
        terrain.observe(level.getChunkAt(source));
        terrain.observe(level.getChunkAt(target));
        int clear = RadioCoverage.sample(List.of(first), target, null).strength();
        int combined = RadioCoverage.sample(List.of(first, two), target, null).strength();
        int halfRange = RadioCoverage.sample(List.of(first), source.east(256), null).strength();
        int edge = RadioCoverage.sample(List.of(first), source.east(512), null).strength();
        test.assertTrue(halfRange >= 35 && edge >= 18 && halfRange > edge, "Clear-space signal must decay gradually through the rated range");
        test.assertTrue(combined > clear, "Two transmitters on the same uplink must combine their signal");
        for (int x = 3; x <= 6; x++) for (int y = 2; y < 7; y++) test.setBlock(x, y, 4, Blocks.STONE);
        BlockPos wall = test.absolutePos(new BlockPos(4, 6, 4));
        test.assertTrue(terrain.height(wall.getX(), wall.getZ()) >= wall.getY() + 1, "The terrain cache must follow block edits");
        int blocked = RadioCoverage.sample(List.of(first), target, terrain).strength();
        test.assertTrue(blocked < clear, "Cached column heights must attenuate the signal");
        for (DeviceKind type : List.of(DeviceKind.BASE_STATION, DeviceKind.BASE_STATION_MEDIUM, DeviceKind.BASE_STATION_LONG)) {
            var tower = new FiberGraph.Tower(source, 1, type);
            test.assertTrue(RadioCoverage.sample(List.of(tower), source.east(type.range() - 1), null).strength() > 0
                    && RadioCoverage.sample(List.of(tower), source.east(type.range() + 1), null).strength() == 0, "Radio cutoff failed for " + type);
        }
        test.succeed();
    }

    @GameTest(template = LAB, timeoutTicks = 150)
    public static void lcdWallAndLight(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos source = test.absolutePos(new BlockPos(6, 1, 4));
        var battery = power(level, source);
        test.runAfterDelay(5, () -> battery.voltage = 160);
        BlockPos hub = source.above();
        place(level,hub,DeviceKind.SWITCH);
        connectPower(level,source,hub);
        BlockPos[] displays = {test.absolutePos(new BlockPos(3, 1, 3)), test.absolutePos(new BlockPos(4, 1, 3)),
                test.absolutePos(new BlockPos(3, 2, 3)), test.absolutePos(new BlockPos(4, 2, 3))};
        for (BlockPos pos : displays) {
            level.setBlockAndUpdate(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
            place(level, pos, pos.equals(displays[0]) ? DeviceKind.LCD : DeviceKind.WIRELESS_LCD);
            if (pos.equals(displays[0])) DisplayWall.text((MachineEntity) level.getBlockEntity(pos), "Existing projection");
            connectPower(level, source, pos);
        }
        for (int i=0;i<displays.length;i++) SignalworksLab.wire(level,hub,i,displays[i],0);
        var net = SignalNetwork.level(level);
        var terminal = UUID.randomUUID();
        var mail = MailStore.of(level.getServer());
        mail.register(terminal,"ScreenLab");
        var tech = LineTests.engineer(level);
        java.util.function.Supplier<java.util.List<SignalPackets.Device>> directory =
                () -> net.devices(tech,net.routeAt(hub.asLong()),terminal);
        test.runAfterDelay(45, () -> {
            MachineEntity first = (MachineEntity) level.getBlockEntity(displays[0]);
            var wall = DisplayWall.find(first);
            test.assertTrue(wall.layout().width() == 2 && wall.layout().height() == 2, "Four powered flat panels must form one rectangle");
            test.assertTrue(wall.root().panel().text().equals("Existing projection"), "Expanding the LCD must retain the current projection");
            for (BlockPos pos : displays) test.assertTrue(level.getBlockState(pos).getLightEmission(level, pos) == 15, "A powered LCD must emit light level 15");
            test.assertTrue(directory.get().size()==1 && directory.get().getFirst().position()==wall.layout().anchor().asLong(),
                    "A joined, unpaired display must present one anchor");
            mail.pair(terminal, SignalNetwork.binding(net,net.index.at(displays[0].asLong())), true);
            test.assertTrue(directory.get().size()==1 && directory.get().getFirst().paired()
                    && directory.get().getFirst().position()==displays[0].asLong(),"Panel pairing lost upon joining");
            DisplayWall.text(first, "Panel test");
            test.assertTrue(wall.root().panel().text().equals("Panel test"), "Text was not projected onto the wall");
            DisplayWall.image(first, examplePicture());
            DisplayWall.image(first, examplePicture());
            test.assertTrue(wall.root().panel().images().size() == 2, "The display must queue images for rotation");
            DisplayWall.enable(first, false);
        });
        test.runAfterDelay(62, () -> {
            for (BlockPos pos : displays) test.assertTrue(level.getBlockState(pos).getLightEmission(level, pos) == 0, "Powering off must extinguish the LCD");
            MachineEntity first = (MachineEntity) level.getBlockEntity(displays[0]);
            DisplayWall.enable(first, true);
            var user = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "ScreenTech"), ClientInformation.createDefault());
            var wrench = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")));
            user.setItemInHand(InteractionHand.MAIN_HAND, wrench);
            click(wrench, user, displays[0], 0);
            test.assertTrue(directory.get().size()==4 && directory.get().stream().filter(SignalPackets.Device::paired).count()==1,
                    "Separated screens must retain individual pairings");
            for (BlockPos pos : displays) {
                MachineEntity tile = (MachineEntity) level.getBlockEntity(pos);
                test.assertTrue(DisplayWall.find(tile).tiles().size() == 1, "Create wrench action must separate the wall into individual screens");
            }
            click(wrench, user, displays[2], 0);
            var restored = DisplayWall.find(first);
            test.assertTrue(directory.get().size()==1 && directory.get().getFirst().paired(),"Rejoined display should have a single bound entry");
            test.assertTrue(restored.tiles().size() == 4 && restored.root().panel().images().size() == 2,
                    "One wrench click on a different tile must rejoin the rectangle and retain its images");
            level.removeBlock(displays[0], false);
            for (int i=1;i<4;i++) {
                var panel = (MachineEntity)level.getBlockEntity(displays[i]);
                test.assertTrue(panel.panel().layout().equals(DisplayWall.Layout.single(displays[i])),
                        "A missing corner left panels bound to an incomplete LCD");
            }
            place(level, displays[0], DeviceKind.LCD);
            var fixed = (MachineEntity)level.getBlockEntity(displays[0]);
            DisplayWall.refresh(fixed);
            test.assertTrue(fixed.panel().layout().width() == 2 && DisplayWall.find(fixed).root().panel().images().size() == 2,
                    "The display must rejoin after the missing corner is repaired");
            test.succeed();
        });
    }

    @GameTest(template = LAB, timeoutTicks = 160)
    public static void cameraUpgradesAndTurret(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos source = test.absolutePos(new BlockPos(2, 1, 2));
        BlockPos turretPos = source.offset(3, 0, 1);
        BlockPos station = source.offset(0, 0, 3);
        BlockPos switchPos = source.offset(2, 0, 3);
        BlockPos suspended = source.offset(3, 2, 3);
        var battery = power(level, source);
        place(level, turretPos, DeviceKind.TURRET);
        place(level, station, DeviceKind.BASE_STATION);
        place(level, switchPos, DeviceKind.SWITCH);
        level.setBlockAndUpdate(suspended.above(), Blocks.SMOOTH_STONE.defaultBlockState());
        place(level, suspended, DeviceKind.PTZ_CAMERA);
        for (BlockPos pos : List.of(turretPos, station, switchPos, suspended)) connectPower(level, source, pos);
        SignalworksLab.wire(level, switchPos, 0, station, 0);
        SignalworksLab.wire(level, switchPos, 1, suspended, 0);
        var world = SignalNetwork.level(level);
        var turret = (MachineEntity) level.getBlockEntity(turretPos);
        var ptz = (MachineEntity) level.getBlockEntity(suspended);
        var author = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "VideoTech"),
                ClientInformation.createDefault()) {
            @Override public void displayClientMessage(Component message, boolean overlay) { }
        };
        test.assertTrue(!turret.radioInstalled() && !turret.cameraAvailable(), "A new turret must start without expansion cards");
        ItemStack radio = new ItemStack(Signalworks.RADIO_CARD.get());
        turret.changeRadio(radio, author);
        turret.changeCameraModule(new ItemStack(Signalworks.CAMERA_MODULE.get()), author);
        test.assertTrue(radio.isEmpty() && world.index.at(turretPos.asLong()).radio() && turret.cameraAvailable(),
                "Expansion cards should be consumed, enable video and update the radio index");
        ptz.rig().aim(-30, 70);
        test.assertTrue(ptz.rig().yaw() == 330 && ptz.rig().pitch() == 45, "PTZ range should wrap yaw and clamp tilt");
        ptz.rig().light(true);
        turret.ammunition().insertItem(0, new ItemStack(Items.ARROW, 6), false);
        test.runAfterDelay(5, () -> battery.voltage = 180);
        for (int tick = 30; tick < 65; tick += 4) test.runAfterDelay(tick, () -> world.routeAt(turretPos.asLong()));
        test.runAfterDelay(65, () -> {
            test.assertTrue(ptz.powered() && level.getBlockState(suspended).getLightEmission(level, suspended) == 15, "Native power must turn on the light");
            test.assertTrue(world.routeAt(turretPos.asLong()) == world.routeAt(station.asLong()), "Installed radio must connect the turret");
            turret.rig().aim(0, 0);
            turret.rig().launchPower(0);
            test.assertTrue(TurretControl.fire(level, turret) && turret.ammunition().getStackInSlot(0).getCount() == 5,
                    "Manual fire must spawn a native projectile and consume one tagged item");
            verifyArrowSpeed(test, turretPos, .65);
            test.assertTrue(!TurretControl.fire(level, turret), "Manual fire must respect its cooldown");
            ptz.rig().light(false);
        });
        test.runAfterDelay(81, () -> {
            turret.rig().launchPower(500);
            test.assertTrue(TurretControl.fire(level, turret), "The raised power must permit a second shot");
            verifyArrowSpeed(test, turretPos, 2.6);
            turret.rig().launchPower(45);
            var saved = new net.minecraft.nbt.CompoundTag();
            turret.rig().save(saved);
            var restored = new CameraRig();
            restored.read(saved);
            test.assertTrue(restored.launchPower() == 45, "Launch power must survive saving");
            var list = TurretTargets.parse("cow, minecraft:cow");
            test.assertTrue(list != null && list.text().equals("minecraft:cow") && TurretTargets.parse("minecraft:player") == null,
                    "The automatic list must validate and deduplicate registered mob IDs");
            turret.rig().targets(list);
            turret.rig().save(saved);
            restored.read(saved);
            test.assertTrue(restored.targets().equals(list), "The configured mob list must survive saving");
        });
        test.runAfterDelay(101, () -> {
            var hostile = EntityType.ZOMBIE.create(level);
            hostile.setNoAi(true);
            hostile.setNoGravity(true);
            hostile.setPersistenceRequired();
            hostile.setInvulnerable(true);
            hostile.moveTo(turretPos.getX() + 3.5, turretPos.getY(), turretPos.getZ() + .5);
            test.assertTrue(level.addFreshEntity(hostile), "The hostile fixture must be added to the level");
            turret.rig().automatic(true);
        });
        test.runAfterDelay(117, () -> {
            test.assertTrue(turret.ammunition().getStackInSlot(0).getCount() == 4, "Automatic mode must ignore an unlisted zombie");
            var cow = EntityType.COW.create(level);
            cow.setNoAi(true);
            cow.setNoGravity(true);
            cow.moveTo(turretPos.getX() + 3.5, turretPos.getY(), turretPos.getZ() + 1.5);
            test.assertTrue(level.addFreshEntity(cow), "The specified cow should spawn");
        });
        test.startSequence().thenWaitUntil(() -> test.assertTrue(turret.ammunition().getStackInSlot(0).getCount() < 4,
                "Automatic mode failed to target the specified cow"))
                .thenExecute(() -> {
                    test.assertTrue(level.getBlockState(suspended).getLightEmission(level, suspended) == 0, "A switched-off light must extinguish");
                    author.setShiftKeyDown(true);
                    author.getAbilities().instabuild = true;
                    turret.changeRadio(new ItemStack(Signalworks.RADIO_CARD.get()), author);
                    test.assertTrue(!turret.radioInstalled() && world.routeAt(turretPos.asLong()) == FiberGraph.DISCONNECTED,
                            "Removing the radio card must immediately disconnect a wireless-only fixed device");
                })
                .thenSucceed();
    }

    @GameTest(template = LAB)
    public static void handsetMailboxAndRemoval(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        MailStore store = MailStore.of(level.getServer());
        ItemStack phone = new ItemStack(Signalworks.HANDSET.get());
        UUID a = HandsetItem.identity(store, phone, "First"), b = UUID.randomUUID(), c = UUID.randomUUID();
        test.assertTrue(!a.equals(HandsetItem.identity(store, new ItemStack(Signalworks.HANDSET.get()), "Other")), "Physical phones must have independent identities");
        ItemStack forged = new ItemStack(Signalworks.HANDSET.get());
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, forged,
                tag -> tag.putUUID("HandsetId", a));
        test.assertTrue(!a.equals(HandsetItem.identity(store, forged, "Unverified")), "A public device UUID must not open a mailbox");
        store.remove(HandsetItem.existingIdentity(forged));
        store.register(b, "Second");
        store.register(c, "Third");
        UUID group = store.createGroup(a, "Maintenance", Set.of(b));
        test.assertTrue(group != null, "Group creation failed");
        test.assertTrue(store.send(a, b, MailPackets.Kind.TEXT, "Private", new byte[0]), "Private message failed");
        byte[] jpg = examplePicture();
        test.assertTrue(MediaValidation.jpeg(jpg), "A compressed JPEG failed validation");
        test.assertTrue(store.send(a, group, MailPackets.Kind.IMAGE, "Group image", jpg), "Group image failed");
        test.assertTrue(store.inbox(1, c).messages().isEmpty(), "Third phone must not see private or group mail");
        var picture = store.inbox(1, b).messages().getLast();
        test.assertTrue(store.media(1, c, picture.id()) == null && store.media(1, b, picture.id()) != null, "Media access must match the mailbox");
        test.assertTrue(store.send(b, a, MailPackets.Kind.VOICE, "", new byte[800]), "Voice attachment failed");
        test.assertTrue(store.send(b, MailPackets.EVERYONE, MailPackets.Kind.LOCATION, "minecraft:overworld 1, 2, 3", new byte[0]), "Broadcast failed");
        test.assertTrue(store.inbox(1, c).messages().getLast().kind() == MailPackets.Kind.LOCATION, "Registered offline phone did not receive the server broadcast");
        var position = Vec3.atCenterOf(test.absolutePos(new BlockPos(3, 1, 3)));
        var drop = new ItemEntity(level, position.x, position.y, position.z, phone);
        level.addFreshEntity(drop);
        test.runAfterDelay(5, drop::discard);
        test.runAfterDelay(30, () -> {
            test.assertTrue(store.inbox(1, a).messages().isEmpty() && !store.send(c, a, MailPackets.Kind.TEXT, "Gone", new byte[0]),
                    "A discarded handset must lose its address and mailbox");
            store.remove(b);
            store.remove(c);
            test.succeed();
        });
    }

    private static void verifyArrowSpeed(GameTestHelper test, BlockPos turret, double speed) {
        var arrows = test.getLevel().getEntitiesOfClass(AbstractArrow.class, new AABB(turret).inflate(2), arrow -> !arrow.isRemoved());
        test.assertTrue(arrows.size() == 1, "The turret must spawn a native arrow");
        var arrow = arrows.getFirst();
        test.assertTrue(Math.abs(arrow.getDeltaMovement().length() - speed) < .02, "The native arrow must match the configured launch speed");
        arrow.discard();
    }

    static void place(ServerLevel level, BlockPos pos, DeviceKind kind) {
        level.setBlockAndUpdate(pos, Signalworks.block(kind).defaultBlockState());
    }

    static CreativeBatteryDevice power(ServerLevel level, BlockPos pos) {
        var source = (CreativeBatteryBlock) BuiltInRegistries.BLOCK.get(ResourceLocation.parse("electroenergetics:creative_battery"));
        level.setBlockAndUpdate(pos, source.defaultBlockState());
        source.ensureNodesExist(level, pos, source.defaultBlockState());
        var result = DevicesSavedData.load(level).getDevice(pos, CreativeBatteryDevice.class);
        result.voltage = 118;
        return result;
    }

    static void connectPower(ServerLevel level, BlockPos source, BlockPos target) {
        var grid = InfrastructureSavedData.load(level);
        for (int pin = 0; pin <= 1; pin++) grid.connect(new InWorldNode(pin, source), new InWorldNode(pin, target), CEEWireTypes.COPPER.get());
    }

    private static void verifyPower(GameTestHelper test, BlockPos pos, double volts, int tick) {
        test.runAfterDelay(tick, () -> {
            var sample = DevicesSavedData.load(test.getLevel()).getDevice(pos, ElectricalLoad.class).supply();
            test.assertTrue(sample.online() && Math.abs(sample.voltage() - volts) < 1 && Math.abs(sample.watts() - DeviceKind.SWITCH.watts) < .14,
                    "Expected " + DeviceKind.SWITCH.watts + " W at " + volts + " V, saw " + sample);
        });
    }

    private static void verifyCutoff(GameTestHelper test, BlockPos pos) {
        var sample = DevicesSavedData.load(test.getLevel()).getDevice(pos, ElectricalLoad.class).supply();
        test.assertTrue(!sample.online() && sample.watts() < .001, "Device drew operational power outside 110–250 V: " + sample);
    }

    private static void click(ItemStack spool, ServerPlayer player, BlockPos pos, int port) {
        var hit = FiberSpoolItem.point(player.serverLevel().getBlockState(pos), pos, port);
        spool.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.NORTH, pos, false)));
    }

    static byte[] examplePicture() {
        var image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            graphics.setColor(new java.awt.Color(28, 55, 83));
            graphics.fillRect(0, 0, 200, 100);
            graphics.setColor(new java.awt.Color(219, 234, 246));
            graphics.fillRect(13, 20, 3, 60);
            graphics.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 21));
            graphics.drawString("SIGNALWORKS", 24, 49);
            graphics.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 11));
            graphics.drawString("YARD DISPLAY  /  ONLINE", 25, 70);
        } finally {
            graphics.dispose();
        }
        try (var bytes = new ByteArrayOutputStream()) {
            ImageIO.write(image, "JPEG", bytes);
            return bytes.toByteArray();
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }
}
