# Server-side waypoint manager with Minecraft dialogs

Players can open the server’s waypoint manager with `/wp ui` or a button in the `/wp` chat menu, even without the client mod. Native Minecraft dialogs show the collections and actions each player can use.

## In scope

- Browse and search waypoints, view their details and teleport when permitted.
- Show each player only the dialog options their existing command permissions allow. Hide empty action groups.
- Create, edit and delete waypoints. Add, Edit and Copy expose all waypoint properties across two dialogs.
- Copy waypoints between Shared and Private in either direction. Require confirmation before sharing a Private waypoint.
- Manage named waypoint lists.
- Browse other servers’ waypoints and use cross-server travel when enabled.

## Implementation stages

Work through these stages in order. Verify each result before building on it. See the [dialog validation notes](../features/dialog-ui/validation/2026-12-22-dialogs.md) for completed checks.

### 1. Verify native dialogs on all four platforms

**Work.** Split the Paper targets in `settings.gradle.kts` and `paper/versions`, align `CompatibilityChecker` and release metadata, and guard version-specific code in `mods` and `paper`. Define the smallest shared dialog in `common` that opens from `/wp ui`, takes a search value and returns it to the same player without changing waypoint data.

**Pass when** a vanilla client can open, submit, cancel and reopen the dialog on Fabric, Forge and NeoForge 1.21.6 and Paper 1.21.7. Repeat on Paper 1.21.8 and each platform’s newest target. Verify the four Paper boundaries from 1.21.6 through 1.21.9 with `CompatibilityCheckerTest`. Older builds must load without dialog classes, buttons or commands.

### 2. Add the collection picker and permission checks

**Work.** Build the shared session and screen transitions in `common`. Connect `/wp ui` and the chat menu button to the same picker. Translate native actions in `mods` and callbacks in `paper`. Reuse the command permission checks for both visibility and execution. Keep `/wp` and `/wp_gui` behavior intact.

**Pass when** two players see only their own choices, denied actions disappear and blocked actions explain why. Compare against `MenuScreenTest`, `DetailsScreenTest` and `CoreWaypointCommandPrivateTest`. Exercise partial grants, revocation, duplicate clicks, old screens, another player’s response and reconnects. No rejected input may change data.

### 3. Browse and travel on the current server

**Work.** Use `WaypointQueryEngine` and the existing collection, navigation and teleport services for Shared and Private. Add dimension and list selection, paging, search, sort and details. Back should restore the previous collection, filters and page.

**Pass when** identical names in Shared and Private lead to the correct targets. Check empty lists, no matches, multiple pages, player isolation and the Add path without Private browsing. Verify the selected navigation target and actual teleport destination, including denied attempts. Compare results with `WaypointQueryEngineTest` and `NavigationServiceTest`.

### 4. Manage lists and edit waypoints

**Work.** Connect list creation, renaming, display names and empty-list removal to existing backend operations. Add waypoint creation, editing and removal. Keep Main and Advanced values in the same draft. Apply validation, access checks and the list identity and revision check when saving. Preserve existing storage, synchronization and navigation behavior.

**Pass when** all fields survive form switches and a successful save survives restart. Test invalid input, reverting a draft, Escape, discard confirmation, quotas, upload contention and persistence failure. With two players, reproduce a concurrent edit and a deleted and recreated list. Verify the inline warning, Reload and Back to List. Check that no stale edit overwrites newer data.

### 5. Copy between Shared and Private

**Work.** Reuse the editor from stage 4 to prepare an independent copy. Show the final destination and coordinates before sharing. Recheck source access, destination permissions and the exact draft on confirmation.

**Pass when** both copy directions preserve the source. Cancel, a name conflict, a quota failure or a revoked grant must leave the destination unchanged. Verify with two players that no Private data is announced or synchronized to others before an intentional Shared save. Repeating confirmation must not create a second copy.

### 6. Browse remote catalogs and verify travel

**Work.** Reuse `RemoteCatalogQuery` and the existing teleport handoff. Add the server picker, remote search, sorting and details. Check that the selected catalog and list are still current before requesting travel. Keep the proxy protocol unchanged.

**Pass when** a stale catalog is readable with a reason for blocked travel, unavailable or unauthorized entries stay hidden, and remote editing, copying and navigation are absent. Run `RemoteWaypointCommandTest` and `RemoteAuthorizationTest`. On two backends behind Velocity, verify destination arrival and confirm that stale targets and permission failures leave the player on the source server.

### 7. Verify compatibility and document the feature

**Work.** Build and test all 25 planned dialog targets, comprising seven each for Fabric, Forge and NeoForge and four for Paper. Check older supported builds for regressions. Maintain all six `common` translations as screens are added. Run `TranslationFilesTest` and exercise the actual `MessageFormat` output. Update the player guide, support table and feature validation notes.

**Pass when** the version matrix records build, server startup, dialog response, visual and multiplayer results separately. Cover the oldest and newest supported clients per platform, the 26.1.2 to 26.2 boundary, the Paper split and Paper 26.4.1. Inspect long labels, GUI scaling, keyboard and mouse use, Back and Escape. Use existing game automation where it fits and verify dedicated servers with vanilla clients separately. Record missing evidence explicitly.

## Actions by collection

Follow the client manager’s collection boundaries. Apply the server’s existing permissions separately for each action and collection.

- **Shared and Private.** Players can browse, search, sort, navigate, teleport and manage waypoints and lists on the current server. Each player can access only their own Private collection.
- **Remote.** Players can browse, search and sort other servers’ Shared waypoints and teleport to them. They must join the destination server to edit its data. Remote navigation and distance sorting are unavailable.
- **Local.** Waypoints saved on a player’s device stay in the client manager.

## Permission-based options

**Match the command menu on every screen.** Use the same effective player permissions and collection rules as `/wp`. Build the visible choices in `common` so every adapter shows the same options. Omit denied actions entirely, including their shortcuts and confirmation paths. Keep Back and Close available.

| Screen or action | Visibility rule |
| --- | --- |
| Shared | Keep browsing available as in `/wp list`. Check Add, Edit, Remove, Navigate and Teleport independently. |
| Private | Use the command menu’s check for any Private grant. Require `privateList` for browsing, searching and viewing details. Only the owner’s collection is eligible. |
| Private actions | Check the matching Private permission for each action. Shared grants do not apply. A player with only `privateAdd` can add a waypoint or create a list without browsing waypoints. |
| Lists | Use the collection’s Add, Edit and Remove permissions for creation, renaming and deletion. Only empty lists can be removed. |
| Copy | Require permission to read the source and add to the destination. Hide Copy if no destination is available. Confirm before sharing. |
| Remote | Show Remote only with `remoteList` and a nonempty server catalog, as in the chat menu. Check `remoteTp` separately and keep all existing destination checks. |

**Recheck on action.** A visible button never grants permission. Recheck the current player, collection and target before acting, including on Save and final confirmation. If access has changed, reject the action and rebuild the permitted choices without exposing restricted data.

**Explain blocked actions only to players with permission.** When a player lacks permission, omit both the button and the explanation. When the player has permission but the current state blocks the action, replace the button with a short, noninteractive message. Show the button again when the action becomes available.

| Example | What the player sees |
| --- | --- |
| No Remove permission | No Remove button or removal message. |
| Remove allowed, list contains waypoints | “Remove all waypoints before deleting this list.” |
| Remove allowed, list empty | A Remove button. |
| Remote teleport allowed, catalog stale | “Teleport is unavailable until this server’s waypoints refresh.” |

**Private actions without browsing.** Match the existing `/wp private` chat menu. Without `privateList`, hide browsing, search, saved waypoint details and actions that require selecting a waypoint. Keep independently permitted options such as Add Waypoint and New List. Leave operations that require typing a known waypoint identifier to the existing commands. Do not add a manual identifier form to bypass the browser.

**Verification.** Compare chat and dialog choices for the same player. With only `privateAdd`, check that the player can create a waypoint or list without browsing saved waypoints. With `privateEdit` but no `privateList`, verify that the existing command can edit a known waypoint while the dialog shows neither its details nor an editor for it.

Also test navigation without teleport, revoking Edit while a form is open, and emptying a list. Check that the server rejects outdated actions and restores Remove only for a player who has permission.

## Editing waypoints and lists

**Main dialog.** Show the waypoint identifier, display name and X, Y and Z coordinates. Players can choose Advanced, Save or Cancel.

**Advanced dialog.** Let players change initials, colour, icon, facing (yaw), visibility, keywords and description. Returning to the main dialog keeps all unsaved values. Players can switch between both dialogs without writing to storage.

**List editor.** Use one form for the list identifier and display name.

### Leaving the editor

**Confirm only when modified.** Back or Escape in Advanced returns to Main with the current entries. In Main, Cancel or Escape returns immediately if both forms match their opening values. If either has unsaved changes, offer Discard and Keep Editing. Discard leaves without saving. Keep Editing returns to the draft with both forms intact.

**Verification.** Change only the description in Advanced and return to Main. Cancelling should ask for confirmation. Choose Keep Editing and restore the original description. Cancelling should now leave immediately. A conflict uses the separate Reload and Back to List behavior below.

### Draft handling

Keep one draft per editing player on the server. Each form sends its current values when the player switches dialogs. The server fills the next dialog from the draft. Save validates the full draft and permissions. Invalid values return to the relevant form with an explanation and the other entries intact.

For example, a player changes the coordinates for Slime Farm, opens Advanced, edits its description and returns. Both changes appear when they revisit the forms. Saving applies both changes together. A Private to Shared copy still requires confirmation.

### Concurrent edits

**Reject the save and keep the dialog open.** Capture the list revision when the editor opens and keep it across Main and Advanced. If the list has changed at Save, explain the conflict inside the dialog and wait for the player to act. Do not close the manager, reload automatically, merge edits or allow the old draft to overwrite newer data. The player must reopen the current version before saving again.

**Show the warning inside the editor.** Keep the player’s entered values visible. Replace Save with Reload and offer Back to List. Reload discards the draft and opens the latest saved version if the player still has access. Back to List leaves the editor without saving.

```text
             Edit Waypoint

 This list changed. Your edits were not saved.
 Reload to edit the latest version.

 Identifier   [ Slime Farm ]
 Display name [ Slime Farm ]
 X            [ 120        ]
 Y            [ 64         ]
 Z            [ -350       ]

              [ Reload ]
           [ Back to List ]
```

**Verification.** Open Slime Farm for editing. Have another player update a different waypoint in the same list. The first player’s save must fail without changing either waypoint. The conflict must remain visible until the player acts. Reopening must show the current saved values.

## Shared server design

**One workflow for all platforms.** `common` owns dialog definitions, screen transitions, validation and waypoint operations. A temporary session per player holds the current screen, collection, search filters, page and draft, including the opening list revision. The existing client edit packet requires the client mod, so native dialogs need their own entry point.

| Module | Responsibility |
| --- | --- |
| `common` | Decide which screen and actions to show and process player input. |
| `mods` | Build native Minecraft dialogs for Fabric, Forge and NeoForge and receive custom actions from the player’s connection. |
| `paper` | Build dialogs with the Paper API and receive callbacks. |
| `cross-server`, `proxy-common`, `velocity` | Keep the existing catalog and teleport protocol unchanged. |

**Bind responses to the player and current screen.** Each adapter passes the sender, action and form values to the shared workflow. Keep the owner, target, opening values and current fields on the server. Ignore obsolete or repeated submissions. Clear the session on disconnect.

**Save through the existing backend.** Recheck access and validate both forms. Reuse upload coordination, persistence, navigation updates and synchronization. Pass the original revision to `WaypointFileManager.updateWaypoint`. Private edits stay with the owner. Shared edits follow the existing broadcast rules.

**Check for replaced lists.** A newly created list can reuse the revision of a deleted list with the same name. Verify the list’s identity and revision together when saving. Test by deleting and recreating a list and waypoint while an editor is open. The old draft must never modify the replacement.

## Copying waypoints

**Copy into an editable draft.** Keep the original unchanged. Saving creates an independent waypoint in the destination collection. Cancelling creates nothing. Recheck access to the source and permission to add to the destination when saving. Apply the existing name conflict rules and Private quotas.

**Confirm before sharing.** When copying from Private to Shared, show the final waypoint name, coordinates and destination and explain that other players will be able to see it. Only an explicit confirmation can create the Shared copy. A Shared to Private copy uses the usual Save action.

For example, copying a Private waypoint called Slime Farm into the Shared Farms list leaves the original private. Cancelling the confirmation must leave the Shared list unchanged.

## What vanilla dialogs support

Minecraft renders body content, then inputs, then a grid of actions in a scrollable column. A `multi_action` dialog uses one column count for the grid and can put one exit button in the footer. Use native buttons for interactive choices and text for information and errors.

A single-choice field cycles through values. A separate picker dialog can show many dimensions. Text, checkboxes and sliders can be submitted with an action. Changing a field does not refresh the list. A Search or Apply action can send values to the server, which returns a new results dialog.

Checked against [Mojang’s dialog specification](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-6), [Paper’s dialog guide](https://docs.papermc.io/paper/dev/dialogs/) and the vanilla client classes `DialogScreen`, `ButtonListDialogScreen`, `DialogBodyHandlers` and `InputControlHandlers` in 1.21.6 and 26.4. This is a source review. In-game appearance and behavior still need testing.

## Opening the manager

**Open with `/wp ui` or the chat menu button.** Players on supported versions can use either entry point to reach the same server dialog, with or without the client mod. Keep `/wp` as the chat menu. Preserve `/wp_gui` and its existing shortcut for players with the client mod.

**Choose a collection first.** Open with separate Shared, Private and Remote buttons when available. Choosing Shared or Private sets the destination for new waypoints. Remote opens the server picker.

**Use native buttons throughout.** Give each waypoint and essential action its own button for consistent mouse and keyboard access. Show the collection name in the browser so players know where they are saving.

**Source evidence.** All nine local client source versions checked from 1.21.6 through 26.4 build a grid of native action buttons with keyboard activation. In the samples through 26.1.2, `FocusableTextWidget` lacks a keyboard handler for links. In 26.2, 26.3 and 26.4, keyboard selection picks the first clickable style in the message. A row of three links therefore cannot serve as three independent keyboard targets.

This sketch illustrates the opening screen. Labels and spacing can change.

```text
     Waypoint Manager
     [    Shared    ]
     [    Private   ]
     [    Remote    ]
     [    Close     ]
```

**Verification.** Confirm that both entry points open the same collection picker for vanilla and modded players. Check that the client shortcut still opens the client manager and older builds retain their existing chat menu.

Check keyboard and mouse activation, long translated labels, small windows, large GUI scales, scrolling, Back and Escape in real clients. Include the earliest supported version, clients on both sides of the 26.2 text change and the newest target.

## Minecraft version coverage

**Support the earliest available native dialogs on each platform.** Start at Minecraft 1.21.6 on Fabric, Forge and NeoForge and at 1.21.7 on Paper. Keep existing commands on older versions.

| Platform | 1.21 releases | 26 releases |
| --- | --- | --- |
| Fabric | 1.21.6–1.21.11 | 26.1–26.1.2, 26.2, 26.3, 26.4 |
| Forge | 1.21.6–1.21.11 | 26.1–26.1.2, 26.2, 26.3, 26.4 |
| NeoForge | 1.21.6–1.21.11 | 26.1–26.1.2, 26.2, 26.3 |
| Paper | 1.21.7–1.21.11 | 26.1–26.1.2, 26.2, 26.3, 26.4 |

**Split the oldest Paper build.** Keep `1.21-paper` for 1.21–1.21.6. Add `1.21.7-paper` for 1.21.7 and 1.21.8. Keep `1.21.9-paper` and newer targets unchanged. The new build can use Paper’s [1.21.7 input fields](https://jd.papermc.io/paper/1.21.7/io/papermc/paper/registry/data/dialog/input/DialogInput.html) and [callback API](https://jd.papermc.io/paper/1.21.7/io/papermc/paper/registry/data/dialog/action/DialogAction.html).

**Check the boundaries.** Align Stonecutter targets, published game versions, the plugin descriptor and `CompatibilityChecker`. Verify that each of 1.21.6, 1.21.7, 1.21.8 and 1.21.9 belongs to exactly one Paper artifact. The release build discovers Paper subprojects automatically.

**Patch coverage.** Paper’s current version guard accepts 26.4.1 and its build 79 API contains the dialog types. Include 26.4.1 in runtime testing. NeoForge currently ends at 26.3 because the project has deferred its 26.4 build.

**Evidence and verification.** These are planned targets based on `settings.gradle.kts`, version properties, Minecraft sources and Paper APIs. Build each target and test opening, submitting, cancelling and reopening dialogs with matching clients and servers. Verify that older builds still load and that the existing chat commands work.
