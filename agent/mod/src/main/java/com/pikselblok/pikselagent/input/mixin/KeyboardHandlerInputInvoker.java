package com.pikselblok.pikselagent.input.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The keyboard callbacks' entry points: private before 26.3, public after, same signatures in 1.21.11 and 26.x. */
@Mixin(KeyboardHandler.class)
public interface KeyboardHandlerInputInvoker {
    @Invoker("keyPress")
    void pikselblok$keyPress(long windowHandle, int action, KeyEvent event);

    @Invoker("charTyped")
    void pikselblok$charTyped(long windowHandle, CharacterEvent event);
}
