package com.pikselblok.pikselagent;

import com.mojang.blaze3d.platform.InputConstants;
import com.pikselblok.pikselagent.version.ContainerClickType;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Game actions. Every method except the key-release scheduling must run on the client thread. */
final class InputController {
    private final ScheduledExecutorService keyReleaseScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "piksel-agent-key-release");
        thread.setDaemon(true);
        return thread;
    });

    static String sendCommand(Minecraft minecraft, String command) {
        String withoutSlash = command.startsWith("/") ? command.substring(1) : command;
        requireConnection(minecraft).getConnection().sendCommand(withoutSlash);
        return "sent /" + withoutSlash;
    }

    static String sendChat(Minecraft minecraft, String message) {
        requireConnection(minecraft).getConnection().sendChat(message);
        return "sent chat";
    }

    static String clickSlot(Minecraft minecraft, int slotIndex, int button, ContainerClickType clickType) {
        LocalPlayer player = requirePlayer(minecraft);
        Screen screen = GameVersionBridge.currentScreen(minecraft);
        AbstractContainerMenu menu = screen instanceof AbstractContainerScreen<?> containerScreen
                ? containerScreen.getMenu()
                : player.inventoryMenu;
        if (slotIndex < -999 || slotIndex >= menu.slots.size()) {
            throw new IllegalArgumentException("slot " + slotIndex + " outside menu of " + menu.slots.size());
        }
        GameVersionBridge.clickContainerSlot(requireGameMode(minecraft), menu.containerId, slotIndex, button, clickType, player);
        return "clicked slot " + slotIndex + " in container " + menu.containerId;
    }

    /**
     * Calls the widget's own click handler. Dispatching through Screen.mouseClicked did nothing on dialog and death
     * screens, likely because the unfocused window's mouse position wins the hit test.
     */
    static String clickWidget(Minecraft minecraft, int widgetIndex) {
        AbstractWidget widget = widgetAt(requireScreen(minecraft), widgetIndex);
        if (!widget.isActive()) {
            throw new IllegalStateException("widget " + widgetIndex + " is not active");
        }
        double centreX = widget.getX() + widget.getWidth() / 2.0;
        double centreY = widget.getY() + widget.getHeight() / 2.0;
        widget.onClick(new MouseButtonEvent(centreX, centreY, new MouseButtonInfo(0, 0)), false);
        return "clicked widget " + widgetIndex + " '" + widget.getMessage().getString() + "'";
    }

    static String typeIntoWidget(Minecraft minecraft, int widgetIndex, String text) {
        if (!(widgetAt(requireScreen(minecraft), widgetIndex) instanceof EditBox editBox)) {
            throw new IllegalArgumentException("widget " + widgetIndex + " is not a text box");
        }
        editBox.setValue(text);
        return "typed into widget " + widgetIndex;
    }

    private static AbstractWidget widgetAt(Screen screen, int widgetIndex) {
        List<AbstractWidget> widgets = ScreenWidgets.collect(screen);
        if (widgetIndex < 0 || widgetIndex >= widgets.size()) {
            throw new IllegalArgumentException("widget " + widgetIndex + " outside 0-" + (widgets.size() - 1));
        }
        return widgets.get(widgetIndex);
    }

    private static Screen requireScreen(Minecraft minecraft) {
        Screen screen = GameVersionBridge.currentScreen(minecraft);
        if (screen == null) {
            throw new IllegalStateException("no screen open");
        }
        return screen;
    }

    static String closeScreen(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player != null && GameVersionBridge.currentScreen(minecraft) instanceof AbstractContainerScreen<?>) {
            player.closeContainer();
        } else {
            GameVersionBridge.setScreen(minecraft, null);
        }
        return "closed";
    }

    static String selectHotbarSlot(Minecraft minecraft, int hotbarSlot) {
        if (hotbarSlot < 0 || hotbarSlot > 8) {
            throw new IllegalArgumentException("hotbar slot must be 0-8");
        }
        requirePlayer(minecraft).getInventory().setSelectedSlot(hotbarSlot);
        return "selected hotbar slot " + hotbarSlot;
    }

    static String look(Minecraft minecraft, float yaw, float pitch) {
        LocalPlayer player = requirePlayer(minecraft);
        player.setYRot(yaw);
        player.setXRot(Math.max(-90f, Math.min(90f, pitch)));
        return "looking yaw=" + yaw + " pitch=" + pitch;
    }

    /** Presses the key once, as a real click: attack and use act on clicks, not on the held state. */
    static String clickKey(Minecraft minecraft, String keyName) {
        KeyMapping mapping = keyMappingByName(minecraft.options, keyName);
        KeyMapping.click(InputConstants.getKey(mapping.saveString()));
        return "clicked " + keyName;
    }

    String holdKeys(Minecraft minecraft, String[] keyNames, long durationMillis) {
        if (durationMillis <= 0 || durationMillis > 30_000) {
            throw new IllegalArgumentException("ms must be 1-30000");
        }
        KeyMapping[] mappings = new KeyMapping[keyNames.length];
        for (int index = 0; index < keyNames.length; index++) {
            mappings[index] = keyMappingByName(minecraft.options, keyNames[index]);
        }
        for (KeyMapping mapping : mappings) {
            mapping.setDown(true);
        }
        keyReleaseScheduler.schedule(
                () -> minecraft.execute(() -> {
                    for (KeyMapping mapping : mappings) {
                        mapping.setDown(false);
                    }
                }),
                durationMillis,
                TimeUnit.MILLISECONDS);
        return "holding " + String.join(",", keyNames) + " for " + durationMillis + " ms";
    }

    // Short aliases for movement keys; anything else is looked up by its mapping name (key.inventory, key.chat, ...).
    private static KeyMapping keyMappingByName(Options options, String keyName) {
        KeyMapping alias = switch (keyName) {
            case "forward" -> options.keyUp;
            case "back" -> options.keyDown;
            case "left" -> options.keyLeft;
            case "right" -> options.keyRight;
            case "jump" -> options.keyJump;
            case "sneak" -> options.keyShift;
            case "sprint" -> options.keySprint;
            case "use" -> options.keyUse;
            case "attack" -> options.keyAttack;
            default -> null;
        };
        if (alias != null) {
            return alias;
        }
        String mappingName = keyName.startsWith("key.") ? keyName : "key." + keyName;
        for (KeyMapping mapping : options.keyMappings) {
            if (mapping.getName().equals(mappingName)) {
                return mapping;
            }
        }
        throw new IllegalArgumentException("unknown key " + keyName
                + "; use forward/back/left/right/jump/sneak/sprint/use/attack or a mapping name such as key.inventory");
    }

    private static Minecraft requireConnection(Minecraft minecraft) {
        if (minecraft.getConnection() == null) {
            throw new IllegalStateException("not connected to a server");
        }
        return minecraft;
    }

    private static LocalPlayer requirePlayer(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            throw new IllegalStateException("no player: not in a world");
        }
        return player;
    }

    private static net.minecraft.client.multiplayer.MultiPlayerGameMode requireGameMode(Minecraft minecraft) {
        if (minecraft.gameMode == null) {
            throw new IllegalStateException("no game mode: not in a world");
        }
        return minecraft.gameMode;
    }
}
