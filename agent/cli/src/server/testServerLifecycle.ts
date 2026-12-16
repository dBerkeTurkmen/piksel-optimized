import { spawn } from "node:child_process";
import { createHash } from "node:crypto";
import { closeSync, existsSync, openSync } from "node:fs";
import { mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { runRconCommands } from "./rconClient.ts";
import {
  renderServerProperties,
  TEST_SERVER_MINECRAFT_VERSION,
  TEST_SERVER_PROPERTIES,
  TEST_SERVER_RCON,
  type TestServerPaths,
} from "./testServerConfig.ts";

const VERSION_MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const START_TIMEOUT_MS = 180_000;
const STOP_TIMEOUT_MS = 60_000;
const POLL_INTERVAL_MS = 250;

const sleep = (milliseconds: number): Promise<void> => new Promise((resolve) => setTimeout(resolve, milliseconds));

export async function downloadServerJar(paths: TestServerPaths): Promise<string> {
  if (existsSync(paths.serverJar)) {
    return `already there: ${paths.serverJar}`;
  }
  await mkdir(paths.directory, { recursive: true });
  const manifest = (await (await fetch(VERSION_MANIFEST_URL)).json()) as { versions: { id: string; url: string }[] };
  const version = manifest.versions.find((entry) => entry.id === TEST_SERVER_MINECRAFT_VERSION);
  if (version === undefined) {
    throw new Error(`Mojang's version manifest has no ${TEST_SERVER_MINECRAFT_VERSION}`);
  }
  const versionJson = (await (await fetch(version.url)).json()) as { downloads: { server: { url: string; sha1: string } } };
  const server = versionJson.downloads.server;
  const jarBytes = Buffer.from(await (await fetch(server.url)).arrayBuffer());
  const sha1 = createHash("sha1").update(jarBytes).digest("hex");
  if (sha1 !== server.sha1) {
    throw new Error(`server jar sha1 ${sha1} does not match Mojang's ${server.sha1}`);
  }
  await writeFile(paths.serverJar, jarBytes);
  return `downloaded ${paths.serverJar} (${jarBytes.length} bytes, sha1 ok)`;
}

export async function isRconReachable(): Promise<boolean> {
  try {
    await runRconCommands(TEST_SERVER_RCON, ["list"], 2000);
    return true;
  } catch {
    return false;
  }
}

function isProcessAlive(pid: number): boolean {
  try {
    process.kill(pid, 0);
    return true;
  } catch {
    return false;
  }
}

async function readServerPid(paths: TestServerPaths): Promise<number | undefined> {
  if (!existsSync(paths.pidFile)) {
    return undefined;
  }
  const pid = Number((await readFile(paths.pidFile, "utf8")).trim());
  return Number.isInteger(pid) && pid > 0 ? pid : undefined;
}

async function logTail(paths: TestServerPaths, lineCount: number): Promise<string> {
  const lines = (await readFile(paths.log, "utf8")).trimEnd().split("\n");
  return lines.slice(-lineCount).join("\n");
}

export async function startTestServer(paths: TestServerPaths): Promise<string> {
  if (await isRconReachable()) {
    return "already running";
  }
  if (!existsSync(paths.serverJar)) {
    throw new Error(`no server jar at ${paths.serverJar}: run "server setup" first`);
  }
  await writeFile(`${paths.directory}/eula.txt`, "eula=true\n");
  await writeFile(`${paths.directory}/server.properties`, renderServerProperties(TEST_SERVER_PROPERTIES));
  const startedAt = Date.now();
  const logDescriptor = openSync(paths.log, "w");
  const child = spawn("java", ["-Xmx3G", "-jar", paths.serverJar, "nogui"], {
    cwd: paths.directory,
    detached: true,
    windowsHide: true,
    stdio: ["ignore", logDescriptor, logDescriptor],
  });
  closeSync(logDescriptor);
  child.unref();
  const pid = child.pid;
  if (pid === undefined) {
    throw new Error("java did not start: is it on PATH?");
  }
  await writeFile(paths.pidFile, `${pid}\n`);
  // RCON opens after the world is loaded and spawn chunks are ready, so a reachable RCON means a joinable server.
  while (Date.now() - startedAt < START_TIMEOUT_MS) {
    if (!isProcessAlive(pid)) {
      throw new Error(`server exited during startup; end of ${paths.log}:\n${await logTail(paths, 20)}`);
    }
    if (await isRconReachable()) {
      return `started pid ${pid} in ${Date.now() - startedAt} ms`;
    }
    await sleep(POLL_INTERVAL_MS);
  }
  throw new Error(`server not reachable after ${START_TIMEOUT_MS} ms; end of ${paths.log}:\n${await logTail(paths, 20)}`);
}

// Waits for the process itself to exit, not only for RCON to close: the world is still being saved after RCON goes
// away, and a reset must not delete it under the running server.
export async function stopTestServer(paths: TestServerPaths): Promise<string> {
  const pid = await readServerPid(paths);
  const running = await isRconReachable();
  if (!running && (pid === undefined || !isProcessAlive(pid))) {
    await rm(paths.pidFile, { force: true });
    return "not running";
  }
  const stoppingAt = Date.now();
  if (running) {
    // The server closes the connection while it answers "stop", so the reply often never arrives.
    await runRconCommands(TEST_SERVER_RCON, ["stop"], 5000).catch(() => undefined);
  }
  if (pid === undefined) {
    throw new Error(`no ${paths.pidFile}: the server was not started by this tool, so its exit cannot be awaited`);
  }
  while (isProcessAlive(pid)) {
    if (Date.now() - stoppingAt > STOP_TIMEOUT_MS) {
      process.kill(pid);
      await sleep(1000);
      break;
    }
    await sleep(POLL_INTERVAL_MS);
  }
  await rm(paths.pidFile, { force: true });
  return `stopped pid ${pid} in ${Date.now() - stoppingAt} ms`;
}

export async function resetTestServer(paths: TestServerPaths): Promise<string> {
  const stopped = await stopTestServer(paths);
  await rm(paths.world, { recursive: true, force: true });
  const started = await startTestServer(paths);
  return `${stopped}; world deleted; ${started}`;
}
