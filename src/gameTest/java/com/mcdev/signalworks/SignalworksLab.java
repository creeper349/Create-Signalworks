package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;

final class SignalworksLab {
    static BlockPos build(ServerPlayer player) {
        ServerLevel world = player.serverLevel();
        BlockPos origin = player.blockPosition();
        for (int x = -6; x <= 6; x++) {
            for (int z = 1; z <= 20; z++) world.setBlockAndUpdate(origin.offset(x, -1, z),
                    (x == 0 || z % 6 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE).defaultBlockState());
        }
        BlockPos batteryPos = origin.offset(0, 0, 7);
        Block battery = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("electroenergetics:creative_battery"));
        world.setBlockAndUpdate(batteryPos, battery.defaultBlockState());
        ((ElectricalDeviceBlock<?>) battery).ensureNodesExist(world, batteryPos, battery.defaultBlockState());
        DevicesSavedData.load(world).getDevice(batteryPos, CreativeBatteryDevice.class).voltage = 180;
        InfrastructureSavedData grid = InfrastructureSavedData.load(world);

        BlockPos fiberSwitch = origin.offset(0, 1, 6);
        add(world, grid, batteryPos, fiberSwitch, DeviceKind.SWITCH, Direction.NORTH, player, "Core Switch");
        BlockPos patchPanel = origin.offset(-3, 0, 6);
        world.setBlockAndUpdate(patchPanel, Signalworks.block(DeviceKind.FIBER_JACK).defaultBlockState());
        world.setBlockAndUpdate(fiberSwitch.below(), Blocks.SMOOTH_STONE.defaultBlockState());
        BlockPos tower = origin.offset(-4, 2, 4);
        world.setBlockAndUpdate(tower.below(2), Signalworks.block(DeviceKind.TOWER).defaultBlockState());
        world.setBlockAndUpdate(tower.below(), Signalworks.block(DeviceKind.TOWER).defaultBlockState());
        add(world, grid, batteryPos, tower, DeviceKind.BASE_STATION, Direction.NORTH, player, "Signalworks Yard");
        add(world, grid, batteryPos, origin.offset(0, 0, 4), DeviceKind.COMPUTER, Direction.NORTH, player, "Yard Workstation");
        add(world, grid, batteryPos, origin.offset(-2, 0, 4), DeviceKind.CHARGER, Direction.NORTH, player, "Charge Dock");
        add(world, grid, batteryPos, origin.offset(2, 0, 4), DeviceKind.REDSTONE_CONTROLLER, Direction.NORTH, player, "Entry Lamps");
        add(world, grid, batteryPos, origin.offset(4, 0, 4), DeviceKind.PRINTER, Direction.NORTH, player, "Dispatch Printer");
        add(world, grid, batteryPos, origin.offset(0, 2, 9), DeviceKind.WIRELESS_CAMERA, Direction.SOUTH, player, "Yard Camera");
        wire(world, fiberSwitch, 0, patchPanel, 0);
        wire(world, patchPanel, 0, tower, 0);
        wire(world, fiberSwitch, 1, origin.offset(0, 0, 4), 0);
        wire(world, fiberSwitch, 2, origin.offset(2, 0, 4), 0);
        wire(world, fiberSwitch, 3, origin.offset(4, 0, 4), 0);
        world.setBlockAndUpdate(origin.offset(0, 1, 9), Blocks.CUT_COPPER.defaultBlockState());
        world.setBlockAndUpdate(origin.offset(0, 0, 9), Blocks.CUT_COPPER.defaultBlockState());
        world.setBlockAndUpdate(origin.offset(2, 0, 3), Blocks.REDSTONE_LAMP.defaultBlockState());

        BlockPos screenBattery = origin.offset(2, 1, 16);
        world.setBlockAndUpdate(screenBattery, battery.defaultBlockState());
        ((ElectricalDeviceBlock<?>) battery).ensureNodesExist(world, screenBattery, battery.defaultBlockState());
        for (int x = 1; x <= 2; x++) {
            for (int y = 1; y <= 2; y++) {
                BlockPos tile = origin.offset(x, y, 14);
                world.setBlockAndUpdate(tile.south(), Blocks.POLISHED_ANDESITE.defaultBlockState());
                add(world, grid, screenBattery, tile, DeviceKind.WIRELESS_LCD, Direction.NORTH, player,
                        x == 2 && y == 2 ? "Notice Wall" : "Panel " + x + " / " + y);
            }
        }

        for (int x = -5; x <= 5; x++) {
            for (int y = 0; y <= 6; y++) {
                Block material = x == -5 || x == 5 || y == 6 || y == 0 ? Blocks.OXIDIZED_CUT_COPPER :
                        x == 0 || y == 2 ? Blocks.TINTED_GLASS : Blocks.BRICKS;
                if (Math.abs(x) > 1 || y > 3) world.setBlockAndUpdate(origin.offset(x, y, 19), material.defaultBlockState());
            }
        }
        for (int x : new int[]{-4, 4}) {
            for (int z : new int[]{12, 16}) {
                world.setBlockAndUpdate(origin.offset(x, 0, z), Blocks.SPRUCE_FENCE.defaultBlockState());
                world.setBlockAndUpdate(origin.offset(x, 1, z), Blocks.SPRUCE_FENCE.defaultBlockState());
                world.setBlockAndUpdate(origin.offset(x, 2, z), Blocks.LANTERN.defaultBlockState());
            }
        }
        var input = world.getCapability(Capabilities.ItemHandler.BLOCK, origin.offset(4, 0, 4), Direction.UP);
        input.insertItem(0, new ItemStack(Items.PAPER, 12), false);
        input.insertItem(1, new ItemStack(Items.BOOK, 8), false);
        ItemStack handset = new ItemStack(Signalworks.HANDSET.get());
        HandsetItem.setCharge(handset, HandsetItem.CAPACITY);
        var store = MailStore.of(world.getServer());
        var address = HandsetItem.identity(store, handset, player.getGameProfile().getName());
        var routeWorld = SignalNetwork.level(world);
        for (BlockPos pos : new BlockPos[]{origin.offset(0, 2, 9), origin.offset(2, 0, 4)}) {
            store.pair(address, SignalNetwork.binding(routeWorld, routeWorld.index.at(pos.asLong())), true);
        }
        player.getInventory().setItem(0, handset);
        player.getInventory().selected = 0;
        player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 1.8);
        player.setYRot(0);
        player.setXRot(12);
        return origin;
    }

    static void settleSupply(ServerLevel world, BlockPos origin) {
        var battery = DevicesSavedData.load(world).getDevice(origin.offset(0, 0, 7), CreativeBatteryDevice.class);
        battery.voltage = 180;
        DevicesSavedData.load(world).getDevice(origin.offset(2, 1, 16), CreativeBatteryDevice.class).voltage = 180;
    }

    static void wire(ServerLevel level, BlockPos first, int firstPort, BlockPos second, int secondPort) {
        var a = new FiberLink.Socket(first, firstPort);
        var b = new FiberLink.Socket(second, secondPort);
        var start = FiberSpoolItem.point(level.getBlockState(first), first, firstPort);
        var end = FiberSpoolItem.point(level.getBlockState(second), second, secondPort);
        String result = SignalNetwork.level(level).connect(new FiberLink(a, b, start, end));
        if (!result.equals("fiber_connected")) throw new IllegalStateException(result);
    }

    static void add(ServerLevel level, InfrastructureSavedData grid, BlockPos battery, BlockPos pos,
                            DeviceKind kind, Direction facing, ServerPlayer owner, String name) {
        level.setBlockAndUpdate(pos, Signalworks.block(kind).defaultBlockState().setValue(MachineBlock.FACING, facing));
        ((MachineEntity) level.getBlockEntity(pos)).setIdentity(owner.getUUID(), name);
        for (int terminal = 0; terminal <= 1; terminal++) {
            grid.connect(new InWorldNode(terminal, battery), new InWorldNode(terminal, pos), CEEWireTypes.COPPER.get());
        }
    }
}
