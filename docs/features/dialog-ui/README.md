# Native waypoint dialogs

Run `/wp ui` or choose **Manager** in the `/wp` chat menu. The server opens a Minecraft dialog even on a vanilla client. Use the mouse or press Tab to focus a button and Enter to activate it. On a small screen, scroll for more actions. Long button labels scroll horizontally.

| Backend | First dialog version | Latest target in this tree |
| --- | --- | --- |
| Fabric and Forge | 1.21.6 | 26.4 |
| NeoForge | 1.21.6 | 26.3 |
| Paper | 1.21.7 | 26.4, also tested on 26.4.1 |

Use the build for your server version. On Paper, the 1.21 build covers 1.21–1.21.6 without dialogs. The 1.21.7 build covers 1.21.7 and 1.21.8. The next build starts at 1.21.9. Older servers keep the chat menu. With the client mod, **Right Shift** and `/wp_gui` still open the client manager, including Local waypoints.

## Find a waypoint

- **Shared** opens this server’s public lists. **Private** opens your own collection on this server. The same name can refer to different places in each collection.
- Choose **Browse** to pick a dimension and list. To search the whole collection, enter text on the collection screen and press **Search**. Search applies when you press the button. Clear the search to see the full results again.
- Choose **Sort** to change the order. Open a waypoint to review its coordinates, description and available actions. **Back** returns to the previous results, including the search, sort and page. **Close** or Escape leaves the browser.
- **Navigate** and **Teleport** have separate permissions. If the list changed while you were reading the details, check the refreshed destination before trying again.

## Manage lists and waypoints

Choose **New list** or **Add waypoint** in the destination collection. Open a list to rename it, change its display name or remove it when empty. To change a waypoint, open its details and choose **Edit waypoint**.

The first form holds the identifier, display name and coordinates. **Advanced** holds initials, colour, icon, yaw, visibility, keywords and description. **Back** or Escape from Advanced keeps your entries. **Save** applies both forms together. Cancelling a changed waypoint asks whether to discard your changes or keep editing.

On Minecraft 1.21.9 and newer, supported item icons appear beside waypoint names in Shared, Private and Remote results and details. Enter an item ID such as `minecraft:diamond` in **Advanced** and go **Back** to preview it in the editor title. Clear the field to remove the icon. Older versions and icons without a chat sprite keep the text label and show the saved icon ID in details.

Separate keywords with commas. Put double quotes around a keyword that contains a comma. For example, "red,blue", green stores two keywords.

If another player changes or replaces the list, Save leaves your draft visible with a warning. **Reload** discards your entries and opens the latest saved version if available. **Back to List** leaves without saving.

**Copy to Private** and **Copy to Shared** create independent waypoints in the same dimension. Choose a destination list and adjust the copy before saving. When sharing a Private waypoint, check the name, coordinates and destination. Only **Share waypoint** makes the copy public. Cancel returns to the draft.

## Visit another server

Choose **Remote**, pick a server, then search its published Shared waypoints across dimensions and lists. The default **Published order** groups waypoints by dimension and list and uses identifiers within each list. Choose name or colour to sort across lists. Open a result to check the server, dimension, list and coordinates. Remote waypoints support travel only. Join the destination to edit, copy or navigate there.

A stale server stays readable while the catalog refreshes. Travel is unavailable during that time. If a publication changes after you open a destination, the dialog shows the latest details and asks you to review them. Unavailable servers and servers you cannot read are hidden.

## Permissions

The server checks permissions when you open a screen and again when you act. Denied actions are hidden. If you have permission but an action is temporarily blocked, the dialog explains why.

- Private browsing requires `privateList`. With only `privateAdd`, you can add waypoints and lists without browsing existing entries. Commands for known identifiers keep their own permissions.
- Copying requires permission to read the source and add to the destination. Private quotas still apply.
- Remote appears with `remoteList` and a readable catalog. Travel requires `remoteTp` here and both `tp` and `remoteTp` on the destination. See the [cross-server setup guide](../cross-server/cross-server-admin.md).

## Implementation and checks

- [Native waypoint dialog redesign plan](plans/2026-12-25-native-waypoint-dialog-redesign.md)
- [Server-side waypoint manager plan](plans/2026-12-21-server-side-waypoint-manager.md)
- [Platform and interaction checks](validation/2026-12-22-dialogs.md)
- [Compatibility matrix](validation/2026-12-23-compatibility.md)
