import { readFile } from "node:fs/promises";
import { homedir } from "node:os";
import { join } from "node:path";

export interface ServerListEntry {
  readonly name: string;
  readonly address: string;
}

// The shared multiplayer list every Prism instance links to (see the piksel-optimized pack).
export const SHARED_SERVER_LIST = join(homedir(), ".pikselblok", "shared-server-list", "servers.dat");

type NbtValue = number | bigint | string | NbtValue[] | { [name: string]: NbtValue } | Int8Array;

// Just enough of uncompressed big-endian NBT to read servers.dat.
class NbtReader {
  private offset = 0;
  private readonly bytes: Buffer;

  constructor(bytes: Buffer) {
    this.bytes = bytes;
  }

  readRoot(): NbtValue {
    const type = this.bytes.readUInt8(this.offset++);
    this.readString();
    return this.readPayload(type);
  }

  private readString(): string {
    const length = this.bytes.readUInt16BE(this.offset);
    this.offset += 2;
    const text = this.bytes.toString("utf8", this.offset, this.offset + length);
    this.offset += length;
    return text;
  }

  private readPayload(type: number): NbtValue {
    const bytes = this.bytes;
    const advance = (size: number): number => {
      const start = this.offset;
      this.offset += size;
      return start;
    };
    switch (type) {
      case 1:
        return bytes.readInt8(advance(1));
      case 2:
        return bytes.readInt16BE(advance(2));
      case 3:
        return bytes.readInt32BE(advance(4));
      case 4:
        return bytes.readBigInt64BE(advance(8));
      case 5:
        return bytes.readFloatBE(advance(4));
      case 6:
        return bytes.readDoubleBE(advance(8));
      case 7: {
        const length = bytes.readInt32BE(advance(4));
        return new Int8Array(bytes.subarray(advance(length), this.offset));
      }
      case 8:
        return this.readString();
      case 9: {
        const elementType = bytes.readUInt8(advance(1));
        const length = bytes.readInt32BE(advance(4));
        return Array.from({ length }, () => this.readPayload(elementType));
      }
      case 10: {
        const compound: { [name: string]: NbtValue } = {};
        for (;;) {
          const childType = bytes.readUInt8(advance(1));
          if (childType === 0) {
            return compound;
          }
          const name = this.readString();
          compound[name] = this.readPayload(childType);
        }
      }
      case 11: {
        const length = bytes.readInt32BE(advance(4));
        return Array.from({ length }, () => bytes.readInt32BE(advance(4)));
      }
      case 12: {
        const length = bytes.readInt32BE(advance(4));
        return Array.from({ length }, () => bytes.readBigInt64BE(advance(8)));
      }
      default:
        throw new Error(`unknown NBT tag type ${type} at byte ${this.offset}`);
    }
  }
}

// Server names carry colour codes (§x) in some lists.
const plainName = (name: string): string => name.replace(/§./g, "").trim();

export function parseServerList(bytes: Buffer): ServerListEntry[] {
  const root = new NbtReader(bytes).readRoot() as { servers?: { name?: string; ip?: string }[] };
  return (root.servers ?? [])
    .filter((server) => typeof server.ip === "string")
    .map((server) => ({ name: plainName(server.name ?? ""), address: server.ip ?? "" }));
}

const TURKISH_TO_ASCII: Readonly<Record<string, string>> = { ç: "c", ğ: "g", ı: "i", ö: "o", ş: "s", ü: "u" };

// Folds Turkish letters to ASCII so "turkskyblock" finds "TürkSkyblock" and "ice" finds "Ice" (tr lowercases I to ı).
const normalize = (text: string): string =>
  text
    .toLocaleLowerCase("tr")
    .replace(/[çğıöşü]/g, (letter) => TURKISH_TO_ASCII[letter] ?? letter)
    .replace(/[^a-z0-9]/g, "");

// An address is used as given; a name is matched against the shared list: exact, then prefix, then substring.
export function resolveServer(query: string, entries: readonly ServerListEntry[]): ServerListEntry {
  if (/[.:]/.test(query)) {
    return entries.find((entry) => entry.address === query) ?? { name: query, address: query };
  }
  const wanted = normalize(query);
  const matchers: ((entry: ServerListEntry) => boolean)[] = [
    (entry) => normalize(entry.name) === wanted,
    (entry) => normalize(entry.name).startsWith(wanted),
    (entry) => normalize(entry.name).includes(wanted) || normalize(entry.address).includes(wanted),
  ];
  for (const matches of matchers) {
    const found = entries.filter(matches);
    if (found.length === 1 && found[0] !== undefined) {
      return found[0];
    }
    if (found.length > 1) {
      throw new Error(`"${query}" matches several servers: ${found.slice(0, 8).map((entry) => `${entry.name} (${entry.address})`).join(", ")}`);
    }
  }
  throw new Error(`no server named "${query}" in ${SHARED_SERVER_LIST}; pass the address instead`);
}

export async function readSharedServerList(): Promise<ServerListEntry[]> {
  return parseServerList(await readFile(SHARED_SERVER_LIST));
}
