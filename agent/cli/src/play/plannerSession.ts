import { spawn, type ChildProcessWithoutNullStreams } from "node:child_process";
import { createInterface } from "node:readline";

export interface PlannerSessionOptions {
  readonly model: string;
  readonly mcpConfigFile: string;
  readonly systemPromptFile: string;
  readonly workingDirectory: string;
}

export interface TurnResult {
  readonly ok: boolean;
  readonly toolCalls: number;
  readonly interrupted: boolean;
  readonly finalText: string;
  readonly errorText?: string;
}

type ContentBlock =
  | { readonly type: "text"; readonly text: string }
  | { readonly type: "tool_use"; readonly name: string; readonly input: unknown }
  | { readonly type: "tool_result"; readonly content: unknown; readonly is_error?: boolean }
  | { readonly type: string };

interface StreamMessage {
  readonly type: string;
  readonly subtype?: string;
  readonly mcp_servers?: readonly { readonly name: string; readonly status: string }[];
  readonly result?: string;
  readonly message?: { readonly content?: readonly ContentBlock[] | string };
}

export type TranscriptWriter = (kind: "ai" | "tool" | "result" | "info", text: string) => void;

// One long-lived Claude Code process in headless stream-json mode on the owner's subscription (no API key). Each
// sendTurn is one user message; the promise settles when Claude ends that turn. interrupt() stops the running turn,
// which is how an operator message gets in without waiting.
export class PlannerSession {
  private readonly child: ChildProcessWithoutNullStreams;
  private settleTurn: ((result: TurnResult) => void) | undefined;
  private lastText = "";
  private interruptRequested = false;
  private toolCalls = 0;
  // From the init message: "connected", "failed", ... for the minecraft MCP server.
  minecraftToolsStatus = "unknown";
  private readonly writeTranscript: TranscriptWriter;
  exited = false;

  constructor(options: PlannerSessionOptions, writeTranscript: TranscriptWriter) {
    this.writeTranscript = writeTranscript;
    this.child = spawn(
      "claude",
      [
        "-p",
        "--input-format", "stream-json",
        "--output-format", "stream-json",
        "--verbose",
        "--model", options.model,
        "--mcp-config", options.mcpConfigFile,
        "--strict-mcp-config",
        "--allowedTools", "mcp__minecraft",
        // The player needs the game only; no shell or file tools.
        "--disallowedTools", "Bash", "PowerShell", "Edit", "Write", "NotebookEdit", "Task", "Agent", "WebFetch", "WebSearch",
        "--append-system-prompt-file", options.systemPromptFile,
      ],
      { cwd: options.workingDirectory, stdio: ["pipe", "pipe", "pipe"] },
    );
    createInterface({ input: this.child.stdout }).on("line", (line) => this.onLine(line));
    createInterface({ input: this.child.stderr }).on("line", (line) => this.writeTranscript("info", `claude stderr: ${line}`));
    this.child.on("exit", (code) => {
      this.exited = true;
      this.writeTranscript("info", `claude exited with code ${code}`);
      this.settleTurn?.({
        ok: false,
        toolCalls: this.toolCalls,
        interrupted: false,
        finalText: this.lastText,
        errorText: `claude exited (${code})`,
      });
      this.settleTurn = undefined;
    });
  }

  sendTurn(text: string): Promise<TurnResult> {
    if (this.settleTurn !== undefined) {
      throw new Error("a turn is already running");
    }
    this.lastText = "";
    this.interruptRequested = false;
    this.toolCalls = 0;
    return new Promise((resolve) => {
      this.settleTurn = resolve;
      this.write({ type: "user", message: { role: "user", content: text } });
    });
  }

  get turnRunning(): boolean {
    return this.settleTurn !== undefined;
  }

  interrupt(): void {
    if (this.settleTurn !== undefined) {
      this.interruptRequested = true;
      this.write({ type: "control_request", request_id: `interrupt-${Date.now()}`, request: { subtype: "interrupt" } });
    }
  }

  close(): void {
    this.child.stdin.end();
  }

  private write(message: unknown): void {
    this.child.stdin.write(`${JSON.stringify(message)}\n`);
  }

  private onLine(line: string): void {
    let message: StreamMessage;
    try {
      message = JSON.parse(line) as StreamMessage;
    } catch {
      return;
    }
    const content = typeof message.message?.content === "string" ? [] : (message.message?.content ?? []);
    if (message.type === "system" && message.subtype === "init") {
      this.minecraftToolsStatus = message.mcp_servers?.find((mcpServer) => mcpServer.name === "minecraft")?.status ?? "missing";
    } else if (message.type === "assistant") {
      for (const block of content) {
        if (block.type === "text" && "text" in block && block.text.trim() !== "") {
          this.lastText = block.text.trim();
          this.writeTranscript("ai", this.lastText);
        } else if (block.type === "tool_use" && "name" in block) {
          this.toolCalls++;
          this.writeTranscript("tool", `${block.name.replace(/^mcp__minecraft__/, "")} ${JSON.stringify(block.input)}`);
        }
      }
    } else if (message.type === "user") {
      for (const block of content) {
        if (block.type === "tool_result" && "content" in block) {
          const text = typeof block.content === "string" ? block.content : JSON.stringify(block.content);
          this.writeTranscript("result", `${block.is_error === true ? "ERROR " : ""}${text}`);
        }
      }
    } else if (message.type === "result") {
      const settle = this.settleTurn;
      this.settleTurn = undefined;
      const ok = message.subtype === "success";
      settle?.({
        ok,
        toolCalls: this.toolCalls,
        interrupted: !ok && this.interruptRequested,
        finalText: message.result ?? this.lastText,
        ...(ok ? {} : { errorText: `${message.subtype ?? "error"}: ${message.result ?? ""}` }),
      });
    }
  }
}
