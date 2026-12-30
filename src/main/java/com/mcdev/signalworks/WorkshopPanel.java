package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;
import static com.mcdev.signalworks.SignalPackets.Operation.*;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class WorkshopPanel {
    private static final int AQUA = 0xff7ee8c8, FG = 0xffdae7eb, MUTED = 0xff9cb3bf;
    private final TerminalScreen screen;
    private SignalPackets.Device selected;
    private CompoundTag data = new CompoundTag();
    private Button toggle, mode;
    private EditBox quota, filter;
    private int x, y, width, bottom;

    WorkshopPanel(TerminalScreen screen) { this.screen = screen; }

    void select(SignalPackets.Device device) {
        selected = device;
        data = new CompoundTag();
    }

    void accept(CompoundTag next) {
        if (next.isEmpty() != data.isEmpty()) {
            data = next;
            screen.rebuild();
        } else data = next;
    }

    void init(Font font, int x, int y, int width, int bottom) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.bottom = bottom;
        screen.button(x + width - 58, y, 58, 18, tr("devices"), false, screen::backToDevices);
        if (data.isEmpty()) return;
        int split = x + width / 2;
        long pos = selected.position();
        toggle = screen.button(x, bottom - 19, 62, 18, tr("kiln_start"), true,
                () -> screen.send(KILN_SWITCH, pos, data.getBoolean("Enabled") ? 0 : 1, ""));
        if (selected.kind() == DeviceKind.FURNACE_ARRAY) {
            mode = screen.button(x + 65, bottom - 19, 78, 18, tr("kiln_mode_0"), false,
                    () -> screen.send(KILN_MODE, pos, (data.getInt("Mode") + 1) % 3, ""));
            screen.button(x + width - 57, bottom - 19, 26, 18, Component.literal("−"), false,
                    () -> screen.send(KILN_LIMIT, pos, data.getInt("Limit") - 1, ""));
            screen.button(x + width - 28, bottom - 19, 26, 18, Component.literal("+"), false,
                    () -> screen.send(KILN_LIMIT, pos, data.getInt("Limit") + 1, ""));
        } else mode = null;
        quota = entry(font, x + 1, bottom - 42, width / 2 - 60, "kiln_unlimited");
        quota.setMaxLength(7);
        quota.setFilter(s -> s.matches("[0-9]*"));
        screen.button(split - 55, bottom - 44, 51, 18, tr("kiln_quota"), false,
                () -> screen.send(KILN_QUOTA, pos, quota.getValue().isBlank() ? 0 : Integer.parseInt(quota.getValue()), ""));
        filter = entry(font, split + 3, bottom - 42, width / 2 - 59, "kiln_filter_hint");
        filter.setValue(data.getString("Filter"));
        screen.button(x + width - 51, bottom - 44, 51, 18, tr("kiln_filter"), false,
                () -> screen.send(KILN_FILTER, pos, 0, filter.getValue()));
    }

    private EditBox entry(Font font, int x, int y, int width, String hint) {
        var box = new EditBox(font, x, y, width, 14, tr(hint));
        box.setMaxLength(120);
        box.setHint(tr(hint));
        screen.addMailboxField(box);
        return box;
    }

    void render(GuiGraphics gui, Font font) {
        String name = selected.label().isBlank() ? Component.translatable(selected.kind().translationKey()).getString() : selected.label();
        gui.drawString(font, font.plainSubstrByWidth(name, width - 64), x, y + 5, FG, false);
        if (data.isEmpty()) {
            gui.drawString(font, tr("waiting_device"), x, y + 38, MUTED, false);
            return;
        }
        boolean array = selected.kind() == DeviceKind.FURNACE_ARRAY;
        toggle.setMessage(tr(data.getBoolean("Enabled") ? "kiln_pause" : "kiln_start"));
        if (mode != null) mode.setMessage(tr("kiln_mode_" + data.getInt("Mode")));
        int progress = data.getInt("Progress");
        int count = data.getInt("Remaining");
        int start = y + 24;
        int row = Math.min(14, (bottom - start - 60) / 5);
        int right = x + width / 2 + 5;
        int current = data.getInt("Engaged");
        gui.fill(x, start, x + width, start + 5 * row + 9, 0xff101b20);
        draw(gui, font, tr(data.getBoolean("Blocked") ? "kiln_blocked" : current > 0 ? "kiln_smelting" : "kiln_idle").getString()
                + "   " + progress + "%", x + 5, start + 4, AQUA);
        draw(gui, font, tr("kiln_quantity", data.getLong("Produced"), count < 0 ? "∞" : count).getString(), right, start + 4, FG);
        draw(gui, font, data.getInt("V") / 10.0 + " V   " + (array ? tr("kiln_control_w", data.getInt("W")).getString() : data.getInt("mA") / 1000.0 + " A"), x + 5, start + 4 + row, MUTED);
        draw(gui, font, data.getInt("TotalW") + " W   " + String.format(Locale.ROOT, "%.2f kJ", data.getLong("Joules") / 1000.0), right, start + 4 + row, MUTED);
        draw(gui, font, tr("kiln_bins", data.getInt("Input"), data.getInt("Output")).getString(), x + 5, start + 4 + row * 2, FG);
        draw(gui, font, tr("kiln_pending", current, data.getInt("Members")).getString(), right, start + 4 + row * 2, MUTED);
        String product = data.getString("Product");
        int seconds = data.getInt("ETA");
        draw(gui, font, product.isBlank() ? "—" : product, x + 5, start + 4 + row * 3, MUTED);
        draw(gui, font, tr("kiln_eta", seconds).getString(), right, start + 4 + row * 3, MUTED);
        int bar = start + 5 * row;
        gui.fill(x + 5, bar, x + width - 5, bar + 3, 0xff34454b);
        gui.fill(x + 5, bar, x + 5 + progress * (width - 10) / 100, bar + 3, AQUA);
        if (array) gui.drawString(font, tr("kiln_cap", data.getInt("Limit") * FurnaceState.RATED), x + 149, bottom - 14, AQUA, false);
    }

    private void draw(GuiGraphics gui, Font font, String text, int x, int y, int color) {
        gui.drawString(font, font.plainSubstrByWidth(text, width / 2 - 10), x, y, color, false);
    }
}
