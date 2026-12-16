<p align="center">
  <img src="prism/instance/piksel-optimized.png" width="96" alt="Piksel Optimized icon">
</p>

<h1 align="center">Piksel Optimized</h1>

<p align="center">
  <b>A fast, good-looking Fabric modpack with a better multiplayer screen, and an AI that can play with you.</b><br>
  Minecraft 1.21.11 to 26.4 · Prism Launcher · updates itself on every launch
</p>

<p align="center">
  <a href="#install"><img src="https://img.shields.io/badge/Minecraft-26.4-3c8527?style=flat-square" alt="Minecraft 26.4"></a>
  <a href="#install"><img src="https://img.shields.io/badge/also-26.3%20%C2%B7%2026.2%20%C2%B7%2026.1.2%20%C2%B7%201.21.11-5b7d3a?style=flat-square" alt="Also 26.3, 26.2, 26.1.2, 1.21.11"></a>
  <img src="https://img.shields.io/badge/loader-Fabric-dbd0b4?style=flat-square" alt="Fabric">
  <a href="https://github.com/dBerkeTurkmen/piksel-optimized/releases"><img src="https://img.shields.io/github/v/release/dBerkeTurkmen/piksel-optimized?style=flat-square" alt="Latest release"></a>
  <a href="LICENSE.md"><img src="https://img.shields.io/badge/license-PolyForm%20Noncommercial-blue?style=flat-square" alt="License"></a>
</p>

<p align="center">
  <img src="docs/images/server-browser.png" alt="The Piksel Optimized multiplayer screen: region tabs, live player counts, filters" width="900">
</p>

## What you get

| | |
|---|---|
| **The pack** | About 45 mods (about 60 in the older editions) on top of [Fabulously Optimized](https://github.com/Fabulously-Optimized/fabulously-optimized): Sodium, Lithium, Iris shaders, entity culling, dynamic lights, zoom, Jade and more. ViaFabricPlus joins servers on older versions. Seven shader packs ready to pick. |
| **Piksel Optimized** (mod) | Replaces the multiplayer screen with a server browser. Comes with about 900 servers from 10 regions, filtered for fakes and scams. |
| **Piksel Agent** (mod + MCP) | Lets Claude, ChatGPT or Codex see your game and play it: walk, mine, craft, chat, open menus. Runs only on your own computer. [Read more](agent/README.md). |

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
| Joins Piksel Blok servers | ✓ | ✗ (they accept 26.4 only) | ✗ |
| Older servers via ViaFabricPlus | down to very old versions | down to very old versions | down to very old versions |
| Newer servers via ViaFabricPlus | is the newest | as far as that release's ViaFabricPlus reaches | up to 26.2 (ViaFabricPlus for 1.21.11 is no longer updated) |
| Extra mods | | AppleSkin, BetterF3, Continuity, Cubes Without Borders, Enchantment Descriptions and about 10 more that have no 26.4 build yet | the same extras |

Pick 26.4 unless you need an older release.

## The server browser

<img src="docs/images/server-browser-small-window.png" align="right" width="380" alt="The server browser in a small window">

- **Region tabs:** Turkey, Germany, France, Poland, Czechia & Slovakia, Russia & CIS, Spain & Latin America, Brazil & Portugal, Italy, Netherlands. Each server's region comes from its address, its list name and the language of its MOTD; right-click a server to correct it.
- **Scam warnings:** flags MOTDs that ask you to "verify" your account (Microsoft-code phishing), copycats of big servers, and inflated or fake player counts.
- **Live counts:** servers on screen are re-pinged every 15 seconds, the rest every 90; sort by players, rising, ping or name.
- **Filters:** game mode (Survival, Skyblock, Lifesteal, BedWars, Towny, Prison and more), hide offline or full servers, only servers your version can join.
- **Joins more servers:** shows which servers your version can join, and in the 26.4 and 26.3 editions switches ViaFabricPlus to auto-detect and remembers an older protocol for servers that break on the newest one.
- **Favorites and recent:** one click to star, a tab for the servers you joined last.
- **One list everywhere:** every instance with the mod shares the same server list, so a server you add shows up in all of them.

The classic vanilla list is one button away, and removing the mod leaves your `servers.dat` untouched.

<br clear="right">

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
