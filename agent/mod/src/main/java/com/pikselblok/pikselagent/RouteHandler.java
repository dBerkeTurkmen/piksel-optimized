package com.pikselblok.pikselagent;

import com.google.gson.JsonElement;

/**
 * Runs on an HTTP worker thread, never the client thread: wrap game access in {@link ClientThread#call}. Throw
 * IllegalArgumentException for a bad request (HTTP 400) and IllegalStateException for a state that forbids the call.
 */
@FunctionalInterface
public interface RouteHandler {
    JsonElement handle(ApiRequest request);
}
