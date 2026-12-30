package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalClient.tr;
import static com.mcdev.signalworks.ScriptPackets.Verb;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

final class ScriptPanel {
    static final String[] EXAMPLES = {
        """
        from signalworks import robot, network

        def check():
            x, y, z = robot.position()
            print("XYZ", x, y, z)
            print("Battery", robot.battery(), "%")
            print("Signal", robot.signal(), "%")

        check()
        print("Front", robot.inspect("front"))
        print(robot.inventory())
        """,
        """
        from signalworks import robot

        for i in range(8):
            if robot.battery() < 20:
                robot.return_home()
                break
            if not robot.mine("front_up"):
                break
            if not robot.mine("front"):
                break
            if not robot.forward():
                break
            print("Step", i + 1)
        """,
        """
        from signalworks import robot

        x, y, z = robot.position()
        for i in range(5):
            if robot.count("stone") == 0:
                print("Need stone")
                break
            ok = robot.place("stone", x+i-2, y, z+2)
            print(i, ok)
        """,
        """
        from signalworks import robot, network

        while robot.battery() > 20:
            if robot.attack(8):
                print("Guard", robot.health())
            robot.wait(1)

        network.send("Returning to dock")
        robot.return_home()
        """
    };
    private final TerminalScreen screen;
    private final Map<UUID, String> drafts = new HashMap<>();
    private UUID robot;
    private String label, code = "";
    private ScriptPackets.Status status;
    private int x, y, width, bottom, editorWidth, example;
    private MultiLineEditBox editor;
    private Button pause;
    private boolean loaded;
    private String beforeImport;

    ScriptPanel(TerminalScreen screen) { this.screen = screen; }

    void open(FleetPacket.Unit unit) {
        robot = unit.id();
        label = unit.label();
        code = drafts.getOrDefault(robot, "");
        loaded = false;
        beforeImport = null;
        status = null;
        example = 0;
        request(Verb.OPEN);
    }

    void accept(ScriptPackets.Status data) {
        if (!data.robot().equals(robot)) return;
        status = data;
        if (!loaded && data.source() != null) {
            loaded = true;
            code = drafts.getOrDefault(robot, data.source().isBlank() ? EXAMPLES[0] : data.source());
            editor.setValue(code);
        }
        pause.active = data.running();
        pause.setMessage(tr(data.paused() ? "py_resume" : "py_pause"));
    }

    void importFile(Path path) {
        if (!loaded) return;
        try {
            if (!Files.isRegularFile(path) || !path.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".py")
                    || Files.size(path) > PythonCode.MAX_SOURCE * 4) throw new IOException();
            String script = Files.readString(path).replaceFirst("^\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
            if (script.length() > PythonCode.MAX_SOURCE || script.split("\n", -1).length > PythonCode.MAX_LINES) throw new IOException();
            beforeImport = code;
            example = 0;
            editor.setValue(script);
            screen.uiNotice("py_imported");
        } catch (IOException error) {
            screen.uiNotice("py_import_failed");
        }
    }

    boolean undoImport() {
        if (beforeImport == null) return false;
        editor.setValue(beforeImport);
        beforeImport = null;
        screen.uiNotice("py_restored");
        return true;
    }

    void exportFile() {
        var path = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("signalworks/scripts");
        try {
            Files.createDirectories(path);
            String name = "robot-" + robot.toString().substring(0, 8) + "-" + System.currentTimeMillis() + ".py";
            Files.writeString(path.resolve(name), code, java.nio.file.StandardOpenOption.CREATE_NEW);
            screen.uiNotice("py_exported");
        } catch (IOException error) {
            screen.uiNotice("py_export_failed");
        }
    }

    void request(Verb action) {
        boolean changes = action == Verb.RUN || action == Verb.SAVE;
        if (changes && !loaded) { screen.uiNotice("bot_unreachable"); return; }
        PacketDistributor.sendToServer(new ScriptPackets.Request(screen.session, robot, action, changes ? code : ""));
    }

    void init(Font font, int left, int top, int span, int end) {
        x = left; y = top; width = span; bottom = end;
        editorWidth = Math.max(175, span * 66 / 100);
        editor = new MultiLineEditBox(font, x, y + 20, editorWidth, end - top - 57, tr("py_loading"), Component.literal("Python 3")) {
            @Override public void setValue(String value) {
                super.setValue(value);
                setScrollAmount(0);
            }
            @Override public boolean keyPressed(int key, int scan, int modifiers) {
                if (key == GLFW.GLFW_KEY_TAB) {
                    for (int n = 0; n < 4; n++) charTyped(' ', 0);
                    return true;
                }
                return super.keyPressed(key, scan, modifiers);
            }
        };
        editor.setCharacterLimit(PythonCode.MAX_SOURCE);
        editor.setValue(code);
        editor.setValueListener(value -> { code = value; drafts.put(robot, value); });
        screen.addEditor(editor);
        int cell = (span - 15) / 6;
        screen.button(x, end - 20, cell, 19, tr("py_run"), true, () -> request(Verb.RUN));
        screen.button(x + cell + 3, end - 20, cell, 19, tr("save"), false, () -> request(Verb.SAVE));
        pause = screen.button(x + (cell + 3) * 2, end - 20, cell, 19, tr("py_pause"), false,
                () -> request(status != null && status.paused() ? Verb.RESUME : Verb.PAUSE));
        pause.active = false;
        screen.button(x + (cell + 3) * 3, end - 20, cell, 19, tr("py_stop"), false, () -> request(Verb.STOP));
        screen.button(x + (cell + 3) * 4, end - 20, cell, 19, tr("py_example"), false, () -> {
            if (!loaded) return;
            if (example == 0) original = code;
            example = (example + 1) % (EXAMPLES.length + 1);
            editor.setValue(example == 0 ? original : EXAMPLES[example % EXAMPLES.length]);
            screen.uiNotice(example == 0 ? "py_restored" : "py_example_" + (example % EXAMPLES.length));
        });
        screen.button(x + (cell + 3) * 5, end - 20, cell, 19, tr("back"), false, screen::backToFleet);
        if (status != null) accept(status);
    }

    private String original = "";

    static Component diagnostic(String error) {
        String[] parts = error.split(" · ", 2);
        if (parts.length != 2 || !parts[0].startsWith("L")) return Component.literal(error);
        String[] detail = parts[1].split(" ", 2);
        String key = "signalworks.python." + detail[0];
        if (!net.minecraft.locale.Language.getInstance().has(key)) return Component.literal(error);
        Component message = Component.translatable(key, detail.length == 2 ? detail[1] : "");
        return tr("python.line", parts[0].substring(1), message);
    }

    void render(GuiGraphics gui, Font font) {
        int cx = x + editorWidth + 10, cw = width - editorWidth - 10;
        gui.drawString(font, font.plainSubstrByWidth("Python 3   /   " + label, editorWidth), x, y + 4, 0xff75e4c7, false);
        gui.drawString(font, tr("py_console"), cx, y + 4, 0xffb5c8ca, false);
        gui.fill(cx, y + 20, x + width, bottom - 37, 0xff0f1b22);
        if (status == null) return;
        String state = status.paused() ? "bot_paused" : status.running() ? "bot_program" : "bot_idle";
        int accent = status.error().isEmpty() ? 0xff86d8c6 : 0xffffac75;
        gui.drawString(font, font.plainSubstrByWidth(tr(state).getString() + "  L" + status.line(), cw - 6), cx + 4, y + 25, accent, false);
        var lines = new ArrayList<net.minecraft.util.FormattedCharSequence>();
        if (!status.console().isEmpty()) lines.addAll(font.split(Component.literal(status.console()), cw - 8));
        if (!status.error().isEmpty()) lines.addAll(font.split(diagnostic(status.error()), cw - 8));
        int available = (bottom - y - 78) / 10;
        for (int i = Math.max(0, lines.size() - available), row = 0; i < lines.size(); i++, row++)
            gui.drawString(font, lines.get(i), cx + 4, y + 40 + row * 10, status.error().isEmpty() ? 0xffd0dedb : accent, false);
        int right = x + editorWidth - font.width("8192/8192") - 6;
        int offset = x;
        for (String hint : tr("py_keys").getString().split("    ")) {
            int length = font.width(hint);
            if (offset + length > right) break;
            gui.drawString(font, hint, offset, bottom - 32, 0xff91aba9, false);
            offset += length + 12;
        }
    }
}
