package com.mcdev.signalworks;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class RigRenderer {
    private static final ResourceLocation BODY = Signalworks.id("textures/block/polymer.png");
    private static final ResourceLocation FACE = Signalworks.id("textures/block/ptz_housing.png");
    private static final ResourceLocation TRIM = Signalworks.id("textures/block/rubber_trim.png");
    private static final ResourceLocation LENS = Signalworks.id("textures/block/ptz_lens.png");
    private static final ResourceLocation MINI_LENS = Signalworks.id("textures/block/turret_lens.png");
    private static final ResourceLocation ANODIZED = Signalworks.id("textures/block/anodized.png");
    private static final ResourceLocation BARREL = Signalworks.id("textures/block/turret_barrel.png");
    private static final ResourceLocation EMITTER = Signalworks.id("textures/block/aux_emitter.png");

    static void draw(MachineEntity machine, PoseStack pose, MultiBufferSource buffers, int light) {
        CameraRig rig = machine.rig();
        boolean turret = machine.kind().turret();
        pose.pushPose();
        pose.translate(.5, turret ? .69 : .53, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-machine.baseYaw() - rig.yaw()));
        pose.mulPose(Axis.XP.rotationDegrees(rig.pitch()));
        if (turret) {
            box(buffers, BARREL, pose, -.19F, -.12F, -.21F, .19F, .13F, .21F, light);
            box(buffers, BARREL, pose, -.071F, -.066F, .19F, .071F, .066F, .595F, light);
            box(buffers, ANODIZED, pose, -.088F, -.088F, .57F, .088F, .088F, .608F, light);
            box(buffers, TRIM, pose, -.054F, -.054F, .608F, .054F, .054F, .613F, light);
            if (rig.installed()) {
                box(buffers, BODY, pose, -.145F, .12F, -.05F, .145F, .27F, .17F, light);
                box(buffers, TRIM, MINI_LENS, pose, -.0625F, .1325F, .17F, .0625F, .2575F, .197F, light);
                illuminators(machine, pose, buffers, .102F, .195F, .17F, light);
            }
        } else {
            box(buffers, BODY, pose, -.25F, -.15625F, -.21875F, .25F, .15625F, .25F, light);
            box(buffers, FACE, pose, -.236F, -.14F, .25F, .236F, .14F, .295F, light);
            box(buffers, TRIM, pose, -.14F, -.14F, .295F, .14F, .14F, .323F, light);
            box(buffers, TRIM, LENS, pose, -.125F, -.125F, .323F, .125F, .125F, .35F, light);
            box(buffers, BODY, pose, -.254F, .15625F, -.16F, .254F, .185F, .32F, light);
            for (float x : new float[]{-.26F, .25F}) {
                box(buffers, ANODIZED, pose, x, -.075F, -.075F, x + .01F, .075F, .075F, light);
                box(buffers, BODY, pose, x - .006F, -.035F, -.035F, x + .016F, .035F, .035F, light);
            }
            illuminators(machine, pose, buffers, .19F, 0, .295F, light);
        }
        pose.popPose();
    }

    private static void illuminators(MachineEntity machine, PoseStack pose, MultiBufferSource buffers,
                                     float offset, float y, float z, int light) {
        boolean on = machine.getBlockState().getValue(MachineBlock.AUXILIARY);
        for (int side : new int[]{-1, 1}) {
            float x = side * offset;
            box(buffers, on ? EMITTER : ANODIZED, pose, x - .026F, y - .052F, z, x + .026F, y + .052F, z + .01F,
                    on ? LightTexture.FULL_BRIGHT : light);
        }
    }

    static void fixedLight(MachineEntity machine, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        pose.translate(.5, .469, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-machine.baseYaw()));
        box(buffers, EMITTER, pose, -.25F, -.055F, .394F, -.182F, .052F, .445F, LightTexture.FULL_BRIGHT);
        box(buffers, EMITTER, pose, .182F, -.055F, .394F, .25F, .052F, .445F, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void box(MultiBufferSource buffers, ResourceLocation material, PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        box(buffers, material, material, pose, x0, y0, z0, x1, y1, z1, light);
    }

    private static void box(MultiBufferSource buffers, ResourceLocation side, ResourceLocation face, PoseStack pose,
                            float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        var p = pose.last();
        float width = x1 - x0;
        float height = y1 - y0;
        float depth = z1 - z0;
        float density = face == side ? 1 : 2;
        quad(buffers.getBuffer(RenderType.entityCutout(face)), p, x0,y0,z1, x1,y0,z1, x1,y1,z1, x0,y1,z1, 0,0,1, light, width * density, height * density);
        var sides = buffers.getBuffer(RenderType.entityCutout(side));
        quad(sides, p, x1,y0,z0, x0,y0,z0, x0,y1,z0, x1,y1,z0, 0,0,-1, light, width, height);
        quad(sides, p, x0,y0,z0, x0,y0,z1, x0,y1,z1, x0,y1,z0, -1,0,0, light, depth, height);
        quad(sides, p, x1,y0,z1, x1,y0,z0, x1,y1,z0, x1,y1,z1, 1,0,0, light, depth, height);
        quad(sides, p, x0,y1,z1, x1,y1,z1, x1,y1,z0, x0,y1,z0, 0,1,0, light, width, depth);
        quad(sides, p, x0,y0,z0, x1,y0,z0, x1,y0,z1, x0,y0,z1, 0,-1,0, light, width, depth);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose p, float ax,float ay,float az, float bx,float by,float bz,
                             float cx,float cy,float cz, float dx,float dy,float dz, float nx,float ny,float nz, int light,
                             float width, float height) {
        float u0 = .5F - width / 2;
        float u1 = .5F + width / 2;
        float v0 = .5F - height / 2;
        float v1 = .5F + height / 2;
        out.addVertex(p, ax, ay, az).setColor(-1).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, bx, by, bz).setColor(-1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, cx, cy, cz).setColor(-1).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, dx, dy, dz).setColor(-1).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
