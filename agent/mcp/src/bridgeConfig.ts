import { homedir } from "node:os";
import { join } from "node:path";

export interface BridgeConfig {
  readonly port: number;
  readonly baseUrl: string;
  readonly timeoutMs: number;
  readonly tokenFile: string;
  readonly pollIntervalMs: number;
}

export function readBridgeConfig(environment: NodeJS.ProcessEnv, homeDirectory: string = homedir()): BridgeConfig {
  const port = Number(environment["AGENT_CLIENT_PORT"] ?? "47811");
  const timeoutMs = Number(environment["AGENT_CLIENT_TIMEOUT_MS"] ?? "60000");
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error(`AGENT_CLIENT_PORT is not a valid port: ${environment["AGENT_CLIENT_PORT"]}`);
  }
  if (!Number.isFinite(timeoutMs) || timeoutMs <= 0) {
    throw new Error(`AGENT_CLIENT_TIMEOUT_MS is not a positive number: ${environment["AGENT_CLIENT_TIMEOUT_MS"]}`);
  }
  return {
    port,
    baseUrl: `http://127.0.0.1:${port}`,
    timeoutMs,
    tokenFile: join(homeDirectory, ".pikselblok", `agent-client-${port}.token`),
    pollIntervalMs: 4000,
  };
}
