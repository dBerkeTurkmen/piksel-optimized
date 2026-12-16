import { Server } from "@modelcontextprotocol/sdk/server/index.js";
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { CallToolRequestSchema, ListToolsRequestSchema, type CallToolResult } from "@modelcontextprotocol/sdk/types.js";
import { readBridgeConfig } from "./bridgeConfig.ts";
import { fetchRoutes, postToRoute, type ClientRoute } from "./clientApi.ts";
import { formatClientResponse } from "./resultFormatting.ts";
import { STATUS_TOOL_NAME, buildToolList, findRoutePath } from "./toolCatalog.ts";

const config = readBridgeConfig(process.env);
let knownRoutes: ClientRoute[] | undefined;
let knownSignature = "";

function textError(text: string): CallToolResult {
  return { content: [{ type: "text", text }], isError: true };
}

async function refreshRoutes(): Promise<boolean> {
  try {
    knownRoutes = await fetchRoutes(config);
  } catch {
    knownRoutes = undefined;
  }
  const signature = JSON.stringify(buildToolList(knownRoutes, config));
  const changed = signature !== knownSignature;
  knownSignature = signature;
  return changed;
}

const server = new Server(
  { name: "piksel-agent-mcp", version: "0.2.0" },
  { capabilities: { tools: { listChanged: true } } },
);

server.setRequestHandler(ListToolsRequestSchema, async () => {
  await refreshRoutes();
  return { tools: buildToolList(knownRoutes, config) };
});

server.setRequestHandler(CallToolRequestSchema, async (request): Promise<CallToolResult> => {
  const toolName = request.params.name;
  if (toolName === STATUS_TOOL_NAME) {
    await refreshRoutes();
    return knownRoutes === undefined
      ? textError(`Client not reachable on ${config.baseUrl}. Is Minecraft running with the Piksel Agent mod loaded?`)
      : { content: [{ type: "text", text: `Client is up with ${knownRoutes.length} routes. Re-list tools.` }], isError: false };
  }
  if (findRoutePath(knownRoutes, toolName) === undefined) {
    await refreshRoutes();
  }
  const routePath = findRoutePath(knownRoutes, toolName);
  if (routePath === undefined) {
    return textError(`Unknown tool "${toolName}". The client route set may have changed; list tools again.`);
  }
  try {
    const response = await postToRoute(config, routePath, request.params.arguments);
    return formatClientResponse(response.status, response.bodyText);
  } catch (error) {
    const reason = error instanceof Error ? error.message : String(error);
    return textError(`Request to ${routePath} failed: ${reason}. Is the game still running (${config.baseUrl})?`);
  }
});

await server.connect(new StdioServerTransport());
console.error(`piksel-agent-mcp ready, client at ${config.baseUrl}`);

// The poll timer would keep the process alive after the agent closes stdin, leaving orphan bridges behind.
process.stdin.on("end", () => process.exit(0));

setInterval(() => {
  void refreshRoutes().then(async (changed) => {
    if (changed) {
      await server.sendToolListChanged();
    }
  });
}, config.pollIntervalMs);
