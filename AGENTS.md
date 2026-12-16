# piksel-optimized

The Piksel Optimized client modpack (Minecraft 26.4, Fabric; moved from 1.21.11 on 2026-12-14), distributed to friends through packwiz: players import `prism/Piksel-Optimized.zip` once, and its Prism pre-launch command runs packwiz-installer-bootstrap against `pack/pack.toml` on `main` before every launch. This repo is PUBLIC.

- Memory from earlier sessions: `C:\hq\agent-vault\memory\piksel-optimized\MEMORY.md`. Source mods (server-browser, piksel-optimized, agent-client) live in the private `project-smp` repo under `tools/`.

## Commands
- Update the pack: change the owner's Prism instance "Piksel Optimized 26.4" (since 2026-12-16 the owner's "Piksel Optimized" runs 1.21.11 and must not be synced into this 26.4 pack), then `python scripts/sync_pack_from_prism.py`, bump `version` in `pack/pack.toml`, `cd pack && packwiz refresh`, commit, push. Pushing to `main` ships to every player at their next launch.
- packwiz: `go install github.com/packwiz/packwiz@latest` (lands in `~/go/bin`).
- `python scripts/build_prism_import_zip.py` rebuilds the import zip; only needed when the instance settings or Fabric/Minecraft version change (packwiz does not update Prism components).

## Gotchas
- The pack ships `agent-client` on purpose (owner decision 2026-12-13: friends drive the game from their own Claude/ChatGPT). `mcp/piksel-minecraft-mcp.tgz` is the MCP bridge bundled by `scripts/build_mcp_bridge.py` from project-smp `tools/agent-client-mcp`; rebuild it when the bridge changes. Friends run it with `npx -y --package=<raw URL> piksel-minecraft-mcp` (a bare tarball path/URL with npx prints nothing and runs nothing).
- `options.txt` ships `pauseOnLostFocus:false` because agent movement fails while the game is paused. The sync script drops `config/minihud/` (per-server data).
- `preserve = true` on `options.txt` and `servers.dat` in `pack/index.toml` keeps players' own settings and server list; `packwiz refresh` keeps it, so never delete `index.toml`.
- Changing the Fabric loader or Minecraft version needs a new import zip for every player: packwiz-installer only syncs files.
- Dropped in the 26.4 move because Modrinth had no 26.4 build (re-check now and then, add back when one appears): AppleSkin, Better Mount HUD, BetterF3, Continuity, Cubes Without Borders, Enchantment Descriptions, FastQuit, Iceberg, Item Highlighter, Language Reload, MixinTrace Reborn, OptiGUI, Paginated Advancements, Polytone, Puzzle, Remove Reloading Screen, e4mc. The shaderpacks BSL, MakeUp, Photon and Solas are not tagged for 26.4 on Modrinth but stay in the pack.
