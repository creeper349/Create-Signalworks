package com.mcdev.signalworks;

import static com.mcdev.signalworks.OpticsLab.*;
import static com.mcdev.signalworks.SignalworksVisualQa.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class SignalworksCameraQa {
    private static final boolean ENABLED = Boolean.getBoolean("signalworks.cameraQa");
    private static int stage, now, next;
    private static volatile boolean built;
    private static volatile boolean unloaded;
    private static double cartX;
    private static float bearingAngle;
    private static volatile double movement;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED || stage == -1 || ++now < next) return;
        Minecraft game = Minecraft.getInstance();
        if (now % 100 == 0) Signalworks.LOGGER.info("Camera test stage {} t={} screen={}", stage, now, game.screen);
        if (now > 2200) throw new IllegalStateException("Camera test timed out at " + stage);
        switch (stage) {
            case 0 -> {
                if (!game.isGameLoadFinished() || game.getOverlay() != null) return;
                String name = "Optics-" + System.currentTimeMillis();
                game.options.pauseOnLostFocus = false;
                game.options.renderDistance().set(4);
                game.options.simulationDistance().set(5);
                game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                game.createWorldOpenFlows().createFreshLevel(name,
                        new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(208L, false, false), registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), game.screen);
                advance(2);
            }
            case 1 -> {
                if (game.player == null || game.screen != null || game.getSingleplayerServer() == null) return;
                game.options.hideGui = true;
                game.player.setNoGravity(true);
                game.player.setDeltaMovement(Vec3.ZERO);
                run(game, player -> { build(player); built = true; });
                advance(48);
            }
            case 2 -> {
                if (!built) return;
                if (game.player.getEyePosition().distanceTo(EYE) > .01) {
                    Signalworks.LOGGER.info("Stabilizing player at {} instead of {}", EYE, game.player.getEyePosition());
                    game.player.setNoGravity(true);
                    game.player.setDeltaMovement(Vec3.ZERO);
                    run(game, player -> player.connection.teleport(EYE.x, EYE.y - player.getEyeHeight(), EYE.z, 0, PITCH));
                    next = now + 10;
                    return;
                }
                run(game, p -> {
                    power(p.serverLevel(), LENS.north(3));
                    power(p.serverLevel(), DESK.south(2));
                    var bearing = (com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity)p.serverLevel().getBlockEntity(BEARING);
                    if (!bearing.isRunning()) bearing.assemble();
                    if (!bearing.isRunning()) throw new IllegalStateException("Bearing didn't start",bearing.getLastAssemblyException());
                });
                game.player.setXRot(PITCH);
                game.player.setYRot(0);
                advance(40);
            }
            case 3 -> {
                if (game.gameRenderer.getMainCamera().getPosition().distanceTo(EYE) > .01) throw new IllegalStateException("Mismatched reference eye");
                Signalworks.LOGGER.info("Reference eye={} pitch={} yaw={} view={} fov={}", EYE, game.player.getXRot(), game.player.getYRot(),
                        game.options.getEffectiveRenderDistance(), game.options.fov().get());
                screenshot(game, "01-day-player");
                run(game, p -> p.serverLevel().setDayTime(18000));
                advance(58);
            }
            case 4 -> {
                screenshot(game, "02-night-player");
                run(game, p -> { p.serverLevel().setDayTime(6000); p.serverLevel().setWeatherParameters(0, 6000, true, false); });
                advance(130);
            }
            case 5 -> {
                screenshot(game, "03-rain-player");
                game.options.hideGui = false;
                game.player.setNoGravity(false);
                run(game, p -> {
                    p.serverLevel().setWeatherParameters(6000, 0, false, false);
                    p.setNoGravity(false);
                    p.connection.teleport(DESK.getX() + .5, DESK.getY(), DESK.getZ() - 2, 0, 12);
                });
                advance(125);
            }
            case 6 -> {
                if (!unloaded) {
                    checkUnloaded(game);
                    next = now + 10;
                    return;
                }
                game.gameMode.useItemOn(game.player, InteractionHand.MAIN_HAND, new BlockHitResult(DESK.getCenter(), Direction.NORTH, DESK, false));
                advance(15);
            }
            case 7 -> {
                if (!(game.screen instanceof TerminalScreen screen) || !screen.connected()) return;
                press(screen, SignalClient.tr("devices"));
                selectDevice(screen, NAME);
                Signalworks.LOGGER.info("Viewing {}", field(TerminalScreen.class, screen, "view"));
                press(screen, SignalClient.tr("watch"));
                advance(60);
            }
            case 8 -> {
                var feed = camera(game);
                if (feed == null || !feed.rendered() || feed.loadedChunks() < 81) return;
                if (feed.scene().eye().distanceTo(EYE) > .01 || game.player.distanceToSqr(EYE) < 200 * 200)
                    throw new IllegalStateException("Camera or player moved");
                advance(52);
            }
            case 9 -> {
                var camera = camera(game);
                var remote = camera.remoteLevel();
                for (var type : new EntityType[]{EntityType.COW, EntityType.VILLAGER, EntityType.SHEEP, EntityType.ITEM,
                        EntityType.ARMOR_STAND, EntityType.MINECART}) {
                    if (remote.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                            new net.minecraft.world.phys.AABB(LENS).inflate(26), e -> e.getType() == type).isEmpty())
                        throw new IllegalStateException("Missing actor " + type);
                }
                for (var entity : remote.entitiesForRendering()) {
                    if (entity instanceof ArmorStand stand && !stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET))
                        throw new IllegalStateException("Missing armor");
                    if (entity instanceof Minecart cart) cartX = cart.getX();
                }
                Signalworks.LOGGER.info("Video in unloaded area: {} chunks, {} sections, client distance={} gear={}",
                        camera.loadedChunks(), camera.renderedSections(), game.player.distanceToSqr(EYE), remote.getBlockEntity(GEAR));
                bearingAngle = angle(camera);
                var wires = camera.wiring();
                Signalworks.LOGGER.info("SW_OPTICS wires={} fiber={} cameraParticles={} playerParticles={}", wires.electric().size(), wires.fibers().size(), camera.particleCount(), game.particleEngine.countParticles());
                if (camera.particleCount() == 0) throw new IllegalStateException("Camera campfire has no particles");
                if (wires.electric().size() < 9 || wires.fibers().size() < 3) throw new IllegalStateException("Missing wires");
                screenshot(game, "11-day-monitor");
                camera.saveFrame("21-day-lens.png");
                press(game.screen, SignalClient.tr("camera_photo"));
                advance(13);
            }
            case 10 -> {
                for (var entity : camera(game).remoteLevel().entitiesForRendering()) {
                    if (entity instanceof Minecart cart) movement = Math.max(movement, Math.abs(cart.getX() - cartX));
                }
                if (movement < .2 || Math.abs(angle(camera(game))-bearingAngle)<2) return;
                Signalworks.LOGGER.info("SW_BEARING angle {} -> {}",bearingAngle,angle(camera(game)));
                camera(game).saveFrame("24-rail-motion.png");
                game.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F, 0, 0);
                run(game, p -> verifyPath(p,false));
                advance(32);
            }
            case 11 -> {
                if (camera(game) == null || !camera(game).rendered()) throw new IllegalStateException("Video lost on failover");
                screenshot(game,"14-fullscreen-spare");
                game.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F, 0, 0);
                run(game,p -> {
                    verifyPath(p,true);
                    p.serverLevel().setDayTime(18000);
                });
                advance(58);
            }
            case 12 -> {
                screenshot(game, "12-night-monitor");
                camera(game).saveFrame("22-night-lens.png");
                run(game, p -> p.serverLevel().setBlockAndUpdate(TEST_LIGHT, Blocks.SEA_LANTERN.defaultBlockState()));
                advance(40);
            }
            case 13 -> {
                if (!camera(game).remoteLevel().getBlockState(TEST_LIGHT).is(Blocks.SEA_LANTERN)) return;
                camera(game).saveFrame("25-light-update.png");
                run(game, p -> {
                    p.serverLevel().setBlockAndUpdate(TEST_LIGHT, Blocks.REDSTONE_LAMP.defaultBlockState());
                    p.serverLevel().setDayTime(6000);
                    p.serverLevel().setWeatherParameters(0, 6000, true, false);
                });
                advance(135);
            }
            case 14 -> {
                screenshot(game, "13-rain-monitor");
                camera(game).saveFrame("23-rain-lens.png");
                unloaded = false;
                game.screen.onClose();
                advance(80);
            }
            case 15 -> {
                if (!unloaded) {
                    checkUnloaded(game);
                    next = now + 10;
                    return;
                }
                Signalworks.LOGGER.info("Camera QA passed: matched eye, cold load, 6 actors, minecart displacement {}, live light, release", movement);
                stage = -1;
                game.stop();
            }
        }
    }

    private static float angle(CameraRenderer camera) {
        var devices = camera.remoteLevel().getEntitiesOfClass(com.simibubi.create.content.contraptions.ControlledContraptionEntity.class,
                new net.minecraft.world.phys.AABB(BEARING).inflate(5));
        if (devices.isEmpty() || devices.getFirst().getContraption() == null || devices.getFirst().getContraption().getBlocks().size() != 5)
            throw new IllegalStateException("Remote Create bearing did not get its five blocks");
        return devices.getFirst().getAngle(1);
    }

    private static void run(Minecraft game, Consumer<ServerPlayer> action) {
        var server = game.getSingleplayerServer();
        var id = game.player.getUUID();
        server.execute(() -> action.accept(server.getPlayerList().getPlayer(id)));
    }

    private static void checkUnloaded(Minecraft game) {
        run(game, p -> unloaded = p.serverLevel().getChunkSource().getChunkNow(LENS.getX() >> 4, LENS.getZ() >> 4) == null);
    }

    private static CameraRenderer camera(Minecraft game) {
        return game.screen instanceof TerminalScreen screen ? (CameraRenderer) field(TerminalScreen.class, screen, "camera") : null;
    }

    private static void screenshot(Minecraft game, String name) {
        Screenshot.grab(game.gameDirectory, name + ".png", game.getMainRenderTarget(), message -> Signalworks.LOGGER.info(message.getString()));
    }

    private static void advance(int delay) { stage++; next = now + delay; }
}
