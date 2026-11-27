"""Check that 4.1.0 backends export only Shared waypoints through Velocity."""
import argparse
import json
from pathlib import Path
import shutil

from release_server import ALICE, DIM, Console, available_port, stage_backend, start_bot
from runner import fresh_directory, sha256, write_json


def exercise(args, home, result):
    ports = set()
    while len(ports) < 4:
        ports.add(available_port())
    proxy_port, coordinator, *backend_ports = sorted(ports)
    ids = ("release-a", "release-b")
    proxy_path = fresh_directory(home / "velocity")
    config = proxy_path / "plugins/server_waypoint"
    config.mkdir(parents=True)
    (config.parent / "bStats").mkdir()
    (config.parent / "bStats/config.txt").write_text("enabled=false\n")
    shutil.copy2(args.proxy_plugin, config.parent / args.proxy_plugin.name)
    write_json(config / "cross-server.json", {
        "enabled": True, "transportMode": "PLAINTEXT", "listen": f"127.0.0.1:{coordinator}",
        "backends": {name: {"enabled": True, "velocityServer": name} for name in ids},
    })
    backend_addresses = "\n".join(f'{name} = "127.0.0.1:{port}"' for name, port in zip(ids, backend_ports))
    (proxy_path / "velocity.toml").write_text(f'''config-version = "2.9"
bind = "127.0.0.1:{proxy_port}"
online-mode = false
force-key-authentication = false
player-info-forwarding-mode = "none"
forwarding-secret-file = "forwarding.secret"
[servers]
{backend_addresses}
try = ["{ids[0]}"]
[advanced]
login-ratelimit = 0
[forced-hosts]
''')
    backends = []
    server_paths = []
    for name, port in zip(ids, backend_ports):
        path, command = stage_backend(args, home / name, port)
        server_paths.append((path, command))
        config = path / "plugins/ServerWaypoint"
        config.mkdir()
        write_json(config / "cross-server.json", {
            "enabled": True, "transportMode": "PLAINTEXT", "serverId": name,
            "coordinator": f"127.0.0.1:{coordinator}", "catalogExport": "PUBLIC",
        })

    proxy = Console([str(args.java), "-Xmx512M", "-jar", str(args.velocity)], proxy_path)
    player = None
    try:
        proxy.expect(r"Done \(", timeout=120)
        for path, command in server_paths:
            backends.append(Console(command, path))
        for backend in backends:
            backend.expect(r"Done \(", timeout=180)
        player = start_bot(str(args.mcc), ALICE, proxy_port, home / ALICE, args.minecraft)
        backends[0].expect(ALICE + r" joined the game")
        backends[0].send(f'tellraw {ALICE} "ReleaseReady"')
        player.expect("ReleaseReady")
        player.send("/send /server " + ids[1])
        backends[1].expect(ALICE + r" joined the game")
        player.command("/send /wp add 24 90 35 ProxyShared PublicPoint", r"Added .*PublicPoint")
        player.command("/send /wp private add -24 90 -35 ProxyPrivate PrivatePoint", r"Added .*PrivatePoint")

        # Put a fresh shared delta after the private mutation so remote presence proves catalog propagation.
        player.command("/send /wp add 26 90 35 ProxyShared AfterPrivate", r"Added .*AfterPrivate")
        rejoin = len(backends[0].read())
        player.send("/send /server " + ids[0])
        backends[0].expect(ALICE + r" joined the game", rejoin)
        offset = len(player.read())
        player.command(f"/send /wp remote list {ids[1]} {DIM} ProxyShared", r"AfterPrivate")
        if "PrivatePoint" in player.read()[offset:]:
            raise AssertionError("Private waypoint appeared in the remote shared list")
        player.command(f"/send /wp remote list {ids[1]} {DIM} ProxyPrivate", r"No list|could not find|does not exist")
        player.command(f"/send /wp remote tp {ids[1]} {DIM} ProxyShared PublicPoint",
                       r"Arrived at .*PublicPoint on release-b")
        backends[1].command(f"data get entity {ALICE} Pos", r"\[24\.5d, 90\.0d, 35\.5d\]")
        result["checks"].extend(("shared catalog export", "private catalog exclusion", "remote teleport arrival"))
    finally:
        if player:
            player.stop("/quit", 6)
        for backend in reversed(backends):
            backend.stop("stop", 60)
        proxy.stop("shutdown", 30)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("java", "server", "plugin", "mcc", "output", "velocity", "proxy-plugin"):
        parser.add_argument("--" + key, type=lambda value: Path(value).resolve(), required=True)
    parser.add_argument("--minecraft", required=True, help="Protocol version of the backends")
    args = parser.parse_args()
    home = fresh_directory(args.output)
    result = {"backends_sha256": sha256(args.plugin), "proxy_plugin": args.proxy_plugin.name,
              "proxy_plugin_sha256": sha256(args.proxy_plugin), "velocity_sha256": sha256(args.velocity),
              "checks": [], "status": "FAIL"}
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
