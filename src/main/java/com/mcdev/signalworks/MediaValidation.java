package com.mcdev.signalworks;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

final class MediaValidation {
    static final int MAX_EDGE = 320;

    static boolean jpeg(byte[] bytes) {
        if (bytes.length < 8 || bytes.length > MailPackets.MAX_MEDIA || bytes[0] != (byte) 0xff || bytes[1] != (byte) 0xd8) return false;
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return false;
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                return width > 0 && width <= MAX_EDGE && height > 0 && height <= MAX_EDGE;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException error) {
            return false;
        }
    }
}
