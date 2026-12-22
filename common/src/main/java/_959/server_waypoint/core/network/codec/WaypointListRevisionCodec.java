package _959.server_waypoint.core.network.codec;

import _959.server_waypoint.core.waypoint.WaypointListRevision;
import io.netty.buffer.ByteBuf;

import java.util.UUID;

public final class WaypointListRevisionCodec {
    private WaypointListRevisionCodec() {
    }

    public static void encode(ByteBuf buf, WaypointListRevision revision) {
        buf.writeLong(revision.generation().getMostSignificantBits());
        buf.writeLong(revision.generation().getLeastSignificantBits());
        buf.writeInt(revision.syncNum());
    }

    public static WaypointListRevision decode(ByteBuf buf) {
        return new WaypointListRevision(new UUID(buf.readLong(), buf.readLong()), buf.readInt());
    }
}
