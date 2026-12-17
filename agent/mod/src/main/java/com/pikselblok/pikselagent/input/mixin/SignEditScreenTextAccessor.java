package com.pikselblok.pikselagent.input.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Before 26.4 the sign editor draws its lines itself, with no edit box widgets to read them from. */
@Mixin(AbstractSignEditScreen.class)
public interface SignEditScreenTextAccessor {
    @Accessor("messages")
    String[] pikselblok$messages();
}
