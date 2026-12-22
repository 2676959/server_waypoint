# Waypoint list recreation in live multiplayer

**All three scenarios passed** on 2026-12-22 with Server Waypoint 4.1.1 at `3e55383a` (protocol 4). Bob deleted each Shared list and recreated it in `minecraft:overworld` with the same name and revision counter. The new generation UUID let the server distinguish the replacement from the original.

| List | Original UUID prefix | Replacement UUID prefix | Counter before and after |
| --- | --- | --- | --- |
| Reconnect | `385590fe` | `19e5d0c3` | 2 |
| Editor | `dd9d3ae3` | `e21a7264` | 2 |
| Mirror | `d5fa5708` | `8cef7655` | 2 |

## Reconnect with a cached revision

While Alice was offline, Bob recreated `Reconnect/Home` at (80, 64, 80). Alice restarted her client with the same game directory and server address. The reconnect request carried the cached UUID and counter 2. Paper returned the replacement UUID at counter 2. Both the live waypoint and Alice's saved cache changed from (10, 64, 10) to (80, 64, 80).

## Save from an open editor

Alice entered yaw 90 in the editor for `Editor/Home`. Bob recreated the list and waypoint with yaw 0. Both clients had received the replacement when Alice submitted the original form. The request still carried the original UUID.

Paper returned `STALE_REVISION`. The editor stayed open, showed the error and retained Alice's input. The server file and both clients kept yaw 0. Reopening the editor and saving returned `SUCCESS`. Both clients then showed yaw 90 at counter 3.

## Upload pending during recreation

Alice ran `/wp upload xaero force local delete minecraft:overworld Mirror`. A loopback relay held the Xaero response containing `Mirror/Original` for about four seconds while Bob recreated the list with `Mirror/Replacement`.

When the relay forwarded the unchanged response, Paper reported `outcome=partial`, `stale_dimensions=1` and zero additions, replacements or deletions. The replacement survived on disk and on both clients. A fresh upload with updated Xaero data returned `outcome=success`, `stale_dimensions=0` and `unchanged=1`.

## Environment and verification

Two offline HeadlessMC clients joined an isolated Paper 26.2 build 24 server on loopback. Both ran Minecraft 26.2 with Fabric Loader 0.20.1 and Fabric API 0.152.1. Alice also ran Xaero's Minimap 26.1.0 and XaeroLib 1.4.0. A client-only test mod drove commands and the editor on the game thread. Server Waypoint was the only server plugin.

After clean shutdown, the server and both client files matched on every list, generation, counter and waypoint field. The comparison excluded only the client display settings `show` and `expand`. The run covered Shared lists on this Paper and Fabric combination. Rendering, physical input, Private lists, Folia and other loaders were outside its scope.

| Server Waypoint artifact | SHA-256 |
| --- | --- |
| `server_waypoint-4.1.1-paper-mc26.2-26.4.jar` | `3b274d9e3672b624377815042b5e49a451e7b407285c80b4d35c38ef6849fe59` |
| `server_waypoint-4.1.1-fabric-mc26.2.jar` | `abb63a2fc655e539bb162145d09e069859918448e234bbb5266d04db21da8f37` |
