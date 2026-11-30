package dev.photopack;

/** Aligns an image with the square the selected camera actually keeps. */
record PhotoPlacement(int left, int top, int width, int height) {
    static PhotoPlacement forTarget(int frameWidth, int frameHeight, int imageWidth, int imageHeight, PhotoMode mode) {
        int square = Math.min(frameWidth, frameHeight);
        int crop = (int) (square * mode.cropFactor());
        // Exposure centers the initial square and the factor crop separately. Keep their integer rounding.
        int cropLeft = (frameWidth - square) / 2 + (square - crop) / 2;
        int cropTop = (frameHeight - square) / 2 + (square - crop) / 2;
        if (crop < 1 || imageWidth < 1 || imageHeight < 1) return new PhotoPlacement(cropLeft, cropTop, 0, 0);

        // Cover the crop: the shorter image side fills the photo, the longer side overflows and the
        // camera's centered crop removes it from both ends.
        double scale = Math.max((double) crop / imageWidth, (double) crop / imageHeight);
        int width = Math.max(1, (int) Math.round(imageWidth * scale));
        int height = Math.max(1, (int) Math.round(imageHeight * scale));
        return new PhotoPlacement(cropLeft + (crop - width) / 2, cropTop + (crop - height) / 2, width, height);
    }
}
