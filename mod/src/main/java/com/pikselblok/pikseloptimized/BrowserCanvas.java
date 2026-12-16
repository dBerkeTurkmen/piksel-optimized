package com.pikselblok.pikseloptimized;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * The few drawing calls the browser needs. 26.x draws through GuiGraphicsExtractor and 1.21.11 through GuiGraphics,
 * with different method names; each build's VersionedServerBrowserScreen adapts its own to this.
 */
public interface BrowserCanvas {
    int mouseX();

    int mouseY();

    void fill(int left, int top, int right, int bottom, int argb);

    void text(String text, int x, int y, int argb);

    void text(FormattedCharSequence text, int x, int y, int argb);

    /** A whole 64x64 favicon texture drawn as a size x size square. */
    void icon(Identifier texture, int x, int y, int size);

    void startClip(int left, int top, int right, int bottom);

    void endClip();

    void tooltip(List<FormattedCharSequence> lines, int x, int y);
}
