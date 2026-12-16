# Piksel Agent

Let an AI assistant see and play your Minecraft game. Piksel Agent is a Fabric client mod with a local control API, an [MCP](https://modelcontextprotocol.io) server that turns that API into tools for Claude, ChatGPT or Codex, and a command-line player that keeps an agent playing on its own.

<p align="center"><img src="../docs/images/agent-demo.gif" width="600" alt="Piksel Agent chops a tree and crafts a crafting table on its own"></p>

It drives the real game client, so everything a player can do is in reach: walking and pathfinding, looking, mining and placing blocks, attacking, crafting, inventories and chests, server menus, signs, chat and commands. The assistant reads the game as data (state, inventory, nearby blocks and entities, scoreboard, boss bars, tab list, chat, events) and asks for a screenshot only when it needs to see.

## Safety

- The API listens on `127.0.0.1` only: nothing outside your computer can reach it.
- Every request needs a secret token. The mod writes it to `%USERPROFILE%\.pikselblok\agent-client-<port>.token` on first launch; the MCP server reads it from there.
- Sending raw network packets is off. To allow it, create `%USERPROFILE%\.pikselblok\agent-client.properties` with the line `allowPacketSend=true`.
- Many servers ban automated play. Using it on a server is your own risk.

## Setup

1. Install the mod. It is already in the [Piksel Optimized pack](../README.md#install); otherwise put the jar for your Minecraft version into `mods/` (needs Fabric API).
2. Install [Node.js](https://nodejs.org) 20 or newer.
3. Start the game, then add the MCP server to your assistant:

**Claude Desktop:** Settings → Developer → Edit Config, put this in `claude_desktop_config.json`, restart Claude:

```json
{
  "mcpServers": {
    "minecraft": {
      "command": "npx",
      "args": ["-y", "--package=https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/mcp/piksel-agent-mcp.tgz", "piksel-agent-mcp"]
    }
  }
}
```

**Claude Code** (on Windows the `cmd /c` is required):

```
claude mcp add minecraft -s user -- cmd /c npx -y --package=https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/mcp/piksel-agent-mcp.tgz piksel-agent-mcp
```

**ChatGPT desktop app / Codex:** add this to `%USERPROFILE%\.codex\config.toml`. ChatGPT in the browser cannot reach programs on your computer; the desktop app can.

```toml
[mcp_servers.minecraft]
command = "npx"
args = ["-y", "--package=https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/mcp/piksel-agent-mcp.tgz", "piksel-agent-mcp"]
```

Then ask something like "What is around me in Minecraft?".

- The pack's `options.txt` keeps the game running when its window loses focus, so the assistant can move the player while you type in the chat window. Without the pack, turn off **Pause on Lost Focus** (F3+P).
- Two games at once: start each with a different `-Dpikselblok.agentClientPort=<port>` (default 47811; if it is taken, the mod tries the next free one) and set `AGENT_CLIENT_PORT` in that MCP server's `env`.
- `GET http://127.0.0.1:47811/tools` lists every API route with its JSON schema.

## Command-line player

`agent/cli` keeps an agent playing without you in the loop: a planner (Claude Code or Codex on your own subscription, no API key) reads the game, sets goals and runs skills through the same API.

```sh
cd agent/cli && npm install                       # Node 24+
npm run play -- --server <name or address> --goal "<game mode and what to do>"
npm run say -- "go back to base"                  # a new instruction for the running agent
npm run say -- --stop
npm run server -- setup | start | stop | reset    # a local vanilla test server
```

## Build

```sh
./gradlew -p agent/mod build             # 26.4; other 26.x: -PminecraftVersion=26.3 -PfabricApiVersion=0.169.0+26.3
./gradlew -p agent/mod-1.21.11 build
cd agent/mcp && npm install && npm test
```

Part of [Piksel Optimized](../README.md). [PolyForm Noncommercial License 1.0.0](../LICENSE.md).
