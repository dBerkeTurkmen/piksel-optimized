import type { AgentSession } from "./agentSession.ts";

export interface BlockPosition {
  readonly x: number;
  readonly y: number;
  readonly z: number;
}

interface BaritoneRunAnswer {
  readonly state: "finished" | "never_started" | "timed_out";
  readonly accepted: boolean;
  readonly elapsedMs: number;
  readonly messages: readonly string[];
}

interface CraftAnswer {
  readonly ok: boolean;
  readonly gained: number;
  readonly stopReason: string;
}

interface InventoryAnswer {
  readonly slots?: readonly { readonly item: { readonly id: string; readonly count: number } }[];
}

interface PlaceAnswer {
  readonly placedAt: BlockPosition & { readonly id: string };
}

interface ContainerAnswer {
  readonly open: boolean;
  readonly menuType?: string;
}

export class SkillFailure extends Error {}

const withNamespace = (itemId: string): string => (itemId.includes(":") ? itemId : `minecraft:${itemId}`);

export async function inventoryCounts(session: AgentSession): Promise<Map<string, number>> {
  const inventory = await session.call<InventoryAnswer>("/inventory");
  const counts = new Map<string, number>();
  for (const slot of inventory.slots ?? []) {
    counts.set(slot.item.id, (counts.get(slot.item.id) ?? 0) + slot.item.count);
  }
  return counts;
}

export async function countItem(session: AgentSession, itemId: string): Promise<number> {
  return (await inventoryCounts(session)).get(withNamespace(itemId)) ?? 0;
}

// A Baritone command that must finish; "never_started" means Baritone refused it or found nothing to do.
export async function runBaritone(session: AgentSession, command: string, timeoutMs = 90_000): Promise<BaritoneRunAnswer> {
  const answer = await session.call<BaritoneRunAnswer>("/baritone/run", { command, timeoutMs }, timeoutMs + 10_000);
  if (answer.state !== "finished") {
    throw new SkillFailure(`baritone "${command}" ended ${answer.state}: ${answer.messages.slice(-3).join(" | ")}`);
  }
  return answer;
}

// Mines until the inventory holds `count` of `itemId`. Repeats because Baritone spends blocks such as cobblestone
// and dirt as scaffolding while it paths, so one "mine N" can end with fewer than N.
export async function ensureMined(session: AgentSession, itemId: string, count: number, blockIds: readonly string[], attempts = 3): Promise<void> {
  for (let attempt = 0; attempt < attempts; attempt++) {
    const have = await countItem(session, itemId);
    if (have >= count) {
      return;
    }
    await runBaritone(session, `mine ${count - have} ${blockIds.join(" ")}`);
  }
  const have = await countItem(session, itemId);
  if (have < count) {
    throw new SkillFailure(`still ${have}/${count} ${itemId} after ${attempts} mining attempts`);
  }
}

export async function craft(session: AgentSession, itemId: string, count = 1): Promise<void> {
  const answer = await session.call<CraftAnswer>("/craft", { item: itemId, count });
  if (!answer.ok) {
    throw new SkillFailure(`craft ${count} ${itemId}: gained ${answer.gained}, ${answer.stopReason}`);
  }
}

export async function placeBlock(session: AgentSession, itemId: string): Promise<BlockPosition> {
  const answer = await session.call<PlaceAnswer>("/world/place_block", { item: itemId });
  if (answer.placedAt.id !== withNamespace(itemId)) {
    throw new SkillFailure(`placing ${itemId} left ${answer.placedAt.id} at the target`);
  }
  return { x: answer.placedAt.x, y: answer.placedAt.y, z: answer.placedAt.z };
}

// Right-clicks the block and waits for the server to open its menu.
export async function openContainerAt(session: AgentSession, position: BlockPosition, expectedMenuType: string, timeoutMs = 3000): Promise<void> {
  await session.call("/world/use_on_block", { ...position });
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const container = await session.call<ContainerAnswer>("/inventory/container");
    if (container.open && container.menuType === withNamespace(expectedMenuType)) {
      return;
    }
    await new Promise((resolve) => setTimeout(resolve, 100));
  }
  throw new SkillFailure(`no ${expectedMenuType} menu opened at ${position.x} ${position.y} ${position.z}`);
}

export async function closeScreen(session: AgentSession): Promise<void> {
  await session.call("/close");
}
