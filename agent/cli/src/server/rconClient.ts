import { connect, type Socket } from "node:net";

// Source RCON as the vanilla server speaks it: little-endian int32 length, request id, type, then the body and two NULs.
export const RCON_TYPE_RESPONSE = 0;
export const RCON_TYPE_COMMAND = 2;
export const RCON_TYPE_LOGIN = 3;
const LOGIN_FAILED_REQUEST_ID = -1;

export interface RconPacket {
  readonly requestId: number;
  readonly type: number;
  readonly body: string;
}

export function encodeRconPacket(packet: RconPacket): Buffer {
  const body = Buffer.from(packet.body, "utf8");
  const buffer = Buffer.alloc(4 + 4 + 4 + body.length + 2);
  buffer.writeInt32LE(buffer.length - 4, 0);
  buffer.writeInt32LE(packet.requestId, 4);
  buffer.writeInt32LE(packet.type, 8);
  body.copy(buffer, 12);
  return buffer;
}

// Returns every complete packet at the front of `pending` and the bytes left over (a packet split across TCP reads).
export function decodeRconPackets(pending: Buffer<ArrayBufferLike>): { packets: RconPacket[]; rest: Buffer<ArrayBufferLike> } {
  const packets: RconPacket[] = [];
  let offset = 0;
  while (pending.length - offset >= 4) {
    const length = pending.readInt32LE(offset);
    if (pending.length - offset - 4 < length) {
      break;
    }
    const start = offset + 4;
    packets.push({
      requestId: pending.readInt32LE(start),
      type: pending.readInt32LE(start + 4),
      body: pending.toString("utf8", start + 8, start + length - 2),
    });
    offset = start + length;
  }
  return { packets, rest: pending.subarray(offset) };
}

export interface RconTarget {
  readonly host: string;
  readonly port: number;
  readonly password: string;
}

class RconConnection {
  private pending: Buffer<ArrayBufferLike> = Buffer.alloc(0);
  private readonly received: RconPacket[] = [];
  private waiter: (() => void) | undefined;
  private failure: Error | undefined;
  private readonly socket: Socket;

  constructor(socket: Socket) {
    this.socket = socket;
    socket.on("data", (chunk: Buffer) => {
      const decoded = decodeRconPackets(Buffer.concat([this.pending, chunk]));
      this.pending = decoded.rest;
      this.received.push(...decoded.packets);
      this.waiter?.();
    });
    const fail = (error: Error): void => {
      this.failure = error;
      this.waiter?.();
    };
    socket.on("error", fail);
    socket.on("close", () => fail(new Error("RCON connection closed")));
  }

  send(packet: RconPacket): void {
    this.socket.write(encodeRconPacket(packet));
  }

  async nextPacket(timeoutMs: number): Promise<RconPacket> {
    const deadline = Date.now() + timeoutMs;
    for (;;) {
      const packet = this.received.shift();
      if (packet !== undefined) {
        return packet;
      }
      if (this.failure !== undefined) {
        throw this.failure;
      }
      const remainingMs = deadline - Date.now();
      if (remainingMs <= 0) {
        throw new Error(`no RCON reply within ${timeoutMs} ms`);
      }
      await new Promise<void>((resolve) => {
        const timer = setTimeout(resolve, remainingMs);
        this.waiter = () => {
          clearTimeout(timer);
          resolve();
        };
      });
      this.waiter = undefined;
    }
  }
}

// Runs each command in order on one connection and returns their outputs. A long output arrives as several packets, so
// every command is followed by a dummy packet: the server answers unknown types in order, which marks the end.
export async function runRconCommands(target: RconTarget, commands: readonly string[], timeoutMs = 10_000): Promise<string[]> {
  const socket = connect({ host: target.host, port: target.port });
  await new Promise<void>((resolve, reject) => {
    socket.once("connect", resolve);
    socket.once("error", reject);
  });
  const connection = new RconConnection(socket);
  try {
    connection.send({ requestId: 1, type: RCON_TYPE_LOGIN, body: target.password });
    const login = await connection.nextPacket(timeoutMs);
    if (login.requestId === LOGIN_FAILED_REQUEST_ID) {
      throw new Error("RCON login refused: wrong rcon.password");
    }
    const outputs: string[] = [];
    let requestId = 2;
    for (const command of commands) {
      const commandId = requestId++;
      const endMarkerId = requestId++;
      connection.send({ requestId: commandId, type: RCON_TYPE_COMMAND, body: command });
      connection.send({ requestId: endMarkerId, type: RCON_TYPE_RESPONSE, body: "" });
      let output = "";
      for (;;) {
        const packet = await connection.nextPacket(timeoutMs);
        if (packet.requestId === endMarkerId) {
          break;
        }
        if (packet.requestId === commandId) {
          output += packet.body;
        }
      }
      outputs.push(output);
    }
    return outputs;
  } finally {
    socket.destroy();
  }
}
