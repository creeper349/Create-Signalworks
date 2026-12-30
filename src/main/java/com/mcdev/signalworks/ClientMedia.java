package com.mcdev.signalworks;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class ClientMedia {
    private static final int INPUT_RATE = 16000;
    private static final AudioFormat AUDIO = new AudioFormat(INPUT_RATE, 16, 1, true, false);
    private static final LinkedHashMap<ByteBuffer, Picture> PICTURES = new LinkedHashMap<>(24, .75F, true);
    private static final ExecutorService IO = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "Signalworks media");
        thread.setDaemon(true);
        return thread;
    });
    private static int serial;

    static CompletableFuture<byte[]> choosePicture() {
        String title = Component.translatable("signalworks.mail_select_image").getString();
        return CompletableFuture.supplyAsync(() -> {
            String name;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var extensions = stack.mallocPointer(3);
                extensions.put(stack.UTF8("*.png")).put(stack.UTF8("*.jpg")).put(stack.UTF8("*.jpeg")).flip();
                name = TinyFileDialogs.tinyfd_openFileDialog(title, "", extensions, "PNG / JPEG", false);
            }
            if (name == null) return null;
            try { return compress(Path.of(name)); }
            catch (IOException error) { throw new IllegalStateException(error); }
        }, IO);
    }

    static byte[] compress(Path path) throws IOException {
        if (Files.size(path) > 24_000_000) throw new IOException("Picture exceeds 24 MB");
        try (var input = ImageIO.createImageInputStream(path.toFile())) {
            if (input == null) throw new IOException("Picture stream unavailable");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported picture format");
            var imageReader = readers.next();
            try {
                imageReader.setInput(input, true, true);
                int width = imageReader.getWidth(0), height = imageReader.getHeight(0);
                if ((long) width * height > 40_000_000) throw new IOException("Picture dimensions exceed 40 megapixels");
                int step = Math.max(1, Math.max(width, height) / (MediaValidation.MAX_EDGE * 2));
                var read = imageReader.getDefaultReadParam();
                read.setSourceSubsampling(step, step, 0, 0);
                var original = imageReader.read(0, read);
                for (int largest : new int[]{320, 256, 192, 128}) {
                    var reduced = resize(original, largest);
                    for (float quality : new float[]{.83F, .67F, .5F}) {
                        byte[] bytes = jpeg(reduced, quality);
                        if (bytes.length <= MailPackets.MAX_MEDIA) return bytes;
                    }
                }
                throw new IOException("Could not fit the picture into a message");
            } finally {
                imageReader.dispose();
            }
        }
    }

    private static BufferedImage resize(BufferedImage image, int largest) {
        double ratio = Math.min(1, (double) largest / Math.max(image.getWidth(), image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(image.getHeight() * ratio));
        var resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = resized.createGraphics();
        try {
            graphics.setColor(new Color(21, 26, 33));
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(image, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return resized;
    }

    private static byte[] jpeg(BufferedImage image, float quality) throws IOException {
        var writer = ImageIO.getImageWritersByFormatName("JPEG").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(20_000);
        try (var output = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(output);
            var parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    static CompletableFuture<byte[]> record() {
        return CompletableFuture.supplyAsync(() -> {
            try (var microphone = AudioSystem.getTargetDataLine(AUDIO)) {
                microphone.open(AUDIO);
                microphone.start();
                byte[] pcm = new byte[INPUT_RATE * 2 * 3];
                int read = 0;
                while (read < pcm.length) {
                    int got = microphone.read(pcm, read, pcm.length - read);
                    if (got <= 0) break;
                    read += got;
                }
                byte[] encoded = new byte[read / 4];
                for (int i = 0; i < encoded.length; i++) {
                    int offset = i * 4;
                    int first = (short) ((pcm[offset] & 255) | (pcm[offset + 1] << 8));
                    int second = (short) ((pcm[offset + 2] & 255) | (pcm[offset + 3] << 8));
                    double sample = (first + second) / 65536.0;
                    encoded[i] = (byte) Math.round(Math.copySign(Math.log1p(255 * Math.abs(sample)) / Math.log(256) * 127, sample));
                }
                return encoded;
            } catch (LineUnavailableException | IllegalArgumentException error) {
                throw new IllegalStateException(error);
            }
        }, IO);
    }

    static short voiceSample(byte value) {
        return (short) Math.round(Math.copySign(Math.expm1(Math.log(256) * Math.min(127, Math.abs(value)) / 127.0) / 255 * 32767, value));
    }

    static CompletableFuture<Void> play(byte[] voice) {
        return CompletableFuture.runAsync(() -> {
            try (var speaker = AudioSystem.getSourceDataLine(AUDIO)) {
                speaker.open(AUDIO);
                speaker.start();
                byte[] pcm = new byte[voice.length * 4];
                for (int i = 0; i < voice.length; i++) {
                    int sample = voiceSample(voice[i]);
                    pcm[i * 4] = pcm[i * 4 + 2] = (byte) sample;
                    pcm[i * 4 + 1] = pcm[i * 4 + 3] = (byte) (sample >> 8);
                }
                speaker.write(pcm, 0, pcm.length);
                speaker.drain();
            } catch (LineUnavailableException | IllegalArgumentException error) {
                throw new IllegalStateException(error);
            }
        }, IO);
    }

    static Picture picture(byte[] bytes) {
        ByteBuffer key = ByteBuffer.wrap(bytes).asReadOnlyBuffer();

        var existing = PICTURES.get(key);
        if (existing != null || PICTURES.containsKey(key)) return existing;
        Picture result = null;
        try {
            if (!MediaValidation.jpeg(bytes)) throw new IOException("Unsupported terminal picture");
            BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
            if (decoded == null) throw new IOException("Empty JPEG decoder output");
            int width = decoded.getWidth(), height = decoded.getHeight();
            int[] colors = decoded.getRGB(0, 0, width, height, null, 0, width);
            NativeImage image = new NativeImage(width, height, false);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int argb = colors[y * width + x];
                    image.setPixelRGBA(x, y, 0xff000000 | (argb & 255) << 16 | argb & 0xff00 | (argb >>> 16) & 255);
                }
            }
            var id = Signalworks.id("media/image_" + serial++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
            result = new Picture(id, width, height);
        } catch (IOException | RuntimeException error) {
            Signalworks.LOGGER.warn("Signalworks could not read a terminal image", error);
        }
        PICTURES.put(key, result);
        if (PICTURES.size() > 48) {
            Picture expired = PICTURES.pollFirstEntry().getValue();
            if (expired != null) Minecraft.getInstance().getTextureManager().release(expired.texture());
        }
        return result;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        var textures = Minecraft.getInstance().getTextureManager();
        PICTURES.values().stream().filter(java.util.Objects::nonNull).forEach(picture -> textures.release(picture.texture()));
        PICTURES.clear();
    }

    record Picture(ResourceLocation texture, int width, int height) { }
}
