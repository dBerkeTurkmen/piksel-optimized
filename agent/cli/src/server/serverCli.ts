import { agentClientTarget, joinServer } from "../agentClient.ts";
import { runRconCommands } from "./rconClient.ts";
import { TEST_SERVER_ADDRESS, TEST_SERVER_RCON, testServerPaths } from "./testServerConfig.ts";
import { downloadServerJar, isRconReachable, resetTestServer, startTestServer, stopTestServer } from "./testServerLifecycle.ts";

const USAGE = `usage: npm run server -- <command>
  setup                     download the vanilla server jar (checked against Mojang's sha1)
  start | stop | status
  reset [--join <port>]     stop, delete the world, start on the fixed seed; with --join, reconnect that agent client
  rcon <command...>         run one server command, e.g. rcon give DBT1337 stone_pickaxe`;

function readJoinPort(argumentsAfterCommand: readonly string[]): number | undefined {
  const flagIndex = argumentsAfterCommand.indexOf("--join");
  if (flagIndex === -1) {
    return undefined;
  }
  const port = Number(argumentsAfterCommand[flagIndex + 1]);
  if (!Number.isInteger(port)) {
    throw new Error("--join needs the agent client's control port, e.g. --join 47815");
  }
  return port;
}

async function runServerCommand(command: string | undefined, rest: readonly string[]): Promise<string> {
  const paths = testServerPaths();
  switch (command) {
    case "setup":
      return downloadServerJar(paths);
    case "start":
      return startTestServer(paths);
    case "stop":
      return stopTestServer(paths);
    case "status":
      return (await isRconReachable()) ? `running at ${TEST_SERVER_ADDRESS}` : "not running";
    case "reset": {
      const joinPort = readJoinPort(rest);
      const startedAt = Date.now();
      const reset = await resetTestServer(paths);
      if (joinPort === undefined) {
        return reset;
      }
      const joinMs = await joinServer(agentClientTarget(joinPort), TEST_SERVER_ADDRESS);
      return `${reset}; client ${joinPort} joined in ${joinMs} ms; total ${Date.now() - startedAt} ms`;
    }
    case "rcon": {
      const [output] = await runRconCommands(TEST_SERVER_RCON, [rest.join(" ")]);
      return output ?? "";
    }
    default:
      throw new Error(USAGE);
  }
}

const [command, ...rest] = process.argv.slice(2);
try {
  console.log(await runServerCommand(command, rest));
} catch (error) {
  console.error(error instanceof Error ? error.message : String(error));
  process.exitCode = 1;
}
