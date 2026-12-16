import { appendFile, mkdir } from "node:fs/promises";
import { join } from "node:path";
import { parseArgs } from "node:util";
import { agentClientTarget, joinServer } from "../agentClient.ts";
import { TEST_SERVER_ADDRESS, testServerPaths } from "../server/testServerConfig.ts";
import { resetTestServer } from "../server/testServerLifecycle.ts";
import { AgentSession } from "../skills/agentSession.ts";
import { runProgramSteps, type ProgramStep } from "./programRunner.ts";
import { STONE_PICKAXE_STEPS } from "./stonePickaxeProgram.ts";

const PROGRAMS: Readonly<Record<string, readonly ProgramStep[]>> = {
  "stone-pickaxe": STONE_PICKAXE_STEPS,
};

const USAGE = `usage: npm run program -- <name> [--port 47815] [--runs 1] [--no-reset]
  programs: ${Object.keys(PROGRAMS).join(", ")}
  Each run resets the local test server (fixed seed, empty inventory) and rejoins the client first, unless --no-reset.
  One JSON line per run is appended to runs/<name>.jsonl.`;

const { positionals, values } = parseArgs({
  allowPositionals: true,
  options: {
    port: { type: "string", default: "47815" },
    runs: { type: "string", default: "1" },
    "no-reset": { type: "boolean", default: false },
  },
});
const programName = positionals[0] ?? "";
const steps = PROGRAMS[programName];
const port = Number(values.port);
const runCount = Number(values.runs);
if (steps === undefined || !Number.isInteger(port) || !Number.isInteger(runCount) || runCount < 1) {
  console.error(USAGE);
  process.exit(1);
}

const runsDirectory = join(import.meta.dirname, "..", "..", "runs");
await mkdir(runsDirectory, { recursive: true });
const logFile = join(runsDirectory, `${programName}.jsonl`);
let succeeded = 0;
for (let run = 1; run <= runCount; run++) {
  const target = agentClientTarget(port);
  if (!values["no-reset"]) {
    await resetTestServer(testServerPaths());
    await joinServer(target, TEST_SERVER_ADDRESS);
    // Chunks around spawn arrive just after the join; Baritone sees no logs until they do.
    await new Promise((resolve) => setTimeout(resolve, 2000));
  }
  const result = await runProgramSteps(new AgentSession(target), steps);
  succeeded += result.ok ? 1 : 0;
  await appendFile(logFile, `${JSON.stringify({ program: programName, run, at: new Date().toISOString(), ...result })}\n`);
  const failedStep = result.steps.find((step) => !step.ok);
  console.log(
    `run ${run}/${runCount}: ${result.ok ? "ok" : "FAILED"} in ${(result.durationMs / 1000).toFixed(1)} s` +
      (failedStep === undefined ? "" : ` at "${failedStep.name}": ${failedStep.error}`),
  );
  console.log(`  ${result.steps.map((step) => `${step.name} ${(step.durationMs / 1000).toFixed(1)}s`).join(", ")}`);
}
console.log(`${succeeded}/${runCount} runs succeeded; details in ${logFile}`);
process.exitCode = succeeded === runCount ? 0 : 1;
