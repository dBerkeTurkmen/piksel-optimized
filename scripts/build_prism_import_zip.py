"""Build the small Prism instance a player imports once: prism/Piksel-Optimized.zip (26.4) or
prism/Piksel-Optimized-1.21.11.zip.

usage: python scripts/build_prism_import_zip.py 26.4|26.3|26.2|26.1.2|1.21.11

The instance holds no mods: its pre-launch command runs packwiz-installer-bootstrap, which syncs
mods and configs from pack/ on GitHub before every launch, so updates arrive by themselves.
"""

import shutil
import sys
import urllib.request
import zipfile
from pathlib import Path

REPOSITORY_ROOT = Path(__file__).resolve().parent.parent
INSTANCE_TEMPLATE = REPOSITORY_ROOT / "prism" / "instance"
RAW_MAIN = "https://raw.githubusercontent.com/dBerkeTurkmen/piksel-optimized/main"
# 26.4 keeps the original zip name and pack/ folder: instances imported before 1.21.11 was added fetch pack/pack.toml.
EDITIONS = {
    "26.4": ("Piksel-Optimized.zip", "Piksel Optimized", "pack"),
    "1.21.11": ("Piksel-Optimized-1.21.11.zip", "Piksel Optimized 1.21.11", "pack-1.21.11"),
    "26.3": ("Piksel-Optimized-26.3.zip", "Piksel Optimized 26.3", "pack-26.3"),
    "26.2": ("Piksel-Optimized-26.2.zip", "Piksel Optimized 26.2", "pack-26.2"),
    "26.1.2": ("Piksel-Optimized-26.1.2.zip", "Piksel Optimized 26.1.2", "pack-26.1.2"),
}
BOOTSTRAP_URL = "https://github.com/packwiz/packwiz-installer-bootstrap/releases/download/v0.0.3/packwiz-installer-bootstrap.jar"
BOOTSTRAP_CACHE = REPOSITORY_ROOT / "prism" / "packwiz-installer-bootstrap.jar"


def instance_config(instance_name: str, pack_url: str) -> str:
    # Quotes around $INST_JAVA: the Java path contains the Windows user name, which may contain spaces.
    return (
        "[General]\r\n"
        "ConfigVersion=1.3\r\n"
        "InstanceType=OneSix\r\n"
        f"name={instance_name}\r\n"
        "iconKey=piksel-optimized\r\n"
        "OverrideCommands=true\r\n"
        f'PreLaunchCommand="\\"$INST_JAVA\\" -jar packwiz-installer-bootstrap.jar {pack_url}"\r\n'
        "OverrideJavaArgs=true\r\n"
        "JvmArgs=-XX:+UseZGC\r\n"
        "OverrideMemory=true\r\n"
        "MinMemAlloc=1024\r\n"
        "MaxMemAlloc=4096\r\n"
        "AutomaticJava=true\r\n"
    )


def main() -> None:
    zip_name, instance_name, pack_folder = EDITIONS[sys.argv[1]]
    output_zip = REPOSITORY_ROOT / "prism" / zip_name
    if not BOOTSTRAP_CACHE.exists():
        with urllib.request.urlopen(BOOTSTRAP_URL) as response, open(BOOTSTRAP_CACHE, "wb") as output:
            shutil.copyfileobj(response, output)
    with zipfile.ZipFile(output_zip, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("instance.cfg", instance_config(instance_name, f"{RAW_MAIN}/{pack_folder}/pack.toml"))
        archive.write(INSTANCE_TEMPLATE / f"mmc-pack-{sys.argv[1]}.json", "mmc-pack.json")
        # Prism installs a custom icon from the archive root when the file is named after iconKey.
        archive.write(INSTANCE_TEMPLATE / "piksel-optimized.png", "piksel-optimized.png")
        archive.write(BOOTSTRAP_CACHE, "minecraft/packwiz-installer-bootstrap.jar")
    print(f"{output_zip} ({output_zip.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
