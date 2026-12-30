package com.mcdev.signalworks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class LinePreview {
    private static BlockPos base;
    private static Direction facing;
    private static int type;
    private static LinePlan plan;

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || NativeMonitorContext.active()) return;
        var game = Minecraft.getInstance();
        if (game.player == null || !game.player.getMainHandItem().is(Signalworks.LINE_BUILDER.get())
                || !(game.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) return;
        var next = hit.getBlockPos().above();
        var dir = game.player.getDirection().getOpposite();
        int selected = LineBuilder.preset(game.player.getMainHandItem());
        if (!next.equals(base) || facing != dir || selected != type) {
            base = next;
            facing = dir;
            type = selected;
            plan = new LinePlan(selected, next, dir);
        }
        var buffers = game.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        var eye = event.getCamera().getPosition();
        var world = game.level;
        plan.parts.forEach((pos, state) -> {
            boolean clear = world.isEmptyBlock(pos) && !world.isOutsideBuildHeight(pos);
            var bounds = state.getShape(world,pos).bounds().move(pos.getX()-eye.x,pos.getY()-eye.y,pos.getZ()-eye.z);
            LevelRenderer.renderLineBox(event.getPoseStack(), lines, bounds, clear ? .22f : 1f, clear ? .93f : .23f, clear ? .9f : .18f, .8f);
        });
        buffers.endBatch(RenderType.lines());
    }
}
