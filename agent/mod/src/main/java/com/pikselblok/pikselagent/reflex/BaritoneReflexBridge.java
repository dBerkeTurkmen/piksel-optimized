package com.pikselblok.pikselagent.reflex;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Pauses Baritone while a reflex uses the hands: its auto-tool switches the held slot and its rotation fights aiming.
 * Counted, so two reflexes at once (eating mid-fight) resume Baritone only after both are done. Baritone is optional,
 * so its classes are only touched after the loader says it is present. Client thread only.
 */
final class BaritoneReflexBridge {
    private static final boolean BARITONE_LOADED = FabricLoader.getInstance().isModLoaded("baritone");

    private static int holders;
    private static boolean pausedByReflex;

    private BaritoneReflexBridge() {}

    static void acquire() {
        holders++;
        if (holders == 1 && BARITONE_LOADED) {
            pausedByReflex = Calls.pauseIfBusy();
        }
    }

    static void release() {
        if (holders == 0) {
            return;
        }
        holders--;
        if (holders == 0 && pausedByReflex) {
            pausedByReflex = false;
            Calls.resume();
        }
    }

    private static final class Calls {
        private Calls() {}

        static boolean pauseIfBusy() {
            IBaritone baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
            boolean busy = baritone.getPathingBehavior().isPathing()
                    || baritone.getPathingControlManager().mostRecentInControl().isPresent();
            return busy && baritone.getCommandManager().execute("pause");
        }

        static void resume() {
            BaritoneAPI.getProvider().getPrimaryBaritone().getCommandManager().execute("resume");
        }
    }
}
