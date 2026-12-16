import { homedir } from "node:os";
import { join } from "node:path";
import type { RconTarget } from "./rconClient.ts";

export const TEST_SERVER_MINECRAFT_VERSION = "26.4";
export const TEST_SERVER_PORT = 25570;
export const TEST_SERVER_ADDRESS = `127.0.0.1:${TEST_SERVER_PORT}`;

// Bound to loopback only, so the fixed RCON password never faces the network.
export const TEST_SERVER_RCON: RconTarget = { host: "127.0.0.1", port: 25571, password: "agent-local-only" };

export interface TestServerPaths {
  readonly directory: string;
  readonly serverJar: string;
  readonly world: string;
  readonly log: string;
  readonly pidFile: string;
}

export function testServerPaths(homeDirectory: string = homedir()): TestServerPaths {
  const directory = join(homeDirectory, ".pikselblok", "agent-player-server");
  return {
    directory,
    serverJar: join(directory, `server-${TEST_SERVER_MINECRAFT_VERSION}.jar`),
    world: join(directory, "world"),
    log: join(directory, "server.log"),
    pidFile: join(directory, "server.pid"),
  };
}

// Rewritten on every start, so the benchmark world never drifts from what is committed here. A fixed seed makes every
// reset the same world: runs stay comparable.
export const TEST_SERVER_PROPERTIES: Readonly<Record<string, string>> = {
  "server-ip": "127.0.0.1",
  "server-port": String(TEST_SERVER_PORT),
  "online-mode": "false",
  "enforce-secure-profile": "false",
  "level-seed": "8675309",
  "level-name": "world",
  difficulty: "easy",
  gamemode: "survival",
  "spawn-protection": "0",
  "view-distance": "8",
  "simulation-distance": "8",
  "max-players": "8",
  "white-list": "false",
  "enable-rcon": "true",
  "rcon.port": String(TEST_SERVER_RCON.port),
  "rcon.password": TEST_SERVER_RCON.password,
  motd: "Piksel Blok agent test server",
};

export function renderServerProperties(properties: Readonly<Record<string, string>>): string {
  return Object.entries(properties)
    .map(([key, value]) => `${key}=${value}\n`)
    .join("");
}
