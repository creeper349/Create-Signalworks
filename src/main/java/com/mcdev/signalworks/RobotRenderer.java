package com.mcdev.signalworks;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class RobotRenderer extends HumanoidMobRenderer<RobotEntity, HumanoidModel<RobotEntity>> {
    private static final ResourceLocation[] SKINS = {texture(0), texture(1), texture(2), texture(3)};

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RobotRegistration.ROBOT.get(), RobotRenderer::new);
    }

    private RobotRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(shell().bakeRoot()), .4f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
    }

    private static ResourceLocation texture(int index) { return Signalworks.id("textures/entity/robot_" + index + ".png"); }
    @Override public ResourceLocation getTextureLocation(RobotEntity bot) { return SKINS[bot.indicator()]; }

    private static LayerDefinition shell() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-3.5f, -7, -3, 7, 6, 6)
                .texOffs(28, 0).addBox(-3, -6, -3.5f, 6, 3, 1)
                .texOffs(44, 0).addBox(-2, -1, -2, 4, 2, 4), PartPose.ZERO);
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 13).addBox(-4, 0, -2, 8, 10, 4)
                .texOffs(26, 5).addBox(-3, 1, 2, 6, 8, 2)
                .texOffs(0, 27).addBox(-3, 10, -1.5f, 6, 2, 3), PartPose.ZERO);
        for (int sign : new int[]{-1, 1}) {
            String side = sign == -1 ? "right_" : "left_";
            root.addOrReplaceChild(side + "arm", CubeListBuilder.create().mirror(sign > 0)
                    .texOffs(25, 16).addBox(sign < 0 ? -2.5f : -.5f, -1, -1.5f, 3, 11, 3)
                    .texOffs(46, 7).addBox(sign < 0 ? -3 : -1, -2, -2, 4, 3, 4), PartPose.offset(sign * 5, 2, 0));
            root.addOrReplaceChild(side + "leg", CubeListBuilder.create().mirror(sign > 0)
                    .texOffs(38, 16).addBox(-1.5f, 0, -1.5f, 3, 10, 3)
                    .texOffs(48, 25).addBox(-2, 10, -2.5f, 4, 2, 4), PartPose.offset(sign * 2, 12, 0));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }
}
