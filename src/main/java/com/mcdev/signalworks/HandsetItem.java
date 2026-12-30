package com.mcdev.signalworks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

final class HandsetItem extends Item {
    static final int CAPACITY = 600;

    HandsetItem(Properties properties) { super(properties); }

    static java.util.UUID existingIdentity(ItemStack stack) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID("HandsetId") ? tag.getUUID("HandsetId") : null;
    }


    static java.util.UUID identity(MailStore store, ItemStack stack, String name) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.hasUUID("HandsetId") && tag.hasUUID("HandsetKey")) {
            java.util.UUID id = tag.getUUID("HandsetId");
            if (store.authentic(id, tag.getUUID("HandsetKey"))) {
                store.register(id, name);
                return id;
            }
        }
        return reissue(store, stack, name);
    }

    static java.util.UUID reissue(MailStore store, ItemStack stack, String name) {
        java.util.UUID id = java.util.UUID.randomUUID();
        java.util.UUID key = java.util.UUID.randomUUID();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putUUID("HandsetId", id);
            tag.putUUID("HandsetKey", key);
        });
        store.registerHandset(id, key, name);
        return id;
    }

    @Override
    public void onCraftedBy(ItemStack stack, Level level, Player player) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) identity(MailStore.of(server.getServer()), stack, player.getName().getString());
    }

    static int charge(ItemStack stack) {
        return Mth.clamp(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("Joules"), 0, CAPACITY);
    }

    static int percent(ItemStack stack) { return Math.round(charge(stack) * 100.0F / CAPACITY); }

    static void setCharge(ItemStack stack, int amount) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("Joules", Mth.clamp(amount, 0, CAPACITY)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) SignalNetwork.get(serverPlayer.server).openHandset(serverPlayer, hand, stack);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) { return charge(stack) < CAPACITY; }

    @Override
    public int getBarWidth(ItemStack stack) { return Math.round(charge(stack) * 13.0F / CAPACITY); }

    @Override
    public int getBarColor(ItemStack stack) { return charge(stack) * 5 < CAPACITY ? 0xE89359 : 0x56DBC1; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("signalworks.battery", percent(stack)).withStyle(ChatFormatting.GRAY));
        java.util.UUID id = existingIdentity(stack);
        if (id != null) tooltip.add(Component.literal(id.toString()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
