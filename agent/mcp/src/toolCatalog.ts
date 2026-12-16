import type { Tool } from "@modelcontextprotocol/sdk/types.js";
import type { BridgeConfig } from "./bridgeConfig.ts";
import type { ClientRoute } from "./clientApi.ts";
import { routePathToToolName } from "./toolNaming.ts";

export const STATUS_TOOL_NAME = "client_status";

export function routeToTool(route: ClientRoute): Tool {
  return {
    name: routePathToToolName(route.path),
    description: route.description,
    inputSchema: { type: "object", ...route.inputSchema },
    annotations: { readOnlyHint: route.readOnly },
  };
}

export function statusTool(config: BridgeConfig): Tool {
  return {
    name: STATUS_TOOL_NAME,
    description:
      `The Minecraft agent client is not reachable on ${config.baseUrl}. The game is probably not running, or the ` +
      "Piksel Agent mod is not loaded (or listens on another port: set AGENT_CLIENT_PORT). Call this tool to re-check; " +
      "the real tools appear automatically once the client is up.",
    inputSchema: { type: "object", properties: {} },
    annotations: { readOnlyHint: true },
  };
}

export function buildToolList(routes: ClientRoute[] | undefined, config: BridgeConfig): Tool[] {
  return routes === undefined ? [statusTool(config)] : routes.map(routeToTool);
}

export function findRoutePath(routes: ClientRoute[] | undefined, toolName: string): string | undefined {
  return routes?.find((route) => routePathToToolName(route.path) === toolName)?.path;
}
