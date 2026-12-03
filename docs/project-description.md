# Server Waypoint

[![Fabric](https://img.shields.io/badge/1.20.x%20%201.21.x%20%2026.1--26.3-555555?style=flat-square&label=Fabric&labelColor=dbb69b)](https://modrinth.com/plugin/server_waypoint/versions?l=fabric)
[![Forge](https://img.shields.io/badge/1.20.x%20%201.21.x%20%2026.1--26.3-555555?style=flat-square&label=Forge&labelColor=959eef)](https://modrinth.com/plugin/server_waypoint/versions?l=forge)
[![NeoForge](https://img.shields.io/badge/1.20.2--1.20.6%20%201.21.x%20%2026.1--26.3-555555?style=flat-square&label=NeoForge&labelColor=f99e6b)](https://modrinth.com/plugin/server_waypoint/versions?l=neoforge)
[![Paper](https://img.shields.io/badge/1.21.x%20%2026.1--26.3-555555?style=flat-square&label=Paper&labelColor=eeaaaa)](https://modrinth.com/plugin/server_waypoint/versions?l=paper)
[![Folia](https://img.shields.io/badge/1.21.x%20%2026.1--26.3-555555?style=flat-square&label=Folia&labelColor=a5e388)](https://modrinth.com/plugin/server_waypoint/versions?l=folia)
[![Velocity](https://img.shields.io/badge/1.20.x%20%201.21.x%20%2026.1--26.3-555555?style=flat-square&label=Velocity&labelColor=8ec9ea)](https://modrinth.com/plugin/server_waypoint/versions?l=velocity)

[![discord-singular](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/social/discord-singular_vector.svg)](https://discord.com/invite/tKtSSYDkHx)

Server Waypoint adds shared and private waypoints to Minecraft servers. Players can browse, edit and navigate to waypoints through clickable chat without a client mod. The optional client mod adds a waypoint manager, local waypoints, in-world markers and minimap sync.

It runs on Fabric, Forge, NeoForge, Paper, Folia and Purpur. An optional Velocity plugin lets players browse and teleport to waypoints on other servers.

## Features

### Server (no client mod needed)

| Feature | Description |
| --- | --- |
| **Shared waypoints** | Named lists for each dimension. Waypoints have a color and initials, plus an optional item icon, description and keywords. |
| **Private waypoints** | Personal lists saved on the server and visible only to their owner. Open them with `/wp private`. |
| **Chat menus** | Browse, search, sort, add, edit and remove waypoints by clicking in chat. Hover over a waypoint for its details. |
| **Navigation** | Find a Shared or Private waypoint with a compass, map, boss bar, action bar, floating label or world marker. Use one or several at once. |
| **World marker** | See your navigation target's initials, distance and optional item icon in the world. Only you can see the marker. It works without a resource pack. |
| **Teleport** | Teleport to a waypoint from chat or the manager, if you have permission. |
| **Restore** | Removing a waypoint gives a Restore link that works once within 10 minutes. |
| **Cross-server** | Browse and teleport to waypoints on other servers behind a Velocity proxy, from chat or the manager. |
| **Styled text** | Display names and descriptions accept JSON text components for colors and formatting. |
| **Permissions** | Choose who can add, edit, remove, navigate, teleport and upload. Supports LuckPerms on Fabric and Paper. |
| **Server settings** | Set per-player limits for Private waypoints, choose who sees Shared waypoint announcements and control which map mods players can upload from. |
| **Translations** | Messages follow each player's language setting. Includes English, Chinese (Simplified, Traditional and Hong Kong), Spanish and Hebrew. |

### Client mod (optional)

| Feature | Description |
| --- | --- |
| **Waypoint manager** | Open with **Right Shift** or `/wp_gui` to browse, search and edit Shared, Private and Local waypoints. View them together or separately and copy them between collections. The status bar shows when server waypoints are ready and flags version mismatches. |
| **Teleport shortcuts** | Hover over a waypoint and press **T** to teleport if you have permission. In Client Settings, rebind the key or choose a double-click, right-click or middle-click shortcut. |
| **In-world markers** | Show enabled waypoints in the world with their color, initials and optional item icon. Look at a marker to see its name and distance. |
| **Local waypoints** | Keep waypoints in client-side profiles for singleplayer and multiplayer. Switch profiles from the manager's status bar. The client selects the associated profile when you join a 4.1.0 server. You can also bind a profile to a world on a server without Server Waypoint. |
| **Map mod sync** | Show Shared waypoints in Xaero's Minimap or VoxelMap-Updated, and upload your map waypoints when permitted. |
| **Xaero's World Map** | Add and edit server waypoints from the world map's right-click menu. Requires Xaero's Minimap. |
| **Notifications** | Choose Chat, Toast or Off for Shared and Private waypoint and list changes. Set a separate preference for map sync. Syncing Xaero's Minimap and VoxelMap together shows one notification. |
| **Client settings** | Adjust marker size, range and opacity, the GUI theme and map sync. Press **C** in the manager. |

## Getting started

- **Server installation.** Use the Fabric mod with Fabric API, the Forge or NeoForge mod, or the Paper plugin for Paper, Folia and Purpur. Join and run `/wp` to browse Shared waypoints or `/wp private` for your own lists. [Paper plugin downloads](https://modrinth.com/plugin/server_waypoint/versions?l=paper)
- **Optional client mod.** Install the Fabric, Forge or NeoForge build for your client. Open the manager with **Right Shift** in multiplayer or singleplayer.
- **Optional Velocity plugin.** Install it on a proxy running Java 25 and enable cross-server support on at least two dedicated backends running Server Waypoint. The feature starts disabled. [Velocity plugin downloads](https://modrinth.com/plugin/server_waypoint/versions?l=velocity)

By default, players can add, edit, remove and navigate. Teleporting and uploading require operator permission. Chat can show item icons on Minecraft 1.21.9 and later.

VoxelMap-Updated works with all supported Fabric builds. On Forge it works with Minecraft 1.21.11 and 26.1–26.3. On NeoForge it works with 1.21.2–1.21.4, 1.21.11 and 26.1–26.3.

[Quick start](https://github.com/2676959/server_waypoint/blob/4.1.0/README.md#your-first-waypoint) · [Server guide](https://github.com/2676959/server_waypoint/blob/4.1.0/docs/tips/server-guide.md) · [Waypoint collections and profiles](https://github.com/2676959/server_waypoint/blob/4.1.0/docs/tips/server-guide.md#shared-private-and-local-waypoints) · [World marker guide](https://github.com/2676959/server_waypoint/blob/4.1.0/docs/features/world-marker/README.md) · [Velocity setup](https://github.com/2676959/server_waypoint/blob/4.1.0/docs/tips/server-guide.md#cross-server-teleport-setup)

## Upgrading to 4.1.0

- Update the server and client mod together to keep waypoint sync working. Forge and NeoForge reject a mismatched client mod when the client and server use the same loader. Velocity proxies running Server Waypoint 4.0.x still work with 4.1.0 backends.
- Start navigation again if you were navigating before the upgrade.
- The waypoint manager now closes when it sends a teleport command. Turn off **Close after teleport** under **Client Settings → Waypoint Manager** to keep it open.
- The NeoForge build for Minecraft 1.21–1.21.1 requires NeoForge 21.0.106-beta or newer.

[4.1.0 release notes](https://github.com/2676959/server_waypoint/blob/4.1.0/CHANGELOG_PUBLISH.md)

## Screenshots

### In-world markers

Look at a marker to see the destination's name and distance. Harbour Town uses item icons to mark its spawn, shops, library and docks.

![Four waypoint markers over Harbour Town, with Harbour Spawn highlighted](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/in-world-waypoint-markers.webp)

### Waypoint manager

Open the manager with **Right Shift**. Pick a dimension, expand a list and select a waypoint to see its details.

![Harbour Town expanded in the waypoint manager, with Harbour Spawn selected and its details visible](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/waypoint-manager.webp)

### Map mods

Shared waypoints from Harbour Town appear on Xaero's World Map through Xaero's Minimap. In Client Settings, turn on automatic sync or sync on demand with Xaero's Minimap and VoxelMap-Updated.

![Xaero's World Map with four synced waypoints over the Harbour Town shoreline](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/shared-waypoints-world-map.webp)

![Client settings with automatic and manual sync controls for Xaero's Minimap and VoxelMap](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/map-integration-sync-settings.webp)

### Chat menus

Run `/wp` to browse by dimension and list. Hover over a waypoint to see its description and coordinates, or click it for details and actions.

![Harbour Town's clickable chat list with the Harbour Spawn hover tooltip](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/interactive-chat-waypoint-browser.webp)

![Harbour Spawn's details in chat with edit, navigation and teleport controls](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/interactive-chat-waypoint-details.webp)

### Navigation

The server-side world marker points to your navigation target. Add it to your current target with `/wp navigate use world_marker`.

![Server navigation marker for Harbour Docks with a boat icon, initials and distance](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/server-world-marker.webp)

### Styled text

The Map Library uses JSON text components for its two-color name and formatted description. Its name carries through to the in-world marker.

![Map Library selected in the manager with a gold and aqua name and multicolored description](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/json-styled-waypoint-details.webp)

![Map Library marker showing its gold and aqua name over the village library](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/json-styled-waypoint-marker.webp)

### Cross-server

From Survival, `/wp remote` shows the status and waypoint count for Arcade, Building and Creative. Open Creative in the manager to browse destinations such as Starship Drydock and teleport there if you have permission.

![Remote chat browser showing Arcade, Building and Creative connected from Survival](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/cross-server-chat-browser.webp)

![Remote waypoint manager with Starship Drydock selected and Creative marked Available in the status bar](https://raw.githubusercontent.com/2676959/server_waypoint/4.1.0/docs/gallery/4.1.0/cross-server-waypoint-manager.webp)

## Migrating from MCDR

Convert `locations.json` from the MCDReforged plugins Locations or LocationMarker with [locations2waypoints.py](https://github.com/2676959/server_waypoint/blob/master/locations2waypoints.py), which needs only Python 3. Follow the [migration steps](https://github.com/2676959/server_waypoint/blob/master/README.md#migrate-waypoints-from-mcdr-plugins) to back up your files and copy the output to the right folder.

## Links

- [Community help on Discord](https://discord.com/invite/tKtSSYDkHx)
- [Report a bug on GitHub](https://github.com/2676959/server_waypoint/issues)
- [Source code](https://github.com/2676959/server_waypoint)
- [Translation credits and review status](https://github.com/2676959/server_waypoint/blob/master/TRANSLATOR_CREDITS.md)
- [Help translate on Crowdin](https://crowdin.com/project/server-waypoint)
