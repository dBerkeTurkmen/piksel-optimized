import { readFile } from "node:fs/promises";
import type { BridgeConfig } from "./bridgeConfig.ts";

export interface ClientRoute {
  readonly path: string;
  readonly description: string;
  readonly inputSchema: Record<string, unknown>;
  readonly readOnly: boolean;
}

export interface ClientResponse {
  readonly status: number;
  readonly bodyText: string;
}

export async function fetchRoutes(config: BridgeConfig): Promise<ClientRoute[]> {
  const response = await fetch(`${config.baseUrl}/tools`, { signal: AbortSignal.timeout(3000) });
  if (!response.ok) {
    throw new Error(`GET /tools returned HTTP ${response.status}`);
  }
  const routes: unknown = await response.json();
  if (!Array.isArray(routes)) {
    throw new Error("GET /tools did not return a JSON array");
  }
  return routes.map((route: Record<string, unknown>): ClientRoute => ({
    path: String(route["path"]),
    description: typeof route["description"] === "string" ? route["description"] : "",
    inputSchema: (route["inputSchema"] as Record<string, unknown> | undefined) ?? { type: "object" },
    readOnly: route["readOnly"] === true,
  }));
}

async function postOnce(config: BridgeConfig, routePath: string, argumentsObject: unknown): Promise<ClientResponse> {
  const token = (await readFile(config.tokenFile, "utf8")).trim();
  const response = await fetch(`${config.baseUrl}${routePath}`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${token}` },
    body: JSON.stringify(argumentsObject ?? {}),
    signal: AbortSignal.timeout(config.timeoutMs),
  });
  return { status: response.status, bodyText: await response.text() };
}

// The token file is re-read on every attempt, so a 401 needs only one more try to pick up a regenerated token.
export async function postToRoute(config: BridgeConfig, routePath: string, argumentsObject: unknown): Promise<ClientResponse> {
  const first = await postOnce(config, routePath, argumentsObject);
  return first.status === 401 ? postOnce(config, routePath, argumentsObject) : first;
}
