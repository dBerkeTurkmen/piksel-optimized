# piksel-optimized

The Piksel Optimized client modpack (Minecraft 1.21.11, Fabric), distributed to friends through packwiz: players import `prism/Piksel-Optimized.zip` once, and its Prism pre-launch command runs packwiz-installer-bootstrap against `pack/pack.toml` on `main` before every launch. This repo is PUBLIC.

- Memory from earlier sessions: `C:\hq\agent-vault\memory\piksel-optimized\MEMORY.md`. Source mods (server-browser, piksel-optimized, agent-client) live in the private `project-smp` repo under `tools/`.

## Commands
- Update the pack: change the owner's Prism instance "Piksel Optimized 1.21.11", then `python scripts/sync_pack_from_prism.py`, bump `version` in `pack/pack.toml`, `cd pack && packwiz refresh`, commit, push. Pushing to `main` ships to every player at their next launch.
- packwiz: `go install github.com/packwiz/packwiz@latest` (lands in `~/go/bin`).
- `python scripts/build_prism_import_zip.py` rebuilds the import zip; only needed when the instance settings or Fabric/Minecraft version change (packwiz does not update Prism components).

## Gotchas
- Never ship `agent-client` (remote control API for agents); the sync script excludes it and `config/minihud/` (per-server data).
- `preserve = true` on `options.txt` and `servers.dat` in `pack/index.toml` keeps players' own settings and server list; `packwiz refresh` keeps it, so never delete `index.toml`.
- Changing the Fabric loader or Minecraft version needs a new import zip for every player: packwiz-installer only syncs files.
