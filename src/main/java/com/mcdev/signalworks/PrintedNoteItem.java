package com.mcdev.signalworks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

final class PrintedNoteItem extends Item {
    PrintedNoteItem(Properties properties) { super(properties); }

    static ItemStack create(String text, String author) {
        ItemStack note = new ItemStack(Signalworks.NOTE.get());
        CustomData.update(DataComponents.CUSTOM_DATA, note, tag -> {
            tag.putString("Text", text);
            tag.putString("Author", author);
        });
        return note;
    }

    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            CompoundTag tag = data(stack);
            SignalClient.openNote(tag.getString("Text"), tag.getString("Author"));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String author = data(stack).getString("Author");
        if (!author.isBlank()) tooltip.add(Component.translatable("signalworks.print_author", author).withStyle(ChatFormatting.GRAY));
    }
}
