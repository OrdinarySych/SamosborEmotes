"""Build, test, package, and optionally install SamosborEmotes using PrismLauncher libraries."""
import argparse
import json
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent
SRC = ROOT / "src" / "main" / "java"
RES = ROOT / "src" / "main" / "resources"
TEST = ROOT / "test"
INSTANCE_NAME = "26.3 Самосбор"


def collect_deps(prism: Path, work: Path) -> list[Path]:
    lib = prism / "libraries"
    instance = prism / "instances" / INSTANCE_NAME
    deps = [
        lib / "com/mojang/minecraft/26.3/minecraft-26.3-client.jar",
        lib / "net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar",
    ]
    meta = json.loads((prism / "meta/net.minecraft/26.3.json").read_bytes())
    for spec in meta.get("libraries", []):
        parts = spec["name"].split(":")
        if len(parts) == 3:
            group, name, ver = parts
            jar = lib / group.replace(".", "/") / name / ver / f"{name}-{ver}.jar"
            if jar.is_file():
                deps.append(jar)
    fapi_jars = sorted((instance / "minecraft/mods").glob("fabric-api-*+26.3.jar"))
    if not fapi_jars:
        raise FileNotFoundError(f"Missing fabric-api-*+26.3.jar in {instance / 'minecraft/mods'}")
    with ZipFile(fapi_jars[0]) as api:
        for path in api.namelist():
            if path.startswith("META-INF/jars/") and path.endswith(".jar"):
                jar = work / Path(path).name
                jar.write_bytes(api.read(path))
                deps.append(jar)
    seen: set[str] = set()
    unique: list[Path] = []
    for d in deps:
        if not d.is_file():
            raise FileNotFoundError(f"Missing dependency: {d}")
        key = str(d.resolve()).lower()
        if key not in seen:
            seen.add(key)
            unique.append(d)
    return unique


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--prism", type=Path, default=Path(os.environ["APPDATA"]) / "PrismLauncher")
    parser.add_argument("--install", action="store_true")
    parser.add_argument("--preview-out", type=Path, default=None)
    args = parser.parse_args()

    prism = args.prism
    java_bin = prism / "java/java-runtime-epsilon/bin"
    javac = java_bin / "javac.exe"
    java = java_bin / "java.exe"
    if not javac.is_file():
        raise FileNotFoundError(f"Missing javac: {javac}")

    mod_meta = json.loads((RES / "fabric.mod.json").read_bytes())
    version = mod_meta["version"]
    target = ROOT / "dist" / f"samosbor-emotes-{version}.jar"
    target.parent.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        classes = work / "classes"
        tests = work / "tests"
        classes.mkdir()
        tests.mkdir()

        deps = collect_deps(prism, work)
        cp = os.pathsep.join(str(d) for d in deps)

        main_sources = sorted(str(p) for p in SRC.rglob("*.java"))
        print(f"Compiling {len(main_sources)} main source files...")
        subprocess.run(
            [
                str(javac),
                "--release", "25",
                "-encoding", "UTF-8",
                "-Xlint:all,-classfile",
                "-proc:none",
                "-d", str(classes),
                "-cp", cp,
                *main_sources,
            ],
            check=True,
        )

        test_sources = sorted(str(p) for p in TEST.rglob("*.java"))
        if test_sources:
            print(f"Compiling {len(test_sources)} test source files...")
            test_cp = os.pathsep.join([str(classes), str(RES), cp])
            subprocess.run(
                [
                    str(javac),
                    "--release", "25",
                    "-encoding", "UTF-8",
                    "-Xlint:all,-classfile",
                    "-proc:none",
                    "-d", str(tests),
                    "-cp", test_cp,
                    *test_sources,
                ],
                check=True,
            )
            run_cmd = [
                str(java),
                "-ea",
                "-cp", os.pathsep.join([str(tests), test_cp]),
                "ru.samosbor.emotes.EmoteWheelTest",
            ]
            if args.preview_out is not None:
                args.preview_out.parent.mkdir(parents=True, exist_ok=True)
                run_cmd.append(str(args.preview_out.resolve()))
            print("Running unit tests...")
            subprocess.run(run_cmd, check=True, cwd=work)

        with ZipFile(target, "w", ZIP_DEFLATED) as out:
            for folder in (classes, RES):
                for path in sorted(folder.rglob("*")):
                    if path.is_file():
                        out.write(path, path.relative_to(folder).as_posix())
        print(f"Built {target} ({target.stat().st_size} bytes)")

    if args.install:
        mods_dir = prism / "instances" / INSTANCE_NAME / "minecraft" / "mods"
        for old_jar in mods_dir.glob("samosbor-emotes-*.jar"):
            old_jar.unlink()
        dest = mods_dir / target.name
        shutil.copy2(target, dest)
        print(f"Installed {dest} ({dest.stat().st_size} bytes)")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
