package dev.oriel.mod.internal.client.render;

public record LayerScissor(int x, int y, int width, int height) {
    static LayerScissor fromGui(int guiLeft, int guiTop, int guiRight, int guiBottom,
                               int scale, int targetWidth, int targetHeight) {
        int left = Math.clamp(guiLeft * scale, 0, targetWidth);
        int top = Math.clamp(guiTop * scale, 0, targetHeight);
        int right = Math.clamp(guiRight * scale, left, targetWidth);
        int bottom = Math.clamp(guiBottom * scale, top, targetHeight);
        return new LayerScissor(left, targetHeight - bottom, right - left, bottom - top);
    }
}
