package com.pikselblok.pikselagent.events;

import com.google.gson.JsonObject;

/** The payload is never modified after the event is added to the log. */
public record LoggedEvent(long sequence, long epochMillis, String type, JsonObject payload) {}
