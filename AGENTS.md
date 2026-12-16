# piksel-optimized

PUBLIC repo, PolyForm Noncommercial 1.0.0 (owner decision 2026-12-16: free, but no commercial use). Holds the Piksel Optimized client modpack in two editions (26.4 in `pack/`, 1.21.11 in `pack-1.21.11/`, distributed through packwiz), the source of the Piksel Optimized mod (server browser + window branding, `mod/`) and of Piksel Agent (AI control mod, MCP server, CLI player, `agent/`). Players import a `prism/*.zip` once; its Prism pre-launch command runs packwiz-installer-bootstrap against that edition's `pack.toml` on `main` before every launch.

- Memory from earlier sessions: `C:\hq\agent-vault\memory\piksel-optimized\MEMORY.md`.

## Commands
- Mods: `./gradlew -p mod build`, `-p mod-1.21.11`, `-p agent/mod`, `-p agent/mod-1.21.11` (standalone builds: the 1.21.11 ones need the remapping Loom plugin and cannot share a build with 26.x). `agent/mcp`, `agent/cli`: `npm install`, `npm run typecheck`, `npm test` (Node 24).
- Update a pack: copy the new jars into the owner's Prism instance ("Piksel Optimized 26.4" for 26.4, "Piksel Optimized" for 1.21.11), change mods/config there, then `python scripts/sync_pack_from_prism.py 26.4|1.21.11`, bump `version` in that `pack.toml`, `cd <pack> && packwiz refresh`, commit, push. Pushing to `main` ships to every player at their next launch.
- packwiz: `go install github.com/packwiz/packwiz@latest` (lands in `~/go/bin`).
- `python scripts/build_prism_import_zip.py 26.4|1.21.11` rebuilds an import zip; only needed when instance settings or the Fabric/Minecraft version change (packwiz does not update Prism components). `python scripts/build_mcp_bridge.py` rebuilds `mcp/piksel-agent-mcp.tgz` from `agent/mcp`.
- Release: push a `v*` tag; `.github/workflows/release.yml` publishes the jars and one `.mrpack` per edition. Only when the owner asks.

## Gotchas
- 26.4 stays in `pack/` and `prism/Piksel-Optimized.zip`: instances imported before 1.21.11 was added fetch `pack/pack.toml`. `mcp/piksel-minecraft-mcp.tgz` is the frozen pre-rename bridge that old friends' MCP configs still point at; it talks to the same API.
- Runtime names kept from before the rename (MCP configs and instances depend on them): token `~/.pikselblok/agent-client-<port>.token`, `~/.pikselblok/agent-client.properties`, `-Dpikselblok.agentClientPort` (default 47811, falls back to the next free port), env `AGENT_CLIENT_PORT`, game-folder `agent-client/`.
- The Piksel Optimized mod reads `config/piksel-optimized.json`, falling back once to the old `config/server-browser.json`.
- `mod-1.21.11` and `agent/mod-1.21.11` hold only the classes that differ from `mod/` / `agent/mod/` (listed in `versionSpecificSources`); change both copies together.
- The pack ships Piksel Agent on purpose (owner decision 2026-12-13: friends drive the game from their own Claude/ChatGPT). `options.txt` ships `pauseOnLostFocus:false` because agent movement fails while the game is paused.
- `preserve = true` on `options.txt` and `servers.dat` in each `index.toml` keeps players' own settings and server list; `packwiz refresh` keeps it, so never delete `index.toml`.
- The sync script skips configs of owner-removed mods (Cape Provider, MiniHUD + MaLiLib, Durability Tooltip, Held Item Info, e4mc, Placeholder API, Freecam, Controlify: never add them back) and `resourceful-config-web.json` (generated password).
- 16 mods are only in the 1.21.11 edition because Modrinth has no 26.4 build (AppleSkin, BetterF3, Continuity, …; re-check now and then). AppleSkin has an unreleased upstream `26.4-fabric` branch.
- Everything third-party keeps its own license; configs from Fabulously Optimized are BSD-3 (NOTICE.md). Do not commit third-party jars other than through `.pw.toml` references.
