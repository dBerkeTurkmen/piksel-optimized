import type { AgentSession } from "../skills/agentSession.ts";
import {
  closeScreen,
  countItem,
  craft,
  ensureMined,
  inventoryCounts,
  openContainerAt,
  placeBlock,
  runBaritone,
  SkillFailure,
} from "../skills/basicSkills.ts";
import type { ProgramStep } from "./programRunner.ts";

const LOG_TYPES = ["oak", "birch", "spruce", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"] as const;
const LOG_BLOCKS = LOG_TYPES.map((type) => `${type}_log`);
// 4 logs = 16 planks: two crafting tables 8, sticks 2, wooden pickaxe 3, three spare.
const LOGS_NEEDED = 4;

// Logs of any kind are mined, so the planks recipe follows whichever log the inventory holds.
async function craftPlanksFromEveryLog(session: AgentSession): Promise<void> {
  const counts = await inventoryCounts(session);
  for (const type of LOG_TYPES) {
    const logs = counts.get(`minecraft:${type}_log`) ?? 0;
    if (logs > 0) {
      await craft(session, `${type}_planks`, logs * 4);
    }
  }
}

async function countAnyLog(session: AgentSession): Promise<number> {
  const counts = await inventoryCounts(session);
  return LOG_BLOCKS.reduce((total, block) => total + (counts.get(`minecraft:${block}`) ?? 0), 0);
}

// Empty inventory to a stone pickaxe with no planner: the Phase 1 exit test of docs/AGENT_PLAYER_PLAN.md.
export const STONE_PICKAXE_STEPS: readonly ProgramStep[] = [
  {
    name: "mine logs",
    run: async (session) => {
      for (let attempt = 0; attempt < 3 && (await countAnyLog(session)) < LOGS_NEEDED; attempt++) {
        await runBaritone(session, `mine ${LOGS_NEEDED - (await countAnyLog(session))} ${LOG_BLOCKS.join(" ")}`);
      }
      if ((await countAnyLog(session)) < LOGS_NEEDED) {
        throw new SkillFailure(`fewer than ${LOGS_NEEDED} logs after 3 attempts`);
      }
    },
  },
  { name: "craft planks", run: craftPlanksFromEveryLog },
  // A second table instead of carrying the first: picking it back up failed when it stood where Baritone found no path.
  { name: "craft two crafting tables", run: (session) => craft(session, "crafting_table", 2) },
  { name: "craft sticks", run: (session) => craft(session, "stick", 4) },
  {
    name: "craft wooden pickaxe at a placed table",
    run: async (session) => {
      const table = await placeBlock(session, "crafting_table");
      await openContainerAt(session, table, "crafting");
      await craft(session, "wooden_pickaxe");
      await closeScreen(session);
    },
  },
  { name: "mine cobblestone", run: (session) => ensureMined(session, "cobblestone", 3, ["stone"]) },
  {
    name: "craft stone pickaxe at a placed table",
    run: async (session) => {
      const table = await placeBlock(session, "crafting_table");
      await openContainerAt(session, table, "crafting");
      await craft(session, "stone_pickaxe");
      await closeScreen(session);
      if ((await countItem(session, "stone_pickaxe")) < 1) {
        throw new SkillFailure("no stone pickaxe in the inventory at the end");
      }
    },
  },
];
