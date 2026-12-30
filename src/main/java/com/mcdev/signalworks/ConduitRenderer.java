package com.mcdev.signalworks;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class ConduitRenderer {
    private static final int[] COLORS = {0xFF3BF2B8,0xFFFFB142,0xFF639FFF,0xFFFF4141,0xFF959A9F};
    private static final RenderType TRACE = RenderType.create("signalworks_service", DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES, 16384, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(3.2)))
                    .setDepthTestState(RenderStateShard.NO_DEPTH_TEST).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));
    private static ConduitView view;

    static void accept(ConduitView packet) { view = packet; }
    @SubscribeEvent public static void leave(ClientPlayerNetworkEvent.LoggingOut event) { view = null; }

    @SubscribeEvent public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || NativeMonitorContext.active()) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || !ConduitTool.held(mc.player)) return;
        var eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(TRACE);
        var pose = event.getPoseStack();
        if (view != null && view.dimension().equals(mc.level.dimension().location().toString())) {
            for (var trace : view.traces()) {
                var path = trace.route();
                if (Math.min(path.from().distanceTo(eye),path.to().distanceTo(eye)) > CablePath.VIEW_RADIUS + path.length()/2) continue;
                draw(pose,lines,path,eye,COLORS[trace.type()],trace.type() == ConduitView.RETURN ? -.055 : 0);
            }
        }
        if (mc.player.getMainHandItem().is(Signalworks.INSTALLER.get()) && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            var data = ConduitTool.data(mc.player.getMainHandItem());
            if (data.contains("Anchor") && data.getString("Dimension").equals(mc.level.dimension().location().toString())) {
                var start = new Vec3(data.getDouble("X"),data.getDouble("Y"),data.getDouble("Z"));
                var path = new CablePath(start,hit.getLocation(),CablePath.bends(data));
                draw(pose,lines,path,eye,path.length() <= CablePath.MAX_LENGTH ? 0xFFE9FAFF : COLORS[ConduitView.TRIP],0);
            }
        }
        RenderSystem.disableDepthTest();
        try { buffers.endBatch(TRACE); }
        finally { RenderSystem.enableDepthTest(); }
    }

    private static void draw(PoseStack pose,VertexConsumer lines,CablePath path,Vec3 eye,int color,double dy) {
        Vec3 last = null;
        var matrix = pose.last();
        for (var point : path.points()) {
            var p = point.subtract(eye).add(0,dy,0);
            if (last != null && p.distanceToSqr(last) > 1e-6) {
                var d = p.subtract(last).normalize();
                lines.addVertex(matrix,(float)last.x,(float)last.y,(float)last.z).setColor(color).setNormal(matrix,(float)d.x,(float)d.y,(float)d.z);
                lines.addVertex(matrix,(float)p.x,(float)p.y,(float)p.z).setColor(color).setNormal(matrix,(float)d.x,(float)d.y,(float)d.z);
            }
            LevelRenderer.renderLineBox(pose,lines,new AABB(p,p).inflate(.045), (color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,1);
            last = p;
        }
    }
}
