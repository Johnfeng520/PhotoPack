package dev.photopack;

/** Frame crops used by Exposure 1.9.18 and Exposure: Polaroid 1.1.6, respectively. */
enum PhotoMode {
    POLAROID(0.75, "screen.photopack.mode.polaroid"),
    CAMERA(0.875, "screen.photopack.mode.camera");

    private final double cropFactor;
    private final String translationKey;

    PhotoMode(double cropFactor, String translationKey) {
        this.cropFactor = cropFactor;
        this.translationKey = translationKey;
    }

    double cropFactor() { return cropFactor; }

    String translationKey() { return translationKey; }
}
