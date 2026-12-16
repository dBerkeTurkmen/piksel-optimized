package com.pikselblok.pikselagent;

import com.google.gson.JsonObject;

/**
 * One control API endpoint. The MCP bridge lists these from {@code GET /tools} and turns each into a tool, so the
 * description and schema are what an agent reads: keep them precise.
 *
 * @param path HTTP path, also the MCP tool name with slashes turned into underscores
 * @param readOnly true when the route never changes game or network state
 */
public record ApiRoute(String path, String description, JsonObject inputSchema, boolean readOnly, RouteHandler handler) {}
