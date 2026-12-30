package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

final class TerminalScreen extends Screen {
    private static final int PANEL = 0xFF172329;
    private static final int INSET = 0xFF101B20;
    private static final int RIM = 0xFF31464C;
    private static final int FOREGROUND = 0xFFDBEAE5;
    private static final int MUTED = 0xFF91ABA9;
    private static final int MINT = 0xFF75E4C7;
    private static final int ORANGE = 0xFFF3AE74;
    private static final long NONE = FiberGraph.DISCONNECTED;
    private final boolean handset;
    final long session;
    final MailboxPanel mailbox = new MailboxPanel(this);
    private SignalPackets.View view;
    private final DirectoryDelta.Receiver directory = new DirectoryDelta.Receiver();
    private List<SignalPackets.Device> matches = List.of();
    private String deviceFilter = "";
    private boolean pairedOnly;
    private EditBox deviceSearch;
    private List<FormattedCharSequence> chatLines = List.of();
    private final List<RowButton> rows = new ArrayList<>();
    private int left, top, panelWidth, panelHeight, mainTop, mainBottom, leftColumn, listWidth, chatScroll, deviceScroll;
    private int time, noticeExpires;
    private ScreenTab tab = ScreenTab.CHAT;
    private long selected = NONE;
    private long watching = NONE;
    private String cameraName = "";
    private int cameraFlags;
    private Component notice;
    private EditBox messageBox;
    private String messageDraft = "";
    private String printDraft = "";
    private String targetsDraft = "";
    private boolean recordingSpeaker;
    private CameraRenderer camera;
    private boolean fullFrame;
    private int commandSerial, acknowledged, sentAt;

    void acknowledge(int serial) { acknowledged = Math.max(acknowledged, serial); }
    private boolean closingFromServer;
    final FleetPanel fleet = new FleetPanel(this);
    final ScriptPanel scripts = new ScriptPanel(this);
    private final ArchivePanel archive = new ArchivePanel(this);
    private final AutomationPanel automation = new AutomationPanel(this);
    private final WorkshopPanel workshop = new WorkshopPanel(this);

    TerminalScreen(long session, boolean handset) {
        super(tr(handset ? "handset_title" : "computer_title"));
        this.session = session;
        this.handset = handset;
        view = new SignalPackets.View(session, SignalPackets.View.UPDATING, handset ? 0 : -1, 0, NONE, List.of(), List.of());
    }

    @Override
    protected void init() {
        layout();
        updateChat();
        rebuild();
    }

    private void layout() {
        boolean video = tab == ScreenTab.CAMERA;
        panelHeight = Math.min(video ? 540 : tab == ScreenTab.SCRIPT || tab == ScreenTab.ARCHIVE ? 352 : 248, height - 12);
        panelWidth = Math.min(video ? Math.max(310, (panelHeight - 108) * 16 / 9 + 24) : tab == ScreenTab.SCRIPT || tab == ScreenTab.ARCHIVE ? 585 : handset ? 386 : 450, width - 14);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        mainTop = top + 62;
        mainBottom = top + panelHeight - 25;
        leftColumn = left + 12;
        listWidth = Math.min(163, (panelWidth - 30) * 43 / 100);
    }

    void accept(DirectoryDelta packet) {
        var next = directory.apply(packet, minecraft.player.blockPosition());
        if (next == null) return;
        boolean differentChat = !view.messages().equals(next.messages());
        boolean differentLink = view.link() != next.link();
        SignalPackets.Device before = selectedDevice();
        view = next;
        filterDevices();
        if (differentChat) updateChat();
        if (tab != ScreenTab.DEVICES) {
            if (differentLink && (tab == ScreenTab.CHAT || tab == ScreenTab.MAIL)) rebuild();
            return;
        }
        clampDeviceScroll();
        SignalPackets.Device after = selectedDevice();
        if (after == null && selected != NONE && next.link() == SignalPackets.View.CONNECTED) selected = NONE;
        if (before == null && after != null || before != null && (after == null || before.status() != after.status() || before.paired() != after.paired() || before.flags() != after.flags() || (after.kind().display() || after.kind().controller()) && before.value() != after.value())) rebuild();
        else updateRows();
    }

    void accept(SignalPackets.Notice packet) {
        if (packet.close()) {
            closingFromServer = true;
            if (minecraft != null && minecraft.player != null) minecraft.player.displayClientMessage(tr(packet.key()), true);
            onClose();
            return;
        }
        if (packet.stopCamera() && tab == ScreenTab.CAMERA) stopCamera(false);
        notice = tr(packet.key());
        noticeExpires = time + 95;
    }


    void accept(ScriptPackets.Status packet) {
        if (tab == ScreenTab.SCRIPT) scripts.accept(packet);
    }

    void openScript(FleetPacket.Unit bot) {
        scripts.open(bot);
        changeTab(ScreenTab.SCRIPT);
    }

    void addEditor(net.minecraft.client.gui.components.MultiLineEditBox editor) {
        addRenderableWidget(editor);
    }

    void backToFleet() {
        scripts.request(ScriptPackets.Verb.CLOSE);
        changeTab(ScreenTab.FLEET);
    }

    void accept(ArchivePacket packet) { if (tab == ScreenTab.ARCHIVE) archive.read(packet); }

    void accept(MachineReadout packet) {
        if (selected == packet.position() && tab == ScreenTab.ARCHIVE) archive.accept(packet.fields());
        if (selected == packet.position() && tab == ScreenTab.AUTOMATION) automation.accept(packet.fields());
        if (selected == packet.position() && tab == ScreenTab.WORKSHOP) workshop.accept(packet.fields());
    }

    void accept(MonitorWiring packet) {
        if (camera != null && watching == packet.camera()) camera.accept(packet);
    }

    void accept(MonitorPackets.Chunk packet) {
        if (camera != null && watching == packet.camera()) camera.accept(packet);
    }

    void accept(MonitorPackets.Patch packet) {
        if (camera != null && watching == packet.camera()) camera.accept(packet);
    }

    void accept(MonitorPackets.Scene packet) {
        if (camera == null || watching != packet.camera()) return;
        camera.accept(packet);
        if (cameraFlags != packet.flags()) {
            cameraFlags = packet.flags();
            rebuild();
        }
    }

    private void updateChat() {
        if (panelWidth <= 0) return;
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (SignalPackets.Message message : view.messages()) {
            Component line = Component.literal(message.author()).withColor(0x75E4C7)
                    .append(Component.literal("  " + message.text()).withColor(0xDBEAE5));
            wrapped.addAll(font.split(line, panelWidth - 43));
        }
        chatLines = wrapped;
    }

    void rebuild() {
        layout();
        clearWidgets();
        rows.clear();
        messageBox = null;
        deviceSearch = null;
        if (tab == ScreenTab.CAMERA) {
            buildCameraControls();
            return;
        }
        if (tab == ScreenTab.SCRIPT) {
            scripts.init(font, leftColumn, mainTop - 22, panelWidth - 24, mainBottom);
            return;
        }
        if (tab == ScreenTab.ARCHIVE) {
            archive.init(font, leftColumn, mainTop - 20, panelWidth - 24, mainBottom);
            return;
        }
        if (tab == ScreenTab.AUTOMATION) {
            automation.init(leftColumn, mainTop - 20, panelWidth - 24, mainBottom);
            return;
        }
        if (tab == ScreenTab.WORKSHOP) {
            workshop.init(font, leftColumn, mainTop - 20, panelWidth - 24, mainBottom);
            return;
        }
        if (tab == ScreenTab.TARGETS) {
            buildTargetsEditor();
            return;
        }
        int right = left + panelWidth - 12;
        int stride = (right - leftColumn - 46) / 4;
        button(leftColumn, top + 35, stride - 4, 20, tr("messages"), tab == ScreenTab.CHAT, () -> changeTab(ScreenTab.CHAT));
        button(leftColumn + stride, top + 35, stride - 4, 20, tr("devices"), tab == ScreenTab.DEVICES, () -> changeTab(ScreenTab.DEVICES));
        button(leftColumn + stride * 2, top + 35, stride - 4, 20, tr("mail_inbox"), tab == ScreenTab.MAIL, () -> changeTab(ScreenTab.MAIL));
        button(leftColumn + stride * 3, top + 35, stride - 4, 20, tr("fleet"), tab == ScreenTab.FLEET, () -> changeTab(ScreenTab.FLEET));
        button(right - 44, top + 35, 44, 20, tr("close"), false, this::onClose);
        if (tab == ScreenTab.FLEET) {
            fleet.init(font, leftColumn, mainTop, right - leftColumn, mainBottom);
            return;
        }
        if (tab == ScreenTab.MAIL) {
            mailbox.init(leftColumn, mainTop, right - leftColumn, mainBottom);
            return;
        }
        if (tab == ScreenTab.CHAT) {
            int y = mainBottom - 20;
            messageBox = new EditBox(font, leftColumn + 2, y, panelWidth - 91, 20, tr("message_hint"));
            messageBox.setHint(tr("message_hint"));
            messageBox.setMaxLength(SignalPackets.MAX_TEXT);
            messageBox.setValue(messageDraft);
            messageBox.setResponder(text -> messageDraft = text);
            messageBox.setEditable(view.link() == SignalPackets.View.CONNECTED);
            addRenderableWidget(messageBox);
            Button send = button(right - 59, y, 59, 20, tr("send"), true, this::sendMessage);
            send.active = view.link() == SignalPackets.View.CONNECTED;
            return;
        }

        deviceSearch = new EditBox(font, leftColumn + 1, mainTop + 1, listWidth - 26, 17, tr("device_search"));
        deviceSearch.setMaxLength(48);
        deviceSearch.setHint(tr("device_search"));
        deviceSearch.setValue(deviceFilter);
        deviceSearch.setResponder(text -> {
            deviceFilter = text;
            deviceScroll = 0;
            filterDevices();
            updateRows();
        });
        addRenderableWidget(deviceSearch);
        var pin = button(leftColumn + listWidth - 21, mainTop, 21, 19, Component.literal("★"), pairedOnly, () -> {
            pairedOnly = !pairedOnly;
            deviceScroll = 0;
            filterDevices();
            rebuild();
        });
        pin.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tr("paired_only")));
        int rowCount = Math.max(1, (mainBottom - mainTop - 21) / 24);
        for (int i = 0; i < rowCount; i++) {
            RowButton row = new RowButton(leftColumn, mainTop + 22 + i * 24, listWidth, i);
            rows.add(addRenderableWidget(row));
        }
        clampDeviceScroll();
        updateRows();
        SignalPackets.Device device = selectedDevice();
        if (device == null) return;
        int x = leftColumn + listWidth + 12;
        int w = right - x;
        int y = mainTop + 43;
        if (SignalNetwork.requiresPair(device.kind())) {
            button(x + w - 62, mainTop + 24, 62, 16, tr(device.paired() ? "unpair" : "pair"), !device.paired(),
                    () -> send(SignalPackets.Operation.PAIR, device.position(), device.paired() ? 0 : 1, ""));
            if (!device.paired()) return;
        }
        if (device.kind() == DeviceKind.DATA_RACK) {
            button(x, y, w, 19, tr("rack_open"), true, () -> {
                archive.select(device.position());
                changeTab(ScreenTab.ARCHIVE);
                send(SignalPackets.Operation.INSPECT, selected, 0, "");
            }).active = device.status() == SignalPackets.Device.ONLINE;
        } else if (device.kind().automation()) {
            button(x, y, w, 19, tr("io_console"), true, () -> {
                automation.select(device, view.devices());
                changeTab(ScreenTab.AUTOMATION);
                send(SignalPackets.Operation.INSPECT, selected, 0, "");
            }).active = device.status() == SignalPackets.Device.ONLINE;
        } else if (device.kind().furnace()) {
            button(x, y, w, 19, tr("open_console"), true, () -> {
                workshop.select(device);
                changeTab(ScreenTab.WORKSHOP);
                send(SignalPackets.Operation.INSPECT, selected, 0, "");
            }).active = device.status() == SignalPackets.Device.ONLINE;
        } else if (device.kind().display()) {
            int editorHeight = Math.max(23, mainBottom - y - 55);
            MultiLineEditBox editor = new MultiLineEditBox(font, x, y, w, editorHeight, tr("display_hint"), tr("display_hint"));
            editor.setCharacterLimit(SignalPackets.MAX_TEXT);
            editor.setValue(printDraft);
            editor.setValueListener(text -> printDraft = text);
            addRenderableWidget(editor);
            int half = (w - 4) / 2;
            boolean ready = device.status() == SignalPackets.Device.ONLINE;
            button(x, mainBottom - 39, half, 17, tr("display_text"), true,
                    () -> send(SignalPackets.Operation.DISPLAY_TEXT, device.position(), 0, printDraft)).active = ready;
            button(x + half + 4, mainBottom - 39, w - half - 4, 17, tr("display_image"), true, () -> mailbox.cast(device.position())).active = ready;
            button(x, mainBottom - 18, half, 17, tr(device.value() == 0 ? "display_on" : "display_off"), false,
                    () -> send(SignalPackets.Operation.DISPLAY_POWER, device.position(), device.value() == 0 ? 1 : 0, "")).active = ready;
            button(x + half + 4, mainBottom - 18, w - half - 4, 17, tr("display_clear"), false,
                    () -> send(SignalPackets.Operation.DISPLAY_CLEAR, device.position(), 0, "")).active = ready;

        } else if (device.kind().camera() || device.kind().turret()) {
            buildRigControls(device, x, y, w);
        } else if (device.kind().speaker()) {
            buildSpeakerControls(device, x, y, w);
        } else if (device.kind().controller()) {
            boolean online = device.status() == SignalPackets.Device.ONLINE;
            int unit = (w - 9) / 4;
            for (int i = 0; i < 4; i++) {
                int strength = i * 5;
                button(x + i * (unit + 3), y + 14, unit, 20, Component.literal(Integer.toString(strength)), device.value() == strength,
                        () -> send(SignalPackets.Operation.REDSTONE, device.position(), strength, "")).active = online;
            }
            button(x, y + 38, 24, 17, Component.literal("−"), false, () -> bumpRedstone(-1)).active = online;
            button(x + 29, y + 38, 24, 17, Component.literal("+"), false, () -> bumpRedstone(1)).active = online;
        } else if (device.kind().printer()) {
            int editorHeight = Math.max(24, mainBottom - y - 36);
            MultiLineEditBox editor = new MultiLineEditBox(font, x, y, w, editorHeight, tr("print_hint"), tr("print_hint"));
            editor.setCharacterLimit(SignalPackets.MAX_TEXT);
            editor.setValue(printDraft);
            editor.setValueListener(text -> printDraft = text);
            addRenderableWidget(editor);
            int half = (w - 4) / 2;
            boolean ready = device.status() == SignalPackets.Device.ONLINE;
            button(x, mainBottom - 20, half, 20, tr("print_note"), true, () -> print(device, false)).active = ready;
            button(x + half + 4, mainBottom - 20, w - half - 4, 20, tr("print_book"), true, () -> print(device, true)).active = ready;
        }
    }


    private void buildRigControls(SignalPackets.Device device, int x, int y, int w) {
        boolean online = device.status() == SignalPackets.Device.ONLINE;
        boolean automatic = flag(device.flags(), CameraRig.AUTOMATIC);
        long pos = device.position();
        if (device.kind().turret()) {
            int half = (w - 4) / 2;
            button(x, y, half, 17, tr(automatic ? "turret_manual" : "turret_auto"), false,
                    () -> send(SignalPackets.Operation.TURRET_MODE, pos, automatic ? 0 : 1, "")).active = online;
            button(x + half + 4, y, w - half - 4, 17, tr("turret_fire"), true,
                    () -> send(SignalPackets.Operation.TURRET_FIRE, pos, 0, "")).active = online && !automatic;
            if (!automatic) aimButtons(pos, x, y + 20, Math.min(25, (w - 9) / 4), online);
            powerButtons(pos, x, y + 42, online);
            button(x + w - 62, y + 42, 62, 18, tr("turret_targets"), false, () -> {
                targetsDraft = selectedDevice().targets();
                changeTab(ScreenTab.TARGETS);
            }).active = online;
            y += 64;
        }
        if (flag(device.flags(), CameraRig.VIDEO)) {
            int width = w - 58;
            button(x, y, width, 18, tr("watch"), true, () -> startCamera(device)).active =
                    online || device.status() == SignalPackets.Device.SLEEPING;
            button(x + width + 4, y, 54, 18, tr(flag(device.flags(), CameraRig.LIGHT) ? "aux_off" : "aux_on"), false,
                    () -> send(SignalPackets.Operation.AUX_LIGHT, pos, flag(device.flags(), CameraRig.LIGHT) ? 0 : 1, "")).active = online;
        }
    }

    private void buildTargetsEditor() {
        int workWidth = panelWidth - 24;
        var editor = new MultiLineEditBox(font, leftColumn, mainTop + 40, workWidth, Math.max(22, mainBottom - mainTop - 75),
                tr("turret_targets_example"), tr("turret_targets"));
        editor.setCharacterLimit(TurretTargets.MAX_TEXT);
        editor.setValue(targetsDraft);
        editor.setValueListener(value -> targetsDraft = value);
        addRenderableWidget(editor);
        button(leftColumn, mainBottom - 19, 58, 18, tr("save"), true, () -> {
            var device = selectedDevice();
            if (device != null) send(SignalPackets.Operation.TURRET_TARGETS, device.position(), 0, targetsDraft);
            changeTab(ScreenTab.DEVICES);
        });
        button(leftColumn + 62, mainBottom - 19, 82, 18, tr("turret_targets_default"), false, () -> editor.setValue(""));
        button(left + panelWidth - 70, mainBottom - 19, 58, 18, tr("back"), false, () -> changeTab(ScreenTab.DEVICES));
    }

    private void buildSpeakerControls(SignalPackets.Device device, int x, int y, int width) {
        long pos = device.position();
        boolean online = device.status() == SignalPackets.Device.ONLINE;
        int half = (width - 4) / 2;
        button(x, y, half, 18, tr("speaker_chime"), false,
                () -> send(SignalPackets.Operation.SPEAKER_CONTROL, pos, SpeakerState.CHIME, "")).active = online;
        button(x + half + 4, y, width - half - 4, 18, tr("speaker_alarm"), true,
                () -> send(SignalPackets.Operation.SPEAKER_CONTROL, pos, SpeakerState.ALARM, "")).active = online;
        button(x, y + 22, half, 18, tr("speaker_play_voice"), false,
                () -> send(SignalPackets.Operation.SPEAKER_CONTROL, pos, SpeakerState.VOICE, "")).active = online;
        button(x + half + 4, y + 22, width - half - 4, 18, tr("speaker_stop"), false,
                () -> send(SignalPackets.Operation.SPEAKER_CONTROL, pos, SpeakerState.STOP, "")).active = online;
        button(x, y + 44, width, 18, tr("speaker_record"), false, () -> recordForSpeaker(pos)).active = online;
    }

    private void recordForSpeaker(long pos) {
        if (recordingSpeaker) return;
        recordingSpeaker = true;
        uiNotice("speaker_recording");
        ClientMedia.record().whenComplete((voice, error) -> minecraft.execute(() -> {
            recordingSpeaker = false;
            if (minecraft.screen != this || minecraft.getConnection() == null) return;
            if (error != null || !SpeakerState.validVoice(voice)) uiNotice("mail_bad_media");
            else PacketDistributor.sendToServer(new MailPackets.Request(session, MailPackets.Action.SPEAKER_VOICE, MailPackets.EVERYONE,
                    pos, MailPackets.Kind.VOICE, "", voice));
        }));
    }

    private void aimButtons(long position, int x, int y, int width, boolean enabled) {
        String[] keys = {"pan_left", "pan_right", "tilt_up", "tilt_down"};
        String[] symbols = {"←", "→", "↑", "↓"};
        int[] changes = {-15, 15, -7, 7};
        for (int i = 0; i < keys.length; i++) {
            int value = changes[i];
            var action = i < 2 ? SignalPackets.Operation.AIM_YAW : SignalPackets.Operation.AIM_PITCH;
            Button control = button(x + i * (width + 3), y, width, 18, Component.literal(symbols[i]), false,
                    () -> send(action, position, value, ""));
            control.active = enabled;
            control.setTooltip(Tooltip.create(tr(keys[i])));
        }
    }

    private void powerButtons(long pos, int x, int y, boolean enabled) {
        Button less = button(x, y, 18, 18, Component.literal("−"), false,
                () -> send(SignalPackets.Operation.TURRET_POWER, pos, -1, ""));
        Button more = button(x + 21, y, 18, 18, Component.literal("+"), false,
                () -> send(SignalPackets.Operation.TURRET_POWER, pos, 1, ""));
        less.active = more.active = enabled;
        less.setTooltip(Tooltip.create(tr("turret_power_down")));
        more.setTooltip(Tooltip.create(tr("turret_power_up")));
    }

    private static boolean flag(int flags, int option) { return (flags & option) != 0; }

    private void buildCameraControls() {
        int y = top + panelHeight - 45;
        int x = leftColumn;
        boolean auto = flag(cameraFlags, CameraRig.AUTOMATIC);
        if (flag(cameraFlags, CameraRig.MOTORIZED) && !auto) aimButtons(watching, x, y, 22, true);
        button(x + 103, y, 57, 19, tr(flag(cameraFlags, CameraRig.LIGHT) ? "aux_off" : "aux_on"), false,
                () -> send(SignalPackets.Operation.AUX_LIGHT, watching, flag(cameraFlags, CameraRig.LIGHT) ? 0 : 1, ""));
        if (flag(cameraFlags, CameraRig.TURRET) && !auto) {
            button(x + 164, y, Math.min(47, panelWidth - 264), 19, tr("turret_fire"), false, () -> send(SignalPackets.Operation.TURRET_FIRE, watching, 0, ""));
        }
        boolean turret = flag(cameraFlags, CameraRig.TURRET);
        if (turret) powerButtons(watching, x, y - 22, true);
        button(left + panelWidth - 149, y - 22, 61, 18, Component.literal("⛶  [F]"), false, () -> fullFrame = true);
        button(left + panelWidth - 84, y - 22, 72, 18, tr("camera_photo"), false, () -> {
            if (camera == null || !camera.rendered()) uiNotice("loading_camera");
            else camera.photograph(message -> minecraft.execute(() -> {
                if (minecraft.player != null) minecraft.player.displayClientMessage(message, false);
                notice = message;
                noticeExpires = time + 95;
            }));
        });
        button(left + panelWidth - 84, y, 72, 19, tr("stop_watch"), true, () -> stopCamera(true));
    }

    private void filterDevices() {
        String query = deviceFilter.strip().toLowerCase(java.util.Locale.ROOT);
        if (query.isBlank() && !pairedOnly) {
            matches = view.devices();
            return;
        }
        matches = view.devices().stream().filter(d -> !pairedOnly || d.paired() && SignalNetwork.requiresPair(d.kind()))
                .filter(d -> query.isBlank() || (name(d) + " " + Component.translatable(d.kind().translationKey()).getString()
                        + " " + d.kind().id + " " + BlockPos.of(d.position()).toShortString()).toLowerCase(java.util.Locale.ROOT).contains(query)).toList();
    }

    private void updateRows() { for (RowButton row : rows) row.update(); }

    private void clampDeviceScroll() { deviceScroll = Mth.clamp(deviceScroll, 0, Math.max(0, matches.size() - rows.size())); }

    private SignalPackets.Device selectedDevice() {
        if (selected == NONE) return null;
        for (SignalPackets.Device device : view.devices()) if (device.position() == selected) return device;
        return null;
    }

    boolean connected() { return view.link() == SignalPackets.View.CONNECTED; }

    void addMailboxField(EditBox field) { addRenderableWidget(field); }

    void uiNotice(String key) {
        notice = tr(key);
        noticeExpires = time + 100;
    }

    private void changeTab(ScreenTab next) {
        if (tab != next) notice = null;
        if (tab != next && (tab == ScreenTab.FLEET || next == ScreenTab.FLEET)) {
            send(SignalPackets.Operation.FLEET, NONE, next == ScreenTab.FLEET ? 1 : 0, "");
        }
        tab = next;
        rebuild();
    }

    private void startCamera(SignalPackets.Device device) {
        watching = device.position();
        cameraName = name(device);
        cameraFlags = device.flags();
        camera = new CameraRenderer(watching);
        tab = ScreenTab.CAMERA;
        rebuild();
        send(SignalPackets.Operation.WATCH, watching, 0, "");
    }

    private void stopCamera(boolean informServer) {
        if (informServer) send(SignalPackets.Operation.STOP_WATCH, watching, 0, "");
        if (camera != null) camera.close();
        camera = null;
        fullFrame = false;
        watching = NONE;
        tab = ScreenTab.DEVICES;
        rebuild();
    }

    private void bumpRedstone(int amount) {
        SignalPackets.Device current = selectedDevice();
        if (current != null) send(SignalPackets.Operation.REDSTONE, current.position(), Mth.clamp(current.value() + amount, 0, 15), "");
    }

    private void print(SignalPackets.Device device, boolean book) {
        send(book ? SignalPackets.Operation.PRINT_BOOK : SignalPackets.Operation.PRINT_NOTE, device.position(), 0, printDraft);
    }

    private void sendMessage() {
        if (view.link() != SignalPackets.View.CONNECTED || messageDraft.isBlank()) return;
        send(SignalPackets.Operation.MESSAGE, NONE, 0, messageDraft);
        messageBox.setValue("");
        chatScroll = 0;
    }

    void backToDevices() {
        send(SignalPackets.Operation.INSPECT, NONE, 0, "");
        changeTab(ScreenTab.DEVICES);
    }

    void send(SignalPackets.Operation operation, long target, int value, String text) {
        if (minecraft != null && minecraft.getConnection() != null) {
            if (operation != SignalPackets.Operation.KEEPALIVE) {
                sentAt = time;
                commandSerial++;
            }
            PacketDistributor.sendToServer(new SignalPackets.Command(session, commandSerial, operation, target, value, text));
        }
    }

    @Override
    public void tick() {
        if (camera != null) camera.tick();
        if (acknowledged < commandSerial && time - sentAt > 45) {
            uiNotice("command_timeout");
            acknowledged = commandSerial;
        }
        if (++time % 35 == 0) send(SignalPackets.Operation.KEEPALIVE, NONE, 0, "");
    }

    @Override
    public void removed() {
        if (camera != null) camera.close();
        if (!closingFromServer) send(SignalPackets.Operation.CLOSE, NONE, 0, "");
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) { }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (tab == ScreenTab.MAIL && mailbox.scroll(y, vertical)) return true;
        if (tab == ScreenTab.CHAT && y >= mainTop && y < mainBottom - 24) {
            chatScroll = Mth.clamp(chatScroll + (int) Math.signum(vertical) * 3, 0, Math.max(0, chatLines.size() - visibleChatLines()));
            return true;
        }
        if (tab == ScreenTab.DEVICES && x >= leftColumn && x < leftColumn + listWidth && y >= mainTop) {
            deviceScroll -= (int) Math.signum(vertical);
            clampDeviceScroll();
            updateRows();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (fullFrame && camera != null) {
            fullFrame = false;
            return true;
        }
        if (tab == ScreenTab.MAIL && mailbox.click(x, y, button, hasShiftDown())) return true;
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> files) {
        if (tab == ScreenTab.SCRIPT && files.size() == 1) scripts.importFile(files.getFirst());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (deviceSearch != null && deviceSearch.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER && !matches.isEmpty()) { selectRow(0); return true; }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE && !deviceFilter.isEmpty()) { deviceSearch.setValue(""); return true; }
        }
        if (messageBox != null && messageBox.isFocused() && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            sendMessage();
            return true;
        }
        if (tab == ScreenTab.MAIL && keyCode == GLFW.GLFW_KEY_ESCAPE && mailbox.leavePreview()) return true;
        if (tab == ScreenTab.SCRIPT) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { backToFleet(); return true; }
            if (keyCode == GLFW.GLFW_KEY_F5) { scripts.request(ScriptPackets.Verb.RUN); return true; }
            if (hasControlDown() && keyCode == GLFW.GLFW_KEY_S) {
                if (hasShiftDown()) scripts.exportFile();
                else scripts.request(ScriptPackets.Verb.SAVE);
                return true;
            }
            if (hasControlDown() && keyCode == GLFW.GLFW_KEY_Z && scripts.undoImport()) return true;
        }
        if ((tab == ScreenTab.WORKSHOP || tab == ScreenTab.AUTOMATION || tab == ScreenTab.ARCHIVE) && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            backToDevices();
            return true;
        }
        if (tab == ScreenTab.TARGETS && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            changeTab(ScreenTab.DEVICES);
            return true;
        }
        if (tab == ScreenTab.CAMERA && (keyCode == GLFW.GLFW_KEY_F || fullFrame && keyCode == GLFW.GLFW_KEY_ESCAPE)) {
            fullFrame = !fullFrame;
            return true;
        }
        if (tab == ScreenTab.CAMERA && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            stopCamera(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        if (fullFrame && camera != null) {
            gui.fill(0, 0, width, height, 0xFF000000);
            int w = Math.min(width, height * 16 / 9);
            int h = w * 9 / 16;
            if (!camera.draw(gui, (width - w) / 2, (height - h) / 2, w, h))
                cameraProgress(gui, (width - w) / 2, (height - h) / 2, w, h);
            return;
        }
        gui.fillGradient(0, 0, width, height, 0xA7051013, 0xD0091013);
        int right = left + panelWidth;
        gui.fill(left + 3, top + 4, right + 3, top + panelHeight + 4, 0x90000000);
        gui.fill(left, top, right, top + panelHeight, PANEL);
        gui.renderOutline(left, top, panelWidth, panelHeight, RIM);
        gui.fill(left + 1, top + 1, right - 1, top + 3, 0xFF579B90);
        gui.fill(leftColumn, top + 13, leftColumn + 5, top + 18, MINT);
        gui.drawString(font, title, leftColumn + 11, top + 12, FOREGROUND, false);
        gui.drawString(font, tr(view.link() == SignalPackets.View.CONNECTED ? "linked" : view.link() == SignalPackets.View.UPDATING
                ? "routing" : view.link() == SignalPackets.View.NO_POWER ? "no_power" : "not_linked"), leftColumn + 11, top + 23, MUTED, false);
        if (handset) {
            battery(gui, right - 46, top + 14);
            int bars = (view.signal() + 24) / 25;
            for (int i = 0; i < 4; i++) gui.fill(right - 69 + i * 4, top + 22 - (i * 2 + 3),
                    right - 66 + i * 4, top + 22, i < bars ? MINT : RIM);
        }
        switch (tab) {
            case CHAT -> renderChat(gui);
            case DEVICES -> renderDevices(gui);
            case MAIL -> mailbox.render(gui, font);
            case FLEET -> fleet.render(gui, font);
            case SCRIPT -> scripts.render(gui, font);
            case AUTOMATION -> automation.render(gui, font);
            case ARCHIVE -> archive.render(gui, font);
            case CAMERA -> renderCamera(gui);
            case WORKSHOP -> workshop.render(gui, font);
            case TARGETS -> {
                gui.drawString(font, tr("turret_targets"), leftColumn, mainTop, FOREGROUND, false);
                gui.drawWordWrap(font, tr("turret_targets_help"), leftColumn, mainTop + 14, panelWidth - 24, MUTED);
            }
        }
        gui.fill(leftColumn, top + panelHeight - 21, right - 12, top + panelHeight - 20, RIM);
        if (notice != null && time < noticeExpires) {
            gui.drawString(font, fit(notice.getString(), panelWidth - 27), leftColumn, top + panelHeight - 15, ORANGE, false);
        } else if (handset && view.tower() != NONE) {
            gui.drawString(font, tr("station_signal", view.signal(), BlockPos.of(view.tower()).toShortString()), leftColumn, top + panelHeight - 15, MUTED, false);
        }
        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void battery(GuiGraphics gui, int x, int y) {
        gui.renderOutline(x, y, 19, 8, MUTED);
        gui.fill(x + 18, y + 2, x + 21, y + 6, MUTED);
        gui.fill(x + 2, y + 2, x + 2 + Math.round(view.battery() * 15 / 100F), y + 6, view.battery() < 20 ? ORANGE : MINT);
        String percent = view.battery() + "%";
        gui.drawString(font, percent, x + 35 - font.width(percent), y + 11, MUTED, false);
    }

    private int visibleChatLines() { return Math.max(1, (mainBottom - mainTop - 32) / 10); }

    private void renderChat(GuiGraphics gui) {
        int right = left + panelWidth - 12;
        gui.fill(leftColumn, mainTop, right, mainBottom - 25, INSET);
        gui.renderOutline(leftColumn, mainTop, right - leftColumn, mainBottom - mainTop - 25, RIM);
        int shown = visibleChatLines();
        int end = Math.max(0, chatLines.size() - chatScroll);
        int first = Math.max(0, end - shown);
        if (chatLines.isEmpty()) {
            Component empty = tr(view.link() == SignalPackets.View.CONNECTED ? "chat_empty" : handset ? "phone_no_link" : "computer_no_link");
            gui.drawWordWrap(font, empty, leftColumn + 9, mainTop + 9, panelWidth - 48, MUTED);
        }
        for (int line = first; line < end; line++) {
            gui.drawString(font, chatLines.get(line), leftColumn + 8, mainTop + 6 + (line - first) * 10, FOREGROUND, false);
        }
        scrollIndicator(gui, right - 5, mainTop + 4, mainBottom - 29, chatLines.size(), shown, Math.max(0, chatLines.size() - shown - chatScroll));
    }

    private void renderDevices(GuiGraphics gui) {
        int x = leftColumn + listWidth + 12;
        int w = left + panelWidth - 12 - x;
        gui.fill(x - 4, mainTop, x - 3, mainBottom, RIM);
        scrollIndicator(gui, x - 7, mainTop + 22, mainBottom, matches.size(), rows.size(), deviceScroll);
        if (matches.isEmpty()) {
            gui.drawWordWrap(font, tr(!connected() ? "no_link" : view.devices().isEmpty() ? "no_devices" : "device_no_match"),
                    leftColumn + 3, mainTop + 30, listWidth - 8, MUTED);
        }
        SignalPackets.Device device = selectedDevice();
        if (device == null) {
            gui.drawWordWrap(font, tr("select_device"), x, mainTop + 7, w, MUTED);
            return;
        }
        gui.drawString(font, fit(name(device), w), x, mainTop + 4, FOREGROUND, false);
        gui.drawString(font, BlockPos.of(device.position()).toShortString(), x, mainTop + 16, MUTED, false);
        int statusWidth = SignalNetwork.requiresPair(device.kind()) ? w - 66 : w;
        gui.drawString(font, fit(status(device).getString(), statusWidth), x, mainTop + 29, statusColor(device), false);
        if (SignalNetwork.requiresPair(device.kind()) && !device.paired()) {
            gui.drawWordWrap(font, tr("pair_required"), x, mainTop + 48, w, MUTED);
        }
        if (device.kind().controller() && device.paired()) gui.drawString(font, tr("strength", device.value()), x, mainTop + 43, MINT, false);
        if (device.kind().speaker() && device.paired() && device.value() != SpeakerState.STOP) {
            gui.drawString(font, tr("speaker_playing"), x, mainTop + 113, MINT, false);
        }
        if (device.kind().turret() && device.paired()) {
            String power = tr("turret_power", device.power()).getString();
            if (font.width(power) > w - 110) power = device.power() + "%";
            gui.drawString(font, power, x + 44, mainTop + 90, MINT, false);
            gui.drawString(font, fit(tr("turret_readout", device.yaw(), -device.pitch(), device.value()).getString(), w),
                    x, mainBottom - 13, MUTED, false);
        }
    }

    private void renderCamera(GuiGraphics gui) {
        int availableW = panelWidth - 24;
        boolean turret = flag(cameraFlags, CameraRig.TURRET);
        int maxH = panelHeight - 111;
        int w = Math.min(availableW, maxH * 16 / 9);
        int h = w * 9 / 16;
        int x = left + (panelWidth - w) / 2;
        int y = top + 40 + (maxH - h) / 2;
        gui.fill(x - 3, y - 3, x + w + 3, y + h + 3, RIM);
        gui.fill(x, y, x + w, y + h, INSET);
        boolean live = camera != null && camera.draw(gui, x, y, w, h);
        if (live) {
            gui.fill(x + 5, y + 5, x + w - 5, y + 20, 0xB4132629);
            gui.fill(x + 10, y + 10, x + 14, y + 14, MINT);
            var scene = camera.scene();
            if (turret) gui.drawString(font, tr("turret_power", scene.power()), leftColumn + 45, top + panelHeight - 62, MINT, false);
            String liveStatus = tr("video_link", NativeCameraFeed.fps(scene.signal()), scene.delay() * 50).getString();
            gui.drawString(font, fit(cameraName, w - font.width(liveStatus) - 32), x + 19, y + 8, FOREGROUND, false);
            gui.drawString(font, liveStatus, x + w - font.width(liveStatus) - 9, y + 8, MUTED, false);
        } else {
            cameraProgress(gui, x, y, w, h);
        }
    }

    private void cameraProgress(GuiGraphics gui, int x, int y, int w, int h) {
        int midX = x + w / 2, midY = y + h / 2;
        gui.drawCenteredString(font, tr("loading_camera"), midX, midY - 12, MUTED);
        if (camera == null || camera.totalChunks() == 0) return;
        int goal = Math.min(25, camera.totalChunks());
        int span = Math.min(140, w * 2 / 3), start = midX - span / 2;
        gui.fill(start, midY + 4, start + span, midY + 7, RIM);
        gui.fill(start, midY + 4, start + span * Math.min(camera.loadedChunks(), goal) / goal, midY + 7, MINT);
    }

    static void scrollIndicator(GuiGraphics gui, int x, int y, int bottom, int total, int shown, int first) {
        if (total <= shown || shown < 1) return;
        int span = bottom - y;
        int thumb = Math.max(7, span * shown / total);
        int position = Mth.clamp(first, 0, total - shown) * (span - thumb) / (total - shown);
        gui.fill(x, y, x + 2, bottom, RIM);
        gui.fill(x, y + position, x + 2, y + position + thumb, MUTED);
    }

    private String fit(String text, int w) {
        return font.width(text) <= w ? text : font.plainSubstrByWidth(text, Math.max(1, w - 8)) + "…";
    }

    private static String name(SignalPackets.Device device) {
        return device.label().isEmpty() ? Component.translatable(device.kind().translationKey()).getString() : device.label();
    }

    private static Component status(SignalPackets.Device device) {
        return tr(switch (device.status()) {
            case SignalPackets.Device.ONLINE -> "online";
            case SignalPackets.Device.SLEEPING -> "sleeping";
            case SignalPackets.Device.BUSY -> "printer_busy";
            default -> "device_offline";
        });
    }

    private static int statusColor(SignalPackets.Device device) {
        return device.status() == SignalPackets.Device.ONLINE ? MINT : device.status() == SignalPackets.Device.OFFLINE ? MUTED : ORANGE;
    }

    Button button(int x, int y, int w, int h, Component caption, boolean selected, Runnable action) {
        return addRenderableWidget(new PanelButton(x, y, w, h, caption, selected, ignored -> action.run()));
    }

    private enum ScreenTab { CHAT, DEVICES, MAIL, CAMERA, TARGETS, WORKSHOP, FLEET, SCRIPT, AUTOMATION, ARCHIVE }

    private class PanelButton extends Button {
        private final boolean filled;

        PanelButton(int x, int y, int w, int h, Component label, boolean filled, OnPress onPress) {
            super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
            this.filled = filled;
        }

        @Override
        protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            boolean focused = isHoveredOrFocused();
            int base = !active ? INSET : filled ? focused ? 0xFF3A7166 : 0xFF285347 : focused ? 0xFF344C52 : 0xFF23353A;
            int x = getX(), y = getY();
            gui.fill(x, y, x + getWidth(), y + getHeight(), base);
            gui.renderOutline(x, y, getWidth(), getHeight(), focused && active ? MINT : RIM);
            int color = active ? FOREGROUND : MUTED;
            if (focused && font.width(getMessage()) > getWidth() - 5) {
                renderScrollingString(gui, font, getMessage(), x + 3, y, x + getWidth() - 3, y + getHeight(), color);
            } else {
                gui.drawCenteredString(font, fit(getMessage().getString(), getWidth() - 5), x + getWidth() / 2,
                        y + (getHeight() - 8) / 2, color);
            }
        }
    }

    private final class RowButton extends PanelButton {
        private final int index;

        RowButton(int x, int y, int w, int index) {
            super(x, y, w, 21, Component.empty(), false, ignored -> selectRow(index));
            this.index = index;
        }

        private SignalPackets.Device device() {
            int at = index + deviceScroll;
            return at < matches.size() ? matches.get(at) : null;
        }

        private void update() {
            SignalPackets.Device device = device();
            visible = device != null;
            active = visible;
            if (device != null) setMessage(Component.literal(name(device)));
        }

        @Override
        protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
            SignalPackets.Device device = device();
            if (device == null) return;
            int x = getX(), y = getY();
            boolean chosen = device.position() == selected;
            gui.fill(x, y, x + getWidth(), y + getHeight(), chosen ? 0xFF285347 : isHoveredOrFocused() ? 0xFF31464C : INSET);
            gui.renderOutline(x, y, getWidth(), getHeight(), chosen ? MINT : RIM);
            gui.fill(x + 6, y + 8, x + 10, y + 12, statusColor(device));
            boolean pinned = device.paired() && SignalNetwork.requiresPair(device.kind());
            int span = getWidth() - (pinned ? 31 : 18);
            if (isHoveredOrFocused() && font.width(getMessage()) > span) {
                renderScrollingString(gui, font, getMessage(), x + 15, y, x + 15 + span, y + getHeight(), FOREGROUND);
            } else gui.drawString(font, fit(name(device), span), x + 15, y + 7, FOREGROUND, false);
            if (pinned) gui.drawString(font, "★", x + getWidth() - 13, y + 6, MINT, false);
        }
    }

    private void selectRow(int index) {
        int at = index + deviceScroll;
        if (at < matches.size()) {
            selected = matches.get(at).position();
            rebuild();
        }
    }
}
