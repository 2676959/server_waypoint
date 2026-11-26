# Server waypoint update notifications

Players can choose how their client confirms that it applied a server update that added,
edited, removed, or restored a waypoint or created, edited, or removed a list. A server
broadcast can arrive even when the corresponding
waypoint update does not reach the client or cannot be applied.

## Client setting

Add **Waypoint update notifications** to Client Config using the existing enum dropdown.
The default is **Off**. The selection applies immediately, is saved with the client
config, and participates in **Reset to defaults**. The map sync notification preference is
independent.

| Mode | Display after a successful update |
| --- | --- |
| **Off** | No client notification |
| **Chat** | A local line such as “Added [HB] Home Base to Farms” with the broadcast's gray text, waypoint marker, and interactive references |
| **Toast** | A Minecraft toast such as “Waypoint added: Home Base” using the map sync toast style, with Chat's verbs, the waypoint's icon or initials badge in place of the compass, and the name in white among gray text |

Use the applied display name for adds and edits, including renames, and the pre-removal
display name for removals. Use client-side Minecraft translations for the setting and messages.
Chat uses the removed waypoint's cached marker and leaves its actions unavailable. List links and
waypoint actions use the update's collection scope. List edits name and link the updated list.
List removals name the cached list that was removed. The update carries no actor attribution.

## Approaches

- **Notify when the client applies an incremental server update.** This is the chosen scope.
  It confirms changes that actually reach the client's Shared or Private waypoint data,
  including changes initiated by the player and changes initiated elsewhere.
- **Also notify for Local profile saves.** This would hook the Local profile's separate success
  path. The requested scope is server updates only.

## Trigger and scope

Emit one notification on the client thread after the existing apply path successfully adds,
updates, removes, or restores a waypoint, or creates, updates, or removes a list from Shared
or Private data. A received packet, a successful edit acknowledgement, and a server broadcast
are each insufficient on their own. Reuse the existing revision and readiness checks and require
an actual mutation. Initial sync, repair snapshots, duplicate or skipped updates, and failed
applies produce no confirmation.

Shared GUI waypoint edits use the same announcement and `broadcastFeedback` recipient
rules as Shared command edits. If both broadcast chat and a corresponding update arrive,
**Chat** mode can display the server announcement and the client confirmation. Protocol 3
carries waypoint restore as a distinct modification so the client can display “Restored.”
The remaining actions use the existing update packets.

The host of a singleplayer or LAN world reads the integrated server's Shared model and skips Shared
update packets, so there is no client apply to hook. The integrated server's success paths, which
already refresh the host's views and map mods on the client thread, also confirm each Shared change
to the host, whoever made it. Map-mod uploads replace data without a confirmation, as on other
clients. Private updates reach the host as packets and use the normal apply path.

## Verification

Verify the setting persists and resets, and that each of the seven actions dispatches
one notification in the selected channel for both Shared and Private. Check that **Off** leaves
updates and errors working, that a broadcast without an applied update creates no confirmation,
and that a successful update still produces a confirmation when server broadcasts are disabled.
Exercise duplicate or rejected updates and snapshot sync. Check chat and toast in a running
client to verify what the player sees.
