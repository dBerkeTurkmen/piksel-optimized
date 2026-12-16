package com.pikselblok.pikselagent.screen;

/** Crop and box-filter downscale on packed 4-byte pixels; works for any channel order. */
final class ImageResample {
    record Frame(int width, int height, int[] pixels) {}

    record Rectangle(int x, int y, int width, int height) {}

    private ImageResample() {}

    static Rectangle clampRectangle(Rectangle requested, int frameWidth, int frameHeight) {
        if (requested.width() < 1 || requested.height() < 1) {
            throw new IllegalArgumentException("crop width and height must be at least 1");
        }
        if (requested.x() < 0 || requested.y() < 0
                || requested.x() >= frameWidth || requested.y() >= frameHeight) {
            throw new IllegalArgumentException("crop origin (" + requested.x() + "," + requested.y()
                    + ") is outside the " + frameWidth + "x" + frameHeight + " frame");
        }
        int width = Math.min(requested.width(), frameWidth - requested.x());
        int height = Math.min(requested.height(), frameHeight - requested.y());
        return new Rectangle(requested.x(), requested.y(), width, height);
    }

    static Frame crop(Frame frame, Rectangle area) {
        int[] cropped = new int[area.width() * area.height()];
        for (int row = 0; row < area.height(); row++) {
            System.arraycopy(
                    frame.pixels(), (area.y() + row) * frame.width() + area.x(),
                    cropped, row * area.width(), area.width());
        }
        return new Frame(area.width(), area.height(), cropped);
    }

    static int scaledHeight(int width, int height, int targetWidth) {
        return Math.max(1, (int) Math.round(height * (double) targetWidth / width));
    }

    /** Returns the frame itself when it is already at most {@code maxWidth} wide; never upscales. */
    static Frame downscaleToWidth(Frame frame, int maxWidth) {
        if (maxWidth < 1) {
            throw new IllegalArgumentException("maxWidth must be at least 1");
        }
        if (frame.width() <= maxWidth) {
            return frame;
        }
        int targetWidth = maxWidth;
        int targetHeight = scaledHeight(frame.width(), frame.height(), targetWidth);
        int[] scaled = new int[targetWidth * targetHeight];
        for (int targetRow = 0; targetRow < targetHeight; targetRow++) {
            int sourceRowStart = targetRow * frame.height() / targetHeight;
            int sourceRowEnd = Math.max(sourceRowStart + 1, (targetRow + 1) * frame.height() / targetHeight);
            for (int targetColumn = 0; targetColumn < targetWidth; targetColumn++) {
                int sourceColumnStart = targetColumn * frame.width() / targetWidth;
                int sourceColumnEnd = Math.max(sourceColumnStart + 1, (targetColumn + 1) * frame.width() / targetWidth);
                scaled[targetRow * targetWidth + targetColumn] =
                        averageBlock(frame, sourceColumnStart, sourceColumnEnd, sourceRowStart, sourceRowEnd);
            }
        }
        return new Frame(targetWidth, targetHeight, scaled);
    }

    private static int averageBlock(Frame frame, int columnStart, int columnEnd, int rowStart, int rowEnd) {
        long[] channelSums = new long[4];
        for (int row = rowStart; row < rowEnd; row++) {
            for (int column = columnStart; column < columnEnd; column++) {
                int pixel = frame.pixels()[row * frame.width() + column];
                for (int channel = 0; channel < 4; channel++) {
                    channelSums[channel] += (pixel >>> (8 * channel)) & 0xFF;
                }
            }
        }
        long count = (long) (columnEnd - columnStart) * (rowEnd - rowStart);
        int packed = 0;
        for (int channel = 0; channel < 4; channel++) {
            packed |= (int) ((channelSums[channel] + count / 2) / count) << (8 * channel);
        }
        return packed;
    }
}
