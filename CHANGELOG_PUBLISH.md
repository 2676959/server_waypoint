# Changelog

## Server Waypoint 4.1.1

**Update the server and client mod together.** Waypoint sync requires matching versions. The Velocity protocol is unchanged.

- Added Minecraft 26.4 support for Fabric, Forge, Paper, Folia, Purpur and Velocity. NeoForge support remains at 26.3.
- On Minecraft 26.4, VoxelMap-Updated integration is available only on Fabric.
- Fixed stale waypoints, edits and uploads affecting a list after someone deleted it and recreated it with the same name.
- Fixed Private waypoints appearing in the wrong singleplayer world. Hidden and collapsed Private lists now stay that way when you reconnect or switch servers.
- Fixed Shared edits arriving out of order on Folia when another player changed the same list.
- Fixed waypoint markers disappearing after repeatedly hiding and showing them.
- Navigation now remembers longer waypoint names after you reconnect. If a name is too long to save, you keep your current target.
- Damaged client settings or Local profile data no longer prevent waypoint sync. The client backs up damaged settings before replacing them.
- Reduced disk writes for Private waypoints and repeated work when syncing cross-server waypoints.
- Added missing translations for navigation and network errors in Spanish, Hebrew and Traditional Chinese for Hong Kong and Taiwan.
