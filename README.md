<p align="center">
  <img src="prism/instance/piksel-optimized.png" width="96" alt="Piksel Optimized icon">
</p>

<h1 align="center">Piksel Optimized</h1>

<p align="center">
  <b>A fast Fabric modpack for server admins, server developers and players: a better multiplayer screen, and an AI that can play with you.</b><br>
  Minecraft 1.21.11 to 26.4 · Prism Launcher · updates itself on every launch
</p>

<p align="center">
  <a href="#install"><img src="https://img.shields.io/badge/Minecraft-26.4-3c8527?style=flat-square" alt="Minecraft 26.4"></a>
  <a href="#install"><img src="https://img.shields.io/badge/also-26.3%20%C2%B7%2026.2%20%C2%B7%2026.1.2%20%C2%B7%201.21.11-5b7d3a?style=flat-square" alt="Also 26.3, 26.2, 26.1.2, 1.21.11"></a>
  <img src="https://img.shields.io/badge/loader-Fabric-dbd0b4?style=flat-square" alt="Fabric">
  <a href="pack/pack.toml"><img src="https://img.shields.io/badge/dynamic/toml?url=https%3A%2F%2Fraw.githubusercontent.com%2FdBerkeTurkmen%2Fpiksel-optimized%2Fmain%2Fpack%2Fpack.toml&query=%24.version&label=pack&style=flat-square" alt="Pack version"></a>
  <a href="https://github.com/dBerkeTurkmen/piksel-optimized/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/dBerkeTurkmen/piksel-optimized/build.yml?branch=main&style=flat-square&label=build" alt="Build"></a>
  <a href="LICENSE.md"><img src="https://img.shields.io/badge/license-PolyForm%20Noncommercial-blue?style=flat-square" alt="License"></a>
</p>

<p align="center">
  <img src="docs/images/server-browser.png" alt="The Piksel Optimized multiplayer screen: region tabs, live player counts, filters" width="900">
</p>

## What you get

| | |
|---|---|
| **The pack** | About 40 mods on top of [Fabulously Optimized](https://github.com/Fabulously-Optimized/fabulously-optimized), kept to performance and a few useful tools: Sodium, Lithium, Iris shaders, entity culling, Entity View Distance, zoom, Jade, Crash Assistant and more. No purely cosmetic mods, and nothing that hides what the server really sends (see [Differences from vanilla](#differences-from-vanilla)). Seven shader packs ready to pick. |
| **Piksel Optimized** (mod) | Replaces the multiplayer screen with a server browser. Comes with about 3000 servers from 10 regions, filtered for fakes and scams. |
| **Piksel Agent** (mod + MCP) | Lets Claude, ChatGPT or Codex see your game and play it: walk, fly, fight, mine, craft, build schematics, chat, open menus. Runs only on your own computer. [Read more](agent/README.md). |

## Install

1. Install [Prism Launcher](https://prismlauncher.org) and sign in with your Microsoft account.
2. **Add Instance → Import**, paste the address of the edition you want, press OK:

   | Edition | Import address |
   |---|---|
   | **26.4** (recommended) | `https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/prism/Piksel-Optimized.zip` |
   | **26.3** | `https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/prism/Piksel-Optimized-26.3.zip` |
   | **26.2** | `https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/prism/Piksel-Optimized-26.2.zip` |
   | **26.1.2** (also for 26.1 and 26.1.1) | `https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/prism/Piksel-Optimized-26.1.2.zip` |
   | **1.21.11** | `https://github.com/dBerkeTurkmen/piksel-optimized/raw/main/prism/Piksel-Optimized-1.21.11.zip` |

3. Press **Launch**. The first launch downloads the mods in a small window, then the game starts.

Every later launch checks GitHub and downloads what changed, so you never update by hand. Your own settings (`options.txt`) and server list are never overwritten. All editions can be installed side by side.

### Which edition?

| | 26.4 | 26.1.2, 26.2, 26.3 | 1.21.11 |
|---|---|---|---|
| Servers it can join | those that accept 26.4 | those that accept that release | those that accept 1.21.11 |
| Extra mods | | BetterF3, Cubes Without Borders, FastQuit, Paginated Advancements, Language Reload, Remove Reloading Screen, zfastnoise, AudioThrottle (no 26.4 build yet); zfastsurface on 26.2 and 26.3 | the same extras, without zfastsurface |

Pick the release your server runs, or 26.4 to play on the newest servers.

## The server browser

<img src="docs/images/server-browser-small-window.png" align="right" width="380" alt="The server browser in a small window">

- **Region tabs:** Turkey, Germany, France, Poland, Czechia & Slovakia, Russia & CIS, Spain & Latin America, Brazil & Portugal, Italy, Netherlands. Each server's region comes from its address, its list name and the language of its MOTD; right-click a server to correct it.
- **Scam warnings:** flags MOTDs that ask you to "verify" your account (Microsoft-code phishing), copycats of big servers, and inflated or fake player counts.
- **Live counts:** servers on screen are re-pinged every 15 seconds, the rest every 90; sort by players, rising, ping or name.
- **Filters:** game mode (Survival, Skyblock, Lifesteal, BedWars, Towny, Prison and more), hide offline or full servers, only servers your version can join.
- **Joins more servers:** shows which servers your version can join. If you add ViaFabricPlus yourself, the 26.4 and 26.3 editions switch it to auto-detect and remember an older protocol for servers that break on the newest one.
- **Favorites and recent:** one click to star, a tab for the servers you joined last.
- **One list everywhere:** every instance with the mod shares the same server list, so a server you add shows up in all of them.

The classic vanilla list is one button away, and removing the mod leaves your `servers.dat` untouched.

<br clear="right">

## Differences from vanilla

The pack is meant for people who run and build servers, so it leaves out mods that would make a server look different from what it really is (no chunk holding past the server's view distance, no chat-signing changes). What still differs from a vanilla client:

- **Rendering:** Sodium, Iris, Better Block Entities and ImmediatelyFast draw terrain, chests, signs, beds and the HUD their own way. Resource packs with core shaders can look different, and Iris turns them off while a shader pack is on.
- **Frame rate:** far higher than a vanilla client on the same machine, so a build that runs smoothly here can still lag for vanilla players.
- **Vanilla bugs:** Debugify fixes client bugs that vanilla players still have, so a bug report may not reproduce here.
- **Sounds:** AudioThrottle (not on 26.4) caps floods of the same sound and particle.
- **Singleplayer only:** Lithium, zfastnoise and zfastsurface change the integrated server's logic and world generation (they aim for vanilla results); joining a server is not affected.
- **Client brand:** servers see a Fabric client, which anticheats and mod blockers may treat differently from vanilla.
- **Server browser:** it pings every listed server (on-screen ones every 15 seconds, the rest every 90), which a strict DDoS filter may notice.

## AI plays Minecraft

<p align="center"><img src="docs/images/agent-demo.gif" width="600" alt="Piksel Agent chops a tree and crafts a crafting table on its own"></p>

Piksel Agent gives an AI assistant eyes and hands in your game through [MCP](https://modelcontextprotocol.io). Ask "what is around me?", "mine some iron" or "build a small hut here". Setup for Claude Desktop, Claude Code, ChatGPT and Codex is in [agent/README.md](agent/README.md).

Many servers ban automated play; use it where it is allowed.

## Repository layout

| Folder | What |
|---|---|
| `pack/`, `pack-<release>/` | The packwiz packs players sync from (26.4 keeps the `pack/` path that older imports use). |
| `prism/` | The import zips and the instance template. |
| `mod/`, `mod-1.21.11/` | Source of the Piksel Optimized mod. `mod/versions/<release>/` and `mod-1.21.11` hold only the classes that differ. |
| `agent/` | Piksel Agent: the mod (`mod/`, `mod-1.21.11/`), the MCP server (`mcp/`) and a command-line player (`cli/`). |
| `scripts/` | Pack sync, new edition, import zip and MCP bundle builders. |

## Build from source

Needs JDK 25 (26.x builds) and JDK 21 (1.21.11 builds); Gradle downloads everything else.

```sh
./gradlew -p mod build                 # build/libs/piksel-optimized-<version>+26.4.jar
./gradlew -p mod build -PminecraftVersion=26.3 -PfabricApiVersion=0.169.4+26.3   # 26.2, 26.1.2 likewise
./gradlew -p mod-1.21.11 build
./gradlew -p agent/mod build
./gradlew -p agent/mod-1.21.11 build
cd agent/mcp && npm install && npm test   # Node 24+
```

## Contributing

Bug reports, server additions and ideas are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). Security problems: [SECURITY.md](SECURITY.md).

## License

Free for personal and other noncommercial use under the [PolyForm Noncommercial License 1.0.0](LICENSE.md); selling it or using it in a commercial product needs permission. Third-party mods keep their own licenses, and the configuration taken from Fabulously Optimized stays BSD 3-Clause: see [NOTICE.md](NOTICE.md).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
