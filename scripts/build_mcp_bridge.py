"""Bundle the agent-client MCP bridge into mcp/piksel-minecraft-mcp.tgz, runnable with npx from a URL.

usage: python scripts/build_mcp_bridge.py

The bridge source lives in the private project-smp repo (tools/agent-client-mcp). esbuild bundles it
with its dependencies into one ESM file, so the npm tarball has no dependencies to install and
runs on any Node 20+. Node refuses to strip TypeScript types inside node_modules, so shipping the
.ts sources as they are would not work through npx.
"""

import json
import shutil
import subprocess
import tempfile
from pathlib import Path

REPOSITORY_ROOT = Path(__file__).resolve().parent.parent
BRIDGE_SOURCE = Path("C:/hq/projects/project-smp/tools/agent-client-mcp")
OUTPUT_TARBALL = REPOSITORY_ROOT / "mcp" / "piksel-minecraft-mcp.tgz"
PACKAGE_NAME = "piksel-minecraft-mcp"
PACKAGE_VERSION = "0.1.0"


def run(command: list[str], folder: Path) -> str:
    # shell=True: npx/npm are .cmd files on Windows and cannot be started directly.
    completed = subprocess.run(" ".join(command), cwd=folder, shell=True, capture_output=True, text=True, check=True)
    return completed.stdout.strip()


def main() -> None:
    with tempfile.TemporaryDirectory() as temporary:
        package_folder = Path(temporary) / "package"
        package_folder.mkdir()
        bundle = package_folder / "server.mjs"
        build_folder = Path(temporary) / "build"
        build_folder.mkdir()
        run(["npm", "install", "--silent", "--no-save", "esbuild@0.28"], build_folder)
        # ESM output because server.ts uses top-level await; the banner gives bundled CommonJS
        # dependencies a working require().
        build_script = f"""
import {{ build }} from "esbuild";
await build({{
  entryPoints: [{json.dumps(str(BRIDGE_SOURCE / "src" / "server.ts"))}],
  bundle: true, platform: "node", format: "esm", target: "node20",
  outfile: {json.dumps(str(bundle))},
  banner: {{ js: "#!/usr/bin/env node\\nimport {{ createRequire }} from 'node:module'; const require = createRequire(import.meta.url);" }},
}});
"""
        (build_folder / "build.mjs").write_text(build_script, encoding="utf-8")
        run(["node", "build.mjs"], build_folder)
        package = {
            "name": PACKAGE_NAME,
            "version": PACKAGE_VERSION,
            "description": "MCP server that lets an AI assistant see and control a Piksel Optimized Minecraft client.",
            "bin": {PACKAGE_NAME: "server.mjs"},
            "files": ["server.mjs"],
            "engines": {"node": ">=20"},
            "license": "UNLICENSED",
        }
        (package_folder / "package.json").write_text(json.dumps(package, indent=2) + "\n", encoding="utf-8")
        tarball_name = run(["npm", "pack", "--silent"], package_folder).splitlines()[-1]
        OUTPUT_TARBALL.parent.mkdir(exist_ok=True)
        shutil.copy2(package_folder / tarball_name, OUTPUT_TARBALL)
    print(f"{OUTPUT_TARBALL} ({OUTPUT_TARBALL.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main()
