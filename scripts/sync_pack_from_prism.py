"""Rebuild pack/ from the owner's Prism instance, then refresh the packwiz index.

usage: python scripts/sync_pack_from_prism.py ["<Prism instance folder name>"]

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
PACK_FOLDER = REPOSITORY_ROOT / "pack"
PRISM_INSTANCES = Path.home() / "AppData/Roaming/PrismLauncher/instances"
SHARED_SERVER_LIST = Path.home() / ".pikselblok/shared-server-list/servers.dat"
PACKWIZ = Path.home() / "go/bin/packwiz.exe"
CONTENT_FOLDERS = ("mods", "resourcepacks", "shaderpacks")
# Dev-only mod (remote control API for agents) and per-server/per-world minihud data: never shipped.
EXCLUDED_FILE_PREFIXES = ("agent-client",)
EXCLUDED_CONFIG_FOLDERS = ("minihud",)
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


def sync_content_folders(game_folder: Path) -> None:
    files = [
        path
        for folder in CONTENT_FOLDERS
        for path in sorted((game_folder / folder).glob("*"))
        if path.is_file() and not path.name.startswith(EXCLUDED_FILE_PREFIXES)
    ]
    sha1_to_path = {hashlib.sha1(path.read_bytes()).hexdigest(): path for path in files}
    versions_by_sha1 = modrinth_post("/version_files", {"hashes": list(sha1_to_path), "algorithm": "sha1"})
    project_ids = sorted({version["project_id"] for version in versions_by_sha1.values()})
    projects = {project["id"]: project for project in modrinth_get("/projects?ids=" + urllib.parse.quote(json.dumps(project_ids, separators=(",", ":"))))}

    for folder in CONTENT_FOLDERS:
        shutil.rmtree(PACK_FOLDER / folder, ignore_errors=True)
        (PACK_FOLDER / folder).mkdir(parents=True)
    for sha1, path in sha1_to_path.items():
        target_folder = PACK_FOLDER / path.parent.name
        version = versions_by_sha1.get(sha1)
        if version is None:
            shutil.copy2(path, target_folder / path.name)
            print(f"bundled: {path.parent.name}/{path.name}")
        else:
            write_modrinth_reference(target_folder, projects[version["project_id"]], version, sha1)


def sync_config_and_options(game_folder: Path) -> None:
    shutil.rmtree(PACK_FOLDER / "config", ignore_errors=True)
    shutil.copytree(
        game_folder / "config",
        PACK_FOLDER / "config",
        ignore=lambda folder, names: [n for n in names if Path(folder) == game_folder / "config" and n in EXCLUDED_CONFIG_FOLDERS],
    )
    options = (game_folder / "options.txt").read_text(encoding="utf-8").splitlines()
    # The agent setup turns pause-on-focus-loss off and remembers the last server; players get defaults.
    options = [
        "pauseOnLostFocus:true" if line.startswith("pauseOnLostFocus:") else "lastServer:" if line.startswith("lastServer:") else line
        for line in options
    ]
    (PACK_FOLDER / "options.txt").write_text("\n".join(options) + "\n", encoding="utf-8", newline="\n")
    shutil.copy2(SHARED_SERVER_LIST, PACK_FOLDER / "servers.dat")


def main() -> int:
    instance_name = sys.argv[1] if len(sys.argv) > 1 else "Piksel Optimized 1.21.11"
    game_folder = PRISM_INSTANCES / instance_name / "minecraft"
    sync_content_folders(game_folder)
    sync_config_and_options(game_folder)
    return subprocess.run([str(PACKWIZ), "refresh"], cwd=PACK_FOLDER, check=False).returncode


if __name__ == "__main__":
    sys.exit(main())
