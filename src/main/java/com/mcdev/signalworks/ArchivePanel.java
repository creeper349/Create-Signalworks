package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;
import static com.mcdev.signalworks.ArchivePacket.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class ArchivePanel {
    private final TerminalScreen screen;
    private CompoundTag state = new CompoundTag();
    private int x, y, width, end, size, selected;
    private long position;
    private final Button[] list = new Button[DataRack.CAPACITY];
    private EditBox title;
    private MultiLineEditBox body;
    private String name = "", draft = "";

    ArchivePanel(TerminalScreen screen) { this.screen = screen; }

    void select(long pos) {
        position = pos;
        state = new CompoundTag();
        selected = 0;
        name = draft = "";
    }

    void accept(CompoundTag data) {
        if (state.isEmpty()) selected = data.getInt("Selected");
        state = data;
    }

    void read(ArchivePacket packet) {
        if (packet.position() != position || packet.slot() != selected) return;
        title.setValue(packet.title());
        body.setValue(packet.body());
    }

    void init(Font font, int left, int top, int span, int bottom) {
        x = left; y = top; width = span; end = bottom; size = width * 38 / 100;
        int rx = x + size + 8, w = width - size - 8;
        screen.button(x + width - 58, y, 58, 18, tr("devices"), false, screen::backToDevices);
        int row = Math.min(20, (end - top - 24) / DataRack.CAPACITY);
        for (int i = 0; i < list.length; i++) {
            int id = i;
            list[i] = screen.button(x, y + 23 + row * i, size, row - 2, Component.empty(), false, () -> {
                selected = id;
                send(Action.SELECT, id, new byte[0]);
            });
        }
        title = new EditBox(font, rx, top + 23, w, 17, tr("rack_name"));
        title.setHint(tr("rack_name"));
        title.setMaxLength(48);
        title.setValue(name);
        title.setResponder(s -> name = s);
        screen.addMailboxField(title);
        body = new MultiLineEditBox(font, rx, top + 44, w - 6, end - top - 104, tr("rack_content"), tr("rack_content"));
        body.setCharacterLimit(PythonCode.MAX_SOURCE);
        body.setValue(draft);
        body.setValueListener(s -> draft = s);
        screen.addEditor(body);
        int cell = (w - 6) / 3;
        screen.button(rx, end - 41, cell, 18, tr("rack_get"), false, () -> send(Action.GET, selected, new byte[0]));
        screen.button(rx + cell + 3, end - 41, cell, 18, tr("save"), true, () -> send(Action.WRITE, selected, new byte[0]));
        screen.button(rx + (cell + 3) * 2, end - 41, cell, 18, tr("rack_delete"), false, () -> send(Action.DELETE, selected, new byte[0]));
        screen.button(rx, end - 20, w / 2 - 2, 18, tr("rack_image"), false, () -> upload(false));
        screen.button(rx + w / 2 + 2, end - 20, w / 2 - 2, 18, tr("rack_voice"), false, () -> upload(true));
    }

    private boolean allowReplace() {
        if (state.contains("Name" + selected) && !Screen.hasShiftDown()) {
            screen.uiNotice("rack_shift");
            return false;
        }
        return true;
    }

    private void upload(boolean voice) {
        if (!allowReplace()) return;
        int slot = selected;
        long rack = position;
        var game = Minecraft.getInstance();
        if (voice) screen.uiNotice("speaker_recording");
        var future = voice ? ClientMedia.record() : ClientMedia.choosePicture();
        future.whenComplete((bytes, error) -> game.execute(() -> {
            if (game.screen != screen || rack != position) return;
            if (error != null) screen.uiNotice(voice ? "mail_sound_error" : "mail_bad_media");
            else if (bytes != null) send(voice ? Action.RECORDING : Action.PICTURE, slot, bytes);
        }));
    }

    private void send(Action op, int slot, byte[] bytes) {
        if ((op == Action.WRITE || op == Action.DELETE) && !allowReplace()) return;
        PacketDistributor.sendToServer(new ArchivePacket(screen.session, position, slot, op, name, op == Action.WRITE ? draft : "", bytes));
    }

    void render(GuiGraphics gui, Font font) {
        gui.drawString(font, tr("rack_title", selected + 1), x, y + 5, 0xff75e4c7, false);
        for (int i = 0; i < list.length; i++) {
            var file = state.getString("Name" + i);
            String line = (i == selected ? "> " : "") + (i + 1) + "   " +
                    (file.isBlank() ? "—" : state.getString("Kind" + i).toUpperCase(java.util.Locale.ROOT) + "  " + file);
            list[i].setMessage(Component.literal(line));
        }
        if (end - y > 218)
            gui.drawWordWrap(font, tr("rack_drive_tip"), x, y + 188, size, 0xff91aba9);
    }
}
