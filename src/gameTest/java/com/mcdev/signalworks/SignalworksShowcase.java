package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalworksVisualQa.press;
import static com.mcdev.signalworks.SignalworksVisualQa.selectDevice;

import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class SignalworksShowcase {
    private static final String SAVE = "Signalworks Showcase 0.3.0";
    private static boolean reopening;
    private static volatile boolean checked;
    private static volatile RuntimeException failure;
    private static int stage;
    private static int ticks;
    private static int next;
    private static float yaw;
    private static float pitch;
    private static int tiltCheck;
    private static Vec3 start;
    private static Vec3 lens;
    private static boolean previousHideGui;
    private static final AtomicInteger audioStarts = new AtomicInteger();
    private static long photoStart;

    @SubscribeEvent
    public static void audio(PlayStreamingSourceEvent event) {
        if (event.getSound().getLocation().equals(Signalworks.id("speaker_audio"))) audioStarts.incrementAndGet();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("signalworks.showcase") || stage == 30 || ++ticks < next) return;
        if (ticks > 2100) throw new IllegalStateException("Showcase timed out at stage " + stage);
        if (failure != null) throw failure;
        Minecraft game = Minecraft.getInstance();
        switch (stage) {
            case 0 -> {
                if (!game.isGameLoadFinished() || game.getOverlay() != null) return;
                game.options.pauseOnLostFocus = false;
                game.getTutorial().setStep(TutorialSteps.NONE);
                reopening = Files.isRegularFile(game.gameDirectory.toPath().resolve("saves").resolve(SAVE).resolve("level.dat"));
                var worlds = game.createWorldOpenFlows();
                if (reopening) worlds.openWorld(SAVE, () -> game.setScreen(new TitleScreen()));
                else worlds.createFreshLevel(SAVE, new LevelSettings("信号工坊 · 通信与自动化展示", GameType.CREATIVE,
                        false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(15003L, false, false), registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), game.screen);
                advance(1);
            }
            case 1 -> {
                if (game.player == null || game.getSingleplayerServer() == null || game.screen != null) return;
                var server = game.getSingleplayerServer();
                var player = game.player.getUUID();
                server.execute(() -> {
                    try {
                        if (reopening) SignalworksShowcaseWorld.ensureSpeaker(server.overworld());
                        else SignalworksShowcaseWorld.build(server.getPlayerList().getPlayer(player));
                    } catch (RuntimeException error) { failure = error; }
                });
                advance(150);
            }
            case 2 -> {
                var server = game.getSingleplayerServer();
                server.execute(() -> SignalworksShowcaseWorld.refreshRadio(server.overworld()));
                advance(22);
            }
            case 3 -> {
                var server = game.getSingleplayerServer();
                server.execute(() -> {
                    try {
                        SignalworksShowcaseWorld.verify(server.overworld());
                        checked = true;
                    } catch (RuntimeException error) { failure = error; }
                });
                advance(15);
            }
            case 4 -> {
                if (!checked) return;
                String screenshot = reopening ? "02-reopened.png" : "01-showcase.png";
                Screenshot.grab(game.gameDirectory, screenshot, game.getMainRenderTarget(),
                        message -> Signalworks.LOGGER.info(message.getString()));
                Signalworks.LOGGER.info("Signalworks showcase {}: power, fiber, radio, camera light, LCD and turret verified",
                        reopening ? "reopened" : "created");
                advance(15);
            }
            case 5 -> {
                if (!reopening) { stop(game); return; }
                if (start == null) {
                    start = game.player.position();
                    movePlayer(game, start.add(0, 0, -104));
                    next = ticks + 26;
                    return;
                }
                game.gameMode.useItem(game.player, InteractionHand.MAIN_HAND);
                advance(14);
            }
            case 6 -> {
                if (!(game.screen instanceof TerminalScreen screen) || !screen.connected()) return;
                press(screen, SignalClient.tr("devices"));
                selectDevice(screen, "云台机位 / PTZ");
                press(screen, SignalClient.tr("watch"));
                advance(32);
            }
            case 7 -> {
                var scene = cameraScene(game);
                if (scene == null || renderedTerrain(game) < 3) return;
                yaw = scene.yaw();
                pitch = scene.pitch();
                lens = scene.eye();
                Screenshot.grab(game.gameDirectory, "03-ptz-monitor.png", game.getMainRenderTarget(), message -> Signalworks.LOGGER.info(message.getString()));
                photoStart = System.currentTimeMillis();
                press(game.screen, SignalClient.tr("camera_photo"));
                press(game.screen, Component.literal("→"));
                advance(20);
            }
            case 8 -> {
                var scene = cameraScene(game);
                if (scene == null || Math.abs(net.minecraft.util.Mth.wrapDegrees(scene.yaw() - yaw) - 15) > .01F) return;
                if (tiltCheck == 0) {
                    press(game.screen, Component.literal("↓"));
                    tiltCheck = 1;
                    next = ticks + 14;
                    return;
                }
                if (tiltCheck == 1) {
                    if (Math.abs(scene.pitch() - pitch - 7) > .01F) return;
                    Screenshot.grab(game.gameDirectory, "09-ptz-tilted.png", game.getMainRenderTarget(),
                            message -> Signalworks.LOGGER.info(message.getString()));
                    press(game.screen, Component.literal("↑"));
                    tiltCheck = 2;
                    next = ticks + 14;
                    return;
                }
                if (Math.abs(scene.pitch() - pitch) > .01F) return;
                press(game.screen, Component.literal("←"));
                advance(14);
            }
            case 9 -> {
                var scene = cameraScene(game);
                if (scene == null || Math.abs(net.minecraft.util.Mth.wrapDegrees(scene.yaw() - yaw)) > .01F) return;
                var screen = (TerminalScreen) game.screen;
                press(screen, SignalClient.tr("stop_watch"));
                selectDevice(screen, "试验炮台 / Range");
                press(screen, SignalClient.tr("watch"));
                advance(32);
            }
            case 10 -> {
                var scene = cameraScene(game);
                if (scene == null) return;
                if (scene.power() != CameraRig.MAX_POWER) throw new IllegalStateException("Legacy showcase turret must default to full power");
                press(game.screen, Component.literal("−"));
                advance(15);
            }
            case 11 -> {
                var scene = cameraScene(game);
                if (scene == null || scene.power() != CameraRig.MAX_POWER - CameraRig.POWER_STEP) return;
                Screenshot.grab(game.gameDirectory, "04-turret-monitor.png", game.getMainRenderTarget(), message -> Signalworks.LOGGER.info(message.getString()));
                press(game.screen, SignalClient.tr("turret_fire"));
                advance(15);
            }
            case 12 -> {
                press(game.screen, Component.literal("+"));
                advance(15);
            }
            case 13 -> {
                var scene = cameraScene(game);
                if (scene == null || scene.power() != CameraRig.MAX_POWER) return;
                game.screen.onClose();
                movePlayer(game, start);
                var server = game.getSingleplayerServer();
                checked = false;
                server.execute(() -> {
                    try {
                        SignalworksShowcaseWorld.verifyAndRestoreAmmo(server.overworld());
                        checked = true;
                    } catch (RuntimeException error) { failure = error; }
                });
                advance(8);
            }
            case 14 -> {
                if (!checked) return;
                Signalworks.LOGGER.info("Signalworks showcase controls verified: distant PTZ terrain, remote power adjustment and live turret fire");
                movePlayer(game, lens.add(Vec3.directionFromRotation(0, yaw).scale(2.1)).add(0, -2.8, 0));
                advance(24);
            }
            case 15 -> {
                game.player.lookAt(EntityAnchorArgument.Anchor.EYES, lens);
                previousHideGui = game.options.hideGui;
                game.options.hideGui = true;
                advance(8);
            }
            case 16 -> {
                Screenshot.grab(game.gameDirectory, "06-ptz-texture.png", game.getMainRenderTarget(),
                        message -> Signalworks.LOGGER.info(message.getString()));
                game.options.hideGui = previousHideGui;
                movePlayer(game, start, 0, 11);
                advance(10);
            }
            case 17 -> {
                if (!photoExists(game)) return;
                game.gameMode.useItem(game.player, InteractionHand.MAIN_HAND);
                advance(18);
            }
            case 18 -> {
                if (!(game.screen instanceof TerminalScreen screen) || !screen.connected()) return;
                press(screen, SignalClient.tr("devices"));
                selectDevice(screen, "广播播音 / PA Speaker");
                if (!selected(screen).paired()) press(screen, SignalClient.tr("pair"));
                advance(12);
            }
            case 19 -> {
                var screen = (TerminalScreen) game.screen;
                if (!selected(screen).paired()) return;
                press(screen, SignalClient.tr("speaker_alarm"));
                advance(12);
            }
            case 20 -> {
                if (audioStarts.get() < 1) return;
                var screen = (TerminalScreen) game.screen;
                Screenshot.grab(game.gameDirectory, "07-network-speaker.png", game.getMainRenderTarget(), message -> Signalworks.LOGGER.info(message.getString()));
                long speaker = selected(screen).position();
                byte[] sample = sampleVoice();
                PacketDistributor.sendToServer(new MailPackets.Request(screen.session, MailPackets.Action.SPEAKER_VOICE, MailPackets.EVERYONE,
                        speaker, MailPackets.Kind.VOICE, "", sample));
                advance(20);
            }
            case 21 -> {
                if (audioStarts.get() < 2) return;
                var screen = (TerminalScreen) game.screen;
                selectDevice(screen, "试验炮台 / Range");
                press(screen, SignalClient.tr("turret_targets"));
                var editor = screen.children().stream().filter(MultiLineEditBox.class::isInstance)
                        .map(MultiLineEditBox.class::cast).findFirst().orElseThrow();
                editor.setValue("minecraft:zombie, minecraft:skeleton");
                press(screen, SignalClient.tr("save"));
                advance(18);
            }
            case 22 -> {
                var screen = (TerminalScreen) game.screen;
                if (!selected(screen).targets().contains("minecraft:skeleton")) return;
                screen.onClose();
                if (!net.neoforged.fml.ModList.get().isLoaded("journeymap")) { done(game); return; }
                advance(20);
            }
            case 23 -> {
                if (JourneyMapStations.visibleCount() < 1) return;
                openJourneyMap();
                advance(65);
            }
            case 24 -> {
                if (game.screen == null) {
                    openJourneyMap();
                    next = ticks + 30;
                    return;
                }
                if (game.screen.getClass().getSimpleName().equals("AboutScreen")) {
                    press(game.screen, Component.translatable("jm.common.close"));
                    next = ticks + 30;
                    return;
                }
                if (!game.screen.getClass().getName().equals("journeymap.client.ui.fullscreen.Fullscreen")) return;
                Screenshot.grab(game.gameDirectory, "08-journeymap-stations.png", game.getMainRenderTarget(),
                        message -> Signalworks.LOGGER.info(message.getString()));
                advance(10);
            }
            case 25 -> done(game);
            default -> throw new IllegalStateException("Unexpected showcase stage " + stage);
        }
    }

    private static void openJourneyMap() {
        try {
            var managerType = Class.forName("journeymap.client.ui.UIManager");
            var manager = managerType.getField("INSTANCE").get(null);
            var map = managerType.getMethod("getOrOpenFullscreenMap").invoke(manager);
            var type = map.getClass();
            type.getMethod("centerOn", double.class, double.class).invoke(map, -7.0, 7.0);
            type.getMethod("zoomIn").invoke(map);
            type.getMethod("zoomIn").invoke(map);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not open the JourneyMap full-screen test view", error);
        }
    }

    private static SignalPackets.Device selected(TerminalScreen screen) {
        long pos = (long) SignalworksVisualQa.field(TerminalScreen.class, screen, "selected");
        var view = (SignalPackets.View) SignalworksVisualQa.field(TerminalScreen.class, screen, "view");
        return view.devices().stream().filter(device -> device.position() == pos).findFirst().orElseThrow();
    }

    private static byte[] sampleVoice() {
        try (var audio = SignalworksShowcase.class.getResourceAsStream("/signalworks-broadcast-test.pcmu")) {
            if (audio == null) throw new IllegalStateException("Missing showcase voice clip");
            return audio.readAllBytes();
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private static boolean photoExists(Minecraft game) {
        try (var files = Files.list(game.gameDirectory.toPath().resolve("screenshots"))) {
            return files.anyMatch(file -> file.getFileName().toString().startsWith("signalworks-camera-")
                    && file.toFile().lastModified() >= photoStart && file.toFile().length() > 0);
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void done(Minecraft game) {
        Signalworks.LOGGER.info("Signalworks showcase verified: camera photo, both audio streams, and automatic mob list{}",
                net.neoforged.fml.ModList.get().isLoaded("journeymap") ? ", including JourneyMap markers" : "");
        stop(game);
    }

    private static void movePlayer(Minecraft game, Vec3 position) {
        movePlayer(game, position, game.player.getYRot(), game.player.getXRot());
    }

    private static void movePlayer(Minecraft game, Vec3 position, float yaw, float pitch) {
        var server = game.getSingleplayerServer();
        var id = game.player.getUUID();
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(id);
            player.teleportTo(player.serverLevel(), position.x, position.y, position.z, java.util.Set.of(), yaw, pitch);
        });
    }

    private static CameraRenderer activeCamera(Minecraft game) {
        return game.screen instanceof TerminalScreen screen ? (CameraRenderer) SignalworksVisualQa.field(TerminalScreen.class, screen, "camera") : null;
    }

    private static int renderedTerrain(Minecraft game) {
        var camera = activeCamera(game);
        return camera == null ? 0 : camera.renderedSections();
    }

    private static MonitorPackets.Scene cameraScene(Minecraft game) {
        var camera = activeCamera(game);
        return camera != null && camera.rendered() ? camera.scene() : null;
    }

    private static void stop(Minecraft game) {
        stage = 30;
        game.stop();
    }

    private static void advance(int delay) {
        stage++;
        next = ticks + delay;
    }
}
