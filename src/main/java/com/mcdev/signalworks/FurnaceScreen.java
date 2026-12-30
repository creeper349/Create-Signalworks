package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class FurnaceScreen extends AbstractContainerScreen<FurnaceMenu> {
    private Button toggle, mode;

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(Signalworks.FURNACE_MENU.get(), FurnaceScreen::new);
    }

    FurnaceScreen(FurnaceMenu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageWidth = 186;
        imageHeight = 181;
    }

    @Override protected void init() {
        super.init();
        toggle = control(8, 41, 0, "");
        if (menu.array) {
            mode = control(51, 56, 1, "");
            control(109, 20, 2, "−");
            control(131, 20, 3, "+");
        }
        control(153, 25, 4, "∞");
    }

    private Button control(int x, int w, int id, String label) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                .bounds(leftPos + x, topPos + 73, w, 17).build());
    }

    @Override protected void renderBg(GuiGraphics gui, float partial, int x, int y) {
        int l = leftPos, t = topPos;
        gui.fill(l - 2, t - 2, l + imageWidth + 2, t + imageHeight + 2, 0xff0f181e);
        gui.fill(l, t, l + imageWidth, t + imageHeight, 0xff202f37);
        gui.fill(l, t, l + imageWidth, t + 2, 0xff65d5be);
        for (var slot : menu.slots) {
            gui.fill(l + slot.x - 1, t + slot.y - 1, l + slot.x + 17, t + slot.y + 17, 0xff111c23);
            gui.renderOutline(l + slot.x - 1, t + slot.y - 1, 18, 18, 0xff465863);
        }
        gui.fill(l + 67, t + 35, l + 119, t + 41, 0xff070e16);
        gui.fill(l + 68, t + 36, l + 68 + menu.data.get(0) / 2, t + 40, 0xffffb563);
    }

    @Override protected void renderLabels(GuiGraphics gui, int x, int y) {
        var d = menu.data;
        String status = d.get(9) == 0 ? "no_supply" : d.get(8) != 0 ? "blocked" : d.get(6) > 0 ? "smelting" : "idle";
        gui.drawString(font, title, 8, 9, 0xffeef8fa, false);
        gui.drawString(font, tr("kiln_" + status), 117, 9, 0xff7be5cb, false);
        gui.drawCenteredString(font, d.get(0) + "%", 93, 24, 0xfffaf4dd);
        String power = d.get(1) / 10.0 + " V    " + (d.get(2) & 65535) + " W";
        gui.drawString(font, power, 8, 50, 0xffcedeec, false);
        if (menu.array) gui.drawString(font, tr("kiln_count", d.get(6), d.get(5), d.get(7) * .8F), 8, 62, 0xffb0c9d2, false);
    }

    @Override public void render(GuiGraphics gui, int x, int y, float partial) {
        toggle.setMessage(tr(menu.data.get(3) == 1 ? "kiln_pause" : "kiln_start"));
        if (mode != null) mode.setMessage(tr("kiln_mode_" + menu.data.get(4)));
        super.render(gui, x, y, partial);
        renderTooltip(gui, x, y);
    }
}
