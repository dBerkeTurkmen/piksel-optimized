package com.pikselblok.pikseloptimized;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** 1.21.11 copy of the 26.x class: screens draw with GuiGraphics, which has no mouse position of its own. */
public final class VersionedServerBrowserScreen extends ServerBrowserScreen {
    public VersionedServerBrowserScreen(Screen lastScreen) {
        super(lastScreen);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        BrowserCanvas canvas = new GraphicsCanvas(graphics, mouseX, mouseY);
        drawBrowser(canvas);
        super.render(graphics, mouseX, mouseY, partialTick);
        // Menus must cover the buttons' text, which a later fill in the same stratum would not.
        graphics.nextStratum();
        drawOverlays(canvas);
    }

    private record GraphicsCanvas(GuiGraphics graphics, int mouseX, int mouseY) implements BrowserCanvas {
        @Override
        public void fill(int left, int top, int right, int bottom, int argb) {
            graphics.fill(left, top, right, bottom, argb);
        }

        @Override
        public void text(String text, int x, int y, int argb) {
            graphics.drawString(font(), text, x, y, argb);
        }

        @Override
        public void text(FormattedCharSequence text, int x, int y, int argb) {
            graphics.drawString(font(), text, x, y, argb);
        }

        @Override
        public void icon(Identifier texture, int x, int y, int size) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, size, size, 32, 32, 32, 32);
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
