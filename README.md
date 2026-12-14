# Piksel Optimized

Minecraft 26.4 Fabric performance and visuals modpack, based on Fabulously Optimized. ViaFabricPlus is included, so you can also join servers on older versions.

**Moved from 1.21.11 to 26.4 on 2026-12-14.** If you imported the pack before that, the old instance no longer starts: delete it in Prism and import the zip again (step 2 below).

## Install (Prism Launcher)

1. Install [Prism Launcher](https://prismlauncher.org) and sign in with your Microsoft account.
2. Choose **Add Instance → Import**, paste this address and press OK:
   `https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/prism/Piksel-Optimized.zip`
3. Press **Launch**. On the first launch a small window downloads the mods, then the game starts.

Updates arrive by themselves: the pack is checked on every launch and anything new is downloaded.

## Let an AI assistant play (MCP)

The pack includes the agent client: a mod that lets an AI assistant (Claude, ChatGPT, Codex) see the game and control the player through MCP. It only listens on your own computer (`127.0.0.1`) and every request needs a secret token that the mod writes to `%USERPROFILE%\.pikselblok\` on first launch.

Needs [Node.js](https://nodejs.org) 20 or newer. Start the game first, then add the server to your assistant:

**Claude Desktop:** Settings → Developer → Edit Config, and put this in `claude_desktop_config.json`, then restart Claude:

```json
{
  "mcpServers": {
    "minecraft": {
      "command": "npx",
      "args": ["-y", "--package=https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/mcp/piksel-minecraft-mcp.tgz", "piksel-minecraft-mcp"]
    }
  }
}
```

**Claude Code** (on Windows the `cmd /c` is required):

```
claude mcp add minecraft -s user -- cmd /c npx -y --package=https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/mcp/piksel-minecraft-mcp.tgz piksel-minecraft-mcp
```

**ChatGPT desktop app / Codex:** add this to `%USERPROFILE%\.codex\config.toml`. ChatGPT on the web cannot reach programs on your computer, only the desktop app can.

```toml
[mcp_servers.minecraft]
command = "npx"
args = ["-y", "--package=https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/mcp/piksel-minecraft-mcp.tgz", "piksel-minecraft-mcp"]
```

Then ask the assistant something like "What is around me in Minecraft?". Tips:

- Sending raw network packets is off. To allow it, create `%USERPROFILE%\.pikselblok\agent-client.properties` with the line `allowPacketSend=true`.
- The game does not pause when you switch windows, so the assistant can keep moving the player while you are in the chat window.
- Many servers ban automated play. Using this on a server is your own risk.
