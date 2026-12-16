import assert from "node:assert/strict";
import { test } from "node:test";
import { agentClientTarget } from "../src/agentClient.ts";
import { runProgramSteps, summarizeRouteLatency } from "../src/programs/programRunner.ts";
import { AgentSession } from "../src/skills/agentSession.ts";
import { ensureMined, SkillFailure } from "../src/skills/basicSkills.ts";

// Answers routes from a handler instead of HTTP, still recording each call like the real session.
class ScriptedSession extends AgentSession {
  private readonly answer: (route: string, body: unknown) => unknown;

  constructor(answer: (route: string, body: unknown) => unknown) {
    super(agentClientTarget(1, "unused"));
    this.answer = answer;
  }

  override async call<Answer>(route: string, body: unknown = {}): Promise<Answer> {
    this.calls.push({ route, startedAtMs: 0, durationMs: 1, ok: true });
    return this.answer(route, body) as Answer;
  }
}

test("a program stops at the first failed step and reports it", async () => {
  const ran: string[] = [];
  const result = await runProgramSteps(new ScriptedSession(() => ({})), [
    { name: "first", run: async () => void ran.push("first") },
    { name: "second", run: async () => { throw new SkillFailure("no logs"); } },
    { name: "third", run: async () => void ran.push("third") },
  ]);
  assert.equal(result.ok, false);
  assert.deepEqual(ran, ["first"]);
  assert.deepEqual(result.steps.map((step) => [step.name, step.ok, step.error]), [["first", true, undefined], ["second", false, "no logs"]]);
});

test("route latency is summarized per route with median and maximum", () => {
  const latency = summarizeRouteLatency([
    { route: "/craft", startedAtMs: 0, durationMs: 30, ok: true },
    { route: "/craft", startedAtMs: 0, durationMs: 10, ok: true },
    { route: "/craft", startedAtMs: 0, durationMs: 20, ok: false, error: "x" },
  ]);
  assert.deepEqual(latency, [{ route: "/craft", calls: 3, failed: 1, p50Ms: 20, maxMs: 30 }]);
});

test("mining repeats for only the missing amount when Baritone spent some as scaffolding", async () => {
  let cobblestone = 0;
  const commands: string[] = [];
  const session = new ScriptedSession((route, body) => {
    if (route === "/inventory") {
      return { slots: cobblestone > 0 ? [{ item: { id: "minecraft:cobblestone", count: cobblestone } }] : [] };
    }
    const command = (body as { command: string }).command;
    commands.push(command);
    cobblestone += commands.length === 1 ? 2 : 1;
    return { state: "finished", accepted: true, elapsedMs: 1, messages: [] };
  });
  await ensureMined(session, "cobblestone", 3, ["stone"]);
  assert.deepEqual(commands, ["mine 3 stone", "mine 1 stone"]);
});
