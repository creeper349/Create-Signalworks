package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.scroll_value.VoltageScrollValueBehaviour;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.capabilities.Capabilities;

final class SignalworksShowcaseWorld {
    private static final String WALL_TEXT = "SIGNALWORKS / 03\n信号工坊 · 通信与自动化展示\n光纤骨干  /  无线基站  /  原版实时画面\nFIBER · RADIO · LIVE VIDEO";
    private static final BlockPos CORE = new BlockPos(0, 1, 3);
    private static final BlockPos SPEAKER = new BlockPos(-8, 1, 3);
    private static final BlockPos DESK = new BlockPos(-3, 1, 3);
    private static final BlockPos PATCH = new BlockPos(1, 2, 7);
    private static final BlockPos TOWER = new BlockPos(-13, 7, 15);
    private static final BlockPos FIXED = new BlockPos(-8, 3, 15);
    private static final BlockPos PTZ = new BlockPos(8, 3, 13);
    private static final BlockPos TURRET = new BlockPos(9, 1, 17);
    private static final BlockPos DISPLAY = new BlockPos(0, 3, 13);
    private static final BlockPos POWER = new BlockPos(-4, 0, 8);
    private static final BlockPos POWER_REMOTE = new BlockPos(7, 0, 15);
    private static final BlockPos POWER_SCREEN = new BlockPos(0, 1, 15);

    static void build(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos origin = origin(level);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        level.setDayTime(2700);
        plaza(level, origin);
        BlockPos supply = origin.offset(POWER);
        BlockPos remoteSupply = origin.offset(POWER_REMOTE);
        battery(level, supply);
        battery(level, remoteSupply);
        battery(level, origin.offset(POWER_SCREEN));
        BlockPos core = origin.offset(CORE);
        BlockPos desk = origin.offset(DESK);
        device(level, core, supply, DeviceKind.SWITCH, Direction.NORTH, "核心交换机 / Core");
        device(level, desk, supply, DeviceKind.COMPUTER, Direction.NORTH, "控制台 / Console");
        device(level, origin.offset(-6, 1, 3), supply, DeviceKind.CHARGER, Direction.NORTH, "充电台 / Charging");
        BlockPos printer = origin.offset(3, 1, 3);
        device(level, printer, supply, DeviceKind.PRINTER, Direction.NORTH, "工单打印 / Printer");
        BlockPos lights = origin.offset(6, 1, 3);
        device(level, lights, supply, DeviceKind.REDSTONE_CONTROLLER, Direction.NORTH, "场地灯 / Yard Lamps");
        block(level, origin.offset(7, 1, 3), Blocks.REDSTONE_LAMP);

        for (int height = 0; height < 7; height++) block(level, origin.offset(-13, height, 15), Signalworks.block(DeviceKind.TOWER));
        device(level, origin.offset(TOWER), supply, DeviceKind.BASE_STATION, Direction.NORTH, "西塔 / West Radio");
        var fixed = device(level, origin.offset(FIXED), supply, DeviceKind.CAMERA, Direction.EAST, "固定机位 / Plaza");
        var ptz = device(level, origin.offset(PTZ), remoteSupply, DeviceKind.PTZ_CAMERA, Direction.WEST, "云台机位 / PTZ");
        ptz.changeRadio(new ItemStack(Signalworks.RADIO_CARD.get()), player);
        ptz.rig().aim(22, 8);
        ptz.rig().light(true);
        ptz.syncPanel();

        var turret = device(level, origin.offset(TURRET), remoteSupply, DeviceKind.TURRET, Direction.SOUTH, "试验炮台 / Range");
        turret.changeRadio(new ItemStack(Signalworks.RADIO_CARD.get()), player);
        turret.changeCameraModule(new ItemStack(Signalworks.CAMERA_MODULE.get()), player);
        turret.ammunition().insertItem(0, new ItemStack(Items.SNOWBALL, 16), false);
        turret.rig().aim(0, 0);
        turret.syncPanel();

        for (int x = 0; x <= 2; x++) for (int y = 2; y <= 3; y++) {
            var tile = device(level, origin.offset(x, y, 13), origin.offset(POWER_SCREEN), DeviceKind.LCD, Direction.NORTH,
                    x == 0 && y == 3 ? "广场大屏 / Display Wall" : "LCD " + x + "." + y);
            if (x != 0 || y != 3) tile.changeRadio(new ItemStack(Signalworks.RADIO_CARD.get()), player);
        }
        var display = machine(level, origin.offset(DISPLAY));
        DisplayWall.refresh(display);
        DisplayWall.text(display, WALL_TEXT);

        var stud = Signalworks.block(DeviceKind.FIBER_JACK).defaultBlockState().setValue(FiberJackBlock.FACING, Direction.NORTH);
        for (int port = 0; port < FiberJackBlock.PORTS.length; port++) {
            stud = stud.setValue(FiberJackBlock.PORTS[port], port == 0 || port == 2 || port == 5);
        }
        var patch = origin.offset(PATCH);
        level.setBlockAndUpdate(patch, stud);
        wire(level, core, 0, patch, 0);
        wire(level, patch, 0, origin.offset(TOWER), 0);
        wire(level, core, 1, desk, 0);
        wire(level, core, 2, printer, 0);
        wire(level, core, 3, lights, 0);
        wire(level, core, 4, fixed.getBlockPos(), 0);
        wire(level, core, 5, display.getBlockPos(), 0);

        ensureSpeaker(level);
        var printInput = level.getCapability(Capabilities.ItemHandler.BLOCK, printer, Direction.UP);
        printInput.insertItem(0, new ItemStack(Items.PAPER, 32), false);
        printInput.insertItem(1, new ItemStack(Items.BOOK, 16), false);
        supplies(level, origin, player);
        BlockPos spawn = origin.offset(0, 3, -12);
        level.setDefaultSpawnPos(spawn, 0);
        player.teleportTo(spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5);
        player.setYRot(0);
        player.setXRot(11);
    }

    static void ensureSpeaker(ServerLevel level) {
        BlockPos origin = origin(level);
        BlockPos pos = origin.offset(SPEAKER);
        if (level.getBlockState(pos).getBlock() == Signalworks.block(DeviceKind.SPEAKER)) return;
        device(level, pos, origin.offset(POWER), DeviceKind.SPEAKER, Direction.NORTH, "广播播音 / PA Speaker");
        wire(level, origin.offset(CORE), 6, pos, 0);
        sign(level, origin.offset(-8, 0, 1), "场地广播", "在手机上配对", "可播放提示和警报", "支持三秒语音");
    }

    private static void plaza(ServerLevel level, BlockPos origin) {
        for (int x = -18; x <= 18; x++) for (int z = -14; z <= 32; z++) {
            Block floor = Math.abs(x) == 18 || z == -14 || z == 32 ? Blocks.DEEPSLATE_TILES
                    : Math.abs(x) <= 2 || z == 0 || z == 9 ? Blocks.POLISHED_ANDESITE
                    : z >= 18 && x >= 5 ? Blocks.SMOOTH_STONE : Blocks.LIGHT_GRAY_CONCRETE;
            block(level, origin.offset(x, -1, z), floor);
        }
        for (int x = -5; x <= 5; x++) for (int z = -13; z <= -10; z++) {
            block(level, origin.offset(x, 0, z), Blocks.POLISHED_DEEPSLATE);
            block(level, origin.offset(x, 1, z), Blocks.SMOOTH_STONE);
            block(level, origin.offset(x, 2, z), Blocks.POLISHED_ANDESITE);
            block(level, origin.offset(x, 0, -9), Blocks.POLISHED_ANDESITE_STAIRS);
        }
        for (int x = -8; x <= 8; x++) {
            block(level, origin.offset(x, 0, 3), x % 3 == 0 ? Blocks.LIGHT_BLUE_CONCRETE : Blocks.POLISHED_DEEPSLATE);
            block(level, origin.offset(x, 4, 5), Blocks.WHITE_CONCRETE);
            block(level, origin.offset(x, 4, 6), x % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.SMOOTH_QUARTZ);
            block(level, origin.offset(x, 4, 7), Blocks.WHITE_CONCRETE);
        }
        for (int x : new int[]{-8, 8}) for (int y = 0; y < 4; y++) block(level, origin.offset(x, y, 6), Blocks.POLISHED_DEEPSLATE);
        for (int x = -3; x <= 4; x++) for (int y = 0; y <= 5; y++) {
            block(level, origin.offset(x, y, 14), x == -3 || x == 4 || y == 0 || y == 5 ? Blocks.POLISHED_DEEPSLATE : Blocks.WHITE_CONCRETE);
        }
        for (int x = 5; x <= 16; x++) {
            block(level, origin.offset(x, 0, 30), Blocks.DEEPSLATE_TILE_WALL);
            if (x % 3 == 0) {
                block(level, origin.offset(x, 1, 29), Blocks.TARGET);
                block(level, origin.offset(x, -1, 18), Blocks.YELLOW_CONCRETE);
            }
        }
        for (int z = 20; z <= 29; z++) for (int x : new int[]{5, 16}) block(level, origin.offset(x, 0, z), Blocks.IRON_BARS);
        for (int x = 6; x <= 15; x++) for (int z = 24; z <= 29; z++) {
            block(level, origin.offset(x, 4, z), z == 24 || z == 29 ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ);
        }
        for (int x : new int[]{6, 15}) for (int z : new int[]{24, 29}) {
            for (int y = 0; y <= 3; y++) block(level, origin.offset(x, y, z), Blocks.POLISHED_DEEPSLATE);
        }
        for (int y = 0; y < 4; y++) {
            block(level, origin.offset(-8, y, 16), y == 3 ? Blocks.WHITE_CONCRETE : Blocks.POLISHED_DEEPSLATE);
            block(level, origin.offset(9, y, 13), Blocks.POLISHED_DEEPSLATE);
        }
        block(level, origin.offset(8, 4, 13), Blocks.WHITE_CONCRETE);
        block(level, origin.offset(9, 4, 13), Blocks.WHITE_CONCRETE);
        block(level, origin.offset(TURRET).below(), Blocks.YELLOW_CONCRETE);
        block(level, origin.offset(PATCH).south(), Blocks.POLISHED_DEEPSLATE);
        for (int x : new int[]{-15, 15}) for (int z : new int[]{-3, 8, 22}) {
            for (int y = 0; y < 3; y++) block(level, origin.offset(x, y, z), Blocks.DEEPSLATE_TILE_WALL);
            block(level, origin.offset(x, 3, z), Blocks.SEA_LANTERN);
            block(level, origin.offset(x, 4, z), Blocks.POLISHED_DEEPSLATE_SLAB);
        }

        sign(level, origin.offset(-3, 3, -10), "信号工坊 03", "通信与自动化展场", "SIGNALWORKS", "向前走 · Start here");
        sign(level, origin.offset(3, 3, -10), "展场导览", "左：终端与光纤", "中：LCD 和摄像头", "右：炮台试验区");
        sign(level, origin.offset(-3, 0, 1), "控制台 / CONSOLE", "右键打开电脑", "设备 → 配对", "也可用手机接入");
        sign(level, origin.offset(2, 0, 1), "打印与红石", "打印机已装纸和书", "可遥控场地灯", "CEE 电源设为 180V");
        sign(level, origin.offset(-3, 0, 10), "六块 LCD 自动拼接", "右键屏幕查看状态", "手机可投屏图文", "Create 扳手可拆分");
        sign(level, origin.offset(-10, 0, 10), "固定摄像机", "向西看光塔", "三枚独立光纤接头", "无线基站接入骨干");
        sign(level, origin.offset(6, 0, 10), "无线云台 / PTZ", "调节转角与仰角", "远程开关补光灯", "无线网卡已安装");
        sign(level, origin.offset(8, 0, 16), "自动炮台试验区", "自带雪球与摄像头", "设备 → 手动或自动", "箱内有刷怪蛋与弹药");
        sign(level, origin.offset(11, 0, 16), "弹药 / AMMUNITION", "手持弹药右键装填", "潜行右键整组装填", "请在围栏内放怪");
    }

    private static void battery(ServerLevel level, BlockPos pos) {
        Block battery = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("electroenergetics:creative_battery"));
        block(level, pos, battery);
        ((ElectricalDeviceBlock<?>) battery).ensureNodesExist(level, pos, level.getBlockState(pos));
        var entity = level.getBlockEntity(pos);
        try {
            var getBehaviour = entity.getClass().getMethod("getBehaviour", ScrollValueBehaviour.TYPE.getClass());
            var setting = (VoltageScrollValueBehaviour) getBehaviour.invoke(entity, ScrollValueBehaviour.TYPE);
            setting.setValue(180_000);
            entity.setChanged();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not set the CEE battery voltage", error);
        }
        DevicesSavedData.load(level).getDevice(pos, CreativeBatteryDevice.class).voltage = 180;
    }

    private static MachineEntity device(ServerLevel level, BlockPos pos, BlockPos supply,
                                        DeviceKind kind, Direction front, String name) {
        level.setBlockAndUpdate(pos, Signalworks.block(kind).defaultBlockState().setValue(MachineBlock.FACING, front));
        var machine = machine(level, pos);
        machine.setIdentity(null, name);
        for (int pin = 0; pin < 2; pin++) InfrastructureSavedData.load(level)
                .connect(new InWorldNode(pin, supply), new InWorldNode(pin, pos), CEEWireTypes.COPPER.get());
        return machine;
    }

    private static void supplies(ServerLevel level, BlockPos origin, ServerPlayer player) {
        var entrance = chest(level, origin.offset(-5, 0, -5));
        entrance.setItem(0, chargedHandset());
        entrance.setItem(1, chargedHandset());
        entrance.setItem(3, new ItemStack(Signalworks.RADIO_CARD.get(), 4));
        entrance.setItem(4, new ItemStack(Signalworks.block(DeviceKind.FIBER_JACK), 8));
        entrance.setItem(5, new ItemStack(Signalworks.FIBER_SPOOL.get(), 3));
        entrance.setItem(7, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench"))));
        sign(level, origin.offset(-5, 0, -6), "演示器材", "箱内有已充电手机", "手持手机右键", "无线网卡与接头");
        var range = chest(level, origin.offset(11, 0, 17));
        range.setItem(0, new ItemStack(Items.ZOMBIE_SPAWN_EGG, 16));
        range.setItem(1, new ItemStack(Items.SKELETON_SPAWN_EGG, 16));
        range.setItem(3, new ItemStack(Items.SNOWBALL, 16));
        range.setItem(4, new ItemStack(Items.ARROW, 64));
        range.setItem(6, new ItemStack(Signalworks.CAMERA_MODULE.get(), 4));

        ItemStack handset = chargedHandset();
        var mail = MailStore.of(level.getServer());
        var address = HandsetItem.identity(mail, handset, player.getGameProfile().getName());
        var world = SignalNetwork.level(level);
        for (BlockPos key : new BlockPos[]{FIXED, PTZ, TURRET, DISPLAY, new BlockPos(3, 1, 3), new BlockPos(6, 1, 3)}) {
            mail.pair(address, SignalNetwork.binding(world, world.index.at(origin.offset(key).asLong())), true);
        }
        player.getInventory().setItem(0, handset);
        player.getInventory().setItem(1, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench"))));
        player.getInventory().selected = 0;
    }

    static void refreshRadio(ServerLevel level) {
        var world = SignalNetwork.level(level);
        var origin = origin(level);
        world.routeAt(origin.offset(TURRET).asLong());
        world.routeAt(origin.offset(PTZ).asLong());
    }

    static void verify(ServerLevel level) {
        var origin = origin(level);
        var world = SignalNetwork.level(level);
        var display = machine(level, origin.offset(DISPLAY));
        var camera = machine(level, origin.offset(PTZ));
        var turret = machine(level, origin.offset(TURRET));
        if (world.routeAt(origin.offset(DESK).asLong()) == FiberGraph.DISCONNECTED
                || world.routeAt(origin.offset(TOWER).asLong()) == FiberGraph.DISCONNECTED
                || !machine(level, origin.offset(CORE)).powered() || !machine(level, origin.offset(FIXED)).powered()
                || !display.powered() || !turret.powered() || !camera.powered()
                || !machine(level, origin.offset(SPEAKER)).powered() || world.routeAt(origin.offset(SPEAKER).asLong()) == FiberGraph.DISCONNECTED
                || !camera.radioInstalled() || !camera.rig().light() || !camera.getBlockState().getValue(MachineBlock.AUXILIARY)
                || !turret.radioInstalled() || !turret.cameraAvailable() || turret.ammunition().getStackInSlot(0).getCount() != 16
                || world.routeAt(turret.getBlockPos().asLong()) == FiberGraph.DISCONNECTED
                || world.routeAt(camera.getBlockPos().asLong()) == FiberGraph.DISCONNECTED
                || DisplayWall.find(display).layout().width() != 3 || DisplayWall.find(display).layout().height() != 2
                || !DisplayWall.find(display).root().panel().text().equals(WALL_TEXT)
                || Integer.bitCount(FiberJackBlock.mask(level.getBlockState(origin.offset(PATCH)))) != 3) {
            throw new IllegalStateException("Showcase equipment did not settle: desk route=" + world.routeAt(origin.offset(DESK).asLong())
                    + ", tower route=" + world.routeAt(origin.offset(TOWER).asLong()) + ", turret route=" + world.routeAt(turret.getBlockPos().asLong())
                    + ", camera route=" + world.routeAt(camera.getBlockPos().asLong())
                    + ", turret ammo=" + turret.ammunition().getStackInSlot(0).getCount()
                    + ", speaker route=" + world.routeAt(origin.offset(SPEAKER).asLong())
                    + ", power core/camera/display/turret=" + machine(level, origin.offset(CORE)).powered() + "/" + camera.powered()
                    + "/" + display.powered() + "/" + turret.powered() + ", LCD=" + DisplayWall.find(display).layout());
        }
    }

    static void verifyAndRestoreAmmo(ServerLevel level) {
        var ammo = machine(level, origin(level).offset(TURRET)).ammunition();
        if (ammo.getStackInSlot(0).getCount() != 15) throw new IllegalStateException("The showcase turret did not fire from the handset");
        ammo.insertItem(0, new ItemStack(Items.SNOWBALL), false);
    }

    private static BlockPos origin(ServerLevel level) {
        return new BlockPos(0, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 19, -13), 0);
    }

    private static ItemStack chargedHandset() {
        var item = new ItemStack(Signalworks.HANDSET.get());
        HandsetItem.setCharge(item, HandsetItem.CAPACITY);
        return item;
    }

    private static ChestBlockEntity chest(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH));
        return (ChestBlockEntity) level.getBlockEntity(pos);
    }

    private static void sign(ServerLevel level, BlockPos pos, String... lines) {
        level.setBlockAndUpdate(pos, Blocks.BIRCH_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 8));
        var sign = (SignBlockEntity) level.getBlockEntity(pos);
        var text = sign.getFrontText();
        for (int line = 0; line < lines.length; line++) text = text.setMessage(line, Component.literal(lines[line]));
        sign.setText(text, true);
        sign.setWaxed(true);
        sign.setChanged();
    }

    private static MachineEntity machine(ServerLevel level, BlockPos pos) {
        return (MachineEntity) level.getBlockEntity(pos);
    }

    private static void block(ServerLevel level, BlockPos pos, Block block) {
        level.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private static void wire(ServerLevel level, BlockPos first, int firstPort, BlockPos second, int secondPort) {
        SignalworksLab.wire(level, first, firstPort, second, secondPort);
    }
}
