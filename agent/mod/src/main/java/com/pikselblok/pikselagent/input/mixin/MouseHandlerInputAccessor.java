package com.pikselblok.pikselagent.input.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Drives the mouse handler like the window callbacks do. The cursor fields are the one mouse position the whole game
 * reads (screen render, hover, tooltips, slot hit tests), so setting them is what makes the agent cursor real.
 * onButton and onScroll are private before 26.3 and public after; the signatures match in 1.21.11 and every 26.x.
 */
@Mixin(MouseHandler.class)
public interface MouseHandlerInputAccessor {
    @Accessor("xpos")
    void pikselblok$setXpos(double xpos);

    @Accessor("ypos")
    void pikselblok$setYpos(double ypos);

    @Invoker("onButton")
    void pikselblok$onButton(long windowHandle, MouseButtonInfo buttonInfo, int action);

    @Invoker("onScroll")
    void pikselblok$onScroll(long windowHandle, double xOffset, double yOffset);
}
