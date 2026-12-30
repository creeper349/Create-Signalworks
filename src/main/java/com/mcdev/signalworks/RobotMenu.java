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
import net.neoforged.neoforge.items.wrapper.EntityArmorInvWrapper;
import net.neoforged.neoforge.items.wrapper.EntityHandsInvWrapper;

final class RobotMenu extends StockMenu {
    private static final int FIELDS = 5;
    final RobotEntity bot;
    final ContainerData data;

    static void open(ServerPlayer player, RobotEntity bot) {
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new RobotMenu(id, inventory, bot),
                Component.literal(bot.label())), buf -> buf.writeVarInt(bot.getId()));
    }

    RobotMenu(int id, Inventory player, RegistryFriendlyByteBuf buf) {
        this(id, player, player.player.level().getEntity(buf.readVarInt()) instanceof RobotEntity robot ? robot : null);
    }

    private RobotMenu(int id, Inventory player, RobotEntity bot) {
        super(RobotRegistration.MENU.get(), id);
        this.bot = bot;
        var hands = bot == null ? new ItemStackHandler(2) : new EntityHandsInvWrapper(bot);
        var armor = bot == null ? new ItemStackHandler(4) : new EntityArmorInvWrapper(bot);
        var stock = bot == null ? new ItemStackHandler(27) : bot.cargo;
        for (int i = 0; i < 4; i++) {
            var slot = RobotEntity.EQUIPMENT[i + 2];
            addSlot(new SlotItemHandler(armor, slot.getIndex(), 8, 24 + i * 18) {
                @Override public boolean mayPlace(ItemStack stack) { return bot != null && stack.canEquip(slot, bot); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(new SlotItemHandler(stock, i, 80 + i % 9 * 18, 42 + i / 9 * 18));
        for (int i = 0; i < 2; i++) addSlot(new SlotItemHandler(hands, i, 29 + i * 23, 99));
        inventory(player, 80, 119, 31);
        data = bot == null || player.player.level().isClientSide ? new SimpleContainerData(FIELDS) : new ContainerData() {
            @Override public int get(int i) {
                return switch (i) {
                    case 0 -> bot.percent();
                    case 1 -> (int) Math.ceil(bot.getHealth());
                    case 2 -> bot.signal();
                    case 3 -> bot.job.mode().ordinal();
                    case 4 -> bot.watts();
                    default -> 0;
                };
            }
            @Override public void set(int i, int value) { }
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }

    @Override public boolean stillValid(Player player) {
        return player.level().isClientSide || bot != null && bot.isAlive() && player instanceof ServerPlayer server
                && bot.mayUse(server) && bot.distanceToSqr(player) < 64;
    }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (bot == null || player.level().isClientSide || !stillValid(player)) return false;
        switch (action) {
            case 0 -> bot.job.stop("idle");
            case 1 -> bot.job.start(RobotJob.Mode.RETURN, bot.blockPosition(), bot.blockPosition(), "");
            case 2 -> bot.bindDock(null);
            default -> { return false; }
        }
        return true;
    }
}
