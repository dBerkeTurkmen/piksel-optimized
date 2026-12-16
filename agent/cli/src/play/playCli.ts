import { randomBytes } from "node:crypto";
import { existsSync } from "node:fs";
import { appendFile, copyFile, mkdir, readFile, writeFile } from "node:fs/promises";
import { createServer } from "node:http";
import { homedir } from "node:os";
import { join } from "node:path";
import { parseArgs } from "node:util";
import { agentClientTarget, callAgentRoute } from "../agentClient.ts";
import { GameObserver } from "./gameObservation.ts";
import { PlannerSession, type TranscriptWriter } from "./plannerSession.ts";
import { readSharedServerList, resolveServer } from "./serverListLookup.ts";

export const PLAY_CONTROL_FILE = join(homedir(), ".pikselblok", "agent-player-play.json");
const ACCOUNTS_FILE = join(homedir(), ".pikselblok", "agent-player-accounts.json");
const PLAYER_ROOT = join(import.meta.dirname, "..", "..");
const MAX_PLANNER_RESTARTS = 3;
// Pacing, so an idle or confused planner cannot burn the subscription in a tight loop.
const MIN_TURN_INTERVAL_MS = 4000;
const IDLE_TURNS_BEFORE_BACKOFF = 3;
const IDLE_BACKOFF_MS = 30_000;

const { values } = parseArgs({
  options: {
    server: { type: "string" },
    goal: { type: "string" },
    port: { type: "string", default: "47815" },
    model: { type: "string", default: "sonnet" },
    "control-port": { type: "string", default: "47915" },
  },
});
if (values.server === undefined || values.goal === undefined) {
  console.error('usage: npm run play -- --server <name or address> --goal "<game mode and what to do>" [--model sonnet] [--port 47815]');
  process.exit(1);
}
const goal = values.goal;
const server = resolveServer(values.server, await readSharedServerList());
const target = agentClientTarget(Number(values.port));
const bridgeDirectory = join(PLAYER_ROOT, "..", "mcp");
if (!existsSync(join(bridgeDirectory, "node_modules"))) {
  console.error(`the MCP bridge has no dependencies yet: run npm install in ${bridgeDirectory}`);
  process.exit(1);
}
const controlPort = Number(values["control-port"]);

// One password per server address, kept so the next session can /login with what the first one registered.
async function passwordFor(address: string): Promise<string> {
  const accounts = existsSync(ACCOUNTS_FILE) ? (JSON.parse(await readFile(ACCOUNTS_FILE, "utf8")) as Record<string, string>) : {};
  const existing = accounts[address];
  if (existing !== undefined) {
    return existing;
  }
  const created = `Pb${randomBytes(6).toString("hex")}`;
  await writeFile(ACCOUNTS_FILE, `${JSON.stringify({ ...accounts, [address]: created }, null, 2)}\n`);
  return created;
}

const runDirectory = join(PLAYER_ROOT, "runs", `play-${new Date().toISOString().replace(/[:.]/g, "-")}`);
await mkdir(runDirectory, { recursive: true });
const transcriptFile = join(runDirectory, "transcript.log");
const writeTranscript: TranscriptWriter = (kind, text) => {
  const shortened = kind === "result" && text.length > 600 ? `${text.slice(0, 600)}…` : text;
  const line = `${new Date().toISOString().slice(11, 19)} ${kind.padEnd(6)} ${shortened.replace(/\n/g, "\n                ")}\n`;
  void appendFile(transcriptFile, line);
  if (kind !== "result") {
    process.stdout.write(line);
  }
};

const mcpConfigFile = join(runDirectory, "mcp.json");
await writeFile(
  mcpConfigFile,
  JSON.stringify({
    mcpServers: {
      minecraft: {
        command: "node",
        args: [join(bridgeDirectory, "src", "server.ts")],
        // Baritone jobs run for minutes; the bridge's default 60 s would cut them off.
        env: { AGENT_CLIENT_PORT: String(target.port), AGENT_CLIENT_TIMEOUT_MS: "900000" },
      },
    },
  }),
);
const systemPromptFile = join(runDirectory, "playerPlaybook.md");
await copyFile(join(import.meta.dirname, "playerPlaybook.md"), systemPromptFile);

const operatorQueue: string[] = [];
let stopRequested = false;
let planner: PlannerSession | undefined;
let wakeFromPause: (() => void) | undefined;

function waitForOperatorOrTimeout(milliseconds: number): Promise<void> {
  return new Promise((resolve) => {
    const timer = setTimeout(resolve, milliseconds);
    wakeFromPause = () => {
      clearTimeout(timer);
      resolve();
    };
  });
}

createServer((request, response) => {
  let body = "";
  request.on("data", (chunk: Buffer) => (body += chunk.toString("utf8")));
  request.on("end", () => {
    const text = body.trim();
    if (request.method !== "POST" || text === "") {
      response.writeHead(400).end("POST a non-empty instruction\n");
      return;
    }
    writeTranscript("info", `operator: ${text}`);
    if (text === "/stop") {
      stopRequested = true;
    } else {
      operatorQueue.push(text);
    }
    planner?.interrupt();
    wakeFromPause?.();
    response.writeHead(200).end("queued\n");
  });
}).listen(controlPort, "127.0.0.1");
await writeFile(PLAY_CONTROL_FILE, JSON.stringify({ controlPort, runDirectory, server, goal, pid: process.pid }));

const password = await passwordFor(server.address);
const firstMessage = [
  "OPERATOR: Start playing.",
  `Server: ${server.name} at ${server.address}. Join it with \`connect\` if the client is not already on it (if it is on another server, use \`command\` with \`disconnect\` only when connect refuses; otherwise ask the operator).`,
  `Goal: ${goal}`,
  `Password for /register and /login on this server: ${password}`,
].join("\n");

// The planner thinks in multi-second turns, so eating, melee defence and respawning are left to client reflexes.
await callAgentRoute(target, "/reflexes", { autoEat: true, autoDefend: true, autoRespawn: true });
const observer = new GameObserver(target);
await observer.skipBacklog();
let restarts = 0;
let nextMessage = firstMessage;
let lastStatus = "";
let idleTurns = 0;
writeTranscript("info", `playing ${server.name} (${server.address}), goal: ${goal}; transcript ${transcriptFile}`);
while (!stopRequested) {
  if (planner === undefined || planner.exited) {
    if (restarts > MAX_PLANNER_RESTARTS) {
      writeTranscript("info", "planner keeps exiting; giving up");
      break;
    }
    if (planner !== undefined) {
      restarts++;
      nextMessage = `${firstMessage}\nThe previous planner session ended; its last status: ${lastStatus}`;
    }
    planner = new PlannerSession({ model: values.model ?? "sonnet", mcpConfigFile, systemPromptFile, workingDirectory: runDirectory }, writeTranscript);
  }
  const turnStartedAt = Date.now();
  const turn = await planner.sendTurn(nextMessage);
  if (planner.minecraftToolsStatus !== "connected") {
    writeTranscript("info", `the minecraft MCP server is ${planner.minecraftToolsStatus}; stopping (check ${mcpConfigFile})`);
    break;
  }
  idleTurns = turn.toolCalls === 0 ? idleTurns + 1 : 0;
  if (turn.ok) {
    lastStatus = turn.finalText;
  } else if (!turn.interrupted) {
    writeTranscript("info", `turn failed: ${turn.errorText ?? "unknown"}`);
    // Usage limits and API hiccups: wait before trying again instead of spinning.
    await new Promise((resolve) => setTimeout(resolve, 15_000));
  }
  if (operatorQueue.length === 0 && !stopRequested) {
    const pauseMs = idleTurns >= IDLE_TURNS_BEFORE_BACKOFF ? IDLE_BACKOFF_MS : MIN_TURN_INTERVAL_MS - (Date.now() - turnStartedAt);
    if (pauseMs > 0) {
      if (idleTurns >= IDLE_TURNS_BEFORE_BACKOFF) {
        writeTranscript("info", `${idleTurns} turns without a game action; next tick in ${pauseMs / 1000} s`);
      }
      await waitForOperatorOrTimeout(pauseMs);
    }
  }
  if (stopRequested) {
    break;
  }
  const operatorText = operatorQueue.splice(0).join("\n");
  let observation: string;
  try {
    observation = await observer.describeChanges();
  } catch (error) {
    observation = `Could not read the game: ${error instanceof Error ? error.message : String(error)}`;
  }
  nextMessage = operatorText !== ""
    ? `OPERATOR: ${operatorText}\n\nGame now:\n${observation}`
    : `TICK\n${observation}`;
}
writeTranscript("info", "stopping");
await callAgentRoute(target, "/baritone/stop").catch(() => undefined);
await callAgentRoute(target, "/reflexes", { autoEat: false, autoDefend: false, autoRespawn: false }).catch(() => undefined);
planner?.close();
process.exit(0);
