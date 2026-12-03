"""Exercise the 4.1.0 Paper/Folia plugin from two vanilla-protocol players."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import time
import uuid

from runner import fresh_directory, sha256, write_json

DIM = "minecraft:overworld"
ALICE = "ReleaseAlice"
BOB = "ReleaseBob"
ANSI = re.compile(r"\x1b\[[0-?]*[ -/]*[@-~]")


def offline_id(name):
    digest = hashlib.md5(("OfflinePlayer:" + name).encode()).digest()
    return str(uuid.UUID(bytes=digest, version=3))


class Console:
    def __init__(self, args, directory, env=None, name="console.log"):
        directory.mkdir(exist_ok=True)
        self.log = directory / name
        with self.log.open("w") as output:
            self.process = subprocess.Popen(args, cwd=directory, stdin=subprocess.PIPE, stdout=output,
                                            stderr=subprocess.STDOUT, text=True, env=env)

    def send(self, line):
        self.process.stdin.write(line + "\n")
        self.process.stdin.flush()

    def read(self):
        return ANSI.sub("", self.log.read_text(errors="replace"))

    def expect(self, pattern, start=0, timeout=30):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            match = re.search(pattern, self.read()[start:], re.IGNORECASE)
            if match:
                return match
            if self.process.poll() is not None:
                raise RuntimeError(f"{self.log} exited {self.process.returncode} before {pattern!r}")
            time.sleep(0.1)
        raise TimeoutError(f"{self.log} missing {pattern!r}")

    def command(self, line, expected):
        start = len(self.read())
        self.send(line)
        return self.expect(expected, start)

    def stop(self, command, timeout):
        if self.process.poll() is not None:
            return
        try:
            self.send(command)
            self.process.wait(timeout=timeout)
        except (BrokenPipeError, subprocess.TimeoutExpired):
            self.process.terminate()
            try:
                self.process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                self.process.kill()
                self.process.wait()


def available_port():
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        return listener.getsockname()[1]


def start_bot(mcc, name, port, directory, minecraft="auto"):
    directory.mkdir(exist_ok=True)
    (directory / "MinecraftClient.ini").write_text(
        '[Main.Advanced]\nLanguage = "en_us"\nExitOnFailure = true\nShowSystemMessages = true\n'
        f'MinecraftVersion = {json.dumps(minecraft)}\n')
    return Console([mcc, name, "-", f"127.0.0.1:{port}", "--EnableSentry=false", "--Language=en_us"],
                   directory, env={**os.environ, "DOTNET_ReadyToRun": "0"})


def absent_after_barrier(server, observer, name, since, forbidden):
    marker = "ReleaseBarrier" + str(since)
    observer_offset = len(observer.read())
    server.send(f'tellraw {name} {json.dumps(marker)}')
    observer.expect(marker, observer_offset)
    if forbidden in observer.read()[since:]:
        raise AssertionError(f"{name} received {forbidden}: {observer.log}")


def stage_backend(args, home, port):
    work = fresh_directory(home)
    plugins = work / "plugins"
    plugins.mkdir()
    shutil.copy2(args.plugin, plugins / args.plugin.name)
    (plugins / "bStats").mkdir()
    (plugins / "bStats/config.yml").write_text("enabled: false\n")
    for name in ("cache", "libraries", "versions"):
        source = args.server.parent / name
        if source.is_dir():
            shutil.copytree(source, work / name)
    eula = args.server.parent / "eula.txt"
    if not eula.is_file() or not re.search(r"(?m)^eula=true\s*$", eula.read_text()):
        raise ValueError("Use a local Paper/Folia runtime with an existing accepted eula.txt")
    shutil.copy2(eula, work / "eula.txt")
    (work / "server.properties").write_text(
        f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\n"
        "level-type=minecraft:flat\ngamemode=creative\nspawn-protection=0\nview-distance=3\nsimulation-distance=3\n"
        "generate-structures=false\nallow-nether=false\n")
    write_json(work / "ops.json", [{"uuid": offline_id(ALICE), "name": ALICE,
                                  "level": 4, "bypassesPlayerLimit": False}])
    java = [str(args.java), "-Xms256M", "-Xmx1400M", "-jar", str(args.server), "--nogui"]
    return work, java


def exercise(args, home, result):
    port = available_port()
    work, java = stage_backend(args, home / "server", port)
    server = Console(java, work)
    bots = []
    try:
        server.expect(r"Done \(", timeout=180)
        server.expect(r"ServerWaypoint.*4\.1\.0")
        for name in (ALICE, BOB):
            bot = start_bot(str(args.mcc), name, port, home / name)
            bots.append(bot)
            server.expect(re.escape(name) + r" joined the game")
            server.send(f'tellraw {name} "ReleaseReady"')
            bot.expect("ReleaseReady")

        owner, observer = bots
        add = "wp private add 12 90 -30 ReleasePrivate OwnerPoint"
        observer_start = len(observer.read())
        owner.command("/send /" + add, r"Added .*OwnerPoint")
        absent_after_barrier(server, observer, BOB, observer_start, "OwnerPoint")
        observer.command(f"/send /wp private details waypoint {DIM} ReleasePrivate OwnerPoint",
                         r"No waypoint called .*OwnerPoint|has no lists yet")
        observer.command("/send /wp private add -22 90 30 ReleasePrivate OwnerPoint", r"Added .*OwnerPoint")
        observer.command(f"/send /wp private details waypoint {DIM} ReleasePrivate OwnerPoint", r"-22")
        owner.command(f"/send /wp private details waypoint {DIM} ReleasePrivate OwnerPoint", r"-30")
        result["checks"].append("private owner isolation and same-name records")

        owner.command(f"/send /wp private edit waypoint {DIM} ReleasePrivate OwnerPoint set description OwnerNote",
                      r"Updated .*OwnerPoint")
        owner.command(f"/send /wp private details waypoint {DIM} ReleasePrivate OwnerPoint", "OwnerNote")
        owner.command("/send /wp private add 15 90 -30 ReleasePrivate RetainedPoint", r"Added .*RetainedPoint")
        observer.command(f"/send /wp private tp {DIM} ReleasePrivate OwnerPoint",
                         r"permission|Unknown.*command|Incorrect argument")
        owner.command(f"/send /wp private tp {DIM} ReleasePrivate OwnerPoint", r"Teleported")
        owner.command("/send /execute positioned 12.5 90 -29.5 if entity @s[distance=..0.1] run say ReleaseArrival",
                      r"ReleaseAlice.*ReleaseArrival")
        owner.command(f"/send /wp private navigate {DIM} ReleasePrivate OwnerPoint world_marker", r"navigating")
        owner.command("/send /wp navigate config world_marker size 1.5", r"World marker size.*1\.5")
        owner.command("/send /wp navigate config world_marker distance 8", r"World marker distance.*8")
        result["checks"].append("private edit, teleport permission and arrival, marker commands")

        observer_start = len(observer.read())
        owner.command("/send /wp add 20 90 30 Announcements AnnounceAll", r"Added .*AnnounceAll")
        observer.expect(r"ReleaseAlice added .*AnnounceAll", observer_start)
        config_path = work / "plugins/ServerWaypoint/config.json"
        config = json.loads(config_path.read_text())
        config["Features"]["waypointUploadPlatforms"] = ["xaero"]
        config["privateWaypoints"]["maxWaypointsPerPlayer"] = 1
        for mode in ("ops", "off"):
            config["Features"]["broadcastFeedback"] = mode
            write_json(config_path, config)
            server.command("wp reload", r"reload")
            name = "Announce" + mode.title()
            observer_start = len(observer.read())
            owner.command("/send /wp add 21 90 30 Announcements " + name, "Added .*" + name)
            absent_after_barrier(server, observer, BOB, observer_start, name)
            if mode == "ops":
                server.command(f"op {BOB}", f"Made {BOB} a server operator")
                observer_start = len(observer.read())
                owner.command("/send /wp add 22 90 30 Announcements AnnounceOperator", r"Added .*AnnounceOperator")
                observer.expect(r"ReleaseAlice added .*AnnounceOperator", observer_start)
        owner.command("/send /wp upload voxelmap", r"Uploads from VoxelMap are disabled")
        owner.command("/send /wp upload xaero", r"Uploading needs Server Waypoint on your client")
        owner.command("/send /wp private add 20 90 30 ReleasePrivate OverflowPoint", r"private waypoint limit")
        owner.command(f"/send /wp private details waypoint {DIM} ReleasePrivate OwnerPoint", "OwnerNote")
        owner.command(f"/send /wp private details waypoint {DIM} ReleasePrivate RetainedPoint", "RetainedPoint")
        result["checks"].append("broadcast modes, upload allowlist and quota after reload")
    finally:
        for bot in reversed(bots):
            bot.stop("/quit", 6)
        server.stop("stop", 60)

    server = Console(java, work, name="restart.log")
    try:
        server.expect(r"Done \(", timeout=180)
        player = start_bot(str(args.mcc), ALICE, port, home / "rejoin")
        try:
            server.expect(re.escape(ALICE) + r" joined the game")
            server.send(f'tellraw {ALICE} "ReleaseReady"')
            player.expect("ReleaseReady")
            player.command(f"/send /wp private details waypoint {DIM} ReleasePrivate OwnerPoint", "OwnerNote")
            player.command("/send /wp navigate config world_marker size", r"World marker size.*1\.5")
            player.command("/send /wp navigate config world_marker distance", r"World marker distance.*8")
        finally:
            player.stop("/quit", 6)
        result["checks"].append("private data and marker settings after server restart")
    finally:
        server.stop("stop", 60)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("java", "server", "plugin", "mcc", "output"):
        parser.add_argument("--" + key, type=lambda value: Path(value).resolve(), required=True)
    args = parser.parse_args()
    home = fresh_directory(args.output)
    result = {"server": args.server.name, "server_sha256": sha256(args.server), "plugin": args.plugin.name,
              "plugin_sha256": sha256(args.plugin), "checks": [], "status": "FAIL"}
    try:
        exercise(args, home, result)
        result["status"] = "PASS"
    except Exception as failure:
        result["failure"] = str(failure)
    finally:
        write_json(home / "result.json", result)
        print(json.dumps(result, indent=4))
    return int(result["status"] != "PASS")


if __name__ == "__main__":
    raise SystemExit(main())
