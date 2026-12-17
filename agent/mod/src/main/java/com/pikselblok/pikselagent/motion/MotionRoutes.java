package com.pikselblok.pikselagent.motion;

import com.pikselblok.pikselagent.RouteTable;
import com.pikselblok.pikselagent.combat.CombatRoutes;

/** Registers the movement features (smooth look, flight, elytra, riding, combat) with one line in AgentClientMod. */
public final class MotionRoutes {
    private MotionRoutes() {}

    public static void register(RouteTable table) {
        LookRoutes.register(table);
        FlightRoutes.register(table);
        ElytraRoutes.register(table);
        RideRoutes.register(table);
        CombatRoutes.register(table);
    }
}
