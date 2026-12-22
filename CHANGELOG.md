# Changelog

## Server Waypoint 4.1.1

**Update the server and client mod together.** 4.1.1 uses protocol 4 for waypoint sync. A 4.1.0 client cannot sync with a 4.1.1 server, or vice versa. The Velocity protocol is unchanged.

### Minecraft 26.4

- Added Fabric and Forge builds for Minecraft 26.4. The Paper plugin now covers 26.2–26.4 on Paper, Folia and Purpur. The Velocity plugin also supports 26.4 backends.
- On Minecraft 26.4, VoxelMap-Updated integration is available only on Fabric.
- NeoForge support remains at 26.3. We deferred the 26.4 build because NeoForge hits the ASM 9.11 operation limit when transforming the `GuiMap` class in Xaero's World Map.

### Fixes

- Recreating a waypoint list under the same name now gives it a new ID. Reconnecting players receive the new list even if its revision counter matches the old one. The server rejects edits based on the deleted list and skips the affected dimension in pending uploads.
- Each singleplayer save now has its own Private waypoint cache. Worlds with matching list names and revisions could previously show each other's waypoints.
- Private lists remember whether you hid or collapsed them when you disconnect or switch servers, even if no further waypoint updates arrive.
- Shared edits from the waypoint manager now refresh navigation and broadcast in revision order. On Folia, a simultaneous command in another region could cause clients to miss both updates.
- The client uses default settings if `client-config.json` is empty, malformed or unreadable. It backs up the damaged file before saving new settings and replaces the file atomically where supported.
- Invalid Local profile records now report a storage error and leave the index untouched. Shared and Private waypoint setup can continue.
- Long waypoint names can now survive a navigation session save and reload. If a target's identifiers exceed the storage budget after JSON escaping, selecting it leaves the current navigation target in place.
- Removing markers frees their render IDs. Repeatedly hiding and showing waypoints no longer exhausts the ID pool after 20,000 additions.
- Added missing navigation and network error translations in Spanish, Hebrew and Traditional Chinese for Hong Kong and Taiwan.

### Performance and maintenance

- Private waypoint storage on the server writes only changed dimensions and retries failed writes without rewriting dimensions that already saved.
- Servers reuse the encoded remote catalog across polls while checking each player's permissions. Backends skip serialization when the catalog is unchanged and already delivered.
- The proxy retains unrelated catalog updates while space permits and reuses the encoded snapshot size when checking cache limits.
- Pinned the shared Netty buffer dependency to `4.1.141.Final` and extended translation checks to every English key in all six locales.

## Server Waypoint 4.1.0

This release adds private waypoints on the server, local waypoints on the client, a server-side world marker, and a waypoint manager status bar. It also adds configurable teleport shortcuts, waypoint update notifications and server settings for announcements and uploads.

### Before you update

- **Update servers and clients together.** 4.1.0 changes the network protocol between the client mod and the server, so it doesn't sync with 4.0.x. If the server and the client both run Forge, or both run NeoForge, the loader refuses the connection with a channel version mismatch until the client mod matches. In other combinations, the client gets a chat message naming the version to install and receives no waypoint sync, while commands and chat menus keep working. The Velocity plugin's cross-server protocol is unchanged, so a 4.0.x proxy still links 4.1.0 backends.
- **Navigation starts over once.** 4.1.0 doesn't load navigation sessions saved by 4.0.x. Players who were navigating start again with `/wp navigate`.
- **The waypoint manager closes after teleporting.** Turn off **Close after teleport** under **Client Settings → Waypoint Manager** to keep it open, as in 4.0.x.
- **NeoForge 1.21–1.21.1 needs NeoForge 21.0.106-beta or newer.** The text-field theming relies on a field that NeoForge added in that build.
- Waypoint files, `config.json` and client settings from 4.0.x load as they are. New settings start at the defaults listed below.

### Private waypoints

- Each player can keep their own lists and waypoints on the server, visible only to them. `/wp private` opens your private menu. Add `private` after `/wp` to use `add`, `list`, `details`, `edit`, `remove`, `restore`, `navigate`, `tp` and `help` on your own collection. They work without the client mod.
- Private changes are sent only to their owner. They aren't announced, aren't offered to other servers through Velocity and aren't part of map-mod uploads or downloads.
- New `CommandPermission` levels: `privateList`, `privateAdd`, `privateEdit`, `privateRemove` and `privateNavigate` (default 0), and `privateTp` (default 2), with matching `server_waypoint.command.private.*` permission nodes. Shared permissions don't grant private actions.
- `privateWaypoints.maxWaypointsPerPlayer` (default 1000) and `privateWaypoints.maxListsPerPlayer` (default 100) in `config.json` limit each player's collection; 0 means unlimited. Lowering a limit keeps existing waypoints.
- Private files are saved in `private-waypoints/<player-uuid>/` beside `config.json`, or in the world save for singleplayer and LAN worlds. Backups of `waypoints/` don't include them.
- See [Shared, Private and Local waypoints](docs/tips/server-guide.md#shared-private-and-local-waypoints) for the commands, permissions and storage.

### Local waypoints

- With the client mod, you can keep your own waypoints on your client, separately for each account and server or singleplayer world. They render on any server, including servers without Server Waypoint, and need no map mod.
- Switch Local profiles from the waypoint manager's status bar. Open **Manage profiles…** to create, rename or delete profiles. On a server running 4.1.0, the client selects the profile saved for that backend. You can choose another profile from the menu.
- On servers without Server Waypoint, choose **Bind profile to this world** to let the client recognize that world on future joins through the same address. If several saved worlds match, the manager asks you to choose. **Use once** applies a profile for the current visit. **Rebind to this profile** changes the saved association without moving waypoints between profiles.
- Each profile has its own teleport command for Local waypoints, by default `/execute in {dimension} run tp @s {x} {y} {z} {yaw} ~`. The server decides whether you can run it.

### Waypoint manager

- A collection dropdown shows **Combined** (the default, with each entry's source labelled), **Shared**, **Private** or **Local**. Search, sorting and selection keep each entry's source.
- **Add** saves to Local in the Combined view, or to the collection shown; the form's **Collection** field changes the destination. **Copy** creates an independent copy of a waypoint in any collection.
- The status bar shows the connected server's sync state and, in Remote view, the selected server's catalog status. Hover or focus the status to see the connected world and the availability of Shared, Private and Local waypoints. When a server reports an incompatible protocol version, the tooltip identifies the older side and shows both versions.
- **Teleport shortcut** under **Client Settings → Waypoint Manager** chooses **Keyboard key** (the default), **Double-click**, **Right-click** or **Middle-click** on a waypoint row. **Teleport key** changes the key from `T` ([#36](https://github.com/2676959/server_waypoint/issues/36)).
- **Close after teleport** (on by default) closes the manager when it sends a teleport command.
- In the add and edit forms, typing `-` in a coordinate field adds a minus sign wherever the cursor is, and `+` removes it.

### Navigation

- New `world_marker` navigation method: a private in-world marker pointing toward the selected Shared or Private waypoint, without a client mod or resource pack. It shows a coloured initials badge, distance and an optional registered item icon. VoxelMap images are omitted. It can run alongside the separate `text_display` HUD.
- Use `/wp navigate <dimension> <list> <waypoint> world_marker` or `/wp navigate use world_marker`. The navigation panel includes a World marker toggle, `all` includes it, and administrators can add it to `defaultNavigationMethods`; the built-in default remains `actionbar`.
- `/wp navigate config world_marker size [<multiplier>]` reads or sets size (`0.25`–`4`, default `1`); `distance [<blocks>]` reads or sets the projection radius (`1`–`32`, default `12`). Both settings persist with the session across target changes and reconnects. Near targets stay at the waypoint block centre; markers hide outside the target dimension. See the [feature guide](docs/features/world-marker/README.md) for rendering limits, diagnostics, packet costs and validation status.
- Private waypoints navigate with `/wp private navigate`. Shared and Private navigation share one session per player, so starting either replaces the current target.

### Notifications

- **Waypoint update notifications** under **Client Settings → Waypoint Manager** confirms Shared or Private waypoint and list changes after your client applies them: **Off** (the default), **Chat** or **Toast**. Chat lines use the same clickable references as server announcements. Toasts use the same wording, show the waypoint's icon or initials and name the waypoint or list as chat does. The host of a singleplayer or LAN world is notified of Shared changes too, including changes other players make.
- **Waypoint sync notifications** under **Map mods** shows Xaero's Minimap and VoxelMap sync results as **Chat** (the default), **Toast** or **Off**. When both map mods are synced, one message covers both.
- Edits to Shared waypoints made in the waypoint manager are announced like command edits.

### Server settings

- `Features.broadcastFeedback` chooses who sees chat announcements of Shared waypoint and list changes: `all` (the default), `ops` or `off`. The player making the change always sees the result.
- `Features.waypointUploadPlatforms` lists the map mods players can upload from: `["xaero", "voxelmap"]` by default, and `[]` disables `/wp upload`. Reloading with a platform removed cancels its pending uploads.
- `/wp reload` applies `privateWaypoints`, `waypointUploadPlatforms` and `broadcastFeedback` immediately.

### Fixes

- Forge clients mark waypoint packets as handled after decoding and dispatching them. This prevents a second receive attempt on the consumed payload and the resulting empty-payload errors.
- NeoForge: fixed a startup crash alongside MiniMOTD and other mods that bundle their own Adventure library ([#37](https://github.com/2676959/server_waypoint/issues/37)). The NeoForge JARs now relocate their Adventure classes.
- NeoForge 1.21–1.21.5: fixed a crash when a text field appeared.
- Xaero's World Map: long initials on synced waypoints are shortened to fit the map icon.
- Switching a coordinate to or from local (`^`) mode in the add and edit forms switches all three axes before checking them, so the form no longer reports a false error.
- The game log no longer shows startup warnings about mixin targets that the Minecraft version doesn't have, or about Xaero's Minimap, Xaero's World Map and VoxelMap when they aren't installed ([#38](https://github.com/2676959/server_waypoint/issues/38)).

## Server Waypoint 4.0.1

A patch release: less server lag when players join or change dimension, cheaper navigation-item checks, and map-mod waypoints that reappear after you reconnect.

### Before you update

- 4.0.1 uses the same network protocol as 4.0.0, so 4.0.0 and 4.0.1 clients, servers and Velocity proxies work together. Update the client mod for the map-mod fixes and servers for the rest.

### Performance

- `/wp list` and `/wp remote` add about 86% fewer nodes to the command list that Minecraft rebuilds and sends when a player joins, changes dimension or has their permissions changed. Building that list stalled some servers for several seconds ([#35](https://github.com/2676959/server_waypoint/issues/35)). The options and their suggestions are unchanged, but an invalid `sort`, `order` or `view` value is now reported when the command runs rather than while you type.
- On Paper and Folia, navigation-item checks read item data directly instead of building Bukkit item metadata, and queued inventory checks for the same player merge into one.
- On Fabric, Forge and NeoForge, inventory clicks skip navigation-item cleanup unless a navigation item is involved, and the checks no longer copy item data.
- `/wp list` searches and command suggestions use less memory with large waypoint sets.
- Xaero's Minimap no longer rewrites every server waypoint on each respawn and dimension change.

### Navigation

- Item protection now checks only the navigation compass or map itself. Bundles, shulker boxes and other containers are no longer searched for them, and anything already inside stays. Putting a navigation item into a bundle or an open shulker box is still blocked.
- On Paper and Folia, items that hoppers and other blocks move between containers are no longer checked for navigation items.
- On Fabric, Forge and NeoForge, allays and dropped items are no longer scanned every tick. Giving a navigation item to an allay is still blocked, and dropped navigation items are still removed.

### Fixes

- VoxelMap and Xaero's Minimap restore server waypoints when you rejoin a server whose waypoints haven't changed. In 4.0.0 they could stay missing until a waypoint changed or you used **Sync now**. Automatic syncs also wait until the map mod has loaded the current world.
- On Paper and Folia, a navigation item can no longer be put into an empty bundle.

## Server Waypoint 4.0.0

A major release: navigation that works without the client mod, waypoint icons, uploads from map mods, VoxelMap support, cross-server waypoints through Velocity, and redesigned commands and screens.

### Before you update

- **Update servers and clients together.** 4.0.0 changes the network protocol and doesn't sync with 3.x. Use matching builds on Velocity and every participating backend too.
- **`/wp edit` has a new syntax.** It changes one property at a time: `/wp edit waypoint <dimension> <list> <waypoint> set <property> [<value>]`, or `clear <property>` for an optional one. The 3.x form that took every property at once is gone, so update command blocks and scripts that use it. `/wp add` still accepts its 3.x syntax.
- **Paper now applies the `CommandPermission` levels.** In 3.x, players without an explicit permission node needed operator status. They now get the level set in `config.json`, so with the defaults every player can use `/wp add`, `/wp edit`, `/wp remove` and `/wp navigate`. To limit these to operators again, set their levels to 2 or deny the nodes in your permission plugin.
- **Xaero's Minimap sets synced by 3.x stay behind.** By default, Server Waypoint now marks the sets it creates and changes only those. Sets synced by 3.x have plain list names, so they remain next to the new ones as your own sets. Delete them in Xaero's Minimap if you don't need them.
- **Direct sync into Xaero's Default set is optional and off by default.** Turning on **Sync into Xaero's default set** makes syncing the server list `gui.xaero_default` replace that set's contents, including personal waypoints. Leave it off to use a separate server-owned set.
- **Custom translation files need updating.** Most server message keys were renamed, so language files made for 3.x no longer override them. Start a new file from the 4.0.0 `en_us.json`.
- **Choose the Paper JAR for your Minecraft version.** The ranges are now 1.21–1.21.8, 1.21.9–1.21.10, 1.21.11 plus 26.1–26.1.2, and 26.2–26.3. The new 1.21.9 build provides native chat icons.
- **NeoForge 1.21.6 and 1.21.7–1.21.8 have separate JARs.** Select the download for your exact version range.
- Waypoint files, `config.json` and client settings from 3.x load as they are.

### Navigation

- `/wp navigate <dimension> <list> <waypoint>` guides you to a waypoint with a compass, a map, the boss bar, the action bar or a floating label. It runs on the server, so it works without the client mod.
- `/wp navigate` shows your target and switches methods on and off. `/wp navigate config text_display` moves, turns and resizes the floating label.
- `defaultNavigationMethods` in `config.json` chooses the methods a new session starts with (default: `actionbar`). `CommandPermission.navigate` sets who can navigate (default: level 0).
- Navigation resumes when you rejoin, and the compass, map and label follow edits to the waypoint.
- Navigation maps remember explored terrain when you change targets or regions. Returning to a previously visited region restores its terrain, including after a server restart; unexplored regions start blank.
- Compass and map tooltips show the waypoint and dimension with clearer formatting.

### Waypoints

- Choose an item or a VoxelMap image as a waypoint's icon. Icons appear on in-world markers and in the waypoint manager. Supported VoxelMap images also sync to VoxelMap; item icons use its default waypoint image.
- Waypoints have an optional display name, keywords and description. Lists can have a display name too.
- `/wp remove` answers with a Restore link that works once within 10 minutes.

### Commands

- `/wp` opens a menu: most features are a click away, and each reply links to the next steps. `/wp help [<topic>]` explains every command with usages you can click and examples.
- The console, RCON and command blocks get the same information as plain text.
- On Minecraft 1.21.9 and later, chat feedback shows supported vanilla item sprites and player heads without the client mod. Older versions and unsupported icons retain text or initials.
- Commands run through `/execute as` send feedback to the executing player and a copy labelled **Viewed as** to the original sender. Teleport confirmations name the player who teleported.
- `/wp list` can search, sort by name, distance or colour, change the page size, and show lists, a tree or flat rows. `/wp list dimensions` lists every dimension with its waypoint count. `defaultPageLimit` in `config.json` sets the default page size.
- `/wp details` shows every property of a waypoint or list, with buttons to edit each one.
- `/wp add` on its own picks a list for a waypoint where you stand. `/wp add <x y z> <list> <name>` fills in the initials, a random colour and your facing; put a dimension first to add it elsewhere. The full form also takes keywords, a description and an icon.
- `/wp edit waypoint ... set color` and `set yaw` without a value open a colour picker and a facing picker. `set color random` picks a colour.
- Errors explain the problem and link to a way to fix it.
- `/wp reload` now applies `defaultPageLimit`, `defaultNavigationMethods`, `CommandPermission`, `addWaypointFromChatSharing` and `compressChunkedMessages` immediately.

### Map mods

- **VoxelMap** (Fabric; Forge 1.21.11, 26.1-26.1.2, 26.2 and 26.3; NeoForge 1.21.2-1.21.4, 1.21.11, 26.1-26.1.2, 26.2 and 26.3): server waypoints sync to VoxelMap. Its waypoint list marks them with a sync icon, and editing one opens Server Waypoint's manager.
- **Upload:** `/wp upload <xaero|voxelmap>` imports waypoints from the map mod on your client. Add `force local` to overwrite conflicts with your copy, or `force local delete` to also remove what your map doesn't have. It also works in singleplayer and for the host of a LAN world. Uploading needs level 2 (`upload`) and deleting needs level 4 (`uploadDelete`).
- **Xaero's World Map:** right-click the map to add a waypoint to the server at that spot, or right-click a waypoint to add it to the server or edit its server copy.
- **Xaero's Minimap and VoxelMap:** editing a synced Minimap waypoint opens the server form. VoxelMap's map popup offers actions to add a waypoint to the server or edit its server copy.
- Sharing a Xaero or VoxelMap waypoint in chat prompts the sender to add it to the server through a prefilled form. Waypoints already identified as server waypoints do not prompt again.
- Xaero's Minimap and VoxelMap show synced sets and waypoints under their server names.
- The server list `gui.xaero_default` syncs to a separate Xaero set by default. **Sync into Xaero's default set** applies on the next sync; other lists always use separate sets.
- The client settings list each map mod with its auto sync setting and a **Sync now** button.
- `/wp download` explicitly refreshes map-mod waypoints even when automatic sync is disabled or the server revision has not changed. Downloading one waypoint refreshes that waypoint without treating the rest of its list as synchronized.
- VoxelMap reports synchronized waypoint updates in chat.
- Opening a singleplayer or LAN host world no longer automatically replaces its saved map-mod waypoints. Use **Sync now** for a full refresh; normal waypoint changes still sync when auto sync is enabled.
- World Map editing resolves the waypoint's own dimension and server-owned list, preserving display names, icons, keywords and descriptions. Unresolved VoxelMap markers keep their normal VoxelMap edit screen.
- VoxelMap uploads generate initials from waypoint names and skip waypoints outside the active subworld.

### Cross-server waypoints (Velocity)

- A new Velocity plugin, `server_waypoint-4.0.0-velocity.jar`, links the servers behind one proxy. It's disabled by default and requires Java 25. Get it from [Modrinth](https://modrinth.com/plugin/server_waypoint/versions?l=velocity) or the [GitHub releases](https://github.com/2676959/server_waypoint/releases) and follow the [setup guide](https://github.com/2676959/server_waypoint/blob/4.0.0/docs/tips/server-guide.md#cross-server-teleport-setup).
- `/wp remote` shows the connected servers and their state. `/wp remote list` and `/wp remote details` browse the waypoints other servers share, and `/wp remote tp` teleports you to one. The destination checks the target and your permission before you switch and confirms your arrival. These commands work without the client mod.
- With the client mod, the waypoint manager has a remote view with a server selector.
- Servers connect over an encrypted channel authenticated with pinned public keys (`NOISE_KK`), or unencrypted over loopback on a single machine (`PLAINTEXT`).
- Backend and proxy logs report specific connection failure reasons, including timeouts, protocol mismatches, authentication failures and duplicate server IDs.
- `/serverwaypoint status` on Velocity reports the coordinator's state. `/sw-cross-server-keygen` on a backend console creates the backend's keys without a start-and-stop pass. `serverIconItem` sets the item a backend shows in the server selector.
- New permissions: `remoteList` (default level 0) and `remoteTp` (default level 2).
- Remote teleport checks `remote.tp` on the source player, independently of local `tp` and remote browsing permissions. The destination checks both its own `tp` and `remote.tp` before transfer and again on arrival.
- Permission failures during destination preparation name the destination and show the separate `tp` and `remote.tp` results. Paper's offline checks honor LuckPerms decisions and each node's configured vanilla fallback level.

### Waypoint manager

- New layout: a dimension rail, the waypoint list and a details panel.
- Search by name; sort by name, distance or colour in either direction; group by list; show every dimension at once. Distances convert between Nether and Overworld coordinates.
- The manager remembers its sorting, grouping and dimension view.
- During the current server or world session, the manager also remembers scroll positions separately for each dimension and the all-dimensions view, restoring them when you switch views or reopen the screen.
- Scrollbars in the waypoint list, details panel, client settings and theme variable list fade in on hover, stay visible while dragging and fade out after you leave.
- Escape closes an open popup before the screen. Enter and Space press the focused button.
- The current/remote scope control identifies which waypoints it shows and includes the current server name in its tooltip. Remote waypoints are read-only and show their server's availability.
- In singleplayer, the manager keeps the world running; add, edit, client settings and theme screens pause it.

### Add and edit screens

- A redesigned form with editable dimension and list comboboxes and suggestions for names, coordinates and facing. Initials follow the name until you type your own.
- New fields for keywords, a description and an icon. Problems are marked on the field they belong to.

### Client settings and themes

- A rebuilt settings screen: hover a row to see what it does and its default, ↺ resets one setting and **Reset to defaults…** resets them all. Mod Menu (Fabric) and the Mods screen (Forge and NeoForge) open it.
- New setting: **Render waypoints under F1** (off by default). Waypoints are hidden on loading screens.
- Colour themes: pick Classic (the default), Translucent Dark, Modern Dark, High Contrast or Light, with white glass surfaces and sky-blue accents, or edit the colours in game. The colour theme editor is a developer tool: it lists the theme's raw colour keys with their `#AARRGGBB` values, edits a key in an ARGB field, with the colour picker or with an Alpha slider, and shows an interactive preview of the mod's widgets that marks where the selected key is used. **Reset** undoes every change since you opened the editor, and **Save** is available only when something changed.
- Themes can enable or disable text shadows, including in text fields and suggestions. GUI icons, matching-input feedback and On/Off toggles follow the selected theme's colours. Waypoint initials badges remain shadow-free for readability.
- Tooltips in the mod's screens follow the colour theme.

### Action logging

- Server consoles receive action logs with the player's name and UUID, the original command sender and UUID, and the outcome. Commands run through `/execute as` retain both identities through asynchronous completion.
- Waypoint and list changes, restore, teleports, navigation, uploads, downloads, chat sharing and reload are logged. Save failures and partial uploads have distinct outcomes; browsing and routine synchronization do not produce action entries.

### Platforms

- Minecraft 26.3 on Fabric, Forge, NeoForge and Paper.
- Folia support.
- Waypoint sync, downloads and uploads use a new chunked network transport. `compressChunkedMessages` (default `true`) compresses its messages.
- The Velocity plugin reports anonymous usage statistics to bStats, as the Paper plugin already does.
- Release JARs include only the classes and resources their platform uses. Velocity packages the shared cross-server code and proxy services, reducing its size and removing backend code and translations.

### Translations

- English and Simplified Chinese include all current server and client translation keys. Traditional Chinese, Hong Kong Chinese, Spanish and Hebrew fall back to English in the waypoint details panel, the manager's search, sort and grouping controls, and some navigation and networking messages. Help translate on [Crowdin](https://crowdin.com/project/server-waypoint).
- Many 4.0.0 translations were generated by AI and may contain mistakes. Earlier community credits recognize past contributions; they do not imply review of these translations. Human review status is tracked in [the verification checklist](https://github.com/2676959/server_waypoint/blob/4.0.0/TRANSLATOR_CREDITS.md#human-verification-checklist-for-400).
- Custom server translations use Java `MessageFormat` placeholders (`{0}`, `{1}`); literal apostrophes must be doubled (`''`).

### Fixes

- In singleplayer, adding or editing waypoints could fail with "RenderSystem called from wrong thread", and some changes didn't refresh the markers, the waypoint manager or the map mods.
- Players on Minecraft 1.21.2 and later receive interactive chat feedback instead of console-style output.
- Movement keys work in waypoint screens on Forge and NeoForge while text entry is inactive.
- Open colour pickers and combobox popups no longer leak hover to controls beneath them.
- The waypoint details panel correctly handles its controls and lays out descriptions, including literal `\n` line breaks and formatted text.
- Remote server status indicators keep their intended colours. Chat colour swatches have consistent sizes, and GUI icons use smoother filtering.
- Paper destination preparation uses the configured `tp` and `remoteTp` levels for unset permissions, so allowing non-operators with level `0` works before transfer as well as on arrival.
- NeoForge 1.21.7–1.21.8 registers client packet handling through the appropriate loader API, fixing startup failures.
- VoxelMap icons load from the correct version-specific resources, preserve transparency and display decoded waypoint labels. Item waypoint icons on Minecraft 1.21 also preserve transparency.
- Map-mod sync keeps waypoints in their correct dimensions and preserves personal map data. World Map actions retain the exact server waypoint identity and metadata.
- Combobox selection on older Minecraft versions restores focus correctly. Saving a waypoint in singleplayer refreshes the waypoint manager and map integrations.
- Suggestions and inline completions stay aligned when long input text scrolls horizontally.
- On Minecraft 1.20.1, respawning preserves the player's language for server feedback and navigation. A failed chat broadcast to one player no longer prevents waypoint synchronization or delivery to other players.
- A connection handshake with no waypoint updates no longer triggers an unnecessary full map-mod sync.
- Hovered in-world waypoint icons render above overlapping markers so they remain visible.
- Xaero dependency pins were aligned with the versions required by each map mod, including XaeroLib on Forge 1.20.1.
- Language loading no longer closes a JAR filesystem owned by the mod loader.
- Chat item icons resolve installed mod assets on supported Minecraft versions, so modded item sprites can appear alongside vanilla icons.
- Text fields and comboboxes reset their horizontal view correctly when focus changes. Widget text alignment, waypoint initials contrast and disabled-icon visibility are more consistent.
- The theme editor's preview supports its controls, popups, tooltips and confirmation dialogs interactively.

### Tools

- `locations2waypoints.py` converts the waypoints of the MCDR plugins Locations and LocationMarker into Server Waypoint files.
- Modrinth and CurseForge upload automation uses this changelog by default, while retaining explicit changelog overrides. Upload names identify the platform and Minecraft version range; Fabric uploads list Mod Menu as an optional integration. VoxelMap-Updated remains an optional Modrinth dependency only for targets with a supported build.
- The README now provides installation and first-use instructions, with full command syntax and server setup in a separate reference.
- A reusable live Minecraft verification runner supports disposable worlds, command checks and retained results.
