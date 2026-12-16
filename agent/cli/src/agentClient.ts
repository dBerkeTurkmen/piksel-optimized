import { readFile } from "node:fs/promises";
import { homedir } from "node:os";
import { join } from "node:path";

export interface AgentClientTarget {
  readonly port: number;
  readonly tokenFile: string;
}

export function agentClientTarget(port: number, homeDirectory: string = homedir()): AgentClientTarget {
  return { port, tokenFile: join(homeDirectory, ".pikselblok", `agent-client-${port}.token`) };
}

// Throws on a non-2xx answer with the route's own error text, so callers see why the client refused.
export async function callAgentRoute(target: AgentClientTarget, routePath: string, body: unknown = {}, timeoutMs = 60_000): Promise<unknown> {
  const token = (await readFile(target.tokenFile, "utf8")).trim();
  const response = await fetch(`http://127.0.0.1:${target.port}${routePath}`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${token}` },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(timeoutMs),
  });
  const text = await response.text();
  if (!response.ok) {
    throw new Error(`${routePath} returned HTTP ${response.status}: ${text}`);
  }
  return JSON.parse(text) as unknown;
}

interface ClientConnectionState {
  readonly server: string | null;
  readonly connected: boolean;
}

const CONNECT_RETRY_AFTER_MS = 15_000;

// /connect works from the title or disconnected screen, which is where a server stop leaves the client. It also
// restarts a join that is still on the connecting screen, so it is only repeated once an attempt has clearly failed.
export async function joinServer(target: AgentClientTarget, address: string, timeoutMs = 60_000): Promise<number> {
  const startedAt = Date.now();
  let lastConnectAt = Number.NEGATIVE_INFINITY;
  while (Date.now() - startedAt < timeoutMs) {
    const state = (await callAgentRoute(target, "/state")) as ClientConnectionState;
    if (state.connected && state.server === address) {
      return Date.now() - startedAt;
    }
    if (!state.connected && Date.now() - lastConnectAt > CONNECT_RETRY_AFTER_MS) {
      lastConnectAt = Date.now();
      await callAgentRoute(target, "/connect", { address }).catch(() => undefined);
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  throw new Error(`client on port ${target.port} did not join ${address} within ${timeoutMs} ms`);
}
