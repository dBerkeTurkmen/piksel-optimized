"""Create the pack folder for another 26.x release from the existing editions, without a Prism instance.

usage: python scripts/create_pack_edition.py 26.3

Takes every Modrinth project of pack/ (26.4) and pack-1.21.11/, resolves the newest Fabric build for the release
(a project without one is left out and printed), copies configs, options.txt, servers.dat, shaderpacks and bundled
resource packs from pack/, builds our two mods for the release into mods/, and refreshes the packwiz index.
Afterwards the edition is maintained like the others: import its Prism zip, then sync_pack_from_prism.py.
"""

import json
import shutil
import subprocess
import sys
import tomllib
import urllib.parse
from pathlib import Path

from sync_pack_from_prism import CONTENT_FOLDERS, PACKWIZ, REPOSITORY_ROOT, modrinth_get, write_modrinth_reference

SOURCE_PACKS = (REPOSITORY_ROOT / "pack", REPOSITORY_ROOT / "pack-1.21.11")
FABRIC_API_PROJECT = "P7dR8mSH"
# Our own mods: Gradle project folder -> jar name prefix.
OWN_MODS = {"mod": "piksel-optimized", "agent/mod": "piksel-agent"}
# (release, Modrinth project id) -> version number to take instead of the newest. Sodium 0.9.4's backports to
# 26.1.2 and 26.2 break Iris <= 1.11.4 and Better Block Entities <= 1.3.9, the newest those releases have, so those
# get Sodium 0.9.2 and the last Sodium Extra and Reese's Sodium Options builds that require exactly 0.9.2.
SODIUM, SODIUM_EXTRA, REESES_SODIUM_OPTIONS = "AANobbMI", "PtjYWJkn", "Bh37bMuy"
PINNED_VERSIONS = {
    ("26.2", SODIUM): "mc26.2-0.9.2-fabric",
    ("26.2", SODIUM_EXTRA): "mc26.2-0.9.5+fabric",
    ("26.2", REESES_SODIUM_OPTIONS): "mc26.2-2.2.6+fabric",
    ("26.1.2", SODIUM): "mc26.1.2-0.9.2-fabric",
    ("26.1.2", SODIUM_EXTRA): "mc26.1.2-0.9.5+fabric",
    ("26.1.2", REESES_SODIUM_OPTIONS): "mc26.1.2-2.2.6+fabric",
}


def modrinth_projects_by_folder() -> dict[str, dict[str, str]]:
    """folder ("mods", "resourcepacks", ...) -> Modrinth project id -> project title."""
    found: dict[str, dict[str, str]] = {}
    for pack in SOURCE_PACKS:
        for folder in CONTENT_FOLDERS:
            for reference in sorted((pack / folder).glob("*.pw.toml")):
                parsed = tomllib.loads(reference.read_text(encoding="utf-8"))
                found.setdefault(folder, {})[parsed["update"]["modrinth"]["mod-id"]] = parsed["name"]
    return found


def newest_build(project_id: str, release: str, folder: str) -> dict | None:
    query = {"game_versions": json.dumps([release]), "include_changelog": "false"}
    if folder == "mods":
        query["loaders"] = json.dumps(["fabric"])
    versions = modrinth_get(f"/project/{project_id}/version?" + urllib.parse.urlencode(query))
    pinned = PINNED_VERSIONS.get((release, project_id))
    if pinned is not None:
        return next(version for version in versions if version["version_number"] == pinned)
    stable = [version for version in versions if version["version_type"] == "release"]
    return (stable or versions or [None])[0]


def write_references(pack_folder: Path, release: str) -> str:
    """Writes the .pw.toml files and returns the Fabric API version our mods build against."""
    fabric_api_version = ""
    for folder, projects in modrinth_projects_by_folder().items():
        project_details = {project["id"]: project for project in modrinth_get("/projects?ids=" + urllib.parse.quote(json.dumps(sorted(projects), separators=(",", ":"))))}
        for project_id, title in projects.items():
            version = newest_build(project_id, release, folder)
            if version is None:
                print(f"left out, no {release} build: {title}")
                continue
            if project_id == FABRIC_API_PROJECT:
                fabric_api_version = version["version_number"]
            primary_file = next((f for f in version["files"] if f["primary"]), version["files"][0])
            write_modrinth_reference(pack_folder / folder, project_details[project_id], version, primary_file["hashes"]["sha1"])
    if not fabric_api_version:
        raise SystemExit(f"Fabric API has no {release} build")
    return fabric_api_version


def build_own_mods(pack_folder: Path, release: str, fabric_api_version: str) -> None:
    gradlew = REPOSITORY_ROOT / ("gradlew.bat" if sys.platform == "win32" else "gradlew")
    for project_folder, jar_prefix in OWN_MODS.items():
        subprocess.run(
            [str(gradlew), "-q", "-p", project_folder, "clean", "build",
             f"-PminecraftVersion={release}", f"-PfabricApiVersion={fabric_api_version}"],
            cwd=REPOSITORY_ROOT, check=True,
        )
        jar = next(path for path in (REPOSITORY_ROOT / project_folder / "build/libs").glob(f"{jar_prefix}-*+{release}.jar"))
        shutil.copy2(jar, pack_folder / "mods" / jar.name)


def main() -> int:
    release = sys.argv[1]
    template = REPOSITORY_ROOT / "pack"
    pack_folder = REPOSITORY_ROOT / f"pack-{release}"
    shutil.rmtree(pack_folder, ignore_errors=True)
    pack_folder.mkdir()
    for folder in CONTENT_FOLDERS:
        (pack_folder / folder).mkdir()
    for folder in ("shaderpacks", "resourcepacks"):
        for bundled in (template / folder).iterdir():
            if not bundled.name.endswith(".pw.toml"):
                shutil.copy2(bundled, pack_folder / folder / bundled.name)
    shutil.copytree(template / "config", pack_folder / "config")
    for name in ("options.txt", "servers.dat", "index.toml"):
        # index.toml only to carry its preserve flags over; packwiz refresh rewrites every entry.
        shutil.copy2(template / name, pack_folder / name)
    pack_toml = (template / "pack.toml").read_text(encoding="utf-8")
    pack_toml = pack_toml.replace('minecraft = "26.4"', f'minecraft = "{release}"')
    pack_toml = "\n".join('version = "1.0.0"' if line.startswith("version = ") else line for line in pack_toml.splitlines()) + "\n"
    (pack_folder / "pack.toml").write_text(pack_toml, encoding="utf-8", newline="\n")

    fabric_api_version = write_references(pack_folder, release)
    build_own_mods(pack_folder, release, fabric_api_version)
    return subprocess.run([str(PACKWIZ), "refresh"], cwd=pack_folder, check=False).returncode


if __name__ == "__main__":
    sys.exit(main())
