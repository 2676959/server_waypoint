package _959.server_waypoint.core.network;

import _959.server_waypoint.core.network.codec.UtfStringCodec;
import _959.server_waypoint.core.network.codec.WaypointListRevisionCodec;
import _959.server_waypoint.core.waypoint.WaypointListRevision;
import io.netty.buffer.ByteBuf;

public record WaypointListSyncIdentifier(String listName, WaypointListRevision revision) {
    public static void encode(ByteBuf buf, WaypointListSyncIdentifier id, EncodingContext context) {
        UtfStringCodec.encode(buf, id.listName(), context);
        WaypointListRevisionCodec.encode(buf, id.revision());
    }

    public static WaypointListSyncIdentifier decode(ByteBuf buf, DecodingContext context) {
        return new WaypointListSyncIdentifier(UtfStringCodec.decode(buf, context), WaypointListRevisionCodec.decode(buf));
    }
}
