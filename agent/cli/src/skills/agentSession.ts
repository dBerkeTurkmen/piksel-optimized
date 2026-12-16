import { callAgentRoute, type AgentClientTarget } from "../agentClient.ts";

export interface RouteCallRecord {
  readonly route: string;
  readonly startedAtMs: number;
  readonly durationMs: number;
  readonly ok: boolean;
  readonly error?: string;
}

// One agent client plus a record of every route call and how long it took, so a run's latency can be read afterwards.
export class AgentSession {
  readonly target: AgentClientTarget;
  readonly calls: RouteCallRecord[] = [];

  constructor(target: AgentClientTarget) {
    this.target = target;
  }

  async call<Answer>(route: string, body: unknown = {}, timeoutMs = 60_000): Promise<Answer> {
    const startedAtMs = Date.now();
    try {
      const answer = (await callAgentRoute(this.target, route, body, timeoutMs)) as Answer;
      this.calls.push({ route, startedAtMs, durationMs: Date.now() - startedAtMs, ok: true });
      return answer;
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      this.calls.push({ route, startedAtMs, durationMs: Date.now() - startedAtMs, ok: false, error: message });
      throw error;
    }
  }
}
