package com.mcdev.signalworks;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

final class SpeakerState {
    static final int STOP = 0, CHIME = 1, ALARM = 2, VOICE = 3;
    static final int RANGE = 32;
    static final int CHIME_TICKS = 60, ALARM_TICKS = 200;
    private static final byte[] EMPTY = new byte[0];

    private byte[] recording = EMPTY;
    private byte[] playingVoice = EMPTY;
    private long started;
    private int mode;
    private final Set<UUID> listeners = new HashSet<>();

    int mode() { return mode; }
    static boolean validVoice(byte[] bytes) { return bytes.length >= 400 && bytes.length <= MailPackets.MAX_MEDIA; }
    void recording(byte[] bytes) { recording = validVoice(bytes) ? bytes.clone() : EMPTY; }
    void save(CompoundTag tag) { if (recording.length != 0) tag.putByteArray("SpeakerRecording", recording); }
    void load(CompoundTag tag) { recording(tag.getByteArray("SpeakerRecording")); }

    String control(ServerLevel level, BlockPos pos, int requested) {
        if (requested < STOP || requested > VOICE) return "denied";
        if (requested == VOICE && recording.length == 0) return "speaker_no_voice";
        stop(level, pos);
        if (requested == STOP) return "speaker_stopped";
        mode = requested;
        playingVoice = mode == VOICE ? recording : EMPTY;
        started = level.getGameTime();
        updateListeners(level, pos, 0);
        return "speaker_playing";
    }

    void tick(ServerLevel level, BlockPos pos, boolean online) {
        if (mode == STOP) return;
        int elapsed = (int) (level.getGameTime() - started);
        if (!online || elapsed >= length(mode, playingVoice.length)) stop(level, pos);
        else if (elapsed % 5 == 0) updateListeners(level, pos, elapsed);
    }

    static int length(int mode, int voiceBytes) {
        return switch (mode) {
            case CHIME -> CHIME_TICKS;
            case ALARM -> ALARM_TICKS;
            case VOICE -> (voiceBytes + 399) / 400;
            default -> 0;
        };
    }

    void stop(ServerLevel level, BlockPos pos) {
        if (mode == STOP) return;
        for (var player : level.players()) if (listeners.contains(player.getUUID())) {
            PacketDistributor.sendToPlayer(player, new SpeakerPackets.Playback(level.dimension().location(), pos.asLong(), STOP, 0, EMPTY));
        }
        listeners.clear();
        mode = STOP;
        playingVoice = EMPTY;
    }

    private void updateListeners(ServerLevel level, BlockPos pos, int elapsed) {
        var start = new SpeakerPackets.Playback(level.dimension().location(), pos.asLong(), mode, elapsed, playingVoice);
        var stop = new SpeakerPackets.Playback(level.dimension().location(), pos.asLong(), STOP, 0, EMPTY);
        var center = Vec3.atCenterOf(pos);
        listeners.removeIf(id -> level.getPlayerByUUID(id) == null);
        for (var player : level.players()) {
            var id = player.getUUID();
            if (player.distanceToSqr(center) < RANGE * RANGE) {
                if (listeners.add(id)) PacketDistributor.sendToPlayer(player, start);
            } else if (listeners.remove(id)) PacketDistributor.sendToPlayer(player, stop);
        }
    }
}
