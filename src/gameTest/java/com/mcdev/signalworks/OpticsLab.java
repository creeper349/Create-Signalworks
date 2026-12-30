package com.mcdev.signalworks;

import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;

final class OpticsLab {
    static final BlockPos SITE = new BlockPos(840, -60, 840);
    static final BlockPos LENS = SITE.above(3);
    static final BlockPos DESK = SITE.west(208);
    static final BlockPos PRIMARY = DESK.offset(4,0,1);
    static final BlockPos SPARE = DESK.offset(4,0,7);
    static final BlockPos CORE = DESK.offset(2,0,1);
    static final BlockPos EDGE = DESK.offset(7,0,1);
    static final BlockPos TEST_LIGHT = SITE.offset(-2, 1, 10);
    static final BlockPos BEARING = SITE.offset(-5,3,15);
    static final BlockPos GEAR = SITE.offset(5, 2, 8);
    static final String NAME = "C01 · 试验广场";
    static final float PITCH = 10;
    static final Vec3 EYE = Vec3.atLowerCornerOf(LENS).add(.5, .53, .5).add(Vec3.directionFromRotation(PITCH, 0).scale(.37));

    static void build(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var rules = level.getGameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
        level.setDayTime(6000);
        plaza(level, SITE);
        LineQa.pair(level, SITE.offset(-8,0,14), 16, 0, Direction.EAST);
        for (int i=1;i<=3;i++) level.setBlockAndUpdate(BEARING.south().below(i),Blocks.POLISHED_ANDESITE.defaultBlockState());
        var motor = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor"));
        var bearing = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_bearing"));
        level.setBlockAndUpdate(BEARING.south(),motor.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.NORTH));
        level.setBlockAndUpdate(BEARING,bearing.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.NORTH));
        var axle = BEARING.north();
        level.setBlockAndUpdate(axle,Blocks.HONEY_BLOCK.defaultBlockState());
        for (var side : new Direction[]{Direction.EAST,Direction.WEST,Direction.UP,Direction.DOWN})
            level.setBlockAndUpdate(axle.relative(side),(side == Direction.UP ? Blocks.ORANGE_CONCRETE : Blocks.QUARTZ_BLOCK).defaultBlockState());
        level.setBlockAndUpdate(LENS.above(), Blocks.SMOOTH_QUARTZ.defaultBlockState());
        var grid = InfrastructureSavedData.load(level);
        var source = LENS.north(3);
        battery(level, source);
        SignalworksLab.add(level, grid, source, LENS, DeviceKind.PTZ_CAMERA, Direction.SOUTH, player, NAME);
        var machine = (MachineEntity) level.getBlockEntity(LENS);
        machine.rig().aim(0, PITCH);
        machine.setChanged();
        var remote = DESK.south(2);
        battery(level, remote);
        SignalworksLab.add(level, grid, remote, DESK, DeviceKind.COMPUTER, Direction.NORTH, player, "远程监控室");
        var desk = (MachineEntity) level.getBlockEntity(DESK);
        var join = LENS.west(104);
        level.setBlockAndUpdate(join, Signalworks.block(DeviceKind.FIBER_JACK).defaultBlockState());
        SignalworksLab.wire(level, LENS, 0, join, 0);
        SignalworksLab.add(level, grid, remote, CORE, DeviceKind.CORE_SWITCH, Direction.NORTH, player, "监控核心");
        SignalworksLab.add(level, grid, remote, EDGE, DeviceKind.SWITCH, Direction.NORTH, player, "光纤上行");
        SignalworksLab.add(level, grid, remote, PRIMARY, DeviceKind.SWITCH, Direction.NORTH, player, "主路");
        SignalworksLab.add(level, grid, remote, SPARE, DeviceKind.SWITCH, Direction.NORTH, player, "备路");
        SignalworksLab.wire(level, join, 0, EDGE, 0);
        SignalworksLab.wire(level, DESK, 0, CORE, 0);
        SignalworksLab.wire(level, CORE, 1, PRIMARY, 0);
        SignalworksLab.wire(level, CORE, 2, SPARE, 0);
        SignalworksLab.wire(level, EDGE, 1, PRIMARY, 1);
        SignalworksLab.wire(level, EDGE, 2, SPARE, 1);
        var routeWorld = SignalNetwork.level(level);
        MailStore.of(level.getServer()).register(desk.identity(), desk.terminalName());
        MailStore.of(level.getServer()).pair(desk.identity(), SignalNetwork.binding(routeWorld, routeWorld.index.at(LENS.asLong())), true);
        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(EYE.x, EYE.y - player.getEyeHeight(), EYE.z, 0, PITCH);
    }

    static void verifyPath(ServerPlayer player, boolean switched) {
        var world = SignalNetwork.level(player.serverLevel());
        var path = world.graph().path(DESK.asLong(), LENS.asLong());
        var branch = switched ? SPARE : PRIMARY;
        var other = switched ? PRIMARY : SPARE;
        if (path == null || path.nodes().length != 5 || path.nodes()[2] != branch.asLong()
                || world.traffic.streams(branch.asLong()) != 1 || world.traffic.streams(other.asLong()) != 0)
            throw new IllegalStateException("Video failed to use " + branch + " " + path);
        Signalworks.LOGGER.info("SW_FAILOVER secondary={} path={}m streams(primary,backup)={},{}",
                switched, path.metres(), world.traffic.streams(PRIMARY.asLong()), world.traffic.streams(SPARE.asLong()));
        if (!switched) {
            var a = new com.george_vi.electroenergetics.foundation.nodes.InWorldNode(0, DESK.south(2));
            var b = new com.george_vi.electroenergetics.foundation.nodes.InWorldNode(0, PRIMARY);
            InfrastructureSavedData.load(player.serverLevel()).removeConnectionNoDrops(
                new com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection(a,b));
        }
    }

    static void battery(ServerLevel world, BlockPos pos) {
        Block battery = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("electroenergetics:creative_battery"));
        world.setBlockAndUpdate(pos, battery.defaultBlockState());
        ((ElectricalDeviceBlock<?>) battery).ensureNodesExist(world, pos, battery.defaultBlockState());
        power(world, pos);
    }

    static void power(ServerLevel level, BlockPos pos) {
        power(level, pos, 220);
    }

    static void power(ServerLevel level, BlockPos pos, int volts) {
        var entity = (com.simibubi.create.foundation.blockEntity.SmartBlockEntity)level.getBlockEntity(pos);
        entity.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE).setValue(volts * 1000);
        entity.setChanged();
        DevicesSavedData.load(level).getDevice(pos, CreativeBatteryDevice.class).voltage = volts;
    }

    static void plaza(ServerLevel level, BlockPos origin) {
        for (int x = -17; x <= 17; x++) {
            for (int z = 0; z <= 28; z++) {
                Block paving = Math.abs(x) == 10 || z % 8 == 3 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE;
                if (Math.abs(x) > 10) paving = Blocks.GRASS_BLOCK;
                if (x >= -7 && x <= -4 && z > 3 && z < 11) paving = Blocks.WATER;
                put(level, origin, x, -1, z, paving);
            }
        }
        for (int x = -13; x <= 13; x++) {
            for (int y = 0; y <= 8; y++) {
                boolean frame = Math.floorMod(x, 6) == 0 || y == 0 || y == 4 || y == 8;
                if (Math.abs(x) < 3 && y < 4) continue;
                put(level, origin, x, y, 19, frame ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_BLUE_STAINED_GLASS);
                put(level, origin, x, y, 23, y % 4 == 2 ? Blocks.SEA_LANTERN : Blocks.GRAY_CONCRETE);
                if (y % 4 == 0) for (int z = 18; z < 23; z++) put(level, origin, x, y, z, Blocks.SMOOTH_QUARTZ);
            }
        }
        for (int x = -3; x <= 3; x++) put(level, origin, x, 4, 17, Blocks.CUT_COPPER);
        for (int x : new int[]{-10, 10}) for (int z : new int[]{7, 16, 25}) {
            for (int y = 0; y < 4; y++) put(level, origin, x, y, z, Blocks.POLISHED_BLACKSTONE_WALL);
            put(level, origin, x, 4, z, Blocks.SEA_LANTERN);
            put(level, origin, x, 5, z, Blocks.POLISHED_BLACKSTONE_SLAB);
        }
        for (int x : new int[]{-13, 13}) for (int z : new int[]{9, 15, 23}) {
            for (int y = 0; y < 5; y++) put(level, origin, x, y, z, Blocks.OAK_LOG);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = 4; y <= 6; y++)
                if (Math.abs(dx) + Math.abs(dz) + y <= 8) put(level, origin, x + dx, y, z + dz, Blocks.OAK_LEAVES);
        }
        for (int x : new int[]{-22, 23, 18}) {
            for (int z = 37; z <= 42; z++) for (int y = 0; y < 22; y++) for (int w = 0; w < 5; w++) {
                put(level, origin, x + w, y, z, y % 3 == 2 ? Blocks.CYAN_TERRACOTTA : Blocks.QUARTZ_BLOCK);
            }
        }
        for (int x = -8; x <= 8; x++) {
            put(level, origin, x, -1, 13, Blocks.REDSTONE_BLOCK);
            level.setBlockAndUpdate(origin.offset(x, 0, 13), Blocks.POWERED_RAIL.defaultBlockState()
                    .setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST).setValue(PoweredRailBlock.POWERED, true));
        }
        for (int x : new int[]{-9, 9}) put(level, origin, x, 0, 13, Blocks.COPPER_BLOCK);
        var cart = new Minecart(level, origin.getX() - 7.5, origin.getY() + .1, origin.getZ() + 13.5);
        cart.setDeltaMovement(.28, 0, 0);
        level.addFreshEntity(cart);
        for (int x = 4; x <= 6; x++) for (int y = 0; y < 3; y++) put(level, origin, x, y, 10, Blocks.DEEPSLATE_TILES);
        var motor = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor"));
        var gear = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:large_cogwheel"));
        level.setBlockAndUpdate(origin.offset(5, 2, 9), motor.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        level.setBlockAndUpdate(origin.offset(5, 2, 8), gear.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        put(level, origin, -5, 0, 12, Blocks.CAMPFIRE);
        put(level, origin, -2, 0, 10, Blocks.POLISHED_BLACKSTONE);
        put(level, origin, -2, 1, 10, Blocks.REDSTONE_LAMP);
        for (int x = -2; x <= 2; x++) put(level, origin, x, 0, 17, Blocks.STONE_BRICK_STAIRS);
        mob(level, origin, EntityType.COW, -2, 6, 148);
        mob(level, origin, EntityType.SHEEP, 3, 5, 210);
        mob(level, origin, EntityType.VILLAGER, 0, 9, 185);
        var stand = EntityType.ARMOR_STAND.create(level);
        stand.moveTo(origin.getX() + 2.5, origin.getY(), origin.getZ() + 8.5, 160, 0);
        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
        level.addFreshEntity(stand);
        var item = new net.minecraft.world.entity.item.ItemEntity(level, origin.getX() + .5, origin.getY() + .5, origin.getZ() + 5.2, new ItemStack(Items.EMERALD));
        item.setExtendedLifetime();
        level.addFreshEntity(item);
    }

    static void mob(ServerLevel level, BlockPos origin, EntityType<? extends Mob> type, int x, int z, float yaw) {
        Mob mob = type.create(level);
        mob.moveTo(origin.getX() + x + .5, origin.getY(), origin.getZ() + z + .5, yaw, 0);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
    }

    static void put(ServerLevel level, BlockPos origin, int x, int y, int z, Block type) {
        level.setBlock(origin.offset(x, y, z), type.defaultBlockState(), 2);
    }
}
