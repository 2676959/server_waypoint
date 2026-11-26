# Server waypoint update notifications validation

## Automated checks

The settings tests cover the Off default, the three dropdown selections, JSON persistence, and reset.
They exercise the Waypoint Manager group without initializing the renderer. The native check below
exercises the full reset. The translation tests check all six client locales and require one display
name argument in each success message.

The packet tests use the real chunk receiver and a recording notification sink. They verify one
dispatch for each applied Shared and Private add, edit, and removal, along with display names for
renames and removals. Replays, revision gaps, missing targets, snapshots, list changes, lost Private
authorization, and old-generation packets produce no confirmation. An edit result and its delta
produce one confirmation in either arrival order, and the edit future reports success.

The full Fabric 26.1.2 suite passed **1,136 tests**. Forge 1.20.1 and NeoForge 26.3 compiled, covering
the earlier and later toast manager API branches. The active targets stayed at `26.1.2-fabric` and
`26.2-paper`.

```sh
rtk proxy env JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home \
    ./gradlew :mods:26.1.2-fabric:test :mods:26.1.2-fabric:shadowJar \
    :mods:1.20.1-forge:compileJava :mods:26.3-neoforge:compileJava --console=plain \
    -Porg.gradle.java.installations.paths=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home
rtk git diff --check
```

## Native Fabric 26.1.2

Two disposable clients connected over loopback to a dedicated server with the same production mod JAR.
Both clients used Fabric Loader 0.19.3 and Fabric API 0.148.2+26.1.2. The local probe invoked real
client handlers, checked native chat history and the toast manager, and captured rendered frames.

| Scenario | Observed result |
| --- | --- |
| Actor Off, observer Chat, `broadcastFeedback=all` | `/wp add`, `/wp edit waypoint … set display-name …`, and `/wp remove` changed both clients’ Shared data. The actor saw command feedback. The observer saw one client confirmation for each change and the server announcements. |
| Actor Off, observer Chat, `broadcastFeedback=off` | After `/wp reload`, the same three operations still generated one confirmation per change for the observer. Server announcements were absent. |
| Broadcast-style system chat only | A `/tellraw` replay with no mutation appeared in chat, left waypoint data unchanged, and generated no confirmation. |
| Waypoint Manager open in Off mode | The visible row model reflected a Shared add, rename, and removal as the updates arrived. No client chat confirmations or toasts were added. |
| Private Toast | `/wp private add`, submission through the native waypoint edit form, and `/wp private remove` generated one compass toast each for the owner. The observer received no Private data or toast. |
| Rejected Private GUI edit | A concurrent `/wp private edit waypoint … set display-name …` advanced the revision before form submission. The stale submission showed the existing form error and generated no additional toast. |
| Restart and full reset | Toast survived a restart. Reconnect sync and a successful Local profile add produced no waypoint update toast. The full client settings reset switched to Off immediately, suppressed the next Private add confirmation, and persisted Off across a second restart. |
| Xaero’s Minimap 25.3.12 | The two preferences independently delivered Chat and Toast while the other preference was Off. Both used the same production compass toast and local chat paths. |

The production Fabric JAR had SHA-256 `e96aa9e75dfa7c83bd41138086d8fdd83cf5b00d5d1564ad93927a30bfc07ffe`.
Native evidence was collected under `/tmp/sw-update-notifications.D0m3dc`, including
`evidence.log` and the client screenshots `shared-chat.png` and `waypoint-toast-message.png`.
The client probe invoked GUI handlers directly. Forge and NeoForge verification was compilation only.

## Broadcast styling follow-up

The updated Fabric 26.1.2 suite passed **1,141 tests**. The formatter tests check colors, scoped
commands, hover events, the removed waypoint's marker, and the original Toast keys and arguments.
Client localization tests verify the new sentences and tooltips in all six locales. The Forge 1.20.1
and NeoForge 26.3 compiles passed again.

On the local dedicated Fabric server, the broadcast and Chat confirmation both rendered the pumpkin
sprite, gold initials, and matching reference colors. The announcement supplied the actor's name and
head. With broadcasts disabled, the observer still saw the styled rename and removal confirmations.
A broadcast-style `/tellraw` produced only its own line. The owner saw the Private confirmation, and
Toast still rendered “Waypoint added: Vista.” The captures and native chat evidence are under
`/tmp/sw-update-chat-style.JKrNfm`.

## List changes, restore, and Shared GUI edits

Two native Fabric 26.1.2 clients connected to a dedicated server on loopback and negotiated protocol 4.
With both clients in Chat and `broadcastFeedback=all`, each applied the seven Shared command
mutations and displayed one client confirmation per action. The actor received command feedback
and the observer received the server announcement.

| Action | Client confirmation observed on both clients |
| --- | --- |
| Create list | Created list NotificationProbe |
| Edit list display name | Updated list SharedReview |
| Add waypoint | Added [M] Mountain to SharedReview |
| Edit waypoint display name | Updated [M] CommandPeak |
| Remove waypoint | Removed [M] CommandPeak from SharedReview |
| Restore waypoint using the command result's Restore link | Restored [M] CommandPeak to SharedReview |
| Remove empty list | Removed list SharedReview |

The probe invoked Save on the native Shared waypoint edit form. Both clients applied the GUI edit
and displayed one confirmation. The observer's server announcement matched the command edit in
component colors, tooltip, and click action after accounting for the new display name.
The probe exercised the form handler directly and inspected the live client state, chat components,
and toast manager.

With `broadcastFeedback=off`, both clients continued to apply updates. The observer in Toast mode
received the waypoint and list messages, including `Waypoint restored: PolicyPeak` and the GUI
edit's `Waypoint edited: PolicyPeak`. The actor in Off mode received zero client notifications, and
the server announcements were absent.

The common suite passed 748 tests and Fabric 26.1.2 passed 1,147 tests. Paper 26.2, Forge 1.20.1,
and NeoForge 26.3 compiled. Active Stonecutter targets stayed at Fabric 26.1.2 and Paper 26.2.
The six client locales passed the Chat and Toast argument checks.

The native evidence is `/tmp/sw-shared-operations.B6ODyY/candidate/evidence.log`. The same
production JAR ran on all three processes with SHA-256
`ef898d676d03e4709dfaadf7f418828432b54c66c2d95f6c623ccfbbf366ae52`.

## Toast wording, icon and integrated host (2026-11-26)

Three pre-release changes. Toasts now use the Chat verbs in every locale: the update toasts said
"edited" where Chat says "updated". A waypoint toast now shows the waypoint's icon, or its initials
badge, in place of the compass. Its text names the waypoint or list as Chat does: white, with
formatting applied, among gray text. Before this change, a JSON display name appeared raw in the toast.

The host of a singleplayer or LAN world received no confirmation of Shared changes. The host's client
reads the integrated server's Shared model, so `onWaypointModification` and `onWaypointListUpdate`
return early for Shared updates. The integrated success hooks in `WaypointServerMod` refreshed the
manager and map mods but never notified. Private updates still reached the host as packets. Each
of those hooks now confirms its change to the host through `WaypointClientMod`, gated on the same
`SYNC_FINISHED` state as received updates. The hooks have the removed waypoint's snapshot, which a
REMOVE packet doesn't carry.

New tests:

- `ClientConfigTranslationTest.waypointUpdateToastsUseTheirChatVerbs` pins each locale's toast verb to
  its Chat verb for all seven actions.
- `WaypointUpdateFeedbackTest` checks the toast's key, gray text, white name without click or hover,
  parsed formatting and the quoted identifier for a blank name. These conversions need the registries,
  so like the Chat checks they run on Fabric only.
- `ClientManualDownloadTest.integratedSharedChangesNotifyTheHostOncePerMutation` drives the real
  `WaypointServerMod` with `runsWithClient` on. It expects one confirmation for each of the seven actions
  and none for a rejected list removal.

All four failed before the change for the reasons above. Afterwards the full Fabric 26.1.2 suite passed
1,252 tests with none skipped. The three classes passed on Fabric 1.20.1, 1.21.11 and 26.3, Forge 1.20.1,
1.21.6 and 26.3, and NeoForge 1.20.2, 1.21.11 and 26.3. On Forge and NeoForge the integrated host test
ran; the skips there are the existing world-creation and registry guards. Main and test sources compiled
for all 41 mods targets.

A real Fabric 26.1.2 client hosted a fresh singleplayer world with `runsWithClient` true. It ran the
working tree's production JAR, `server_waypoint-4.1.0-fabric-mc26.1-26.1.2.jar`, with SHA-256
`d88f2dcdab8cd9fcefaf268527c99c7bbb8df917fcd92f06f2c492aee12c0de8`. The probe ran every change as the
integrated server's console, so the host player never made the change. The `live-game-test` harness
logged each visible toast's icon and colour-marked text, plus the chat history, and saved three frames.

| Change by the console | Host's notification |
| --- | --- |
| Create list `farms` (Toast) | Compass toast: gray "List created:" and white "farms" |
| Add waypoint `home` (Toast) | `HO` initials badge in the waypoint's colour: gray "Waypoint added:" and white "home" |
| Set its icon to `minecraft:diamond` (Toast) | Diamond toast: "Waypoint updated: home" |
| Rename it to a gold JSON display name (Toast) | Diamond toast: "Waypoint updated:" and "Home Base" in gold |
| Rename it to plain "Home Base" (Chat) | Chat line "Updated ◆ [HO] Home Base" between the server's announcements |
| Remove it (Toast) | Diamond toast: "Waypoint removed:" and white "Home Base" |

The harness marked the run FAIL only for the offline client's "Couldn't connect to realms" log line;
the create, probe and close steps passed. The evidence and frames are in
`/Volumes/ssd/sw-update-toast-check/results-161455/26.1.2-Fabric/` (`probe-evidence.txt` and
`toast-*.png`). A LAN guest was not connected: the host's hooks don't depend on who made the change,
and the unit test covers each action.
