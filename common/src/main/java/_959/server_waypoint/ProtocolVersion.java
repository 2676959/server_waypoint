package _959.server_waypoint;

public final class ProtocolVersion {
    // For an incompatible release, increment the last public protocol once. Development numbers are temporary.
    // 4.1.0 used protocol 3. List generations change the wire format in 4.1.1.
    public static final int PROTOCOL_VERSION = 4;
    // For the Forge and NeoForge channel APIs that take the version as a string.
    public static final String PROTOCOL_VERSION_STRING = Integer.toString(PROTOCOL_VERSION);
    public static final String COMPATIBLE_VERSION = ModInfo.MOD_VERSION;
}
