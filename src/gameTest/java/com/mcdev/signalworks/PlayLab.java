package com.mcdev.signalworks;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

final class PlayLab {
    static boolean create(Minecraft game, String name) {
        if (!game.isGameLoadFinished() || game.getOverlay() != null) return false;
        game.options.pauseOnLostFocus = false;
        game.options.renderDistance().set(6);
        game.options.simulationDistance().set(5);
        game.options.guiScale().set(3);
        game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        game.createWorldOpenFlows().createFreshLevel(name,
                new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(208L, false, false), registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), game.screen);
        return true;
    }

    static boolean ready(Minecraft game) {
        return game.player != null && game.screen == null && game.getSingleplayerServer() != null;
    }

    static void run(Minecraft game, Consumer<ServerPlayer> action) {
        var server = game.getSingleplayerServer();
        var id = game.player.getUUID();
        server.execute(() -> action.accept(server.getPlayerList().getPlayer(id)));
    }

    static void move(ServerPlayer player, Vec3 point, float yaw, float pitch) {
        player.connection.teleport(point.x, point.y, point.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
    }

    static void shot(Minecraft game, String name) {
        Screenshot.grab(game.gameDirectory, name + ".png", game.getMainRenderTarget(), message -> Signalworks.LOGGER.info(message.getString()));
    }
}
