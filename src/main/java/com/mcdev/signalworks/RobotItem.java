package com.mcdev.signalworks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

final class RobotItem extends Item {
    RobotItem() { super(new Properties().stacksTo(1)); }

    @Override public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getPlayer() == null) return InteractionResult.PASS;
        if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        var pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        if (!level.mayInteract(ctx.getPlayer(), pos)) return InteractionResult.FAIL;
        var robot = RobotRegistration.ROBOT.get().create(level);
        robot.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, ctx.getPlayer().getYRot() + 180, 0);
        if (!level.noCollision(robot)) return InteractionResult.FAIL;
        robot.initialize(ctx.getPlayer().getUUID(), pos);
        if (ctx.getItemInHand().has(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
            robot.setCustomName(ctx.getItemInHand().getHoverName());
        if (!level.addFreshEntity(robot)) return InteractionResult.FAIL;
        ctx.getItemInHand().consume(1, ctx.getPlayer());
        return InteractionResult.CONSUME;
    }
}
