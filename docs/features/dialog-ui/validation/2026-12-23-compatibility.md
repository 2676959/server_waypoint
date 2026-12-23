# Dialog compatibility, 2026-12-23 UTC

All 25 dialog targets passed builds and tests. The 21 mod targets each ran with a matching vanilla client. The four Paper targets ran on six versions in the browser checks and one more, 26.3, in the Velocity checks. Each run used an isolated loopback dedicated server. The installed backend JARs matched the Gradle outputs byte for byte.

## Version matrix

Each row names a Stonecutter target. Where a build covers multiple versions, the runtime column names the versions actually exercised. **Pass** in Response covers the native interaction sequence below. Visual records the Shared results screenshot inspected for each run. Multiplayer counts separate two-player tests. A stage number refers to the [earlier checks](2026-12-22-dialogs.md), which used earlier iterations of the dialogs. A dash means no two-player check was recorded for that target.

| Target | Build and tests | Runtime versions | Startup | Response | Visual | Multiplayer |
| --- | --- | --- | --- | --- | --- | --- |
| 1.21.6-fabric | Pass | 1.21.6 | Pass | Pass | Long name | Stages 1–2 |
| 1.21.9-fabric | Pass | 1.21.9 | Pass | Pass | Long name | — |
| 1.21.11-fabric | Pass | 1.21.11 | Pass | Pass | Long name | — |
| 26.1.2-fabric | Pass | 26.1.2 | Pass | Pass | Long name | — |
| 26.2-fabric | Pass | 26.2 | Pass | Pass | Long name | — |
| 26.3-fabric | Pass | 26.3 | Pass | Pass | Long name | — |
| 26.4-fabric | Pass | 26.4 | Pass | Pass | Long name | Stages 1–5 |
| 1.21.6-forge | Pass | 1.21.6 | Pass | Pass | Empty list | Stages 1–2 |
| 1.21.9-forge | Pass | 1.21.9 | Pass | Pass | Empty list | — |
| 1.21.11-forge | Pass | 1.21.11 | Pass | Pass | Empty list | — |
| 26.1.2-forge | Pass | 26.1.2 | Pass | Pass | Empty list | — |
| 26.2-forge | Pass | 26.2 | Pass | Pass | Empty list | — |
| 26.3-forge | Pass | 26.3 | Pass | Pass | Empty list | — |
| 26.4-forge | Pass | 26.4 | Pass | Pass | Empty list | Stages 1–2 |
| 1.21.6-neoforge | Pass | 1.21.6 | Pass | Pass | Empty list | Stages 1–2 |
| 1.21.7-neoforge | Pass | 1.21.7 | Pass | Pass | Empty list | — |
| 1.21.9-neoforge | Pass | 1.21.9 | Pass | Pass | Empty list | — |
| 1.21.11-neoforge | Pass | 1.21.11 | Pass | Pass | Empty list | — |
| 26.1.2-neoforge | Pass | 26.1.2 | Pass | Pass | Empty list | — |
| 26.2-neoforge | Pass | 26.2 | Pass | Pass | Empty list | — |
| 26.3-neoforge | Pass | 26.3 | Pass | Pass | Empty list | Stages 1–2 |
| 1.21.7-paper | Pass | 1.21.7, 1.21.8 | Pass | Pass | Long name | Stages 1–2 |
| 1.21.9-paper | Pass | 1.21.9 | Pass | Pass | Long name | — |
| 1.21.11-paper | Pass | 26.1.2 | Pass | Pass | Long name | — |
| 26.2-paper | Pass | 26.2, 26.3, 26.4.1 | Pass | Pass | Long name · 26.3 Remote | 26.3 Velocity, stage 6 · 26.4.1 stages 1–5 |

The preceding 1.21.5 Fabric, Forge and NeoForge builds and the 1.21 Paper build on 1.21.6 also passed builds and tests. Each started, answered `wp help` and rejected `wp ui` in the console. Their JARs omitted the native adapter. No older graphical clients were run. Paper compatibility tests covered the 1.21.6, 1.21.7, 1.21.8 and 1.21.9 boundaries.

## Vanilla clients

The test launcher ran the vanilla game with no loader or client mods. On the render thread it sent `/wp ui`, used Tab and Enter for Shared, clicked Search with an empty query, used keyboard Back followed by mouse Back, pressed Escape, reopened, clicked Private, used keyboard Back and clicked Close. It waited for each expected screen. The probes used Minecraft screen events and captured in-game screenshots. They did not use physical input.

- Fabric and Paper showed a long Slime Farm name followed by list and dimension. Forge and NeoForge loaded their empty collections from `defaultconfigs`. Both states retained Search, Sort, Back and Close. Long labels showed only part of the text at a time inside the button.
- The English runs used an 850 × 540 window and GUI scales 2–4. The offline server’s temporary chat warning overlapped part of the header at scale 4. A Spanish run on Paper 26.4.1 used 700 × 480 at scale 4 after the warning cleared. The picker and Shared controls fit. Results needed vertical scrolling to see all of Back. The full name wrapped in Details. Tab reached the edit action below the viewport. Escape from Advanced returned to the main form. Escape from the unchanged form restored the results.
- Initial harness runs needed a separate launcher package for signed client JARs, matching 1.21.8 mappings, updated 26.3–26.4 input conventions, the Forge server shim and a single ASM version on the Fabric classpath. The table reflects successful reruns. No backend changes were required for these launcher issues.
- The 27 English runs checked the common browser flow. They do not establish every edit or cross-server path on every platform. Stage 6 used protocol players for proxy travel and a separate vanilla client to check Remote before and after a destination disconnect. Stage 7 did not repeat modded client tests or exercise Folia, Purpur, physical devices, every patch version or all six locales visually.

## Automated checks

The [stage 3 Gradle command](2026-12-22-dialogs.md#stage-3) covered all 29 versioned builds plus common, cross-server, proxy-common and Velocity. The final 33 project reports counted 31,618 tests, 814 skipped and zero failures or errors, including 806 passing common tests. The initial run had a `PEER_DISCONNECTED` failure during setup in `ConnectionLifecycleTest.missingRegistrationAndTranscriptMismatchNeverBecomePresence`. The isolated proxy suite and two subsequent full commands passed. Gradle reused up-to-date tasks.

`TranslationFilesTest` checked the six common locales with Java `MessageFormat` and Adventure rendering, including the server name in the changed-catalog warning, search results, empty search results and sort labels.
