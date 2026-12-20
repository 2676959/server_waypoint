package _959.server_waypoint;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CompatibilityCheckerTest {
    @ParameterizedTest
    @MethodSource("declaredGameVersions")
    void theBuildAcceptsEveryDeclaredGameVersion(String version) {
        assertTrue(CompatibilityChecker.isCompatible(version),
                version + " is outside " + CompatibilityChecker.getSupportedVersions());
    }

    private static String[] declaredGameVersions() {
        return System.getProperty("server_waypoint.test.gameVersions").split("\\s*,\\s*");
    }

    @Test
    void theBuildAcceptsTheVersionInItsPluginDescriptor() throws IOException {
        String apiVersion;
        try (InputStream descriptor = Objects.requireNonNull(
                CompatibilityCheckerTest.class.getResourceAsStream("/paper-plugin.yml"))) {
            apiVersion = new String(descriptor.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(line -> line.startsWith("api-version:"))
                    .map(line -> line.substring("api-version:".length()).trim().replace("'", ""))
                    .findFirst()
                    .orElseThrow();
        }

        assertTrue(CompatibilityChecker.isCompatible(apiVersion),
                apiVersion + " is outside " + CompatibilityChecker.getSupportedVersions());
    }
}
