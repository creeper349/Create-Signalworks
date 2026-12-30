package com.mcdev.signalworks;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

abstract class StockMenu extends AbstractContainerMenu {
    private int machineSlots;
    private int inputSlots;

    StockMenu(MenuType<?> type, int id) { super(type, id); }

    protected final void inventory(Inventory player, int x, int y, int inputs) {
        machineSlots = slots.size();
        inputSlots = inputs;
        for (int i = 0; i < 27; i++) addSlot(new Slot(player, 9 + i, x + i % 9 * 18, y + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(player, i, x + i * 18, y + 58));
    }

    @Override public ItemStack quickMoveStack(Player player, int id) {
        Slot slot = slots.get(id);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        boolean moved = id < machineSlots ? moveItemStackTo(stack, machineSlots, slots.size(), true) : moveItemStackTo(stack, 0, inputSlots, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return copy;
    }
}
