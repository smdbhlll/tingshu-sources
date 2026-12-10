#!/usr/bin/env python3
"""Load the merged plugin on a disposable Android emulator, then stop all services.

Uses official host stubs and real library dependencies. Checks entry loading and
three preserved source IDs, not App UI or playback. Needs a local API 36 image.
Run under tools/operations.py; every mutable file stays in .task-cache/.
"""
import argparse
import contextlib
import os
from pathlib import Path
import socket
import subprocess
import sys
import time
import zipfile

sys.dont_write_bytecode = True
import build


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", default=os.environ.get("ANDROID_SDK_ROOT"))
    args = parser.parse_args()
    if not args.sdk:
        parser.error("Set --sdk or ANDROID_SDK_ROOT")
    sdk = Path(args.sdk).resolve()
    cache = build.CACHE / "android-probe"
    cache.mkdir(parents=True, exist_ok=True)
    for name in ("tmp", "home", "avd", "emulator", "probe-classes"):
        (cache / name).mkdir(exist_ok=True)
    for port in (5117, 5584, 5585):
        with socket.socket() as sock:
            if sock.connect_ex(("127.0.0.1", port)) == 0:
                raise RuntimeError(f"Test port {port} is in use; do not disturb another task")
    android = build.UPSTREAM / "CustomSources/libs/android.jar"
    java = build.ROOT / "tools/MergedSourceProbe.java"
    subprocess.run(["javac", f"-J-Djava.io.tmpdir={cache / 'tmp'}", "--release", "8",
                    "-classpath", str(android), "-d", str(cache / "probe-classes"), str(java)], check=True)
    probe = cache / "probe-classes.jar"
    with zipfile.ZipFile(probe, "w") as out:
        for path in (cache / "probe-classes").glob("*.class"):
            out.write(path, path.name)
    libraries = [build.dependency(c) for c in build.LIBRARIES if c[0] != "org.json"]
    host = cache / "probe-host.jar"
    subprocess.run(["java", f"-Djava.io.tmpdir={cache / 'tmp'}", "-Xmx1024m", "-cp",
                    str(build.UPSTREAM / "dx/lib/d8.jar"), "com.android.tools.r8.D8", "--release",
                    "--min-api", "21", "--lib", str(android), "--output", str(host),
                    str(build.CACHE / "host-stubs.jar"), str(probe), *map(str, libraries)], check=True)
    env = os.environ.copy()
    env.update({"ANDROID_SDK_ROOT": str(sdk), "ANDROID_HOME": str(sdk),
                "ANDROID_USER_HOME": str(cache / "home"), "ANDROID_AVD_HOME": str(cache / "avd"),
                "ANDROID_EMULATOR_HOME": str(cache / "emulator"), "ANDROID_ADB_SERVER_PORT": "5117",
                "ADB_SERVER_SOCKET": "tcp:localhost:5117", "TMPDIR": str(cache / "tmp")})
    # Create only this probe's local AVD files. This also avoids mutating a
    # shared SDK or depending on its avdmanager's repository XML version.
    image = sdk / "system-images/android-36/google_apis/x86_64"
    if not (image / "system.img").is_file():
        raise RuntimeError("Missing local API 36 x86_64 image: " + str(image))
    device = cache / "avd/device.avd"
    device.mkdir(exist_ok=True)
    (cache / "avd/tingshu-merged-probe.ini").write_text(
        f"avd.ini.encoding=UTF-8\npath={device}\ntarget=android-36\n")
    (device / "config.ini").write_text(f"""AvdId=tingshu-merged-probe
avd.ini.encoding=UTF-8
abi.type=x86_64
hw.cpu.arch=x86_64
hw.cpu.ncore=2
hw.ramSize=2048
hw.lcd.width=540
hw.lcd.height=960
hw.lcd.density=240
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader
hw.keyboard=yes
hw.sdCard=no
disk.dataPartition.size=2G
image.sysdir.1={image}/
tag.id=google_apis
tag.display=Google APIs
vm.heapSize=256
fastboot.forceColdBoot=yes
fastboot.forceFastBoot=no
""")
    adb = [str(sdk / "platform-tools/adb"), "-P", "5117"]
    serial = adb + ["-s", "emulator-5584"]
    emulator = None
    adb_started = False
    remote = "/data/local/tmp/tingshu-merged-probe"
    try:
        subprocess.run(adb + ["start-server"], env=env, check=True)
        adb_started = True
        with (cache / "emulator.log").open("w") as log:
            emulator = subprocess.Popen([str(sdk / "emulator/emulator"), "-avd", "tingshu-merged-probe",
                "-port", "5584", "-no-window", "-no-audio", "-no-boot-anim", "-no-snapshot",
                "-gpu", "swiftshader", "-memory", "2048", "-cores", "2", "-wipe-data"],
                env=env, stdout=log, stderr=subprocess.STDOUT)
        deadline = time.monotonic() + 150
        last_update = 0
        while time.monotonic() < deadline:
            if emulator.poll() is not None:
                raise RuntimeError("Emulator exited; see " + str(cache / "emulator.log"))
            result = subprocess.run(serial + ["shell", "getprop", "sys.boot_completed"],
                                    env=env, capture_output=True, text=True, timeout=10)
            if result.returncode == 0 and result.stdout.strip() == "1":
                break
            if time.monotonic() - last_update >= 15:
                print("Waiting for disposable Android emulator to boot...", flush=True)
                last_update = time.monotonic()
            time.sleep(2)
        else:
            raise RuntimeError("Android boot timed out; see emulator.log")
        subprocess.run(serial + ["shell", "mkdir", "-p", remote], env=env, check=True)
        subprocess.run(serial + ["push", str(host), remote + "/host.jar"], env=env, check=True)
        subprocess.run(serial + ["push", str(build.ROOT / "sources_by_m1ngzer.jar"), remote + "/source.jar"], env=env, check=True)
        subprocess.run(serial + ["shell", "chmod", "444", remote + "/host.jar", remote + "/source.jar"], env=env, check=True)
        command = f"CLASSPATH={remote}/host.jar app_process {remote} MergedSourceProbe {remote}/source.jar {remote}"
        result = subprocess.run(serial + ["shell", command], env=env, text=True,
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=45)
        print(result.stdout, flush=True)
        if result.returncode or "MERGED_SOURCE_OK count=3 original_ids_preserved=true" not in result.stdout:
            raise RuntimeError("Merged plugin failed its ART loading check")
    finally:
        if adb_started:
            for command in (["shell", "rm", "-rf", remote], ["emu", "kill"]):
                with contextlib.suppress(subprocess.TimeoutExpired, OSError):
                    subprocess.run(serial + command, env=env, capture_output=True, timeout=15)
        if emulator:
            try:
                emulator.wait(timeout=15)
            except subprocess.TimeoutExpired:
                emulator.terminate()
                try:
                    emulator.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    emulator.kill()
                    emulator.wait()
        if adb_started:
            with contextlib.suppress(subprocess.TimeoutExpired, OSError):
                subprocess.run(adb + ["kill-server"], env=env, capture_output=True, timeout=15)
        print("Stopped the disposable emulator and task adb server.", flush=True)


if __name__ == "__main__":
    main()
