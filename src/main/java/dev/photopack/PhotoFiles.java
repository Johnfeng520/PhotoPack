package dev.photopack;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

final class PhotoFiles {
    static final String DIRECTORY = "photopack";
    static final int MAX_SOURCE_SIDE = 4096;
    private static final int MAX_TEXTURE_SIDE = 2048;
    private static final long MAX_FILE_BYTES = 72L * 1024 * 1024;
    private static final int BACKGROUND = 0x17191d;

    private PhotoFiles() {}

    static void ensureDirectory(Path folder) throws IOException {
        Files.createDirectories(folder);
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("PhotoPack path is not a real directory: " + folder);
        }
    }

    static List<Path> list(Path folder) throws IOException {
        ensureDirectory(folder);
        try (var files = Files.list(folder)) {
            return files.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(PhotoFiles::hasSupportedExtension)
                    .sorted(Comparator.<Path, String>comparing(path -> path.getFileName().toString(),
                            String.CASE_INSENSITIVE_ORDER).thenComparing(path -> path.getFileName().toString()))
                    .toList();
        }
    }

    static Decoded decode(Path folder, Path path) throws IOException {
        Path root = folder.toAbsolutePath().normalize();
        Path file = path.toAbsolutePath().normalize();
        if (!root.equals(file.getParent()) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || !hasSupportedExtension(file)) {
            throw new InvalidPhoto(Reason.INVALID);
        }
        if (Files.size(file) > MAX_FILE_BYTES) {
            throw new InvalidPhoto(Reason.TOO_LARGE);
        }

        try (var stream = new FileImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new InvalidPhoto(Reason.INVALID);
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!(format.equals("png") || format.equals("jpg") || format.equals("jpeg"))) {
                    throw new InvalidPhoto(Reason.INVALID);
                }
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) throw new InvalidPhoto(Reason.INVALID);
                if (width > MAX_SOURCE_SIDE || height > MAX_SOURCE_SIDE) throw new InvalidPhoto(Reason.TOO_LARGE);

                var parameters = reader.getDefaultReadParam();
                int sample = Math.max(1, (Math.max(width, height) + MAX_TEXTURE_SIDE - 1) / MAX_TEXTURE_SIDE);
                parameters.setSourceSubsampling(sample, sample, 0, 0);
                BufferedImage image = reader.read(0, parameters);
                if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0
                        || image.getWidth() > MAX_TEXTURE_SIDE || image.getHeight() > MAX_TEXTURE_SIDE) {
                    throw new InvalidPhoto(Reason.INVALID);
                }
                int textureWidth = image.getWidth();
                int textureHeight = image.getHeight();
                int[] pixels = image.getRGB(0, 0, textureWidth, textureHeight, null, 0, textureWidth);
                for (int index = 0; index < pixels.length; index++) {
                    pixels[index] = opaqueAbgr(pixels[index]);
                }
                return new Decoded(width, height, textureWidth, textureHeight, pixels);
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean hasSupportedExtension(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    private static int opaqueAbgr(int argb) {
        int alpha = argb >>> 24;
        int red = composite((argb >>> 16) & 255, (BACKGROUND >>> 16) & 255, alpha);
        int green = composite((argb >>> 8) & 255, (BACKGROUND >>> 8) & 255, alpha);
        int blue = composite(argb & 255, BACKGROUND & 255, alpha);
        return 0xff000000 | blue << 16 | green << 8 | red;
    }

    private static int composite(int value, int background, int alpha) {
        return (value * alpha + background * (255 - alpha) + 127) / 255;
    }

    record Decoded(int sourceWidth, int sourceHeight, int textureWidth, int textureHeight, int[] abgr) {}

    enum Reason { TOO_LARGE, INVALID }

    static final class InvalidPhoto extends IOException {
        private static final long serialVersionUID = 1L;
        private final Reason reason;

        InvalidPhoto(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }

        Reason reason() { return reason; }
    }
}
