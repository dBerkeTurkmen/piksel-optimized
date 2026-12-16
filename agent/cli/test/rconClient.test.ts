import assert from "node:assert/strict";
import { createServer, type AddressInfo, type Socket } from "node:net";
import { test } from "node:test";
import { decodeRconPackets, encodeRconPacket, RCON_TYPE_COMMAND, RCON_TYPE_LOGIN, RCON_TYPE_RESPONSE, runRconCommands, type RconPacket } from "../src/server/rconClient.ts";

test("a packet survives encode and decode, and a partial packet is kept as the rest", () => {
  const first = encodeRconPacket({ requestId: 7, type: RCON_TYPE_COMMAND, body: "list" });
  const second = encodeRconPacket({ requestId: 8, type: RCON_TYPE_RESPONSE, body: "çok uzun" });
  const decoded = decodeRconPackets(Buffer.concat([first, second.subarray(0, 5)]));
  assert.deepEqual(decoded.packets, [{ requestId: 7, type: RCON_TYPE_COMMAND, body: "list" }]);
  assert.equal(decoded.rest.length, 5);
  const completed = decodeRconPackets(Buffer.concat([decoded.rest, second.subarray(5)]));
  assert.deepEqual(completed.packets, [{ requestId: 8, type: RCON_TYPE_RESPONSE, body: "çok uzun" }]);
});

// Behaves like the vanilla server: replies to a command in two chunks and to an unknown type with one packet.
async function withFakeServer(password: string, run: (port: number) => Promise<void>): Promise<void> {
  const server = createServer((socket: Socket) => {
    let pending: Buffer<ArrayBufferLike> = Buffer.alloc(0);
    socket.on("data", (chunk: Buffer) => {
      const decoded = decodeRconPackets(Buffer.concat([pending, chunk]));
      pending = decoded.rest;
      for (const packet of decoded.packets) {
        const reply = (answer: RconPacket): boolean => socket.write(encodeRconPacket(answer));
        if (packet.type === RCON_TYPE_LOGIN) {
          reply({ requestId: packet.body === password ? packet.requestId : -1, type: RCON_TYPE_COMMAND, body: "" });
        } else if (packet.type === RCON_TYPE_COMMAND) {
          reply({ requestId: packet.requestId, type: RCON_TYPE_RESPONSE, body: `ran ${packet.body} ` });
          reply({ requestId: packet.requestId, type: RCON_TYPE_RESPONSE, body: "part two" });
        } else {
          reply({ requestId: packet.requestId, type: RCON_TYPE_RESPONSE, body: "Unknown request 0" });
        }
      }
    });
  });
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  try {
    await run((server.address() as AddressInfo).port);
  } finally {
    server.close();
  }
}

test("each command's output joins all its chunks, in order", async () => {
  await withFakeServer("secret", async (port) => {
    const outputs = await runRconCommands({ host: "127.0.0.1", port, password: "secret" }, ["list", "time query daytime"]);
    assert.deepEqual(outputs, ["ran list part two", "ran time query daytime part two"]);
  });
});

test("a wrong password is reported as such", async () => {
  await withFakeServer("secret", async (port) => {
    await assert.rejects(runRconCommands({ host: "127.0.0.1", port, password: "wrong" }, ["list"]), /wrong rcon.password/);
  });
});
