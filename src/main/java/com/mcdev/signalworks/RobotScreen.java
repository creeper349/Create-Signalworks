package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class RobotScreen extends AbstractContainerScreen<RobotMenu> {
    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(RobotRegistration.MENU.get(), RobotScreen::new);
    }

    RobotScreen(RobotMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = 250;
        imageHeight = 204;
    }

    @Override protected void init() {
        super.init();
        String[] labels = {"bot_stop", "bot_return", "bot_unbind"};
        for (int i = 0; i < labels.length; i++) {
            int id = i;
            addRenderableWidget(Button.builder(tr(labels[i]), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                    .bounds(leftPos + 7, topPos + 136 + i * 20, 63, 18).build());
        }
    }

    @Override protected void renderBg(GuiGraphics gui, float partial, int x, int y) {
        int l = leftPos, t = topPos;
        gui.fill(l - 2, t - 2, l + imageWidth + 2, t + imageHeight + 2, 0xff0f181e);
        gui.fill(l, t, l + imageWidth, t + imageHeight, 0xff202f37);
        gui.fill(l, t, l + imageWidth, t + 2, 0xff65d5be);
        gui.fill(l + 27, t + 23, l + 70, t + 95, 0xff14212b);
        for (var slot : menu.slots) {
            gui.fill(l + slot.x - 1, t + slot.y - 1, l + slot.x + 17, t + slot.y + 17, 0xff111c23);
            gui.renderOutline(l + slot.x - 1, t + slot.y - 1, 18, 18, 0xff465863);
        }
        if (menu.bot != null) InventoryScreen.renderEntityInInventoryFollowsMouse(gui, l + 27, t + 23, l + 70, t + 95, 31, .06f, x, y, menu.bot);
        gui.fill(l + 80, t + 21, l + 240, t + 24, 0xff0d1a24);
        gui.fill(l + 80, t + 21, l + 80 + menu.data.get(0) * 160 / 100, t + 24, 0xff74e4c4);
    }

    @Override protected void renderLabels(GuiGraphics gui, int x, int y) {
        var d = menu.data;
        gui.drawString(font, font.plainSubstrByWidth(title.getString(), 68), 8, 9, 0xffeef8fa, false);
        gui.drawString(font, "HP " + d.get(1) + "   " + d.get(0) + "%    " + d.get(4) + "W    " + d.get(2) + "%", 80, 9, 0xff7be5cb, false);
        gui.drawString(font, tr("bot_cargo"), 80, 29, 0xffb0c9d2, false);
        gui.drawString(font, tr("bot_" + RobotJob.Mode.values()[d.get(3)].id()), 175, 29, 0xffeed3a5, false);
        gui.drawString(font, tr("bot_hands"), 8, 121, 0xffb0c9d2, false);
        gui.drawString(font, playerInventoryTitle, 80, 105, 0xffb0c9d2, false);
    }

    @Override public void render(GuiGraphics gui, int x, int y, float partial) {
        super.render(gui, x, y, partial);
        renderTooltip(gui, x, y);
    }
}
