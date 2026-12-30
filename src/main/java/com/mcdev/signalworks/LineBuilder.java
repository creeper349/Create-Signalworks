package com.mcdev.signalworks;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.CollisionContext;

final class LineBuilder extends Item {
    LineBuilder() { super(new Properties().stacksTo(1)); }

    static int preset(ItemStack stack) {
        return Math.floorMod(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("Preset"), LinePlan.NAMES.length);
    }

    private static boolean packed(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("Packed");
    }

    private static void pack(ItemStack stack, boolean value) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag -> tag.putBoolean("Packed",value));
    }

    static Component name(int index) { return Component.translatable("signalworks.plan_" + LinePlan.NAMES[index]); }

    @Override public boolean isFoil(ItemStack stack) { return packed(stack); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        int index = preset(stack);
        lines.add(name(index).copy().withColor(0x64dec6));
        lines.add(Component.translatable(packed(stack) ? "signalworks.plan_ready" : "signalworks.plan_help"));
        if (!packed(stack)) new LinePlan(index, BlockPos.ZERO, Direction.NORTH).materials().forEach((item, n) ->
                lines.add(Component.literal(n + " × ").append(item.getDescription()).withColor(0xb5c4c9)));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var tool = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            var preset = preset(tool);
            var inventory = player.getInventory();
            var costs = new LinePlan(preset, BlockPos.ZERO, Direction.NORTH).materials();
            if (packed(tool)) {
                if (player.isShiftKeyDown()) {
                    costs.forEach((item,n) -> inventory.placeItemBackInInventory(new ItemStack(item,n)));
                    pack(tool,false);
                    MachineEntity.tell(server,"plan_returned");
                } else MachineEntity.tell(server,"plan_ready");
            } else if (player.isShiftKeyDown() || player.isCreative()) {
                int next = (preset + 1) % LinePlan.NAMES.length;
                CustomData.update(DataComponents.CUSTOM_DATA,tool,t -> t.putInt("Preset",next));
                player.displayClientMessage(name(next),true);
            } else {
                for (var entry : costs.entrySet()) {
                    int have = inventory.items.stream().filter(s -> s.is(entry.getKey())).mapToInt(ItemStack::getCount).sum();
                    if (have < entry.getValue()) {
                        MachineEntity.tell(server,"plan_missing",entry.getValue()-have,entry.getKey().getDescription());
                        return InteractionResultHolder.consume(tool);
                    }
                }
                costs.forEach((item,n) -> {
                    for (var stack : inventory.items) {
                        if (n == 0) break;
                        if (stack.is(item)) {
                            int used = Math.min(n, stack.getCount());
                            stack.shrink(used);
                            n -= used;
                        }
                    }
                });
                pack(tool,true);
                MachineEntity.tell(server,"plan_ready");
            }
        }
        return InteractionResultHolder.sidedSuccess(tool,level.isClientSide);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        var tool = context.getItemInHand();
        if (!player.isCreative() && !packed(tool)) {
            MachineEntity.tell(player,"plan_help");
            return InteractionResult.CONSUME;
        }
        var world = player.serverLevel();
        var base = context.getClickedPos().above();
        var plan = new LinePlan(preset(tool),base,context.getHorizontalDirection().getOpposite());
        for (var part : plan.parts.entrySet()) {
            var pos = part.getKey();
            if (world.isOutsideBuildHeight(pos) || !world.hasChunkAt(pos) || !world.mayInteract(player,pos) ||
                    !world.isEmptyBlock(pos) || !world.isUnobstructed(part.getValue(),pos,CollisionContext.empty())) {
                MachineEntity.tell(player,"plan_blocked",pos.toShortString());
                return InteractionResult.CONSUME;
            }
        }
        plan.parts.forEach(world::setBlockAndUpdate);
        pack(tool,false);
        world.playSound(null,base,SoundEvents.ANVIL_PLACE,SoundSource.BLOCKS,.55f,1.3f);
        return InteractionResult.CONSUME;
    }
}
