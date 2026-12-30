package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class AutomationPanel {
    private static final int MINT = 0xff75e4c7, FG = 0xffdbeae5, DIM = 0xff91aba9;
    private static final long NONE = FiberGraph.DISCONNECTED;
    private final TerminalScreen screen;
    private SignalPackets.Device selected;
    private List<SignalPackets.Device> sources, targets;
    private CompoundTag state = new CompoundTag();
    private int x, y, width, end, channel, threshold = 1;
    private long from, to;
    private boolean reverse;
    private Button input, output, condition, sense, toggle;

    AutomationPanel(TerminalScreen screen) { this.screen = screen; }

    void select(SignalPackets.Device device, List<SignalPackets.Device> devices) {
        selected = device;
        state = new CompoundTag();
        sources = devices.stream().filter(d -> d.paired() && AutomationState.source(d.kind())).toList();
        targets = devices.stream().filter(d -> d.paired() && AutomationState.destination(d.kind())).toList();
        channel = 0;
    }

    private CompoundTag rule() { return state.getCompound("Channel" + channel); }

    void accept(CompoundTag data) {
        boolean fresh = state.isEmpty();
        state = data;
        if (fresh && selected.kind() == DeviceKind.LOGIC_UNIT) load();
    }

    private void load() {
        var config = rule();
        from = config.isEmpty() ? cycle(sources, NONE) : config.getLong("From");
        to = config.isEmpty() ? cycle(targets, NONE) : config.getLong("To");
        threshold = Math.max(1, config.getInt("Limit"));
        reverse = config.getBoolean("Reverse");
    }

    private static long cycle(List<SignalPackets.Device> devices, long value) {
        if (devices.isEmpty()) return NONE;
        for (int i = 0; i < devices.size(); i++)
            if (devices.get(i).position() == value) return devices.get((i + 1) % devices.size()).position();
        return devices.getFirst().position();
    }

    private String label(Font font, List<SignalPackets.Device> devices, long value, int space) {
        for (var d : devices) if (d.position() == value) {
            String name = d.label().isBlank() ? Component.translatable(d.kind().translationKey()).getString() : d.label();
            return font.plainSubstrByWidth(name + "   " + BlockPos.of(value).toShortString(), space);
        }
        return tr("io_none").getString();
    }

    private void send(int action, String text) {
        screen.send(SignalPackets.Operation.AUTOMATE, selected.position(), action, text);
    }

    void init(int left, int top, int span, int bottom) {
        x = left; y = top; width = span; end = bottom;
        screen.button(x + width - 58, y, 58, 18, tr("devices"), false, screen::backToDevices);
        switch (selected.kind()) {
            case LOGIC_UNIT -> {
                int cell = width / 4;
                for (int i = 0; i < 4; i++) {
                    int id = i;
                    screen.button(x + cell * i, y + 23, cell - 3, 17, Component.literal("CH 0" + (i + 1)), i == channel, () -> {
                        channel = id;
                        load();
                        screen.rebuild();
                    });
                }
                input = screen.button(x + 43, y + 45, width - 43, 18, Component.empty(), false, () -> from = cycle(sources, from));
                condition = screen.button(x + 43, y + 67, width - 94, 18, Component.empty(), false, () -> reverse = !reverse);
                screen.button(x + width - 47, y + 67, 22, 18, Component.literal("−"), false, () -> threshold = Math.max(1, threshold - 1));
                screen.button(x + width - 22, y + 67, 22, 18, Component.literal("+"), false, () -> threshold = Math.min(15, threshold + 1));
                output = screen.button(x + 43, y + 89, width - 43, 18, Component.empty(), false, () -> to = cycle(targets, to));
                screen.button(x + width - 120, bottom - 19, 58, 19, tr("io_clear"), false, () -> send(channel, ""));
                screen.button(x + width - 58, bottom - 19, 58, 19, tr("save"), true, () ->
                        send(channel, from + "," + to + "," + threshold + "," + (reverse ? "1" : "0")));
            }
            case SENSOR -> {
                sense = screen.button(x, bottom - 43, width - 104, 19, Component.empty(), true,
                        () -> send((state.getInt("Sensor") + 1) % 7, ""));
                screen.button(x + width - 100, bottom - 43, 24, 19, Component.literal("−"), false, () -> send(-Math.max(2, state.getInt("Radius") - 1), ""));
                screen.button(x + width - 24, bottom - 43, 24, 19, Component.literal("+"), false, () -> send(-Math.min(16, state.getInt("Radius") + 1), ""));
            }
            case CARD_READER -> {
                screen.button(x, bottom - 24, 98, 19, tr("io_grant"), true, () -> send(1, ""));
                screen.button(x + 104, bottom - 24, 132, 19, tr("io_revoke"), false, () -> {
                    if (net.minecraft.client.gui.screens.Screen.hasShiftDown()) send(0, "");
                    else screen.uiNotice("io_shift");
                });
            }
            case SMART_LIGHT -> toggle = screen.button(x, bottom - 24, 110, 19, Component.empty(), true,
                    () -> send(state.getInt("Output") > 0 ? 0 : 1, ""));
            default -> { }
        }
    }

    void render(GuiGraphics gui, Font font) {
        String title = selected.label().isEmpty() ? Component.translatable(selected.kind().translationKey()).getString() : selected.label();
        gui.drawString(font, font.plainSubstrByWidth(title + "   /   " + state.getInt("V") / 10.0 + " V    " + state.getInt("W") + " W", width - 67), x, y + 5, FG, false);
        if (selected.kind() == DeviceKind.LOGIC_UNIT) {
            gui.drawString(font, tr("io_in"), x, y + 50, DIM, false);
            gui.drawString(font, tr("io_if"), x, y + 72, DIM, false);
            gui.drawString(font, tr("io_out"), x, y + 94, DIM, false);
            input.setMessage(Component.literal(label(font, sources, from, width - 54)));
            output.setMessage(Component.literal(label(font, targets, to, width - 54)));
            condition.setMessage(tr(reverse ? "io_below" : "io_above", threshold));
            var r = rule();
            var value = r.isEmpty() ? tr("io_empty") : !r.getBoolean("Online") ? tr("io_offline")
                    : tr("io_live", r.getInt("Value"), r.getBoolean("High") ? 15 : 0);
            gui.drawString(font, font.plainSubstrByWidth(value.getString(), width - 124), x, end - 14, MINT, false);
            if (end - y > 146) gui.drawString(font, font.plainSubstrByWidth(tr("io_help").getString(), width), x, y + 114, DIM, false);
            return;
        }
        gui.fill(x, y + 24, x + width, y + 62, 0xff101b20);
        int value = state.getInt("Output");
        gui.drawString(font, tr("io_level", value), x + 7, y + 30, MINT, false);
        int cell = (width - 10) / 15;
        for (int i = 0; i < 15; i++) gui.fill(x + 6 + i * cell, y + 46, x + 3 + (i + 1) * cell, y + 56, i < value ? MINT : 0xff394b50);
        if (selected.kind() == DeviceKind.SENSOR) {
            int id = state.getInt("Sensor");
            sense.setMessage(tr("io_sensor_" + id));
            gui.drawCenteredString(font, state.getInt("Radius") + " m", x + width - 50, end - 37, FG);
            gui.drawWordWrap(font, tr("io_sensor_tip_" + id), x, y + 70, width, DIM);
        } else if (selected.kind() == DeviceKind.CARD_READER) {
            gui.drawString(font, tr("io_last", state.getString("Entry")), x, y + 69, MINT, false);
            gui.drawWordWrap(font, tr("io_cards"), x, y + 86, width, DIM);
        } else if (toggle != null) {
            toggle.setMessage(tr(value > 0 ? "display_off" : "display_on"));
            gui.drawWordWrap(font, tr("io_light"), x, y + 70, width, DIM);
        }
    }
}
