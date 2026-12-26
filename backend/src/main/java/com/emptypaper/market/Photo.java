package com.emptypaper.market;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

final class Photo {
    private Photo() {}

    static byte[] jpeg(MultipartFile file) {
        try (var input = ImageIO.createImageInputStream(file.getInputStream())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid();
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!("JPEG".equalsIgnoreCase(format) || "PNG".equalsIgnoreCase(format))) throw invalid();
                reader.setInput(input, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if ((long) w * h > 16000000 || w > 8192 || h > 8192) throw invalid();
                double scale = Math.min(1, 1400.0 / Math.max(w, h));
                BufferedImage out = new BufferedImage(Math.max(1, (int)(w * scale)),
                        Math.max(1, (int)(h * scale)), BufferedImage.TYPE_INT_RGB);
                var graphics = out.createGraphics();
                try {
                    graphics.drawImage(reader.read(0), 0, 0, out.getWidth(), out.getHeight(), java.awt.Color.WHITE, null);
                } finally {
                    graphics.dispose();
                }
                var bytes = new ByteArrayOutputStream();
                ImageIO.write(out, "jpeg", bytes);
                return bytes.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a JPEG or PNG up to 16 megapixels");
    }
}
