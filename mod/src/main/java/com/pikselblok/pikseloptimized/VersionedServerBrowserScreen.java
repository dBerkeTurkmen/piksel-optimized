package com.pikselblok.pikseloptimized;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** 26.x: screens draw by filling a GuiGraphicsExtractor. The 1.21.11 build has its own copy for GuiGraphics. */
public final class VersionedServerBrowserScreen extends ServerBrowserScreen {
    public VersionedServerBrowserScreen(Screen lastScreen) {
        super(lastScreen);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        BrowserCanvas canvas = new ExtractorCanvas(graphics);
        drawBrowser(canvas);
        super.extractRenderState(graphics);
        // Menus must cover the buttons' text, which a later fill in the same stratum would not.
        graphics.nextStratum();
        drawOverlays(canvas);
    }

    private record ExtractorCanvas(GuiGraphicsExtractor graphics) implements BrowserCanvas {
        @Override
        public int mouseX() {
            return graphics.mouseX();
        }

        @Override
        public int mouseY() {
            return graphics.mouseY();
        }

        @Override
        public void fill(int left, int top, int right, int bottom, int argb) {
            graphics.fill(left, top, right, bottom, argb);
        }

        @Override
        public void text(String text, int x, int y, int argb) {
            graphics.text(font(), text, x, y, argb);
        }

        @Override
        public void text(FormattedCharSequence text, int x, int y, int argb) {
            graphics.text(font(), text, x, y, argb);
        }

        @Override
        public void icon(Identifier texture, int x, int y, int size) {
            graphics.blit(GuiPipeline.TEXTURED, texture, x, y, 0.0F, 0.0F, size, size, 32, 32, 32, 32);
        }

        @Override
        public void startClip(int left, int top, int right, int bottom) {
            graphics.enableScissor(left, top, right, bottom);
        }

        @Override
        public void endClip() {
            graphics.disableScissor();
        }

        @Override
        public void tooltip(List<FormattedCharSequence> lines, int x, int y) {
            graphics.setTooltipForNextFrame(lines, x, y);
        }

        private static Font font() {
            return Minecraft.getInstance().font;
        }
    }
}
