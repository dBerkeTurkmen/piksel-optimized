package com.pikselblok.pikselagent;

import com.pikselblok.pikselagent.autopilot.BaritoneRoutes;
import com.pikselblok.pikselagent.camera.CameraMode;
import com.pikselblok.pikselagent.camera.CameraReconnect;
import com.pikselblok.pikselagent.camera.CameraRoutes;
import com.pikselblok.pikselagent.construction.BuildRoutes;
import com.pikselblok.pikselagent.events.EventLog;
import com.pikselblok.pikselagent.events.EventRoutes;
import com.pikselblok.pikselagent.input.InputRoutes;
import com.pikselblok.pikselagent.inventory.InventoryRoutes;
import com.pikselblok.pikselagent.macro.MacroRoutes;
import com.pikselblok.pikselagent.options.OptionRoutes;
import com.pikselblok.pikselagent.motion.MotionRoutes;
import com.pikselblok.pikselagent.packets.PacketRoutes;
import com.pikselblok.pikselagent.pathfinding.PathfindingRoutes;
import com.pikselblok.pikselagent.recording.RecordingRoutes;
import com.pikselblok.pikselagent.reflex.ReflexRoutes;
import com.pikselblok.pikselagent.screen.DisplayRoutes;
import com.pikselblok.pikselagent.screen.ScreenshotRoutes;
import com.pikselblok.pikselagent.server.ServerInfoRoutes;
import com.pikselblok.pikselagent.session.SessionRoutes;
import com.pikselblok.pikselagent.sound.SoundRoutes;
import com.pikselblok.pikselagent.world.WorldRoutes;
import java.io.IOException;
import java.net.BindException;
import java.io.UncheckedIOException;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AgentClientMod implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("piksel-agent");
    private static final int CONTROL_PORT = Integer.getInteger("pikselblok.agentClientPort", 47811);
    private static final int PORT_ATTEMPTS = 10;

    @Override
    public void onInitializeClient() {
        ChatLog chatLog = new ChatLog(1000);
        ClientReceiveMessageEvents.GAME.register(
                (message, overlay) -> chatLog.add(overlay ? "actionbar" : "game", message.getString()));
        ClientReceiveMessageEvents.CHAT.register(
                (message, signedMessage, sender, chatType, receivedAt) -> chatLog.add("chat", message.getString()));

        RouteTable table = new RouteTable();
        CoreRoutes.register(table, chatLog);
        PacketRoutes.register(table);
        EventLog eventLog = EventRoutes.register(table);
        SoundRoutes.register(table, eventLog);
        RecordingRoutes.register(table);
        ServerInfoRoutes.register(table);
        WorldRoutes.register(table);
        InventoryRoutes.register(table);
        ReflexRoutes.register(table);
        ScreenshotRoutes.register(table);
        DisplayRoutes.register(table);
        PathfindingRoutes.register(table);
        MotionRoutes.register(table);
        CameraRoutes.register(table);
        SessionRoutes.register(table);
        OptionRoutes.register(table);
        InputRoutes.register(table);
        BuildRoutes.register(table);
        if (FabricLoader.getInstance().isModLoaded("baritone")) {
            BaritoneRoutes.register(table);
        }
        // Last: macros call the other routes through the table.
        MacroRoutes.register(table);

        CameraReconnect.registerIfConfigured();

        // A second running client (copied Prism instance) would otherwise crash at startup on the taken port. Build lab
        // cameras keep their own port, because the next one up belongs to the next camera.
        int portAttempts = CameraMode.ENABLED ? 1 : PORT_ATTEMPTS;
        for (int port = CONTROL_PORT; port < CONTROL_PORT + portAttempts; port++) {
            try {
                new AgentHttpServer(port, table, AccessToken.loadOrCreate(port)).start();
                LOGGER.info("Agent control API listening on http://127.0.0.1:{} ({} routes)", port, table.all().size());
                return;
            } catch (BindException exception) {
                LOGGER.warn("Agent control API port {} is taken, trying the next one", port);
            } catch (IOException exception) {
                throw new UncheckedIOException("agent control API could not bind 127.0.0.1:" + port, exception);
            }
        }
        LOGGER.error(
                "Agent control API disabled: ports {}-{} are all taken",
                CONTROL_PORT,
                CONTROL_PORT + portAttempts - 1);
    }
}
