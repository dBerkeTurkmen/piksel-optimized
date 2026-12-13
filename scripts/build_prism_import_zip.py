"""Build prism/Piksel-Optimized.zip: the small instance a player imports into Prism once.

usage: python scripts/build_prism_import_zip.py

The instance holds no mods: its pre-launch command runs packwiz-installer-bootstrap, which syncs
mods and configs from pack/ on GitHub before every launch, so updates arrive by themselves.
"""

import shutil
import urllib.request
import zipfile
from pathlib import Path

REPOSITORY_ROOT = Path(__file__).resolve().parent.parent
OUTPUT_ZIP = REPOSITORY_ROOT / "prism" / "Piksel-Optimized.zip"
INSTANCE_TEMPLATE = REPOSITORY_ROOT / "prism" / "instance"
PACK_URL = "https://raw.githubusercontent.com/dBerkeTurkmen/piksel-optimized/main/pack/pack.toml"
BOOTSTRAP_URL = "https://github.com/packwiz/packwiz-installer-bootstrap/releases/download/v0.0.3/packwiz-installer-bootstrap.jar"
BOOTSTRAP_CACHE = REPOSITORY_ROOT / "prism" / "packwiz-installer-bootstrap.jar"

# Quotes around $INST_JAVA: the Java path contains the Windows user name, which may contain spaces.
INSTANCE_CONFIG = (
    "[General]\r\n"
    "ConfigVersion=1.3\r\n"
    "InstanceType=OneSix\r\n"
    "name=Piksel Optimized\r\n"
    "iconKey=piksel-optimized\r\n"
    "OverrideCommands=true\r\n"
    f'PreLaunchCommand="\\"$INST_JAVA\\" -jar packwiz-installer-bootstrap.jar {PACK_URL}"\r\n'
    "OverrideJavaArgs=true\r\n"
    "JvmArgs=-XX:+UseZGC\r\n"
    "OverrideMemory=true\r\n"
    "MinMemAlloc=1024\r\n"
    "MaxMemAlloc=4096\r\n"
    "AutomaticJava=true\r\n"
)


def main() -> None:
    if not BOOTSTRAP_CACHE.exists():
        with urllib.request.urlopen(BOOTSTRAP_URL) as response, open(BOOTSTRAP_CACHE, "wb") as output:
            shutil.copyfileobj(response, output)
    with zipfile.ZipFile(OUTPUT_ZIP, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("instance.cfg", INSTANCE_CONFIG)
        archive.write(INSTANCE_TEMPLATE / "mmc-pack.json", "mmc-pack.json")
        # Prism installs a custom icon from the archive root when the file is named after iconKey.
        archive.write(INSTANCE_TEMPLATE / "piksel-optimized.png", "piksel-optimized.png")
        archive.write(BOOTSTRAP_CACHE, "minecraft/packwiz-installer-bootstrap.jar")
    print(f"{OUTPUT_ZIP} ({OUTPUT_ZIP.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
