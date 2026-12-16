package com.pikselblok.pikselagent.version;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.pikselblok.pikselagent.screen.mixin.HudAccessor;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import org.jspecify.annotations.Nullable;

/**
 * 26.1.2 copy of the 26.2 class: no Hud object yet (its state lives on Gui), the current screen is a field of
 * Minecraft, and teams, render targets and the login packet still have their 1.21.11 shape.
 */
public final class GameVersionBridge {
    private GameVersionBridge() {}

    public static @Nullable Screen currentScreen(Minecraft minecraft) {
        return minecraft.screen;
    }

    public static void setScreen(Minecraft minecraft, @Nullable Screen screen) {
        minecraft.setScreen(screen);
    }

    // 26.1.2 has no Hud object; F1 just flips this option.
    public static boolean isHudHidden(Minecraft minecraft) {
        return minecraft.options.hideGui;
    }

    public static void toggleHud(Minecraft minecraft) {
        minecraft.options.hideGui = !minecraft.options.hideGui;
    }

    public static HudAccessor hudAccessor(Minecraft minecraft) {
        return (HudAccessor) minecraft.gui;
    }

    public static BossHealthOverlay bossOverlay(Minecraft minecraft) {
        return minecraft.gui.getBossOverlay();
    }

    public static PlayerTabOverlay tabList(Minecraft minecraft) {
        return minecraft.gui.getTabList();
    }

    public static void clickContainerSlot(
            MultiPlayerGameMode gameMode,
            int containerId,
            int slot,
            int button,
            ContainerClickType clickType,
            Player player) {
        gameMode.handleContainerInput(containerId, slot, button, ContainerInput.valueOf(clickType.name()), player);
    }

    public static IntList removedEntityIds(ClientboundRemoveEntitiesPacket packet) {
        return packet.getEntityIds();
    }

    public static EntityType<?> playerEntityType() {
        return EntityType.PLAYER;
    }

    /** The packet the vanilla client sends when the player attacks; before 26.3 that is the arm swing. */
    public static Packet<?> punchPacket() {
        return new ServerboundSwingPacket(InteractionHand.MAIN_HAND);
    }

    public static @Nullable DisplaySlot teamSidebarSlot(PlayerTeam team) {
        ChatFormatting color = team.getColor();
        return color.isColor() ? DisplaySlot.teamColorToSlot(color) : null;
    }

    public static SignText signText(SignBlockEntity sign, boolean front) {
        return sign.getText(front);
    }

    public static void forEachBlockProperty(BlockState state, BiConsumer<String, String> nameAndValue) {
        state.getValues().forEach(value -> nameAndValue.accept(value.property().getName(), value.valueName()));
    }

    public static String itemId(ItemStack stack) {
        return stack.typeHolder().getRegisteredName();
    }

    public static RenderTarget mainRenderTarget(Minecraft minecraft) {
        return minecraft.getMainRenderTarget();
    }

    public static List<RenderSection> visibleSections(LevelRenderer levelRenderer) {
        return levelRenderer.getVisibleSections();
    }

    public static boolean layerUploaded(CompiledSectionMesh mesh, ChunkSectionLayer layer) {
        return mesh.isVertexBufferUploaded(layer);
    }

    public static boolean hasDayClock(ClientLevel level) {
        return level.dimensionType().defaultClock().isPresent();
    }

    public static long dayClockTicks(ClientLevel level) {
        return level.getDefaultClockTime();
    }

    public static Biome.Precipitation precipitationAt(ClientLevel level, BlockPos position) {
        return level.precipitationAt(position);
    }

    // The 26.1.2 login packet does not carry the online-mode flag.
    public static @Nullable Boolean onlineMode(ClientboundLoginPacket login) {
        return null;
    }

    // A maximized window ignores size requests until it is restored.
    public static void resizeWindow(Window window, int width, int height) {
        GLFW.glfwRestoreWindow(window.handle());
        GLFW.glfwSetWindowSize(window.handle(), width, height);
    }

    public static InteractionResult interactWithEntity(
            MultiPlayerGameMode gameMode, Player player, Entity target, EntityHitResult hit, InteractionHand hand) {
        return gameMode.interact(player, target, hit, hand);
    }

    public static void applyGuiScaleOption(Minecraft minecraft) {
        minecraft.resizeGui();
    }
}
