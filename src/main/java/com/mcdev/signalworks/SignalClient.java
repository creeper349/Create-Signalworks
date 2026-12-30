package com.mcdev.signalworks;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

final class SignalClient {
    static Component tr(String key, Object... arguments) { return Component.translatable("signalworks." + key, arguments); }

    static void openTerminal(SignalPackets.Open open) {
        Minecraft.getInstance().setScreen(new TerminalScreen(open.session(), open.handset()));
    }

    static void archive(ArchivePacket packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.accept(packet);
    }

    static void script(ScriptPackets.Status packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.accept(packet);
    }

    static void fleet(FleetPacket packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.fleet.accept(packet);
    }

    static void readout(MachineReadout packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.accept(packet);
    }

    static void receipt(SignalPackets.Receipt packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.acknowledge(packet.serial());
    }

    static void updateTerminal(DirectoryDelta view) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == view.session()) screen.accept(view);
    }

    static void showNotice(SignalPackets.Notice notice) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == notice.session()) screen.accept(notice);
    }


    static void monitorWiring(MonitorWiring packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.accept(packet);
    }

    static void monitorChunk(MonitorPackets.Chunk packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.accept(packet);
    }

    static void monitorPatch(MonitorPackets.Patch packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.accept(packet);
    }

    static void monitorScene(MonitorPackets.Scene packet) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == packet.session()) screen.accept(packet);
    }

    static void stations(StationPackets.Snapshot packet) {
        if (net.neoforged.fml.ModList.get().isLoaded("journeymap")) JourneyMapStations.accept(packet);
    }

    static void clearStations() {
        if (net.neoforged.fml.ModList.get().isLoaded("journeymap")) JourneyMapStations.clear();
    }

    static void inbox(MailPackets.Inbox value) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == value.session()) screen.mailbox.inbox(value);
    }

    static void media(MailPackets.Media value) {
        if (Minecraft.getInstance().screen instanceof TerminalScreen screen && screen.session == value.session()) screen.mailbox.media(value);
    }

    static void openNote(String text, String author) {
        Minecraft.getInstance().setScreen(new NoteScreen(text, author));
    }

    private static final class NoteScreen extends Screen {
        private final String text;
        private final String author;
        private List<FormattedCharSequence> lines = List.of();
        private int left, top, panelWidth, panelHeight, shown, first;

        private NoteScreen(String text, String author) {
            super(tr("note_title"));
            this.text = text;
            this.author = author;
        }

        @Override
        protected void init() {
            panelWidth = Math.min(244, width - 20);
            panelHeight = Math.min(205, height - 16);
            left = (width - panelWidth) / 2;
            top = (height - panelHeight) / 2;
            shown = Math.max(1, (panelHeight - 73) / 11);
            lines = font.split(text.isBlank() ? tr("empty_note") : Component.literal(text), panelWidth - 48);
            first = Math.max(0, Math.min(first, lines.size() - shown));
            addRenderableWidget(Button.builder(tr("close"), button -> onClose()).bounds(left + panelWidth / 2 - 36,
                    top + panelHeight - 27, 72, 18).build());
        }

        @Override
        public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            gui.fill(0, 0, width, height, 0xB00E161B);
            gui.fill(left + 3, top + 4, left + panelWidth + 3, top + panelHeight + 4, 0x82000000);
            gui.fill(left, top, left + panelWidth, top + panelHeight, 0xFFF7EACD);
            gui.renderOutline(left, top, panelWidth, panelHeight, 0xFFC6AA7C);
            gui.fill(left + 12, top + 11, left + 14, top + panelHeight - 35, 0xFFC68167);
            gui.drawString(font, title, left + 23, top + 13, 0xFF45362B, false);
            if (!author.isBlank()) gui.drawString(font, tr("print_author", author), left + 23, top + 26, 0xFF816653, false);
            for (int i = 0; i < shown && first + i < lines.size(); i++) {
                int y = top + 43 + i * 11;
                gui.fill(left + 20, y + 10, left + panelWidth - 16, y + 11, 0xFFDFCBA7);
                gui.drawString(font, lines.get(first + i), left + 23, y, 0xFF3F3730, false);
            }
            super.render(gui, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
            first = Mth.clamp(first - (int) Math.signum(vertical) * 3, 0, Math.max(0, lines.size() - shown));
            return true;
        }

        @Override
        public boolean isPauseScreen() { return false; }

        @Override
        public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) { }
    }
}
