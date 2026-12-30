#!/usr/bin/env python3
"""Build the Android dex source plugin with JDK 17+ and pinned official stubs.

Run: python3 tools/operations.py run '编译源包' -- python3 tools/build.py
All regenerable downloads/classes live in .task-cache, upstream source is retained.
"""
import argparse
import concurrent.futures
import hashlib
import json
from pathlib import Path
import shutil
import struct
import subprocess
import urllib.request
import zipfile
import zlib

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / ".task-cache/merged"
UPSTREAM = ROOT / ".upstream/tingshu"
UPSTREAM_REV = "31251416540e519110b2d2a6487fb27ad344e445"
PACKAGE = "com/github/eprendre/sources_by_m1ngzer/"
AUDNEXT_PACKAGE = "com/github/eprendre/sources_by_audnext/"
BILI_PACKAGE = "com/github/eprendre/sources_by_bili/"
BILI_SHA256 = "22b2e8a030e22f40977c03f5ff90c465b10c4c0beb471592cf1e7c4fcd34a63d"
KOTLIN = "1.8.22"
COMPILER = [
    ("org.jetbrains.kotlin", "kotlin-compiler-embeddable", KOTLIN),
    ("org.jetbrains.kotlin", "kotlin-stdlib", KOTLIN),
    ("org.jetbrains.kotlin", "kotlin-script-runtime", KOTLIN),
    ("org.jetbrains.kotlin", "kotlin-reflect", "1.6.10"),
    ("org.jetbrains.intellij.deps", "trove4j", "1.0.20200330"),
    ("org.jetbrains", "annotations", "13.0"),
]
LIBRARIES = [
    ("org.jetbrains.kotlin", "kotlin-stdlib", KOTLIN),
    ("org.jetbrains", "annotations", "13.0"),
    ("com.github.kittinunf.fuel", "fuel", "2.3.1"),
    ("com.github.kittinunf.fuel", "fuel-json", "2.3.1"),
    ("com.github.kittinunf.result", "result", "3.1.0"),
    ("org.json", "json", "20200518"),
    ("com.google.code.gson", "gson", "2.9.0"),
    ("org.jsoup", "jsoup", "1.13.1"),
    ("io.reactivex.rxjava2", "rxjava", "2.2.21"),
    ("org.reactivestreams", "reactive-streams", "1.0.3"),
    ("com.squareup.okhttp3", "okhttp", "4.10.0"),
    ("com.squareup.okio", "okio-jvm", "3.0.0"),
]


def dependency(coordinates, cache=CACHE):
    group, name, version = coordinates
    filename = f"{name}-{version}.jar"
    dest = cache / "deps" / filename
    if not dest.exists():
        shared = Path.home() / ".gradle/caches/modules-2/files-2.1" / group / name / version
        existing = next(shared.glob(f"*/{filename}"), None)
        url = "https://repo.maven.apache.org/maven2/" + "/".join([
            group.replace(".", "/"), name, version, filename])
        data = existing.read_bytes() if existing else urllib.request.urlopen(url, timeout=60).read()
        expected = urllib.request.urlopen(url + ".sha1", timeout=30).read().decode().strip().split()[0]
        if hashlib.sha1(data).hexdigest() != expected:
            raise RuntimeError("Maven checksum mismatch: " + filename)
        dest.write_bytes(data)
        print("Dependency:", filename, flush=True)
    return dest


def verify_dex(path, audnext=False):
    with zipfile.ZipFile(path) as archive:
        assert archive.namelist() == ["classes.dex"], "Only classes.dex may be packaged"
        dex = archive.read("classes.dex")
    assert dex[:4] == b"dex\n" and len(dex) == struct.unpack_from("<I", dex, 32)[0]
    assert hashlib.sha1(dex[32:]).digest() == dex[12:32]
    assert zlib.adler32(dex[12:]) & 0xffffffff == struct.unpack_from("<I", dex, 8)[0]
    count, offset = struct.unpack_from("<II", dex, 56)
    strings = []
    for i in range(count):
        start = struct.unpack_from("<I", dex, offset + i * 4)[0]
        while dex[start] & 0x80:
            start += 1
        start += 1
        strings.append(dex[start:dex.index(b"\0", start)])
    type_count, type_offset = struct.unpack_from("<II", dex, 64)
    types = [strings[struct.unpack_from("<I", dex, type_offset + i * 4)[0]]
             for i in range(type_count)]
    class_count, class_offset = struct.unpack_from("<II", dex, 96)
    classes = [types[struct.unpack_from("<I", dex, class_offset + i * 32)[0]]
               for i in range(class_count)]
    packages = (AUDNEXT_PACKAGE,) if audnext else (PACKAGE, BILI_PACKAGE, AUDNEXT_PACKAGE)
    prefixes = tuple(("L" + p).encode() for p in packages)
    assert all(c.startswith(prefixes) for c in classes), "Host stubs were packaged"
    for name in ("SourceEntry", "Audnext", "AudnextApi"):
        assert ("L" + AUDNEXT_PACKAGE + name + ";").encode() in classes
    if audnext:
        print(f"Audnext DEX verified: {class_count} plugin classes, no host stubs")
        return
    for name in ("SourceEntry", "TingYouFm", "ShuYinFm"):
        assert ("L" + PACKAGE + name + ";").encode() in classes
    assert b"https://tingyouba.com" in strings
    assert b"https://tingyoufm.com" not in strings
    assert b"https://www.tingyou.fm" not in strings
    for name in ("SourceEntry", "BiliBiliAudio", "BiliAudioExtractor"):
        assert ("L" + BILI_PACKAGE + name + ";").encode() in classes
    assert b"Compile-only stub must never be packaged" not in strings
    print(f"Merged DEX verified: {class_count} plugin classes across four sources; no host/compile-only stubs", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    options = parser.add_mutually_exclusive_group()
    options.add_argument("--smoke", action="store_true", help="Run compiled TingYou source against the live site")
    options.add_argument("--audnext", action="store_true", help="Build only the standalone Audnext source")
    args = parser.parse_args()
    cache = ROOT / ".task-cache/audnext/build" if args.audnext else CACHE
    packages = (AUDNEXT_PACKAGE,) if args.audnext else (PACKAGE, AUDNEXT_PACKAGE)
    (cache / "deps").mkdir(parents=True, exist_ok=True)
    (cache / "tmp").mkdir(exist_ok=True)
    subprocess.run(["python3", "tools/operations.py", "cache", str(cache.relative_to(ROOT))], cwd=ROOT, check=True)
    if not UPSTREAM.exists():
        subprocess.run(["git", "clone", "https://github.com/eprendre/tingshu.git", str(UPSTREAM)], check=True)
        subprocess.run(["git", "-C", str(UPSTREAM), "checkout", UPSTREAM_REV], check=True)
    revision = subprocess.check_output(["git", "-C", str(UPSTREAM), "rev-parse", "HEAD"], text=True).strip()
    if revision != UPSTREAM_REV:
        raise RuntimeError("Expected upstream " + UPSTREAM_REV + ", got " + revision)
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        items = list(dict.fromkeys(COMPILER + LIBRARIES))
        deps = dict(zip(items, pool.map(lambda item: dependency(item, cache), items)))
    stubs = UPSTREAM / "CustomSources/src/main/kotlin/com/github/eprendre/tingshu"
    android = UPSTREAM / "CustomSources/libs/android.jar"
    classes = cache / "classes"
    if classes.exists():
        shutil.rmtree(classes)
    classes.mkdir()
    compiler = ["java", "-Xmx768m", f"-Djava.io.tmpdir={cache / 'tmp'}", "-cp",
                ":".join(str(deps[c]) for c in COMPILER), "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
                "-no-stdlib", "-no-reflect", "-jvm-target", "1.8"]
    libraries = ":".join(str(deps[c]) for c in LIBRARIES)
    sources = sorted((ROOT / "audnext/src").rglob("*.kt")) + sorted(stubs.rglob("*.kt"))
    if not args.audnext:
        sources.extend(sorted((ROOT / "src/main/kotlin").rglob("*.kt")))
        sources.append(ROOT / "tools/compile-only/SourceEntry.java")
    subprocess.run(compiler + ["-classpath", libraries + ":" + str(android), "-d", str(classes)]
                   + list(map(str, sources)), check=True)
    plugin = cache / "plugin-classes.jar"
    host = cache / "host-stubs.jar"
    with zipfile.ZipFile(plugin, "w", zipfile.ZIP_DEFLATED) as out, zipfile.ZipFile(host, "w") as stub:
        for path in sorted(classes.rglob("*.class")):
            name = path.relative_to(classes).as_posix()
            (out if name.startswith(packages) else stub).write(path, name)
    inputs = [str(plugin)]
    if not args.audnext:
        bili = ROOT / "bilibili/sources_by_bili.jar"
        if hashlib.sha256(bili.read_bytes()).hexdigest() != BILI_SHA256:
            raise RuntimeError("Original Bili DEX package changed; review it before merging")
        bili_dex = cache / "bili-input.dex"
        with zipfile.ZipFile(bili) as archive:
            bili_dex.write_bytes(archive.read("classes.dex"))
        inputs.append(str(bili_dex))
    dex = cache / ("sources_by_audnext.jar" if args.audnext else "sources_by_m1ngzer.jar")
    command = ["java", f"-Djava.io.tmpdir={cache / 'tmp'}", "-cp", str(UPSTREAM / "dx/lib/d8.jar"),
               "com.android.tools.r8.D8", "--release", "--min-api", "21", "--lib", str(android),
               "--classpath", str(host), "--output", str(dex)]
    for coord in LIBRARIES:
        command += ["--classpath", str(deps[coord])]
    subprocess.run(command + inputs, check=True)
    verify_dex(dex, args.audnext)
    if args.audnext:
        dest = ROOT / "audnext" / dex.name
        shutil.copyfile(dex, dest)
        print("Built:", dest, "SHA256:", hashlib.sha256(dest.read_bytes()).hexdigest())
        return
    if args.smoke:
        smoke = CACHE / "smoke"
        smoke.mkdir(exist_ok=True)
        runtime = f"{classes}:{libraries}"
        subprocess.run(compiler + ["-classpath", runtime, "-d", str(smoke), str(ROOT / "tools/SmokeTingYou.kt")], check=True)
        subprocess.run(["java", f"-Djava.io.tmpdir={CACHE / 'tmp'}", "-cp", f"{smoke}:{runtime}", "SmokeTingYouKt"], check=True, timeout=180)
    dest = ROOT / "sources_by_m1ngzer.jar"
    shutil.copyfile(dex, dest)
    digest = hashlib.sha256(dest.read_bytes()).hexdigest()
    (ROOT / "SHA256SUMS").write_text(digest + "  " + dest.name + "\n")
    release = ROOT / "tingyou"
    if release.is_dir():
        shutil.copyfile(dest, release / dest.name)
        (release / "SHA256SUMS").write_text(digest + "  " + dest.name + "\n")
        manifest = ROOT / "external_sources.json"
        if manifest.is_file():
            shutil.copyfile(manifest, release / manifest.name)
        print("Synced release directory:", release)
    print("Built:", dest, "SHA256:", digest)


if __name__ == "__main__":
    main()
