package com.pikselblok.pikseloptimized;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Join, direct join, add, edit and delete, each through the vanilla dialog screens, as the vanilla list does them. */
final class ServerListActions {
    private final ServerBrowserScreen screen;
    private final Minecraft minecraft = Minecraft.getInstance();
    private ServerData editing = new ServerData("", "", ServerData.Type.OTHER);

    ServerListActions(ServerBrowserScreen screen) {
        this.screen = screen;
    }

    void join(ServerData server) {
        ConnectScreen.startConnecting(screen, minecraft, ServerAddress.parseString(server.ip), server, false, null);
    }

    void directJoin() {
        editing = new ServerData(Component.translatable("selectServer.defaultName").getString(), "", ServerData.Type.OTHER);
        VersionedScreens.setScreen(minecraft, new DirectJoinServerScreen(screen, this::directJoinDone, editing));
    }

    private void directJoinDone(boolean confirmed) {
        if (!confirmed) {
            VersionedScreens.setScreen(minecraft, screen);
            return;
        }
        ServerList servers = screen.servers();
        ServerData existing = servers.get(editing.ip);
        if (existing != null) {
            join(existing);
            return;
        }
        // Hidden, as vanilla does: remembered for resource pack choices, not shown in the list.
        servers.add(editing, true);
        servers.save();
        join(editing);
    }

    void add() {
        editing = new ServerData("", "", ServerData.Type.OTHER);
        VersionedScreens.setScreen(minecraft,
                new ManageServerScreen(screen, Component.translatable("manageServer.add.title"), this::addDone, editing));
    }

    private void addDone(boolean confirmed) {
        if (confirmed) {
            ServerList servers = screen.servers();
            ServerData hidden = servers.unhide(editing.ip);
            if (hidden != null) {
                hidden.copyNameIconFrom(editing);
            } else {
                servers.add(editing, false);
            }
            servers.save();
            screen.select(hidden != null ? hidden : editing);
            screen.rearrange();
        }
        VersionedScreens.setScreen(minecraft, screen);
    }

    void edit(ServerData server) {
        editing = new ServerData(server.name, server.ip, ServerData.Type.OTHER);
        editing.copyFrom(server);
        VersionedScreens.setScreen(minecraft, new ManageServerScreen(
                screen, Component.translatable("manageServer.edit.title"), confirmed -> editDone(server, confirmed), editing));
    }

    private void editDone(ServerData server, boolean confirmed) {
        if (confirmed) {
            server.name = editing.name;
            server.ip = editing.ip;
            server.setState(ServerData.State.INITIAL);
            server.setResourcePackStatus(editing.getResourcePackStatus());
            screen.servers().save();
            screen.rearrange();
        }
        VersionedScreens.setScreen(minecraft, screen);
    }

    void delete(ServerData server) {
        ConfirmScreen confirm = new ConfirmScreen(
                confirmed -> deleteDone(server, confirmed),
                Component.translatable("selectServer.deleteQuestion"),
                Component.translatable("selectServer.deleteWarning", server.name),
                Component.translatable("selectServer.deleteButton"),
                CommonComponents.GUI_CANCEL);
        VersionedScreens.setScreen(minecraft, confirm);
    }

    private void deleteDone(ServerData server, boolean confirmed) {
        if (confirmed) {
            screen.servers().remove(server);
            screen.servers().save();
            screen.select(null);
            screen.rearrange();
        }
        VersionedScreens.setScreen(minecraft, screen);
    }

    /** The plain vanilla screen, for buttons other mods add there (Auth Me) and anything this screen lacks. */
    void openVanillaList() {
        JoinMultiplayerScreen vanilla = new JoinMultiplayerScreen(screen.lastScreen);
        VanillaServerList.allow(vanilla);
        VersionedScreens.setScreen(minecraft, vanilla);
    }
}
