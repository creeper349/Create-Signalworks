package com.mcdev.signalworks;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.phys.AABB;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class DisplayRenderer implements BlockEntityRenderer<MachineEntity> {
    private final Font font;
    private final Map<DisplayWall.Panel, Lettering> labels = new WeakHashMap<>();

    private record Lettering(String text, int width, int height, List<FormattedCharSequence> lines,
                             int rows, float size, boolean centered) { }

    @Override public AABB getRenderBoundingBox(MachineEntity machine) {
        var pos = machine.getBlockPos();
        if (!machine.kind().display()) return new AABB(pos);
        var wall = machine.panel().layout();
        var right = machine.getBlockState().getValue(MachineBlock.FACING).getCounterClockWise();
        return AABB.encapsulatingFullBlocks(wall.anchor(), wall.anchor().relative(right, wall.width()-1).below(wall.height()-1));
    }

    private Lettering lettering(DisplayWall.Panel panel, int width, int height) {
        var print = labels.get(panel);
        if (print != null && print.width == width && print.height == height && print.text.equals(panel.text())) return print;
        var lines = font.split(Component.literal(panel.text()), width);
        int rows = height / 12;
        int widest = lines.stream().mapToInt(font::width).max().orElse(1);
        boolean centered = lines.size() <= 4 && lines.size() <= rows;
        float size = centered ? Math.max(1, Math.min(20, Math.min((float)width / Math.max(1,widest),
                height * .8F / (12 * Math.max(1, lines.size()))))) : 1;
        print = new Lettering(panel.text(), width, height, lines, rows, size, centered);
        labels.put(panel, print);
        return print;
    }

    public DisplayRenderer(BlockEntityRendererProvider.Context context) { font = context.getFont(); }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Signalworks.MACHINE.get(), DisplayRenderer::new);
    }

    @Override
    public void render(MachineEntity machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (machine.kind().motorized()) RigRenderer.draw(machine, pose, buffers, light);
        else if (machine.kind().camera() && machine.getBlockState().getValue(MachineBlock.AUXILIARY)) RigRenderer.fixedLight(machine, pose, buffers);
        if (!machine.kind().display() || !machine.getBlockState().getValue(MachineBlock.LIT) || machine.getLevel() == null) return;
        var panel = machine.panel();
        var layout = panel.layout();
        if (!layout.anchor().equals(machine.getBlockPos())) return;
        if (layout.width() == 1 && layout.height() == 1 && panel.images().isEmpty() && panel.text().isBlank()) return;
        Direction front = machine.getBlockState().getValue(MachineBlock.FACING);
        Direction right = front.getCounterClockWise();
        for (int row = 0; row < layout.height(); row++) {
            for (int column = 0; column < layout.width(); column++) {
                var tile = machine.getLevel().getBlockState(layout.anchor().below(row).relative(right, column));
                if (!tile.hasProperty(MachineBlock.LIT) || !tile.getValue(MachineBlock.LIT)) return;
            }
        }
        boolean merged = layout.width() > 1 || layout.height() > 1;
        double depth = merged ? .319 : .37;
        pose.pushPose();
        pose.translate(.5 - front.getStepX() * depth, .5, .5 - front.getStepZ() * depth);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        pose.translate(-.5, .5, .002);
        long clock = machine.getLevel().getGameTime();
        float width = layout.width() - .06F;
        float height = layout.height() - .06F;
        if (merged) {
            drawImage(pose, buffers.getBuffer(RenderType.entityCutout(Signalworks.id("textures/block/lcd_glass.png"))),
                    .03F, -.03F, width, height);
            pose.translate(0, 0, .006F);
        }
        if (!panel.images().isEmpty()) {
            int index = (int) Math.floorMod(clock / 85, (long) panel.images().size());
            ClientMedia.Picture image = ClientMedia.picture(panel.images().get(index));
            if (image != null) {
                float scale = Math.min(width / image.width(), height / image.height());
                float imageWidth = image.width() * scale, imageHeight = image.height() * scale;
                drawImage(pose, buffers.getBuffer(RenderType.entityCutout(image.texture())),
                        .03F + (width - imageWidth) / 2, -.03F - (height - imageHeight) / 2, imageWidth, imageHeight);
            }
        } else if (!panel.text().isBlank()) {
            var print = lettering(panel, (int) (width * 112) - 14, (int) (height * 112) - 14);
            float scale = print.size / 112F;
            pose.translate(.03 + 7./112, -.03 - 7./112, 0);
            pose.scale(scale, -scale, scale);
            var lines = print.lines;
            float top = print.centered ? (print.height / print.size - lines.size() * 12 + 4) * .5F : 0;
            int first = Math.floorMod((int) (clock / 15), Math.max(1, lines.size() - print.rows + 1));
            for (int index = first; index < Math.min(lines.size(), first + print.rows); index++) {
                var line = lines.get(index);
                float left = print.centered ? (print.width / print.size - font.width(line)) * .5F : 0;
                font.drawInBatch(line, left, top + (index - first) * 12, 0xFFE4EDF5, false, pose.last().pose(), buffers,
                        Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            }
        }
        pose.popPose();
    }

    private static void drawImage(PoseStack pose, VertexConsumer out, float x, float y, float width, float height) {
        vertex(out, pose, x, y - height, 0, 1);
        vertex(out, pose, x + width, y - height, 1, 1);
        vertex(out, pose, x + width, y, 1, 0);
        vertex(out, pose, x, y, 0, 0);
    }

    private static void vertex(VertexConsumer out, PoseStack pose, float x, float y, float u, float v) {
        out.addVertex(pose.last(), x, y, .003F).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(), 0, 0, 1);
    }
}
