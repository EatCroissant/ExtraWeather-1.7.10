"""Launch the built mod in a separate Ariamis LWJGL3 client."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
import uuid

root = Path(__file__).resolve().parents[1]
host = root.parents[1] / "AriamisHost"
data = host / "launcher/docker/local/data"
source = host / "tmp-ops/run-lwjgl/game"
game = root / ("run/angelicaDS-smoke" if "--smoke" in sys.argv else "run/angelicaDS")
mods = game / "mods"
mods.mkdir(parents=True, exist_ok=True)
profile = json.loads((data / "profiles/ariamis1710-lwjgl3ify.json").read_text(encoding="utf-8-sig"))


def install(folder, pattern):
    jars = list(folder.glob(pattern))
    if len(jars) != 1:
        raise SystemExit(f"Expected one {pattern} in {folder}, found {jars}")
    for old in mods.glob(pattern):
        if old.name != jars[0].name:
            old.rename(old.with_suffix(".jar.disabled"))
    shutil.copy2(jars[0], mods)


for name in ("AAunimixins-all", "gtnhlib", "lwjgl3ify", "angelica", "DynamicSurroundings",
             "ModOptions", "SereneSeasons", "AriamisDistantHorizons"):
    install(source / "mods", name + "-*.jar")
install(root / "build/libs", "ExtraWeather-*.jar")

config = game / "config"
config.mkdir(exist_ok=True)
for name in ("AriamisDH.toml", "AriamisDHBlockColors.cfg"):
    if not (config / name).exists():
        shutil.copy2(source / "config" / name, config)

java = data / "updates/java21-windows-x86-64/bin/java.exe"
classpath = os.pathsep.join(str(source / entry) for entry in profile["classPath"])
args = [java, "-Xmx3G", f"-Djava.library.path={source}/natives/mustdie/x86-64",
        *profile["jvmArgs"], "-cp", classpath, profile["mainClass"],
        "--username", "LocalTest", "--version", profile["version"], "--gameDir", game,
        "--assetsDir", data / "updates" / profile["assetDir"], "--assetIndex", profile["assetIndex"],
        "--uuid", uuid.uuid3(uuid.NAMESPACE_DNS, "LocalTest").hex, "--accessToken", "0",
        "--userProperties", "{}", "--userType", "legacy", *profile["clientArgs"]]
if "--smoke" not in sys.argv:
    raise SystemExit(subprocess.call(args, cwd=game))

# Only the disposable test client is stopped automatically.
with (game / "startup.log").open("w", encoding="utf-8") as log:
    client = subprocess.Popen(args, cwd=game, stdout=log, stderr=subprocess.STDOUT)
    try:
        for _ in range(120):
            if client.poll() is not None:
                raise SystemExit("Client exited before startup completed. Check startup.log")
            output = (game / "startup.log").read_text(encoding="utf-8", errors="replace")
            if "Forge Mod Loader has successfully loaded" in output and "Sound engine started" in output:
                print("Client loaded successfully")
                break
            time.sleep(1)
        else:
            raise SystemExit("Startup timed out. Check startup.log")
    finally:
        if client.poll() is None:
            client.terminate()
        client.wait()
