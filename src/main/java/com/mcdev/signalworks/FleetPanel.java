package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

final class FleetPanel {
    private static final int PAPER = 0xffdbeae5, DIM = 0xff90afac, GREEN = 0xff74e4c4, WARM = 0xffffb57e;
    private static final RobotJob.Mode[] TASKS = {RobotJob.Mode.MOVE, RobotJob.Mode.MINE, RobotJob.Mode.BUILD,
            RobotJob.Mode.GUARD, RobotJob.Mode.PATROL, RobotJob.Mode.FOLLOW, RobotJob.Mode.HAUL, RobotJob.Mode.FARM, RobotJob.Mode.LOG};
    private final TerminalScreen screen;
    private List<FleetPacket.Unit> list = List.of();
    private UUID selected;
    private int choice, x, y, width, bottom, rail;
    private String a = "~ ~ ~", b = "", filter = "";

    FleetPanel(TerminalScreen screen) { this.screen = screen; }

    private FleetPacket.Unit current() {
        for (var unit : list) if (unit.id().equals(selected)) return unit;
        return null;
    }

    void accept(FleetPacket packet) {
        var before = current();
        list = packet.units();
        if (current() == null && !list.isEmpty()) selected = list.getFirst().id();
        var now = current();
        if (now == null && before != null || now != null && (before == null || !now.id().equals(before.id()) || before.paired() != now.paired())) screen.rebuild();
    }

    void init(Font font, int left, int top, int span, int end) {
        x = left; y = top; width = span; bottom = end; rail = Math.min(148, width * 38 / 100);
        var bot = current();
        if (bot == null) return;
        int rx = x + rail + 8, w = width - rail - 8;
        screen.button(x + 2, y + 2, 17, 16, Component.literal("‹"), false, () -> skip(-1)).active = list.size() > 1;
        screen.button(x + rail - 19, y + 2, 17, 16, Component.literal("›"), false, () -> skip(1)).active = list.size() > 1;
        screen.button(x + 3, bottom - 21, rail - 6, 18, tr(bot.paired() ? "unpair" : "pair"), !bot.paired(), () ->
                screen.send(SignalPackets.Operation.ROBOT, 0, bot.paired() ? FleetPacket.UNPAIR : FleetPacket.PAIR, bot.id().toString()));
        if (!bot.paired()) return;
        screen.button(x + 3, bottom - 42, rail - 6, 18, Component.literal("Python 3"), true, () -> screen.openScript(bot));
        screen.button(rx, y, 18, 18, Component.literal("‹"), false, () -> cycle(-1));
        screen.button(rx + w - 18, y, 18, 18, Component.literal("›"), false, () -> cycle(1));
        field(font, rx + 14, y + 24, w - 14, 64, a, value -> a = value, "bot_coord");
        field(font, rx + 14, y + 45, w - 14, 64, b, value -> b = value, "bot_coord_end");
        field(font, rx + 14, y + 66, w - 14, 384, filter, value -> filter = value, "bot_filter");
        int cell = (w - 6) / 3;
        screen.button(rx, bottom - 19, cell, 19, tr("bot_run"), true, () -> send(TASKS[choice]));
        screen.button(rx + cell + 3, bottom - 19, cell, 19, tr("bot_return"), false, () -> send(RobotJob.Mode.RETURN));
        screen.button(rx + (cell + 3) * 2, bottom - 19, cell, 19, tr("bot_stop"), false, () -> send(RobotJob.Mode.IDLE));
    }

    private void field(Font font, int left, int top, int span, int max, String value, Consumer<String> response, String key) {
        var input = new EditBox(font, left, top, span, 17, tr(key));
        input.setMaxLength(max);
        input.setValue(value);
        input.setHint(tr(key));
        input.setResponder(response);
        screen.addMailboxField(input);
    }

    private void cycle(int delta) {
        choice = Math.floorMod(choice + delta, TASKS.length);
        filter = "";
        screen.rebuild();
    }

    private void skip(int delta) {
        selected = list.get(Math.floorMod(list.indexOf(current()) + delta, list.size())).id();
        screen.rebuild();
    }

    static BlockPos parse(String input, BlockPos origin) {
        if (input.isBlank()) return origin;
        String[] parts = input.strip().split("[,，\\s]+");
        if (parts.length != 3) throw new IllegalArgumentException();
        int[] values = {origin.getX(), origin.getY(), origin.getZ()};
        for (int i = 0; i < 3; i++) {
            if (parts[i].equals("~")) continue;
            boolean relative = parts[i].startsWith("~");
            values[i] = Math.addExact(relative ? values[i] : 0, Integer.parseInt(relative ? parts[i].substring(1) : parts[i]));
        }
        var result = new BlockPos(values[0], values[1], values[2]);
        if (!BlockPos.of(result.asLong()).equals(result)) throw new IllegalArgumentException();
        return result;
    }

    private void send(RobotJob.Mode mode) {
        var bot = current();
        if (bot == null) return;
        try {
            boolean needsPoint = mode != RobotJob.Mode.IDLE && mode != RobotJob.Mode.RETURN && mode != RobotJob.Mode.FOLLOW;
            var from = needsPoint ? parse(a, bot.position()) : bot.position();
            var to = !needsPoint || b.isBlank() ? from : parse(b, bot.position());
            screen.send(SignalPackets.Operation.ROBOT, from.asLong(), mode.ordinal(), bot.id() + "\n" + to.asLong() + "\n" + filter.strip());
        } catch (IllegalArgumentException | ArithmeticException problem) {
            screen.uiNotice("bot_invalid");
        }
    }

    void render(GuiGraphics gui, Font font) {
        var unit = current();
        if (unit == null) {
            gui.drawWordWrap(font, tr("bot_none"), x + 7, y + 15, width - 14, DIM);
            return;
        }
        int rx = x + rail + 8, w = width - rail - 8;
        gui.fill(x, y, x + rail, bottom, 0xff101b20);
        gui.drawCenteredString(font, (list.indexOf(unit) + 1) + " / " + list.size(), x + rail / 2, y + 6, DIM);
        gui.drawString(font, font.plainSubstrByWidth(unit.label(), rail - 10), x + 5, y + 24, PAPER, false);
        gui.drawString(font, font.plainSubstrByWidth(unit.position().toShortString(), rail - 10), x + 5, y + 37, DIM, false);
        gui.fill(x + 5, y + 51, x + rail - 5, y + 54, 0xff36434d);
        gui.fill(x + 5, y + 51, x + 5 + (rail - 10) * unit.battery() / 100, y + 54, unit.battery() < 15 ? WARM : GREEN);
        gui.drawString(font, "HP " + unit.health() + "   " + unit.battery() + "%", x + 5, y + 59, PAPER, false);
        gui.drawString(font, unit.watts() + " W  ·  " + unit.signal() + "%", x + 5, y + 71, DIM, false);
        gui.drawString(font, font.plainSubstrByWidth(tr("bot_" + unit.status()).getString(), rail - 10), x + 5, y + 87, GREEN, false);
        String progress = unit.total() > 0 ? unit.progress() + " / " + unit.total() + (unit.missed() == 0 ? "" : "  !" + unit.missed())
                : unit.dock() == null ? "—" : "⌂ " + unit.dock().toShortString();
        if (bottom - y > 152) gui.drawString(font, font.plainSubstrByWidth(progress, rail - 10), x + 5, y + 100, DIM, false);
        if (!unit.paired()) {
            gui.drawWordWrap(font, tr("bot_pair_help"), rx + 2, y + 12, w - 4, DIM);
            return;
        }
        gui.drawCenteredString(font, tr("bot_" + TASKS[choice].id()), rx + w / 2, y + 5, GREEN);
        for (int i = 0; i < 3; i++) gui.drawString(font, List.of("A", "B", "#").get(i), rx + 2, y + 28 + i * 21, DIM, false);
        gui.enableScissor(rx, y + 87, rx + w, bottom - 20);
        gui.drawWordWrap(font, tr("bot_tip_" + TASKS[choice].id()), rx, y + 89, w, DIM);
        gui.disableScissor();
    }
}
