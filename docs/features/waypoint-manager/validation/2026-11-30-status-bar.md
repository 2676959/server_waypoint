# Waypoint Manager status bar validation

Run on November 30, 2026, with the 4.1.0 branch and the status bar changes in the working tree.

## Automated tests and loader compilation

```sh
rtk ./gradlew :mods:26.1.2-fabric:test :mods:1.20.1-forge:compileJava :mods:1.21.11-neoforge:compileJava --console=plain
```

| Target | Result |
| --- | --- |
| Fabric 26.1.2 | 1,275 tests passed across 169 suites |
| Forge 1.20.1 | Java compilation passed |
| NeoForge 1.21.11 | Java compilation passed |

The targeted tests cover higher and lower reported protocol versions, protocol zero, invalid and
missing values, a stale handshake, a matching handshake, and clearing diagnostics on disconnect.
They also cover Local access after rejection, saved and visit-only switching, unresolved fingerprints,
storage failure, stale menu feedback, long profile names in narration, and the panel margin at
320×240. The active Stonecutter target stayed on Fabric 26.1.2.

## In-game checks

A disposable HeadlessMC 2.10.0 session ran the production Fabric 26.2 JAR with Fabric Loader 0.20.1
and Java 25. The probe opened the actual Waypoint Manager at 320×240 scaled GUI pixels and checked
the status label and the narrated Shared, Private, and Local state details. It exercised Tab,
Enter, arrow keys, Escape, scrolling and clicks through the manager, then switched profiles with
both the keyboard and mouse.

| Session | Result |
| --- | --- |
| Integrated singleplayer | **Pass.** Showed **Singleplayer**. Profile switching stayed in the manager. |
| Direct Paper 26.2 dedicated server | **Pass.** Showed **Server waypoints ready** after synchronization. Profile switching stayed in the manager. |
| Velocity with two Paper 26.2 backends | **Pass.** Opened a catalog received from the other backend, kept the connected server's status in the footer, and switched Local profiles while staying in the remote view. |

All three command tests finished successfully and the clients exited with code 0. Headless execution
exercised the real screen and input dispatch. Pixel appearance and the older renderer's layering were
outside the live checks.

Local logs and results are in `build/waypoint-status-bar-live/run-164109/`. The production Fabric
26.2 JAR used by the probe had SHA-256
`19ee90391f5288553abc2063411af7edee45870c882718df29a8e1aef85e0703`.

## Panel-aligned placement

The follow-up places the 12-pixel bar two scaled pixels below the panels and aligns it to their
outside edges. A resize regression test confirmed both controls' positions at 427×240, 320×240,
and 854×480. The Fabric 26.1.2 suite passed all 1,276 tests, and the Fabric 26.3 target compiled.

The Fabric 26.2 HeadlessMC probe confirmed the new positions at 320×240 and passed profile
switching in singleplayer, on a direct Paper server, and while browsing a Velocity catalog.
The run is in `build/waypoint-status-bar-live/run-164742/`.
