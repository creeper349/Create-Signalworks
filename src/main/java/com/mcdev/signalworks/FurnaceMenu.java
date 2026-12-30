package com.mcdev.signalworks;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

final class FurnaceMenu extends StockMenu {
    private static final int FIELDS = 10;
    private final MachineEntity machine;
    final ContainerData data;
    final boolean array;

    static void open(ServerPlayer player, MachineEntity machine) {
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new FurnaceMenu(id, inventory, machine, machine.kind() == DeviceKind.FURNACE_ARRAY),
                Component.translatable(machine.kind().translationKey())), buf -> buf.writeBoolean(machine.kind() == DeviceKind.FURNACE_ARRAY));
    }

    FurnaceMenu(int id, Inventory player, RegistryFriendlyByteBuf buf) { this(id, player, null, buf.readBoolean()); }

    private FurnaceMenu(int id, Inventory player, MachineEntity machine, boolean array) {
        super(Signalworks.FURNACE_MENU.get(), id);
        this.machine = machine;
        this.array = array;
        var stock = machine == null ? new ItemStackHandler(6) : machine.furnace().stock;
        for (int i = 0; i < 3; i++) addSlot(new SlotItemHandler(stock, i, 9 + i * 18, 30) {
            @Override public boolean mayPlace(ItemStack stack) { return stock.isItemValid(getSlotIndex(), stack); }
        });
        for (int i = 0; i < 3; i++) addSlot(new SlotItemHandler(stock, 3 + i, 125 + i * 18, 30) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
            @Override public void onTake(Player who, ItemStack stack) {
                if (who instanceof ServerPlayer server && machine != null) machine.furnace().collect(server);
                super.onTake(who, stack);
            }
        });
        inventory(player, 13, 98, 3);
        data = machine == null ? new SimpleContainerData(FIELDS) : new ContainerData() {
            @Override public int get(int i) {
                var state = machine.furnace();
                return switch (i) {
                    case 0 -> state.progress();
                    case 1 -> (int) Math.round(machine.supply().voltage() * 10);
                    case 2 -> (int) Math.round(state.totalWatts());
                    case 3 -> state.enabled() ? 1 : 0;
                    case 4 -> state.mode();
                    case 5 -> state.members();
                    case 6 -> state.engaged();
                    case 7 -> state.limit();
                    case 8 -> state.blocked() ? 1 : 0;
                    case 9 -> machine.powered() ? 1 : 0;
                    default -> 0;
                };
            }
            @Override public void set(int i, int value) { }
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }

    @Override public boolean stillValid(Player player) {
        return machine == null || !machine.isRemoved() && player instanceof ServerPlayer server && machine.mayUse(server)
                && player.canInteractWithBlock(machine.getBlockPos(), 4);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (machine == null || !stillValid(player)) return false;
        var state = machine.furnace();
        switch (button) {
            case 0 -> state.configure(0, state.enabled() ? 0 : 1, "");
            case 1 -> state.configure(1, (state.mode() + 1) % 3, "");
            case 2, 3 -> state.configure(2, state.limit() + (button == 2 ? -1 : 1), "");
            case 4 -> state.configure(3, 0, "");
            default -> { return false; }
        }
        return true;
    }
}
