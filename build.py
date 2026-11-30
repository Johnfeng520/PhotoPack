"""Build PhotoPack offline with an installed Minecraft 1.21.1 / NeoForge 21.1.251 profile."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tomllib
import uuid


PROJECT = Path(__file__).resolve().parent
RESOURCES = PROJECT / "src/main/resources"
EXPECTED = ("21.1.251", "1.21.1", "20240808.144430")


def execute(*args):
    subprocess.run([str(arg) for arg in args], check=True)


def quote(value):
    # javac expands quotes and backslashes in @argument files.
    text = str(value)
    if os.name == "nt":
        text = text.replace("\\", "/")
    return '"' + text.replace("\\", "\\\\").replace('"', '\\"') + '"'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--instance", type=Path, required=True,
                        help="directory in <game root>/versions containing <instance name>.json")
    parser.add_argument("--test", action="store_true", help="run image and framing tests")
    args = parser.parse_args()
    instance = args.instance.resolve()
    try:
        manifest = instance / f"{instance.name}.json"
        profile = json.loads(manifest.read_text(encoding="utf-8-sig"))
        game = profile["arguments"]["game"]
        neo, mc, form = (game[game.index("--fml." + name) + 1]
                         for name in ("neoForgeVersion", "mcVersion", "neoFormVersion"))
    except (OSError, TypeError, KeyError, ValueError, IndexError) as error:
        parser.error(f"Could not read the installed NeoForge profile: {error}")
    if (neo, mc, form) != EXPECTED:
        parser.error("Expected NeoForge 21.1.251 / Minecraft 1.21.1 in the installed profile.")
    if not os.getenv("JAVA_HOME"):
        parser.error("Set JAVA_HOME to a JDK 21 installation.")
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    suffix = ".exe" if os.name == "nt" else ""
    java, javac, jar = [jdk / (tool + suffix) for tool in ("java", "javac", "jar")]
    if not all(tool.is_file() for tool in (java, javac, jar)):
        parser.error("JAVA_HOME must point to a JDK with java, javac and jar.")
    library_dir = instance.parents[1] / "libraries"
    neo_dir = library_dir / "net/neoforged/neoforge" / neo
    dependencies = [neo_dir / f"neoforge-{neo}-client.jar",
                    library_dir / f"net/minecraft/client/{mc}-{form}/client-{mc}-{form}-srg.jar",
                    neo_dir / f"neoforge-{neo}-universal.jar"]
    for dependency in dependencies:
        if not dependency.is_file():
            parser.error(f"Missing installed dependency: {dependency}")
    for library in profile["libraries"]:
        relative = library.get("downloads", {}).get("artifact", {}).get("path")
        if relative and "-natives-" not in relative:
            path = library_dir / relative
            if path.is_file() and path not in dependencies:
                dependencies.append(path)

    with (RESOURCES / "META-INF/neoforge.mods.toml").open("rb") as metadata:
        [mod] = tomllib.load(metadata)["mods"]
    version = mod["version"]
    build = PROJECT / "build"
    build.mkdir(exist_ok=True)
    staging = build / ("compile-" + uuid.uuid4().hex)
    staging.mkdir()
    try:
        classes = staging / "classes"
        classes.mkdir()
        sources = sorted((PROJECT / "src/main/java").rglob("*.java"))
        argfile = staging / "compile.args"
        compile_args = ["--release", "21", "-encoding", "UTF-8", "-proc:none", "-Xlint:all", "-cp",
                        quote(os.pathsep.join(map(str, dependencies))), "-d", quote(classes)]
        compile_args.extend(map(quote, sources))
        argfile.write_text("\n".join(compile_args), encoding="utf-8")
        execute(javac, f"@{argfile}")
        if args.test:
            test_classes = staging / "test-classes"
            test_classes.mkdir()
            execute(javac, "--release", "21", "-encoding", "UTF-8", "-proc:none",
                    "-cp", classes, "-d", test_classes,
                    PROJECT / "src/test/java/dev/photopack/PhotoPackTests.java")
            execute(java, "-Djava.awt.headless=true", "-cp",
                    f"{classes}{os.pathsep}{test_classes}", "dev.photopack.PhotoPackTests", staging / "fixtures")
        release = PROJECT / "release"
        release.mkdir(exist_ok=True)
        output = release / f"photopack-neoforge-{mc}-{version}.jar"
        execute(jar, "--create", "--file", output, "-C", classes, ".", "-C", RESOURCES, ".")
        print(f"Built {output}\nSHA256: {hashlib.sha256(output.read_bytes()).hexdigest()}")
    finally:
        if staging.resolve(strict=True) == build.resolve(strict=True) / staging.name:
            shutil.rmtree(staging)


if __name__ == "__main__":
    main()
