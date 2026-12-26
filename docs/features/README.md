# Features

- [Client config](client-config/) — client settings screen, settings list widget and mod-list entry points.
- [Client loading](client-loading/) — production startup failures, loader API boundaries and validation evidence.
- [Command feedback](command-feedback/) — `/wp` chat feedback: menu, lists, details, pickers, remote browsing and console output.
- [Cross-server waypoints](cross-server/) — discovery and teleportation over Velocity.
- [Native waypoint dialogs](dialog-ui/) — the server-side `/wp ui` manager for vanilla clients, design plans and compatibility checks.
- [GUI tooltips](gui-tooltips/) — themed tooltips in the mod's screens: surface, scheduling, placement and layering.
- [Jar packaging](jar-packaging/) — what each release jar ships, the `cross-server` module boundary and the release gate's content checks.
- [Private and local waypoints](private-waypoint/) — owner-only server collections, independent client profiles, collection views, and explicit copying.
- [Publishing](publishing/) — Modrinth and CurseForge metadata, release checklists, artifact manifests and upload recovery.
- [Server performance](server-performance/) — current-release audits, zero-player test worlds, Azalea bot tiers, measured repairs and future regression gates.
- [Theme editor](theme-editor/) — the color theme editor: raw key list, key editor, live preview with usage markers, Reset and Save.
- [Upload transport](upload/) — chunked upload/download transport and startup fixes.
- [VoxelMap sync](voxelmap-sync/) — VoxelMap waypoint sync on Fabric, Forge and NeoForge: target matrix, gating, mixin registration and checks.
- [Waypoint form](waypoint-form/) — add and edit screens: layout, checks, feedback and keyboard use.
- [Waypoint icons](waypoint-icons/) — item and VoxelMap icon selection and display plan.
- [Waypoint manager](waypoint-manager/) — manager screen states, layout and empty states.
- [Server-side world markers](world-marker/) — private display entities projected toward a navigation target, saved size and distance settings, feature contract and validation evidence.

Each feature owns `plans/`, `specs/` and `validation/`, indexed by its README.
