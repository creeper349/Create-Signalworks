package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;

import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

final class MailboxPanel {
    private static final int PAPER = 0xFF192228;
    private static final int LINE = 0xFF3B4B55;
    private static final int INK = 0xFFE0E8EE;
    private static final int SECONDARY = 0xFF9DADB9;
    private final TerminalScreen screen;
    private final Minecraft game = Minecraft.getInstance();
    private MailPackets.Inbox data;
    private EditBox destination;
    private EditBox body;
    private String targetDraft = "";
    private String bodyDraft = "";
    private boolean directory;
    private boolean busy;
    private byte[] preview;
    private MailPackets.Header letter;
    private List<FormattedCharSequence> lines = List.of();
    private int firstLine;
    private int offset;
    private int left, top, width, bottom, listTop, listBottom;

    MailboxPanel(TerminalScreen screen) { this.screen = screen; }

    void inbox(MailPackets.Inbox value) { data = value; }

    void media(MailPackets.Media value) {
        if (value.kind() == MailPackets.Kind.IMAGE) {
            preview = value.bytes();
            screen.rebuild();
        } else if (value.kind() == MailPackets.Kind.VOICE) {
            ClientMedia.play(value.bytes()).exceptionally(error -> {
                game.execute(() -> screen.uiNotice("mail_sound_error"));
                return null;
            });
        }
    }

    void init(int left, int top, int width, int bottom) {
        this.left = left; this.top = top; this.width = width; this.bottom = bottom;
        Font font = game.font;
        if (preview != null) {
            screen.button(left, bottom - 19, 91, 19, tr("mail_back"), false, this::leavePreview);
            return;
        }
        if (letter != null) {
            lines = font.split(Component.literal(letter.text()), width - 22);
            firstLine = Mth.clamp(firstLine, 0, Math.max(0, lines.size() - visibleLines()));
            int end = bottom - 19;
            screen.button(left, end, 65, 19, tr("mail_reply"), true, this::reply);
            screen.button(left + 69, end, 70, 19, tr("mail_copy_text"), false, () -> {
                game.keyboardHandler.setClipboard(letter.text());
                screen.uiNotice("mail_copied");
            });
            if (lines.size() > visibleLines()) {
                screen.button(left + 144, end, 22, 19, Component.literal("↑"), false, () -> move(-visibleLines()));
                screen.button(left + 170, end, 22, 19, Component.literal("↓"), false, () -> move(visibleLines()));
            }
            screen.button(left + width - 83, end, 83, 19, tr("mail_back"), false, this::leavePreview);
            return;
        }
        screen.button(left + width - 108, top, 48, 17, tr("mail_copy"), false, () -> {
            if (data != null) game.keyboardHandler.setClipboard(data.address().toString());
        });
        screen.button(left + width - 56, top, 56, 17, tr(directory ? "mail_inbox" : "mail_contacts"), false, () -> {
            directory = !directory;
            offset = 0;
            screen.rebuild();
        });
        destination = new EditBox(font, left, top + 22, width - 75, 18, tr("mail_target"));
        destination.setMaxLength(890);
        destination.setHint(tr("mail_target"));
        destination.setValue(targetDraft);
        destination.setResponder(input -> targetDraft = input);
        screen.addMailboxField(destination);
        screen.button(left + width - 70, top + 22, 70, 18, tr("mail_group"), false, this::group);
        listTop = top + 45;
        listBottom = bottom - 48;
        body = new EditBox(font, left, bottom - 40, width, 18, tr("mail_text"));
        body.setMaxLength(SignalPackets.MAX_TEXT);
        body.setHint(tr("mail_text"));
        body.setValue(bodyDraft);
        body.setResponder(input -> bodyDraft = input);
        screen.addMailboxField(body);

        String[] labels = {"send", "mail_image", "mail_voice", "mail_location"};
        Runnable[] actions = {() -> send(MailPackets.Kind.TEXT, new byte[0]),
                () -> mediaChoice(false), () -> mediaChoice(true), () -> send(MailPackets.Kind.LOCATION, new byte[0])};
        int w = (width - 9) / 4;
        for (int i = 0; i < labels.length; i++) {
            Button button = screen.button(left + i * (w + 3), bottom - 18, w, 18, tr(labels[i]), i == 0, actions[i]);
            button.active = screen.connected();
        }
    }

    void render(GuiGraphics gui, Font font) {
        if (preview != null) {
            var picture = ClientMedia.picture(preview);
            if (picture == null) return;
            int available = Math.max(12, bottom - top - 27);
            float scale = Math.min((float) width / picture.width(), (float) available / picture.height());
            int w = Math.max(1, Math.round(picture.width() * scale));
            int h = Math.max(1, Math.round(picture.height() * scale));
            int x = left + (width - w) / 2;
            int y = top + (available - h) / 2;
            gui.blit(picture.texture(), x, y, w, h, 0, 0, picture.width(), picture.height(), picture.width(), picture.height());
            return;
        }
        if (letter != null) {
            String target = letter.target().equals(MailPackets.EVERYONE) ? tr("mail_everyone").getString() : letter.channel();
            String title = letter.name() + "  →  " + target;
            String date = java.time.Instant.ofEpochMilli(letter.time()).atZone(java.time.ZoneId.systemDefault())
                    .format(MESSAGE_DATE);
            gui.drawString(font, fit(font, title, width - font.width(date) - 15), left + 2, top + 4, 0xff75e4c7, false);
            gui.drawString(font, date, left + width - font.width(date) - 2, top + 4, SECONDARY, false);
            gui.fill(left, top + 19, left + width, bottom - 24, PAPER);
            gui.renderOutline(left, top + 19, width, bottom - top - 43, LINE);
            int count = visibleLines();
            for (int i = 0; i < count && i + firstLine < lines.size(); i++)
                gui.drawString(font, lines.get(firstLine + i), left + 8, top + 26 + i * 11, INK, false);
            TerminalScreen.scrollIndicator(gui, left + width - 6, top + 23, bottom - 28, lines.size(), count, firstLine);
            return;
        }
        String id = data == null ? "…" : data.address().toString();
        gui.drawString(font, fit(font, tr("mail_my_address", id).getString(), width - 115), left + 2, top + 4, SECONDARY, false);
        gui.fill(left, listTop, left + width, listBottom, PAPER);
        gui.renderOutline(left, listTop, width, listBottom - listTop, LINE);
        List<?> entries = rows();
        if (entries.isEmpty()) {
            gui.drawWordWrap(font, tr(directory ? "mail_contacts_empty" : "mail_empty"), left + 5, listTop + 5, width - 10, SECONDARY);
            return;
        }
        for (int row = 0; row < rowCount(); row++) {
            Object item = row(row);
            if (item == null) break;
            int y = listTop + row * 19 + 3;
            if (row % 2 == 1) gui.fill(left + 1, y - 2, left + width - 1, y + 15, 0xFF222E37);
            if (item instanceof MailPackets.Address person) {
                String label = (person.group() ? tr("mail_group_prefix").getString() + " " : "") + person.name() + " · " + person.id();
                gui.drawString(font, fit(font, label, width - 12), left + 6, y + 2, INK, false);
            } else if (item instanceof MailPackets.Header message) {
                String detail = switch (message.kind()) {
                    case TEXT -> message.text();
                    case IMAGE -> tr("mail_image").getString() + "  " + message.text();
                    case VOICE -> tr("mail_voice").getString() + "  " + message.text();
                    case LOCATION -> message.text();
                };
                gui.drawString(font, fit(font, message.name() + "  ·  " + detail.replace('\n', ' '), width - 12), left + 6, y + 2, INK, false);
            }
        }
    }

    boolean click(double x, double y, int button, boolean shift) {
        if (button != 0 || preview != null || letter != null || x < left || x >= left + width || y < listTop || y >= listBottom) return false;
        Object row = row((int) (y - listTop) / 19);
        if (row instanceof MailPackets.Address person) {
            if (shift && !person.group()) destination.setValue(targetDraft.isBlank() ? person.id().toString() : targetDraft + "," + person.id());
            else {
                targetDraft = person.id().toString();
                directory = false;
                offset = 0;
                screen.rebuild();
            }
            return true;
        }
        if (row instanceof MailPackets.Header message) {
            if (shift || message.kind() == MailPackets.Kind.TEXT) {
                letter = message;
                firstLine = 0;
                screen.rebuild();
            } else if (message.kind() == MailPackets.Kind.LOCATION) {
                game.keyboardHandler.setClipboard(message.text());
                screen.uiNotice("mail_location_copied");
            } else request(MailPackets.Action.FETCH, MailPackets.EVERYONE, message.id(), message.kind(), "", new byte[0]);
            return true;
        }
        return false;
    }

    private static final java.time.format.DateTimeFormatter MESSAGE_DATE =
            java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm");

    private int visibleLines() { return Math.max(1, (bottom - top - 55) / 11); }

    private void move(int delta) {
        firstLine = Mth.clamp(firstLine + delta, 0, Math.max(0, lines.size() - visibleLines()));
    }

    private void reply() {
        boolean group = data.contacts().stream().anyMatch(a -> a.group() && a.id().equals(letter.target()));
        UUID to = group || letter.sender().equals(data.address()) ? letter.target() : letter.sender();
        targetDraft = to.equals(MailPackets.EVERYONE) ? "" : to.toString();
        leavePreview();
        screen.setFocused(body);
    }

    boolean scroll(double y, double wheel) {
        if (preview != null) return false;
        if (letter != null) {
            move(-2 * (int) Math.signum(wheel));
            return true;
        }
        if (y < listTop || y >= listBottom) return false;
        offset = Mth.clamp(offset - (int) Math.signum(wheel), 0, Math.max(0, rows().size() - rowCount()));
        return true;
    }

    boolean leavePreview() {
        if (preview != null) preview = null;
        else if (letter != null) {
            letter = null;
            lines = List.of();
        } else return false;
        screen.rebuild();
        return true;
    }

    private List<?> rows() { return data == null ? List.of() : directory ? data.contacts() : data.messages(); }

    private int rowCount() { return Math.max(1, (listBottom - listTop) / 19); }

    private Object row(int row) {
        List<?> entries = rows();
        int actual = directory ? offset + row : entries.size() - 1 - offset - row;
        return actual >= 0 && actual < entries.size() ? entries.get(actual) : null;
    }

    private void group() {
        if (!screen.connected() || bodyDraft.isBlank() || targetDraft.isBlank()) {
            screen.uiNotice("mail_group_hint");
            return;
        }
        request(MailPackets.Action.CREATE_GROUP, MailPackets.EVERYONE, 0, MailPackets.Kind.TEXT,
                MachineEntity.limit(bodyDraft, 40) + "\n" + targetDraft, new byte[0]);
    }

    private UUID target() {
        if (targetDraft.isBlank()) return MailPackets.EVERYONE;
        try { return UUID.fromString(targetDraft.strip()); }
        catch (IllegalArgumentException error) { screen.uiNotice("mail_bad_address"); return null; }
    }

    private void send(MailPackets.Kind kind, byte[] media) {
        UUID target = target();
        if (target == null || !screen.connected()) return;
        request(MailPackets.Action.SEND, target, 0, kind, bodyDraft, media);
        if (body != null) body.setValue("");
        offset = 0;
    }

    private void mediaChoice(boolean voice) {
        if (busy || !screen.connected()) return;
        UUID selectedTarget = target();
        if (selectedTarget == null) return;
        String caption = bodyDraft;
        busy = true;
        screen.uiNotice(voice ? "mail_recording" : "mail_select_image");
        (voice ? ClientMedia.record() : ClientMedia.choosePicture()).whenComplete((bytes, error) -> game.execute(() -> {
            busy = false;
            if (game.screen != screen) return;
            if (error != null) screen.uiNotice(voice ? "mail_sound_error" : "mail_bad_media");
            else if (bytes != null) {
                request(MailPackets.Action.SEND, selectedTarget, 0, voice ? MailPackets.Kind.VOICE : MailPackets.Kind.IMAGE, caption, bytes);
                if (body != null && bodyDraft.equals(caption)) body.setValue("");
                offset = 0;
            }
        }));
    }

    void cast(long display) {
        if (busy || !screen.connected()) return;
        busy = true;
        screen.uiNotice("mail_select_image");
        ClientMedia.choosePicture().whenComplete((bytes, error) -> game.execute(() -> {
            busy = false;
            if (game.screen != screen) return;
            if (error != null) screen.uiNotice("mail_bad_media");
            else if (bytes != null) request(MailPackets.Action.CAST_IMAGE, MailPackets.EVERYONE, display, MailPackets.Kind.IMAGE, "", bytes);
        }));
    }

    private void request(MailPackets.Action action, UUID address, long id, MailPackets.Kind kind, String text, byte[] media) {
        if (game.getConnection() != null) PacketDistributor.sendToServer(new MailPackets.Request(screen.session, action, address, id, kind, text, media));
    }

    private static String fit(Font font, String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(1, width - 8)) + "…";
    }
}
