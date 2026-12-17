package com.pikselblok.pikselagent.input.mixin;

import java.util.List;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Drawn-only elements (labels, images) are in renderables but not in children(). */
@Mixin(Screen.class)
public interface ScreenRenderablesAccessor {
    @Accessor("renderables")
    List<Renderable> pikselblok$renderables();
}
