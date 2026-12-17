package com.pikselblok.pikselagent.input.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Slot coordinates are relative to the container image's top-left corner. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenPositionAccessor {
    @Accessor("leftPos")
    int pikselblok$leftPos();

    @Accessor("topPos")
    int pikselblok$topPos();
}
