package com.pikselblok.pikselagent.input.mixin;

import java.util.List;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The page edit box shows only the current page; the screen keeps every page here. */
@Mixin(BookEditScreen.class)
public interface BookEditScreenPagesAccessor {
    @Accessor("pages")
    List<String> pikselblok$pages();

    @Accessor("currentPage")
    int pikselblok$currentPage();
}
