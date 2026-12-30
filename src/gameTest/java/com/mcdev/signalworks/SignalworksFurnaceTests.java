package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalworksUpgradeTests.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class SignalworksFurnaceTests {
    @GameTest(template = "empty_lab", timeoutTicks = 340)
    public static void electricFurnaceCycle(GameTestHelper test) {
        var world = test.getLevel();
        var battery = test.absolutePos(new BlockPos(2, 1, 2));
        var power = power(world, battery);
        var pos = battery.east(3);
        place(world, pos, DeviceKind.ELECTRIC_FURNACE);
        connectPower(world, battery, pos);
        var machine = (MachineEntity) world.getBlockEntity(pos);
        var furnace = machine.furnace();
        var input = world.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        var output = world.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
        test.assertTrue(input.insertItem(0, new ItemStack(Items.RAW_IRON, 2), false).isEmpty()
                && input.extractItem(0, 1, false).isEmpty() && !output.insertItem(0, new ItemStack(Items.IRON_INGOT), false).isEmpty(), "Unexpected furnace automation direction");
        int[] paused = new int[1];
        test.runAfterDelay(6, () -> power.voltage = 220);
        test.runAfterDelay(55, () -> {
            test.assertTrue(furnace.running() && Math.abs(machine.supply().watts() - 800) < 1, "Heater did not draw 800 W: " + machine.supply());
            power.voltage = 90;
        });
        test.runAfterDelay(70, () -> {
            paused[0] = furnace.progress();
            test.assertTrue(!furnace.running() && paused[0] > 0, "Voltage cutoff lost progress");
            var snapshot = new CompoundTag();
            furnace.save(snapshot, world.registryAccess());
            var clone = new FurnaceState(machine);
            clone.load(snapshot, world.registryAccess());
            test.assertTrue(clone.progress() == paused[0] && clone.count(false) == 2, "Inventory/progress did not survive save and restore");
        });
        test.runAfterDelay(98, () -> {
            test.assertTrue(furnace.progress() == paused[0], "Low voltage advanced smelting");
            power.voltage = 180;
        });
        test.runAfterDelay(187, () -> {
            test.assertTrue(output.extractItem(0, 64, false).is(Items.IRON_INGOT) && furnace.produced() == 1, "Wrong recipe result");
            for (int i = 3; i < 6; i++) furnace.stock.setStackInSlot(i, new ItemStack(Items.BRICK, 64));
        });
        test.runAfterDelay(218, () -> {
            test.assertTrue(furnace.blocked() && furnace.count(false) == 1 && machine.supply().watts() < 1, "Blocked output consumed input or power");
            furnace.stock.setStackInSlot(4, ItemStack.EMPTY);
        });
        test.runAfterDelay(325, () -> {
            test.assertTrue(furnace.produced() == 2 && furnace.count(false) == 0, "Furnace did not resume");
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 300)
    public static void furnaceDispatch(GameTestHelper test) {
        var world = test.getLevel();
        var battery = test.absolutePos(new BlockPos(2, 1, 2));
        var power = power(world, battery);
        var root = battery.south(2);
        for (int i = 0; i <= 4; i++) {
            place(world, root.east(i), i == 0 ? DeviceKind.FURNACE_ARRAY : DeviceKind.ELECTRIC_FURNACE);
            connectPower(world, battery, root.east(i));
        }
        var state = ((MachineEntity) world.getBlockEntity(root)).furnace();
        state.configure(1, FurnaceState.LIMIT, "");
        state.configure(2, 2, "");
        state.configure(3, 3, "");
        state.configure(4, 0, "minecraft:raw_copper");
        test.assertTrue(!state.automation(Direction.UP).insertItem(0, new ItemStack(Items.RAW_IRON), true).isEmpty(), "Recipe filter not enforced");
        state.automation(Direction.UP).insertItem(0, new ItemStack(Items.RAW_COPPER, 8), false);
        test.runAfterDelay(6, () -> power.voltage = 200);
        test.runAfterDelay(60, () -> {
            test.assertTrue(state.members() == 4 && state.engaged() == 2, "Wrong array size/limit " + state.members() + "/" + state.engaged());
            test.assertTrue(Math.abs(state.totalWatts() - 1632) < 1, "Controller did not aggregate heater power");
        });
        test.runAfterDelay(255, () -> {
            test.assertTrue(state.remaining() == 0 && state.produced() == 3 && state.count(true) == 3 && state.count(false) == 5,
                    "Quota overshoot or loss: remaining " + state.remaining() + " products " + state.produced() + " feed " + state.count(false));
            test.assertTrue(state.energy() > 11600 && state.energy() < 12400, "Array did not meter heating energy " + state.energy());
            test.succeed();
        });
    }
}
