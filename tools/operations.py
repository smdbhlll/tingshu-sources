#!/usr/bin/env python3
"""Track this project's work and clean only registered caches after one idle hour."""
import argparse
import contextlib
import datetime
import fcntl
import json
import os
from pathlib import Path
import shutil
import subprocess
import time

ROOT = Path(__file__).resolve().parent.parent
STATE = ROOT / ".operation-state"
LOG = ROOT / "操作记录.md"


def identity(pid):
    try:
        text = Path(f"/proc/{pid}/stat").read_text()
        fields = text[text.rfind(")") + 2:].split()
        if fields[0] == "Z":
            return None
        return [Path("/proc/sys/kernel/random/boot_id").read_text().strip(), fields[19]]
    except (OSError, IndexError):
        return None


def alive(item):
    if any(identity(p[0]) == p[1] for p in item.get("processes", []) if p[1]):
        return True
    # A compiler may outlive a killed wrapper; its dedicated process group must
    # also be gone before any files can be removed. Never inspect other groups.
    group = item.get("group")
    if group and group[1] == Path("/proc/sys/kernel/random/boot_id").read_text().strip():
        for stat in Path("/proc").glob("[0-9]*/stat"):
            try:
                text = stat.read_text()
                fields = text[text.rfind(")") + 2:].split()
                if fields[0] != "Z" and int(fields[2]) == group[0]:
                    return True
            except (OSError, IndexError, ValueError):
                continue
    return False


def log(text):
    stamp = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
    with LOG.open("a") as stream:
        stream.write(f"- {stamp} {text}\n")


@contextlib.contextmanager
def locked():
    STATE.mkdir(exist_ok=True)
    with (STATE / "lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        path = STATE / "state.json"
        state = json.loads(path.read_text()) if path.exists() else {
            "last_finished": time.time(), "running": {}, "caches": []}
        yield state
        temporary = STATE / "state.json.new"
        temporary.write_text(json.dumps(state, ensure_ascii=False, indent=2) + "\n")
        temporary.replace(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    subs = parser.add_subparsers(dest="action", required=True)
    note = subs.add_parser("note")
    note.add_argument("text")
    cache = subs.add_parser("cache")
    cache.add_argument("paths", nargs="+")
    run = subs.add_parser("run")
    run.add_argument("label")
    run.add_argument("command", nargs=argparse.REMAINDER)
    subs.add_parser("cleanup")
    args = parser.parse_args()
    if args.action == "note":
        with locked() as state:
            log(args.text)
            state["last_finished"] = time.time()
    elif args.action == "cache":
        with locked() as state:
            for value in args.paths:
                path = (ROOT / value).resolve()
                if not path.is_relative_to(ROOT / ".task-cache"):
                    raise ValueError("Only task-specific .task-cache paths may be registered")
                if str(path) not in state["caches"]:
                    state["caches"].append(str(path))
            log("登记本任务可再生成缓存：" + ", ".join(args.paths))
    elif args.action == "run":
        command = args.command[1:] if args.command[:1] == ["--"] else args.command
        key = str(os.getpid())
        with locked() as state:
            state["running"][key] = {"label": args.label,
                "processes": [[os.getpid(), identity(os.getpid())]]}
        result = 1
        try:
            child = subprocess.Popen(command, start_new_session=True, cwd=ROOT)
            with locked() as state:
                state["running"][key]["processes"].append([child.pid, identity(child.pid)])
                state["running"][key]["group"] = [child.pid,
                    Path("/proc/sys/kernel/random/boot_id").read_text().strip()]
            result = child.wait()
        finally:
            with locked() as state:
                state["running"].pop(key, None)
                state["last_finished"] = time.time()
                log(f"{args.label}；结果：退出码 {result}；缓存/临时文件：.task-cache/（如有），详见持久化清单。")
        return result
    else:
        with locked() as state:
            for key, item in list(state["running"].items()):
                if not alive(item):
                    state["running"].pop(key)
                    state["last_finished"] = time.time()
                    log("核实进程已退出，清除异常遗留执行状态：" + item["label"])
            if state["running"] or time.time() - state["last_finished"] < 3600:
                return 0
            remaining = []
            for value in state["caches"]:
                path = Path(value)
                if not path.resolve().is_relative_to(ROOT / ".task-cache"):
                    remaining.append(value)
                    continue
                try:
                    if path.is_dir() and not path.is_symlink():
                        shutil.rmtree(path)
                    elif path.exists() or path.is_symlink():
                        path.unlink()
                    log("空闲满 1 小时，清理本任务缓存成功：" + value)
                except OSError as error:
                    remaining.append(value)
                    log(f"缓存清理失败：{value}；{error}")
            state["caches"] = remaining
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
