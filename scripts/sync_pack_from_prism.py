"""Rebuild one pack folder from the owner's Prism instance, then refresh its packwiz index.

usage: python scripts/sync_pack_from_prism.py 26.4|26.3|26.2|26.1.2|1.21.11

Mods found on Modrinth become .pw.toml references (downloaded by packwiz-installer on the player's
machine); everything else (our own jars, FO placeholder files) is copied into pack/ as is.
"""

import hashlib
import json
import shutil
import subprocess
import sys
import urllib.parse
import urllib.request
from pathlib import Path

REPOSITORY_ROOT = Path(__file__).resolve().parent.parent
# Edition -> (owner's Prism instance, pack folder). 26.4 keeps pack/: already imported instances fetch pack/pack.toml.
EDITIONS = {
    "26.4": ("Piksel Optimized 26.4", REPOSITORY_ROOT / "pack"),
    "1.21.11": ("Piksel Optimized", REPOSITORY_ROOT / "pack-1.21.11"),
    "26.3": ("Piksel Optimized 26.3", REPOSITORY_ROOT / "pack-26.3"),
    "26.2": ("Piksel Optimized 26.2", REPOSITORY_ROOT / "pack-26.2"),
    "26.1.2": ("Piksel Optimized 26.1.2", REPOSITORY_ROOT / "pack-26.1.2"),
}
PRISM_INSTANCES = Path.home() / "AppData/Roaming/PrismLauncher/instances"
SHARED_SERVER_LIST = Path.home() / ".pikselblok/shared-server-list/servers.dat"
PACKWIZ = Path.home() / "go/bin/packwiz.exe"
CONTENT_FOLDERS = ("mods", "resourcepacks", "shaderpacks")
# Configs left behind by mods the owner removed (2026-12-14/16: never add these mods back), minihud's per-server
# data from the owner's own play, caches, and resourceful-config-web.json (holds a generated web-editor password;
# each install makes its own).
EXCLUDED_CONFIG_ENTRIES = (
    "minihud", "minihud.json", "malilib.json", "cape-provider", "durabilitytooltip-common.toml", "held-item-info.json",
    "controlify", "controlify.json", "e4mc", "freecam.json5", "freecam.toml", ".puzzle_cache",
    "resourceful-config-web.json",
    # 2026-12-17 the owner removed the cosmetic mods, AppleSkin, Shulker Box Tooltip, ViaFabricPlus, Mouse Tweaks
    # and Enchantment Descriptions.
    "animatica.properties", "appleskin.json5", "bettergrass.json", "chat_heads.json5", "continuity.json",
    "enchdesc.json", "entity_model_features.json", "entity_texture_features.json", "etf_warnings.json",
    "highlighter.toml", "lambdynlights.toml", "MouseTweaks.cfg", "puzzle.json", "skyboxify.json",
    "sodium-shadowy-path-blocks-options.json", "viafabricplus", "emf", "etf", "optigui", "polytone",
    "shulkerboxtooltip.json", "bettermounthud.json",
    # Removed the same day because they mislead server admins, the pack's audience: Hold That Chunk shows chunks the
    # server has unloaded, No Chat Reports hides the chat-signing state vanilla players see.
    "HoldThatChunk_V2", "NoChatReports", "fabric_loader_dependencies.json",
)
USER_AGENT = "piksel-optimized-pack-sync"


def modrinth_post(path: str, body: object) -> dict:
    request = urllib.request.Request(
        f"https://api.modrinth.com/v2{path}",
        data=json.dumps(body).encode(),
        headers={"Content-Type": "application/json", "User-Agent": USER_AGENT},
    )
    with urllib.request.urlopen(request) as response:
        return json.load(response)


def modrinth_get(path: str) -> list:
    request = urllib.request.Request(f"https://api.modrinth.com/v2{path}", headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request) as response:
        return json.load(response)


def toml_string(value: str) -> str:
    return json.dumps(value, ensure_ascii=False)


def write_modrinth_reference(target_folder: Path, project: dict, version: dict, sha1: str) -> None:
    version_file = next(f for f in version["files"] if f["hashes"]["sha1"] == sha1)
    reference = (
        f"name = {toml_string(project['title'])}\n"
        f"filename = {toml_string(version_file['filename'])}\n"
        'side = "client"\n\n'
        "[download]\n"
        f"url = {toml_string(version_file['url'])}\n"
        'hash-format = "sha512"\n'
        f"hash = {toml_string(version_file['hashes']['sha512'])}\n\n"
        "[update]\n"
        "[update.modrinth]\n"
        f"mod-id = {toml_string(project['id'])}\n"
        f"version = {toml_string(version['id'])}\n"
    )
    (target_folder / f"{project['slug']}.pw.toml").write_text(reference, encoding="utf-8", newline="\n")


def sync_content_folders(game_folder: Path, pack_folder: Path) -> None:
    files = [
        path
        for folder in CONTENT_FOLDERS
        for path in sorted((game_folder / folder).glob("*"))
        if path.is_file() and path.suffix != ".disabled"
    ]
    sha1_to_path = {hashlib.sha1(path.read_bytes()).hexdigest(): path for path in files}
    versions_by_sha1 = modrinth_post("/version_files", {"hashes": list(sha1_to_path), "algorithm": "sha1"})
    project_ids = sorted({version["project_id"] for version in versions_by_sha1.values()})
    projects = {project["id"]: project for project in modrinth_get("/projects?ids=" + urllib.parse.quote(json.dumps(project_ids, separators=(",", ":"))))}

    for folder in CONTENT_FOLDERS:
        shutil.rmtree(pack_folder / folder, ignore_errors=True)
        (pack_folder / folder).mkdir(parents=True)
    for sha1, path in sha1_to_path.items():
        target_folder = pack_folder / path.parent.name
        version = versions_by_sha1.get(sha1)
        if version is None:
            shutil.copy2(path, target_folder / path.name)
            print(f"bundled: {path.parent.name}/{path.name}")
        else:
            write_modrinth_reference(target_folder, projects[version["project_id"]], version, sha1)


def sync_config_and_options(game_folder: Path, pack_folder: Path) -> None:
    shutil.rmtree(pack_folder / "config", ignore_errors=True)
    shutil.copytree(
        game_folder / "config",
        pack_folder / "config",
        ignore=lambda folder, names: [n for n in names if Path(folder) == game_folder / "config" and n in EXCLUDED_CONFIG_ENTRIES],
    )
    options = (game_folder / "options.txt").read_text(encoding="utf-8").splitlines()
    # pauseOnLostFocus stays false: the agent-client cannot move the player while the game is paused,
    # and the player is usually in the AI chat window, not the game, while an agent drives it.
    options = ["lastServer:" if line.startswith("lastServer:") else line for line in options]
    (pack_folder / "options.txt").write_text("\n".join(options) + "\n", encoding="utf-8", newline="\n")
    shutil.copy2(SHARED_SERVER_LIST, pack_folder / "servers.dat")


def main() -> int:
    instance_name, pack_folder = EDITIONS[sys.argv[1]]
    game_folder = PRISM_INSTANCES / instance_name / "minecraft"
    sync_content_folders(game_folder, pack_folder)
    sync_config_and_options(game_folder, pack_folder)
    return subprocess.run([str(PACKWIZ), "refresh"], cwd=pack_folder, check=False).returncode


if __name__ == "__main__":
    sys.exit(main())
