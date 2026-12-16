import type { AgentClientTarget } from "../agentClient.ts";
import { callAgentRoute } from "../agentClient.ts";

interface ChatLine {
  readonly sequence: number;
  readonly kind: string;
  readonly text: string;
}

interface LoggedEvent {
  readonly sequence: number;
  readonly type: string;
  readonly payload: unknown;
}

interface ClientState {
  readonly server: string | null;
  readonly connected: boolean;
  readonly player?: {
    readonly x: number;
    readonly y: number;
    readonly z: number;
    readonly health: number;
    readonly food: number;
    readonly dimension: string;
    readonly selectedHotbarSlot: number;
    readonly inventory: readonly { readonly id: string; readonly count: number; readonly slot: number }[];
  };
  readonly screen: { readonly open?: boolean; readonly title?: string; readonly type?: string };
}

interface HudState {
  readonly actionBar?: { readonly visible: boolean; readonly text?: string };
}

interface CompactContainer {
  readonly open: boolean;
  readonly title?: string;
  readonly containerSlots?: readonly string[];
  readonly decorationSlotsHidden?: number;
}

interface ReflexAnswer {
  readonly log: readonly { readonly sequence: number; readonly text: string }[];
}

interface SidebarState {
  readonly sidebar?: { readonly title?: string; readonly lines?: readonly { readonly text?: string }[] };
}

// Events the planner learns nothing new from: chat and system lines come from the chat log, the action bar from the
// HUD, and the rest is noise at this level. Titles stay, because they vanish before the next look.
const QUIET_EVENT_TYPES = new Set([
  "chat",
  "system_message",
  "action_bar",
  "player_listed",
  "player_unlisted",
  "teleported",
  "health_change",
  "player_entity_spawned",
  "player_entity_removed",
]);
const MAX_CHAT_LINES = 30;
const MAX_EVENTS = 15;
const MAX_LINE_LENGTH = 220;

const clip = (text: string): string => (text.length > MAX_LINE_LENGTH ? `${text.slice(0, MAX_LINE_LENGTH)}…` : text);

// Builds the short "what changed" text sent to the planner after every turn, so it does not spend tool calls just to
// look around. Remembers what it already reported: chat and events by sequence, the sidebar by content.
export class GameObserver {
  private lastChatSequence = 0;
  private lastEventSequence = -1;
  private lastSidebar = "";
  private lastReflexSequence = 0;
  private readonly target: AgentClientTarget;

  constructor(target: AgentClientTarget) {
    this.target = target;
  }

  async skipBacklog(): Promise<void> {
    const chat = (await callAgentRoute(this.target, "/chat/log", { after: 0 })) as ChatLine[];
    this.lastChatSequence = chat.at(-1)?.sequence ?? 0;
    const events = (await callAgentRoute(this.target, "/events", { afterSequence: -1 })) as { latestSequence: number };
    this.lastEventSequence = events.latestSequence;
    const reflexes = (await callAgentRoute(this.target, "/reflexes", { afterSequence: 0 })) as ReflexAnswer;
    this.lastReflexSequence = reflexes.log.at(-1)?.sequence ?? 0;
  }

  async describeChanges(): Promise<string> {
    const lines: string[] = [];
    const state = (await callAgentRoute(this.target, "/state")) as ClientState;
    if (!state.connected || state.player === undefined) {
      lines.push(`Client: NOT connected to a server (screen: ${state.screen.title ?? "none"}).`);
    } else {
      const player = state.player;
      const held = player.inventory.find((item) => item.slot === 36 + player.selectedHotbarSlot);
      lines.push(
        `Client: on ${state.server}, ${player.dimension} at ${Math.floor(player.x)} ${Math.floor(player.y)} ${Math.floor(player.z)},` +
          ` health ${player.health}/20, food ${player.food}/20, holding ${held === undefined ? "nothing" : `${held.count} ${held.id}`},` +
          ` ${player.inventory.length} inventory stacks, open screen: ${state.screen.open === true || state.screen.title !== undefined ? (state.screen.title ?? state.screen.type ?? "yes") : "none"}.`,
      );
      const container = (await callAgentRoute(this.target, "/inventory/container", { compact: true })) as CompactContainer;
      if (container.open) {
        lines.push(
          `Open menu "${container.title ?? "?"}" (click a slot by its number; ${container.decorationSlotsHidden ?? 0} decoration slots hidden):`,
          ...(container.containerSlots ?? []).map((slot) => `  ${slot}`),
        );
      }
      const hud = (await callAgentRoute(this.target, "/screen/hud")) as HudState;
      if (hud.actionBar?.visible === true && hud.actionBar.text !== undefined) {
        lines.push(`Action bar: ${clip(hud.actionBar.text)}`);
      }
      const scoreboard = (await callAgentRoute(this.target, "/scoreboard")) as SidebarState;
      const sidebar = scoreboard.sidebar === undefined ? "" : [scoreboard.sidebar.title ?? "", ...(scoreboard.sidebar.lines ?? []).map((line) => line.text ?? "")].join(" | ");
      if (sidebar !== this.lastSidebar) {
        lines.push(sidebar === "" ? "Sidebar: gone." : `Sidebar now: ${clip(sidebar)}`);
        this.lastSidebar = sidebar;
      }
    }
    const chat = (await callAgentRoute(this.target, "/chat/log", { after: this.lastChatSequence })) as ChatLine[];
    if (chat.length > 0) {
      this.lastChatSequence = chat.at(-1)?.sequence ?? this.lastChatSequence;
      const shown = chat.slice(-MAX_CHAT_LINES);
      lines.push(`New chat (${chat.length}${chat.length > shown.length ? `, last ${shown.length} shown` : ""}):`);
      lines.push(...shown.map((line) => `  [${line.kind}] ${clip(line.text)}`));
    }
    const events = (await callAgentRoute(this.target, "/events", { afterSequence: this.lastEventSequence, limit: 200 })) as {
      events: LoggedEvent[];
      latestSequence: number;
    };
    this.lastEventSequence = events.latestSequence;
    const notable = events.events.filter((event) => !QUIET_EVENT_TYPES.has(event.type)).slice(-MAX_EVENTS);
    if (notable.length > 0) {
      lines.push("Events:", ...notable.map((event) => `  ${event.type} ${clip(JSON.stringify(event.payload))}`));
    }
    const reflexes = (await callAgentRoute(this.target, "/reflexes", { afterSequence: this.lastReflexSequence })) as ReflexAnswer;
    if (reflexes.log.length > 0) {
      this.lastReflexSequence = reflexes.log.at(-1)?.sequence ?? this.lastReflexSequence;
      lines.push(`Reflexes: ${reflexes.log.map((entry) => entry.text).join("; ")}`);
    }
    return lines.join("\n");
  }
}
