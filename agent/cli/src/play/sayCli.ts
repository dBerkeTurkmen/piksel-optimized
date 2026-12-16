import { readFile } from "node:fs/promises";
import { homedir } from "node:os";
import { join } from "node:path";

// Same file playCli.ts writes; not imported from there because importing it would start a play session.
const PLAY_CONTROL_FILE = join(homedir(), ".pikselblok", "agent-player-play.json");

// A flag, not "/stop": Git Bash rewrites a leading-slash argument into a Windows path.
const text = process.argv[2] === "--stop" ? "/stop" : process.argv.slice(2).join(" ").trim();
if (text === "") {
  console.error('usage: npm run say -- "<instruction for the playing agent>"   or   npm run say -- --stop');
  process.exit(1);
}
const control = JSON.parse(await readFile(PLAY_CONTROL_FILE, "utf8")) as { controlPort: number; runDirectory: string };
const response = await fetch(`http://127.0.0.1:${control.controlPort}/`, { method: "POST", body: text });
console.log(`${response.status} ${(await response.text()).trim()}; transcript: ${join(control.runDirectory, "transcript.log")}`);
