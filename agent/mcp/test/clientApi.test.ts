import assert from "node:assert/strict";
import { mkdtempSync, mkdirSync, writeFileSync } from "node:fs";
import { createServer, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, before, test } from "node:test";
import { readBridgeConfig, type BridgeConfig } from "../src/bridgeConfig.ts";
import { fetchRoutes, postToRoute } from "../src/clientApi.ts";
import { buildToolList, findRoutePath } from "../src/toolCatalog.ts";

let fakeClient: Server;
let config: BridgeConfig;
let home: string;

before(async () => {
  fakeClient = createServer((request, response) => {
    if (request.url === "/tools") {
      response.end(JSON.stringify([{ path: "/chat/send", description: "Send chat", inputSchema: { type: "object" }, readOnly: false }]));
      return;
    }
    const chunks: Buffer[] = [];
    request.on("data", (chunk: Buffer) => chunks.push(chunk));
    request.on("end", () => {
      if (request.headers.authorization !== "Bearer secret") {
        response.statusCode = 401;
        response.end('{"error":"unauthorized"}');
        return;
      }
      response.end(JSON.stringify({ echoed: JSON.parse(Buffer.concat(chunks).toString()) }));
    });
  });
  await new Promise<void>((resolve) => fakeClient.listen(0, "127.0.0.1", resolve));
  const port = (fakeClient.address() as AddressInfo).port;
  home = mkdtempSync(join(tmpdir(), "mcp-home-"));
  mkdirSync(join(home, ".pikselblok"));
  config = readBridgeConfig({ AGENT_CLIENT_PORT: String(port) }, home);
});

after(() => fakeClient.close());

test("routes are listed and mapped to tools", async () => {
  const routes = await fetchRoutes(config);
  const tools = buildToolList(routes, config);
  assert.equal(tools[0]?.name, "chat_send");
  assert.equal(tools[0]?.annotations?.readOnlyHint, false);
  assert.equal(findRoutePath(routes, "chat_send"), "/chat/send");
});

test("an unreachable client yields only client_status", () => {
  assert.deepEqual(buildToolList(undefined, config).map((tool) => tool.name), ["client_status"]);
});

test("post sends the token and picks up a rewritten token after a 401", async () => {
  writeFileSync(config.tokenFile, "stale");
  const stale = await postToRoute(config, "/chat/send", { message: "hi" });
  assert.equal(stale.status, 401);
  writeFileSync(config.tokenFile, "secret\n");
  const fresh = await postToRoute(config, "/chat/send", { message: "hi" });
  assert.equal(fresh.status, 200);
  assert.deepEqual(JSON.parse(fresh.bodyText), { echoed: { message: "hi" } });
});
