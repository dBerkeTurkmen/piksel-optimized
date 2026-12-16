import type { AgentSession, RouteCallRecord } from "../skills/agentSession.ts";

export interface ProgramStep {
  readonly name: string;
  readonly run: (session: AgentSession) => Promise<void>;
}

export interface StepResult {
  readonly name: string;
  readonly ok: boolean;
  readonly durationMs: number;
  readonly error?: string;
}

export interface RouteLatency {
  readonly route: string;
  readonly calls: number;
  readonly failed: number;
  readonly p50Ms: number;
  readonly maxMs: number;
}

export interface ProgramRunResult {
  readonly ok: boolean;
  readonly durationMs: number;
  readonly steps: StepResult[];
  readonly routeLatency: RouteLatency[];
}

// Stops at the first failed step: later steps depend on what earlier ones produced.
export async function runProgramSteps(session: AgentSession, steps: readonly ProgramStep[]): Promise<ProgramRunResult> {
  const startedAt = Date.now();
  const results: StepResult[] = [];
  for (const step of steps) {
    const stepStartedAt = Date.now();
    try {
      await step.run(session);
      results.push({ name: step.name, ok: true, durationMs: Date.now() - stepStartedAt });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      results.push({ name: step.name, ok: false, durationMs: Date.now() - stepStartedAt, error: message });
      break;
    }
  }
  return {
    ok: results.length === steps.length && results.every((result) => result.ok),
    durationMs: Date.now() - startedAt,
    steps: results,
    routeLatency: summarizeRouteLatency(session.calls),
  };
}

export function summarizeRouteLatency(calls: readonly RouteCallRecord[]): RouteLatency[] {
  const byRoute = new Map<string, RouteCallRecord[]>();
  for (const call of calls) {
    byRoute.set(call.route, [...(byRoute.get(call.route) ?? []), call]);
  }
  return [...byRoute.entries()].map(([route, routeCalls]) => {
    const durations = routeCalls.map((call) => call.durationMs).sort((left, right) => left - right);
    return {
      route,
      calls: routeCalls.length,
      failed: routeCalls.filter((call) => !call.ok).length,
      p50Ms: durations[Math.floor((durations.length - 1) / 2)] ?? 0,
      maxMs: durations[durations.length - 1] ?? 0,
    };
  });
}
