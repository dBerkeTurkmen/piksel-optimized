import assert from "node:assert/strict";
import { mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { MAXIMUM_TEXT_CHARACTERS, formatClientResponse, formatResponseText } from "../src/resultFormatting.ts";
import { routePathToToolName } from "../src/toolNaming.ts";

test("route paths become snake_case tool names", () => {
  assert.equal(routePathToToolName("/chat/send"), "chat_send");
  assert.equal(routePathToToolName("/players/count"), "players_count");
  assert.equal(routePathToToolName("/macro-run/start"), "macro_run_start");
  assert.equal(routePathToToolName("/screenshot"), "screenshot");
});

test("small JSON is pretty printed, large JSON is compact", () => {
  assert.equal(formatResponseText('{"a":1}'), '{\n  "a": 1\n}');
  const large = JSON.stringify({ items: Array.from({ length: 2000 }, (_, index) => index) });
  assert.ok(!formatResponseText(large).includes("\n"));
});

test("oversized text is truncated with a narrowing hint", () => {
  const text = formatResponseText("x".repeat(MAXIMUM_TEXT_CHARACTERS + 100));
  assert.ok(text.includes("[truncated:"));
  assert.ok(text.includes("Narrow the query"));
});

test("non-2xx responses are errors", () => {
  assert.equal(formatClientResponse(400, '{"error":"bad"}').isError, true);
  assert.equal(formatClientResponse(200, "{}").isError, false);
});

test("imagePath adds an image block only when the file exists", () => {
  const directory = mkdtempSync(join(tmpdir(), "mcp-image-"));
  const imagePath = join(directory, "shot.png");
  writeFileSync(imagePath, Buffer.from([1, 2, 3]));
  const withImage = formatClientResponse(200, JSON.stringify({ imagePath }));
  assert.equal(withImage.content.length, 2);
  assert.deepEqual(withImage.content[1], { type: "image", data: "AQID", mimeType: "image/png" });
  const missing = formatClientResponse(200, JSON.stringify({ imagePath: join(directory, "gone.png") }));
  assert.equal(missing.content.length, 1);
});
