package com.mcdev.signalworks;

import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class SignalworksVisualQa {
    private static final boolean ENABLED = Boolean.getBoolean("signalworks.visualQa");
    private static final String MESSAGE = "Yard control online. 光纤链路已接通。";
    private static volatile BlockPos origin;
    private static volatile boolean outputsVerified;
    private static int ticks;
    private static int next;
    private static int stage;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED || stage == 21 || ++ticks < next) return;
        if (ticks > 2400) throw new IllegalStateException("Signalworks visual QA timed out at stage " + stage);
        Minecraft game = Minecraft.getInstance();
        switch (stage) {
            case 0 -> {
                if (!game.isGameLoadFinished() || game.getOverlay() != null) return;
                String name = "Signalworks-QA-" + System.currentTimeMillis();
                game.options.pauseOnLostFocus = false;
                game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                game.createWorldOpenFlows().createFreshLevel(name,
                        new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(27182L, false, false), registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), game.screen);
                advance(1);
            }
            case 1 -> {
                if (game.player == null || game.getSingleplayerServer() == null || game.screen != null) return;
                var server = game.getSingleplayerServer();
                var id = game.player.getUUID();
                server.execute(() -> origin = SignalworksLab.build(server.getPlayerList().getPlayer(id)));
                advance(40);
            }
            case 2 -> {
                if (origin == null) return;
                var server = game.getSingleplayerServer();
                server.execute(() -> SignalworksLab.settleSupply(server.overworld(), origin));
                game.player.setYRot(0);
                game.player.setXRot(17);
                advance(20);
            }
            case 3 -> {
                screenshot(game, "01-yard.png");
                game.gameMode.useItem(game.player, InteractionHand.MAIN_HAND);
                advance(12);
            }
            case 4 -> {
                if (!(game.screen instanceof TerminalScreen screen) || view(screen).link() != SignalPackets.View.CONNECTED) return;
                var editor = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
                editor.setValue(MESSAGE);
                press(screen, SignalClient.tr("send"));
                advance(20);
            }
            case 5 -> {
                var screen = (TerminalScreen) game.screen;
                if (view(screen).messages().stream().noneMatch(message -> message.text().equals(MESSAGE))) return;
                screenshot(game, "02-handset-messages.png");
                press(screen, SignalClient.tr("devices"));
                press(screen, Component.literal("Yard Camera"));
                press(screen, SignalClient.tr("watch"));
                advance(30);
            }
            case 6 -> {
                var screen = (TerminalScreen) game.screen;
                Object renderer = field(TerminalScreen.class, screen, "camera");
                if (!(renderer instanceof CameraRenderer nativeRenderer) || !nativeRenderer.rendered()) return;
                screenshot(game, "03-live-camera.png");
                press(screen, SignalClient.tr("stop_watch"));
                press(screen, Component.literal("Entry Lamps"));
                press(screen, Component.literal("15"));
                advance(20);
            }
            case 7 -> {
                var screen = (TerminalScreen) game.screen;
                if (view(screen).devices().stream().noneMatch(device -> device.label().equals("Entry Lamps") && device.value() == 15)) return;
                screenshot(game, "04-redstone-controller.png");
                press(screen, Component.literal("Dispatch Printer"));
                var editor = screen.children().stream().filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast).findFirst().orElseThrow();
                editor.setValue("Yard log\nLamp circuit 15");
                press(screen, SignalClient.tr("print_note"));
                advance(30);
            }
            case 8 -> {
                screenshot(game, "05-printer.png");
                game.screen.onClose();
                var server = game.getSingleplayerServer();
                var id = game.player.getUUID();
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(id);
                    var level = player.serverLevel();
                    var result = level.getCapability(Capabilities.ItemHandler.BLOCK, origin.offset(4, 0, 4), Direction.DOWN);
                    outputsVerified = result.getStackInSlot(0).is(Signalworks.NOTE.get())
                            && level.getBlockState(origin.offset(2, 0, 3)).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT);
                });
                advance(10);
            }
            case 9 -> {
                if (!outputsVerified) return;
                game.player.getInventory().selected = 1;
                BlockPos computer = origin.offset(0, 0, 4);
                game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(computer).add(0, 0, -0.5), Direction.NORTH, computer, false));
                advance(14);
            }
            case 10 -> {
                if (!(game.screen instanceof TerminalScreen screen) || view(screen).link() != SignalPackets.View.CONNECTED) return;
                if (!screen.getTitle().equals(SignalClient.tr("computer_title"))) throw new IllegalStateException("Workstation UI did not open");
                screenshot(game, "06-wired-computer.png");
                press(screen, SignalClient.tr("mail_inbox"));
                var editor = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                        .filter(box -> box.getMessage().equals(SignalClient.tr("mail_text"))).findFirst().orElseThrow();
                editor.setValue("Maintenance broadcast.");
                press(screen, SignalClient.tr("send"));
                advance(20);
            }

            case 11 -> {
                var screen = (TerminalScreen) game.screen;
                var inbox = (MailPackets.Inbox) field(MailboxPanel.class, screen.mailbox, "data");
                if (inbox == null || inbox.messages().stream().noneMatch(message -> message.text().equals("Maintenance broadcast."))) return;
                screenshot(game, "07-inbox.png");
                press(screen, SignalClient.tr("devices"));
                advance(15);
            }
            case 12 -> {
                var screen = (TerminalScreen) game.screen;
                if (view(screen).devices().stream().noneMatch(device -> device.label().equals("Notice Wall"))) return;
                selectDevice(screen, "Notice Wall");
                press(screen, SignalClient.tr("pair"));
                advance(18);
            }
            case 13 -> {
                var screen = (TerminalScreen) game.screen;
                var device = view(screen).devices().stream().filter(entry -> entry.label().equals("Notice Wall")).findFirst().orElseThrow();
                if (!device.paired()) return;
                var editor = screen.children().stream().filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast).findFirst().orElseThrow();
                editor.setValue("SIGNALWORKS\nYard terminal connected. 车间网络在线。");
                press(screen, SignalClient.tr("display_text"));
                advance(24);
            }
            case 14 -> {
                var screen = (TerminalScreen) game.screen;
                BlockPos anchor = origin.offset(2, 2, 14);
                var tile = (MachineEntity) game.level.getBlockEntity(anchor);
                if (tile == null || !tile.panel().text().contains("车间网络在线")) return;
                screenshot(game, "08-lcd-controls.png");
                var device = view(screen).devices().stream().filter(entry -> entry.label().equals("Notice Wall")).findFirst().orElseThrow();
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new MailPackets.Request(screen.session, MailPackets.Action.CAST_IMAGE,
                        MailPackets.EVERYONE, device.position(), MailPackets.Kind.IMAGE, "", compressedPicture(game)));
                advance(18);
            }
            case 15 -> {
                var tile = (MachineEntity) game.level.getBlockEntity(origin.offset(2, 2, 14));
                if (tile == null || tile.panel().images().isEmpty()) return;
                if (ClientMedia.picture(tile.panel().images().getFirst()) == null) throw new IllegalStateException("LCD image could not be decoded");
                game.screen.onClose();
                var server = game.getSingleplayerServer();
                var id = game.player.getUUID();
                server.execute(() -> {
                    var player = server.getPlayerList().getPlayer(id);
                    player.teleportTo(origin.getX() + 1.95, origin.getY() + .05, origin.getZ() + 9.5);
                });
                advance(12);
            }
            case 16 -> {
                game.player.setYRot(0);
                game.player.setXRot(-1);
                advance(8);
            }
            case 17 -> {
                screenshot(game, "09-lcd-wall.png");
                advance(18);
            }
            case 18 -> {
                Signalworks.LOGGER.info("Signalworks visual QA passed: fiber rendering, handset, wired computer, mailbox broadcast, live camera, redstone, printing and LCD projection");
                stage = 21;
                game.stop();
            }
            default -> throw new IllegalStateException("Unexpected visual QA stage " + stage);
        }
    }

    static void selectDevice(TerminalScreen screen, String name) {
        int x = (int) field(TerminalScreen.class, screen, "leftColumn") + 8;
        int y = (int) field(TerminalScreen.class, screen, "mainTop") + 8;
        for (int row = 0; row < view(screen).devices().size(); row++) {
            if (screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .anyMatch(button -> button.visible && button.getMessage().getString().equals(name))) {
                press(screen, Component.literal(name));
                return;
            }
            screen.mouseScrolled(x, y, 0, -1);
        }
        throw new IllegalStateException("Missing device " + name);
    }

    static void press(Screen screen, Component label) {
        screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.visible && button.active && button.getMessage().equals(label))
                .findFirst().orElseThrow(() -> new IllegalStateException("Missing enabled button " + label.getString())).onPress();
    }

    private static SignalPackets.View view(TerminalScreen screen) {
        return (SignalPackets.View) field(TerminalScreen.class, screen, "view");
    }

    static Object field(Class<?> type, Object instance, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static byte[] compressedPicture(Minecraft game) {
        try {
            var file = java.nio.file.Files.createTempFile(game.gameDirectory.toPath(), "qa-picture-", ".jpg");
            try {
                java.nio.file.Files.write(file, SignalworksUpgradeTests.examplePicture());
                return ClientMedia.compress(file);
            } finally {
                java.nio.file.Files.deleteIfExists(file);
            }
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void screenshot(Minecraft game, String name) {
        Screenshot.grab(game.gameDirectory, name, game.getMainRenderTarget(), message -> Signalworks.LOGGER.info(message.getString()));
    }

    private static void advance(int delay) {
        stage++;
        next = ticks + delay;
    }
}
