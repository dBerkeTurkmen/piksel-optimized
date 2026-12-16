package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Calls a route in-process: RouteTable::invoke in the game, a fake in tests. */
@FunctionalInterface
interface MacroRouteInvoker {
    JsonElement invoke(String path, JsonObject body);
}
