# Native waypoint dialog redesign

Players opening `/wp ui` should be able to spot a waypoint, check its destination and act on it without a client mod or resource pack. Keep the waypoint name prominent, show the list and dimension beside it, and reserve native buttons for actions and pickers.

This plan builds on the [server-side waypoint manager](2026-12-21-server-side-waypoint-manager.md). It covers the server dialogs on the mod and Paper backends. The [current player guide](../README.md), chat commands and client-side manager remain separate. The layouts below describe planned behavior.

## Find a waypoint

Open the collection picker from `/wp ui` or **Manager** in the chat menu. Show the collections the player can use. Picking **Shared** or **Private** opens **All waypoints**. Picking **Remote** first asks for a server.

The example below shows the top and bottom of one scrollable Shared collection. Each waypoint is a single text message with three independent links.

```text
            Shared · 14 waypoints

              Search & actions…

          Base · Farms · Overworld
       Slime Farm · Farms · Overworld
            Hub · Travel · Nether
                      …
        Iron Farm · Farms · Overworld

     Search
     [                                 ]
     [    Search     ] [    Browse     ]
     [ Add waypoint  ] [   New list    ]

                  [ Back ]
```

**Show every readable waypoint in one column.** The opening collection has no preview limit or paging controls. Use clickable text throughout individual lists, Browse, search, filtered results and every results page, including an empty search. Keep an optional supported icon with the name. Never render waypoint rows as native buttons.

**Make each link do one thing.** Use the command feedback styles and tooltips. In the example, the player is in the Overworld at `0 80 0` and Base is at `12 90 -30`.

| Text | Appearance | Hover | Select |
| --- | --- | --- | --- |
| Base | White, underlined, first in the message | Description if present, XYZ, paired coordinates where applicable and 34 m away | Open the waypoint summary |
| Farms | Gray | Full list name and permitted waypoint count | Open Farms in this dimension and collection |
| Overworld | Localized dimension name in its command color | Full ID and the dimension information the player may see | Open the dimension’s list picker |

Keep separators inert. Match the aqua action hint to each link. Selecting the current unfiltered list returns to its beginning without adding a duplicate Back step.

**Distance belongs only in the waypoint tooltip.** Follow `WaypointRefs.waypointTooltip` and `RemoteRefs.waypointTooltip`. Use the command’s distance format only for a known player position in the same local dimension. Otherwise show the dimension, or the server and dimension for Remote. Sorting by distance leaves the display rule unchanged.

**Use the command’s dimension colors.** Follow `DimensionStyle` and `DimensionKind`. Overworld is green, Nether red, End light purple and other types yellow. Use the loaded local world’s type, gray for an unloaded local world and the published ID for Remote. Keep the name visible even when color is unavailable.

## Controls and navigation

**Search & actions…** appears above the first waypoint. It opens a compact dialog with the same search field and permitted actions as the bottom of the list. Both routes keep the same collection, server, dimension and list. Apply the same permission checks to both.

| Screen or state | Proposed controls in reading order |
| --- | --- |
| Editable Shared or Private collection | Search and Browse, then Add waypoint and New list in a 2 × 2 grid |
| Editable individual list | Search and Sort, then Add waypoint and Edit list in a 2 × 2 grid |
| Read-only individual list or Remote collection or list | Search and Sort |
| Genuinely empty editable list | Add waypoint, Edit list and Remove list, with confirmation for removal |
| Filter with no matches | Keep the shortcut, search field and a way to clear the filter. A zero-result search never makes a nonempty list removable. |
| Private creation without browsing | Only permitted creation actions. Reveal no stored names, entries or counts. |

**Always use two columns for the dimension’s list picker.** Use native buttons with names and waypoint counts, even for long labels. Show the full name and count on hover. Opening a list returns to one column of clickable text. Limit list search and sort to the selected list.

**Back and Escape return one level when browsing.** Keep Back in the fixed footer. Only the root collection picker uses Close. Preserve the applied query, sort and page. A fresh vanilla dialog can reset scrolling. A text link cannot submit unsent search input. Preserve editor draft protection and confirmation behavior separately.

**Example return path.** Open Remote, select Survival, click Overworld on the Base row, choose Farms, then Base. Back returns through Farms, the Overworld list picker, Survival and the server picker. Clicking Farms directly on the original row skips the dimension picker on return. More details always returns to the summary first.

## Waypoint summary

Place the native item icon beside a compact group with the name first, then location, coordinates and direction. Center the text alone when the item is unavailable. Put travel warnings before the full description. Show the description on the summary whenever present, even if it needs scrolling.

Keep all six actions directly on the summary when permitted. Use two columns and three rows, with Back in the fixed footer.

| Left | Right |
| --- | --- |
| Navigate | Teleport |
| Edit waypoint | More details |
| Copy to Private or Copy to Shared | Remove |

- **More details** shows the identifier, initials, color, visibility, icon ID, yaw and keywords. Keep it available whenever the waypoint is readable. A missing waypoint shows an error and Back.
- **Check each action independently.** Hide denied actions and explain temporary blocks to players who would otherwise have access. Recheck permissions and the destination on submission. Refresh changed travel details for review before another attempt.
- **Copy** requires access to the source and Add at the destination. Keep the source intact. Require confirmation before sharing a private waypoint. Confirm removal separately and keep destructive actions last.

## Add a waypoint from All waypoints

Both **Add waypoint** buttons, in **Search & actions…** and at the bottom of the collection, open the same destination picker. From an individual list, skip the picker and open the editor for that list.

```text
                Add waypoint

                Choose a list
             Shared · Overworld

     [   Farms · 4   ] [  Village · 2  ]
     [  Travel · 2   ] [ Old mines · 0 ]
     [   New list…   ] [  Dimension…   ]

                  [ Back ]
```

**Choose the destination.** Include empty lists. Selecting an existing list opens the waypoint form with that destination visible. The proposed picker starts in the player’s current dimension and offers **Dimension…** to switch within the collection. From a dimension’s All waypoints, keep that dimension selected. Back returns to the originating screen.

**Create the list only when the waypoint is saved.** Keep **New list…** available even if there are no lists yet. The collection’s separate **New list** action still creates an empty list intentionally.

1. Enter the new list identifier and optional display name. **Next** opens the waypoint editor without writing anything.
2. Treat the list and waypoint as one draft. **Back** lets the player revise the list name. **Next** restores the waypoint fields, including the chosen color.
3. **Save** creates the new list and its first waypoint together. Canceling a changed draft offers **Keep Editing** and **Discard**. Discard creates neither item.
4. If validation fails, another player takes the identifier or storage fails, retain both forms and explain how to retry. Never silently add to a different or newly conflicting list. A failed save leaves no partial change.

**Protect Private data.** With `privateAdd` but no `privateList`, accept a known list identifier or offer New list… without enumerating destinations. Hide Add for read-only access and Remote. Recheck access, the dimension and the selected list when opening the form and saving.

## Edit a waypoint

Keep Main and Advanced in one draft. Opening either form or the palette must preserve unsaved entries, including incomplete text. Only Save writes the waypoint. Retain the current conflict warning, Reload and Back to List behavior for stale edits.

| Form | Fields | Proposed actions |
| --- | --- | --- |
| Main | Identifier, Display name, Coordinates (X Y Z) | Color…, Advanced and Save in one row. Keep Advanced and Save adjacent. |
| Advanced | Initials, Color, Icon, Yaw, Global, Keywords and Description | Palette… and Back in the footer. Back or Escape keeps the draft. |

**Use one coordinate field.** Accept three signed integers separated by spaces (`12 90 -30`) or commas (`12, 90, -30`). Preserve the entered text between forms and keep the stored values as three integers. On invalid input, show both accepted formats and retain the entire draft. Check missing, empty or extra components, non-integers and overflow. Treat equivalent valid spellings as the same position for change detection. Incomplete edits still count as unsaved.

### Color palette

Use native form buttons to collect the current fields before opening the picker from Add or Edit. Show the waypoint name, current color and hex code above the grid. Add starts with a random color. Edit starts with the saved value, including a custom color.

- Use a **4 × 4 grid** of the command picker’s 16 named Minecraft colors. Each native button contains exactly one colored `█` (U+2588, FULL BLOCK), matching `PickerScreens.COLOR_SWATCH`. Use the same single symbol for the editor and current color preview. Keep the native button background.
- Show the localized name and hex code on hover. Mark the current preset with a separate check. A custom color may match none of the presets.
- Center **Random color** as a full-width seventeenth action below the grid. Draw once per press from the full RGB range, as the command does. Keep the result through form switches, reopening the palette and retries.
- A selection changes only the draft color and returns to the form that opened the picker. Back or Escape leaves the original entry intact. Choosing the current color should leave an otherwise unchanged draft clean.
- Keep manual entry in Advanced. Accept existing color names and six hex digits with or without `#`. Show invalid color errors on Advanced and retain the original text and all other fields.

## Remote waypoints

After server selection, show the server name and all readable published waypoints in the same scrolling layout. Preserve the selected server across all three row links, lists, summaries, searches and sorts. Keep published order and existing sort options. Hide unavailable servers. Back from the collection returns to the server picker.

Keep search results as clickable text even for an empty query. The proposed **Browse** action on results leads to that server’s dimensions and lists. Return to the original query, sort and page on Back.

Remote summaries offer **More details** and permitted **Teleport** only. Omit creation, editing, copying and navigation. A stale catalog stays readable with a warning and travel blocked. If a destination changes, refresh the summary and require a fresh Teleport action.

## Implementation and verification

The browser walkthrough covered 48 examples at 320 and 736 pixels. It used sample records and simulated actions. Actual rendering, keyboard access, input submission and multiplayer behavior still need Minecraft checks. The [earlier dialog checks](../validation/2026-12-22-dialogs.md) and [compatibility matrix](../validation/2026-12-23-compatibility.md) describe the baseline.

### 1. Prove the native layout and link behavior

Keep screen definitions, session state, access checks, lookup and validation in [common](../../../../common/src/main/java/_959/server_waypoint/dialog/). Translate them in [ModDialogs](../../../../mods/src/main/java/_959/server_waypoint/common/server/ModDialogs.java) and [PaperDialogs](../../../../paper/src/main/java/_959/server_waypoint/PaperDialogs.java). Vanilla stacks body text, inputs and one action grid between the header and footer. Use one column count per grid and center short final rows.

Build the three links as siblings under a neutral parent following the [Adventure text guidance](../../../tips/adventure-text.md). Keep player content inert. Bind server-owned callbacks to the player, session, collection, server and canonical identifiers. Recheck access and existence on selection.

**Pass when** each link opens the correct screen on both backends without running a chat command. Test with unsent search text and identically named lists in different dimensions. Replayed, stale and other players’ clicks must have no effect. Confirm that both confirmation buttons stay accessible while long text scrolls.

### 2. Check browsing on real clients

Check mouse hover ranges, translated wrapping, dark swatches, long labels, icons, small screens and keyboard focus. Sampled 26.2–26.4 clients activate the first clickable style in a focused message. Keep the name first. Earlier clients may require a mouse.

**Pass when** the collection, list and results paths preserve their scope and every permitted entry is reachable. Measure encoded sizes with large collections and tooltips. If a transport limit prevents opening the full collection, explain the limit and offer paged text results without silently dropping entries.

### 3. Verify edits and storage

Extend the editor draft and [conditional write](../../../../common/src/main/java/_959/server_waypoint/core/WaypointChange.java) to carry the optional display name for a new list. Check the selected revision for an existing list and require a new identifier to remain unused. Cover both coordinate formats and palette changes in draft tests.

**Pass when** duplicate clicks, simultaneous creation, permission changes, quotas and failed writes leave no partial list or waypoint. A successful retry creates exactly one waypoint with the intended list name. Verify both after a restart.

### 4. Check both backends with two players

Cover Shared, Private, creation-only, read-only and Remote access. Exercise discard, copy confirmation, stale edits, changed destinations and unavailable servers.

**Pass when** each player sees only permitted information, actions recheck access, and canceled changes stay private and unpublished. Confirm the actual navigation target and travel destination separately from button visibility. Record results and remaining gaps in [validation](../validation/).
