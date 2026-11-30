package dev.photopack;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class PhotoPackTests {
    public static void main(String[] args) throws IOException {
        PhotoMode polaroid = PhotoMode.POLAROID;
        PhotoMode camera = PhotoMode.CAMERA;
        check(PhotoPlacement.forTarget(1920, 1080, 1600, 900, polaroid).equals(new PhotoPlacement(240, 135, 1440, 810)),
                "Polaroid: wide image keeps full height");
        check(PhotoPlacement.forTarget(1920, 1080, 900, 1600, polaroid).equals(new PhotoPlacement(555, -180, 810, 1440)),
                "Polaroid: tall image keeps full width");
        check(PhotoPlacement.forTarget(1920, 1080, 1000, 1000, polaroid).equals(new PhotoPlacement(555, 135, 810, 810)),
                "Polaroid: square image fills the frame");
        check(PhotoPlacement.forTarget(1281, 721, 1000, 1000, polaroid).equals(new PhotoPlacement(370, 90, 540, 540)),
                "Polaroid: odd dimensions use the same rounding");
        check(PhotoPlacement.forTarget(1080, 1080, 1600, 900, polaroid).equals(new PhotoPlacement(-180, 135, 1440, 810)),
                "Polaroid: square frame still center-crops wide images");
        check(PhotoPlacement.forTarget(1920, 1080, 1600, 900, camera).equals(new PhotoPlacement(120, 67, 1680, 945)),
                "Camera: wide image keeps full height");
        check(PhotoPlacement.forTarget(1920, 1080, 900, 1600, camera).equals(new PhotoPlacement(487, -300, 945, 1680)),
                "Camera: tall image keeps full width");
        check(PhotoPlacement.forTarget(1281, 721, 1000, 1000, camera).equals(new PhotoPlacement(325, 45, 630, 630)),
                "Camera: round the crop side down");
        check(PhotoPlacement.forTarget(1921, 1080, 1000, 1000, camera).equals(new PhotoPlacement(487, 67, 945, 945)),
                "Camera: center each crop separately rather than shifting the final crop 1px right");
        // The reported screenshots have a 2560x1494 drawable area, excluding the title bar.
        check(PhotoPlacement.forTarget(2560, 1494, 1000, 1000, polaroid).equals(new PhotoPlacement(720, 187, 1120, 1120)),
                "Polaroid: preserve the working framing in the reported window size");
        check(PhotoPlacement.forTarget(2560, 1494, 1000, 1000, camera).equals(new PhotoPlacement(626, 93, 1307, 1307)),
                "Camera: cover the larger crop in the reported window size");
        for (PhotoMode mode : PhotoMode.values()) {
            check(PhotoPlacement.forTarget(0, 1, 1, 1, mode).width() == 0, "empty target: " + mode);
        }

        Path fixtures = Path.of(args[0]);
        Path folder = fixtures.resolve(PhotoFiles.DIRECTORY);
        check(Files.notExists(folder), "start with a missing folder");
        PhotoFiles.ensureDirectory(folder);
        check(Files.isDirectory(folder), "startup creates the missing folder without opening the picker");
        check(PhotoFiles.list(folder).isEmpty(), "new folder starts empty");

        Path fallback = fixtures.resolve("fallback").resolve(PhotoFiles.DIRECTORY);
        check(PhotoFiles.list(fallback).isEmpty() && Files.isDirectory(fallback), "picker recreates a missing folder");
        Path blocked = fixtures.resolve("blocked").resolve(PhotoFiles.DIRECTORY);
        Files.createDirectories(blocked.getParent());
        Files.writeString(blocked, "do not overwrite me");
        try {
            PhotoFiles.ensureDirectory(blocked);
            throw new AssertionError("A file cannot replace the photo directory");
        } catch (IOException expected) {
            check(Files.readString(blocked).equals("do not overwrite me"), "leave a conflicting file untouched");
        }

        Path png = folder.resolve("A_方图.PNG");
        var square = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        square.setRGB(0, 0, 0xffe31247);
        square.setRGB(0, 1, 0xffffffff);
        check(ImageIO.write(square, "PNG", png.toFile()), "write fixture");
        Path jpg = folder.resolve("b.jpg");
        check(ImageIO.write(new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB), "JPEG", jpg.toFile()), "JPEG fixture");
        Path wide = folder.resolve("c.png");
        ImageIO.write(new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), "PNG", wide.toFile());
        Path tall = folder.resolve("e.png");
        ImageIO.write(new BufferedImage(2, 5, BufferedImage.TYPE_INT_RGB), "PNG", tall.toFile());
        Path wrong = folder.resolve("d.png");
        Files.writeString(wrong, "not an image");
        Files.writeString(folder.resolve("readme.txt"), "Ignored");
        Files.createDirectories(folder.resolve("folder.png"));
        check(PhotoFiles.list(folder).equals(List.of(png, jpg, wide, wrong, tall)), "sort and filter");

        var loaded = PhotoFiles.decode(folder, png);
        check(loaded.sourceWidth() == 2 && loaded.sourceHeight() == 2
                && loaded.textureWidth() == 2 && loaded.textureHeight() == 2, "PNG dimensions");
        check(loaded.abgr()[0] == 0xff4712e3, "RGBA channel order");
        check(loaded.abgr()[1] == 0xff1d1917, "flatten PNG alpha against neutral backing");
        check(loaded.abgr()[2] == 0xffffffff, "preserve row order");

        var rect = PhotoFiles.decode(folder, wide);
        check(rect.sourceWidth() == 3 && rect.sourceHeight() == 2
                && rect.textureWidth() == 3 && rect.textureHeight() == 2, "rectangular image accepted");
        check(PhotoFiles.decode(folder, tall).sourceHeight() == 5, "portrait image accepted");

        Path huge = folder.resolve("large.png");
        ImageIO.write(new BufferedImage(4096, 1000, BufferedImage.TYPE_INT_RGB), "PNG", huge.toFile());
        var sampled = PhotoFiles.decode(folder, huge);
        check(sampled.textureWidth() <= 2048 && sampled.textureHeight() <= 2048,
                "long side is downsampled for the GPU");

        Path oversized = folder.resolve("oversized.png");
        ImageIO.write(new BufferedImage(4097, 1, BufferedImage.TYPE_BYTE_BINARY), "PNG", oversized.toFile());
        expect(PhotoFiles.Reason.TOO_LARGE, folder, oversized);
        expect(PhotoFiles.Reason.INVALID, folder, wrong);
        Path outside = fixtures.resolve("outside.png");
        Files.copy(png, outside);
        expect(PhotoFiles.Reason.INVALID, folder, outside);

        System.out.println("Passed: cover-crop placement; PNG, JPEG, landscape and portrait decoding; "
                + "downsampling, corrupt, outside and oversized files.");
    }

    private static void expect(PhotoFiles.Reason reason, Path folder, Path file) throws IOException {
        try {
            PhotoFiles.decode(folder, file);
            throw new AssertionError("Expected " + reason + " from " + file.getFileName());
        } catch (PhotoFiles.InvalidPhoto expected) {
            check(expected.reason() == reason, "error reason: " + file.getFileName());
        }
    }

    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
    }
}
