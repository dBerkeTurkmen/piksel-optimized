import assert from "node:assert/strict";
import { test } from "node:test";
import { resolveServer, type ServerListEntry } from "../src/play/serverListLookup.ts";

const entries: ServerListEntry[] = [
  { name: "[TR] TürkSkyblock", address: "play.turkskyblock.com" },
  { name: "Ice Kingdom", address: "ice.example.net" },
  { name: "Craft Alpha", address: "alpha.example.net" },
  { name: "Craft Beta", address: "beta.example.net" },
];

test("a name matches without Turkish letters or case", () => {
  assert.equal(resolveServer("turkskyblock", entries).address, "play.turkskyblock.com");
  assert.equal(resolveServer("ICE", entries).address, "ice.example.net");
});

test("an address is used as given even when it is not in the list", () => {
  assert.deepEqual(resolveServer("mc.unknown.org:25566", entries), { name: "mc.unknown.org:25566", address: "mc.unknown.org:25566" });
});

test("an ambiguous or unknown name throws", () => {
  assert.throws(() => resolveServer("craft", entries), /several servers/);
  assert.throws(() => resolveServer("nothing", entries), /no server named/);
});
