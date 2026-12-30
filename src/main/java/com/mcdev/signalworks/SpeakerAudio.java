package com.mcdev.signalworks;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class SpeakerAudio {
    private static final int RATE = 8000;
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);
    private static final Map<Long, Playback> sounds = new HashMap<>();
    private static ClientLevel lastLevel;

    static void accept(SpeakerPackets.Playback packet) {
        var game = Minecraft.getInstance();
        if (game.level == null || !packet.dimension().equals(game.level.dimension().location())) return;
        syncLevel(game);
        var manager = game.getSoundManager();
        var last = sounds.remove(packet.pos());
        if (last != null) manager.stop(last);
        if (packet.mode() == SpeakerState.STOP) return;
        var next = new Playback(packet);
        sounds.put(packet.pos(), next);
        manager.play(next);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        syncLevel(game);
        sounds.values().removeIf(playback -> !game.getSoundManager().isActive(playback) && playback.age++ > 15);
    }

    private static void syncLevel(Minecraft game) {
        if (lastLevel == game.level) return;
        sounds.values().forEach(game.getSoundManager()::stop);
        sounds.clear();
        lastLevel = game.level;
    }

    private static final class Playback extends AbstractSoundInstance {
        private final SpeakerPackets.Playback packet;
        int age;

        Playback(SpeakerPackets.Playback packet) {
            super(Signalworks.id("speaker_audio"), SoundSource.BLOCKS, RandomSource.create());
            this.packet = packet;
            BlockPos pos = BlockPos.of(packet.pos());
            x = pos.getX() + .5;
            y = pos.getY() + .5;
            z = pos.getZ() + .5;
        }

        @Override
        public WeighedSoundEvents resolve(SoundManager manager) {
            sound = new Sound(location, ConstantFloat.of(1), ConstantFloat.of(1), 1,
                    Sound.Type.FILE, true, false, SpeakerState.RANGE);
            return new WeighedSoundEvents(location, null);
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            return CompletableFuture.completedFuture(new Samples(packet));
        }
    }

    private static final class Samples implements AudioStream {
        private final int mode;
        private final int end;
        private final byte[] voice;
        private int sample;

        Samples(SpeakerPackets.Playback packet) {
            mode = packet.mode();
            voice = packet.voice();
            end = mode == SpeakerState.VOICE ? voice.length : SpeakerState.length(mode, 0) * RATE / 20;
            sample = Math.clamp((long) packet.tick() * RATE / 20, 0, end);
        }

        @Override public AudioFormat getFormat() { return FORMAT; }
        @Override public void close() { sample = end; }

        @Override
        public ByteBuffer read(int size) {
            int samples = Math.min(end - sample, size / 2);
            var buffer = ByteBuffer.allocateDirect(samples * 2).order(ByteOrder.LITTLE_ENDIAN);
            for (int count = 0; count < samples; count++, sample++) {
                buffer.putShort(mode == SpeakerState.VOICE ? ClientMedia.voiceSample(voice[sample]) : tone());
            }
            return buffer.flip();
        }

        private short tone() {
            double elapsed = (double) sample / RATE;
            double period = mode == SpeakerState.ALARM ? .85 : .75;
            double phase = elapsed % period;
            double frequency = mode == SpeakerState.ALARM ? 640 + 300 * Math.sin(2 * Math.PI * phase)
                    : phase < .20 ? 659 : 784;
            double gain = Math.max(0, Math.min(1, Math.min(phase * 55, (period - .15 - phase) * 28)));
            double wave = Math.sin(2 * Math.PI * (mode == SpeakerState.ALARM
                    ? 640 * phase + 300 * (1 - Math.cos(2 * Math.PI * phase)) / (2 * Math.PI) : frequency * phase));
            return (short) (6500 * gain * wave);
        }
    }
}
