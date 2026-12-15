package _959.server_waypoint.common.client.local;

import _959.server_waypoint.common.client.*;
import _959.server_waypoint.core.WaypointFilesManagerCore;
import _959.server_waypoint.core.waypoint.*;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class LocalWaypointProfilesTest {
    @TempDir Path root;
    private final UUID account = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private ClientWaypointCollections collections() {
        return new ClientWaypointCollections(new WaypointFilesManagerCore(root.resolve("shared")));
    }

    private LocalWaypointFingerprint fingerprint(long seed) {
        return new LocalWaypointFingerprint(seed, "minecraft:overworld", List.of("minecraft:the_nether", "minecraft:overworld"),
                "minecraft:overworld", false);
    }

    @Test
    void aJoinWithoutABiomeSeedHasItsOwnPersistentBinding() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        var zero = fingerprint(0);
        var unseeded = new LocalWaypointFingerprint(null, zero.dimension(), zero.dimensions(),
                zero.dimensionType(), zero.flat());
        profiles.joinMultiplayer(account, "proxy", zero);
        UUID first = profiles.active().id();
        profiles.rememberFingerprint(first);

        profiles.joinMultiplayer(account, "proxy", unseeded);
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        UUID second = profiles.create("Second").id();
        profiles.rememberFingerprint(second);

        profiles.joinMultiplayer(account, "proxy", zero);
        assertEquals(first, profiles.active().id());
        profiles.joinMultiplayer(account, "proxy", unseeded);
        assertEquals(second, profiles.active().id());
        assertEquals(LocalWaypointProfiles.ActiveReason.FINGERPRINT, profiles.activeReason());
    }

    @Test
    void rebindingTheSameWorldMovesItsBindingAndLeavesBothProfiles() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        var fingerprint = fingerprint(10);
        profiles.joinMultiplayer(account, "proxy", fingerprint);
        UUID first = profiles.active().id();
        add(profiles, collections, "First home");
        profiles.rememberFingerprint(first);
        UUID second = profiles.create("Second").id();
        assertEquals(LocalWaypointProfiles.FingerprintBindingStatus.REBIND, profiles.fingerprintBindingStatus());
        profiles.rememberFingerprint(second);
        assertEquals(Set.of(second), profiles.boundProfiles());
        assertEquals(2, profiles.profiles().size());

        profiles.joinMultiplayer(account, "proxy", fingerprint);
        assertEquals(second, profiles.active().id());
        assertEquals(LocalWaypointProfiles.ActiveReason.FINGERPRINT, profiles.activeReason());
        profiles.selectForVisit(first);
        assertNotNull(collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("Homes").getWaypointByName("First home"));
    }

    @Test
    void ambiguousWorldCannotMoveMultipleBindingsWithoutDisambiguatingEvidence() throws Exception {
        var profiles = new LocalWaypointProfiles(root, collections());
        var fingerprint = fingerprint(10);
        profiles.joinMultiplayer(account, "proxy", fingerprint);
        UUID first = profiles.active().id();
        profiles.observeFingerprint("spawn", "0,64,0");
        profiles.rememberFingerprint(first);
        profiles.joinMultiplayer(account, "proxy", fingerprint);
        profiles.observeFingerprint("spawn", "12,64,12");
        UUID second = profiles.create("Second").id();
        profiles.rememberFingerprint(second);

        profiles.joinMultiplayer(account, "proxy", fingerprint);
        assertEquals(LocalWaypointProfiles.FingerprintBindingStatus.NO_PROFILE, profiles.fingerprintBindingStatus());
        profiles.selectForVisit(second);
        assertEquals(LocalWaypointProfiles.FingerprintBindingStatus.AMBIGUOUS, profiles.fingerprintBindingStatus());
        assertThrows(IllegalStateException.class, () -> profiles.rememberFingerprint(second));
        assertEquals(Set.of(first, second), profiles.boundProfiles());
        profiles.observeFingerprint("spawn", "12,64,12");
        assertEquals(LocalWaypointProfiles.FingerprintBindingStatus.BOUND, profiles.fingerprintBindingStatus());
    }

    @Test
    void movingAKnownRouteAlsoMovesItsPreviousJoinFingerprint() throws Exception {
        var profiles = new LocalWaypointProfiles(root, collections());
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        profiles.observeFingerprint("id:velocity", "survival");
        profiles.rememberFingerprint(profiles.active().id());
        profiles.joinMultiplayer(account, "proxy", fingerprint(20));
        profiles.observeFingerprint("id:velocity", "survival");
        UUID replacement = profiles.create("Replacement").id();
        profiles.rememberFingerprint(replacement);

        assertEquals(Set.of(replacement), profiles.boundProfiles());
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        assertEquals(replacement, profiles.active().id());
        profiles.joinMultiplayer(account, "proxy", fingerprint(20));
        assertEquals(replacement, profiles.active().id());
    }

    @Test
    void boundProfilesReflectSavedAssociationsIndependentlyOfSelection() throws Exception {
        var profiles = new LocalWaypointProfiles(root, collections());
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        UUID remembered = profiles.active().id();
        assertEquals(Set.of(), profiles.boundProfiles());
        profiles.rememberFingerprint(remembered);
        UUID confirmed = profiles.create("Backend").id();
        assertEquals(Set.of(remembered), profiles.boundProfiles());
        profiles.onBackendIdentity(20);
        assertEquals(Set.of(remembered, confirmed), profiles.boundProfiles());

        profiles.leave();
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        assertEquals(Set.of(remembered, confirmed), profiles.boundProfiles());
        profiles.delete(confirmed);
        assertEquals(Set.of(remembered), profiles.boundProfiles());
    }

    @Test
    void fingerprintsRestoreProfilesAndUnknownVisitsNeedAChoice() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        UUID survival = profiles.active().id();
        profiles.rememberFingerprint(survival);
        profiles.joinMultiplayer(account, "proxy", fingerprint(20));
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        UUID creative = profiles.create("Creative").id();
        profiles.rememberFingerprint(creative);
        profiles.leave();

        var reloaded = new LocalWaypointProfiles(root, collections);
        reloaded.joinMultiplayer(account, "proxy:25565", fingerprint(10));
        assertEquals(survival, reloaded.active().id());
        assertEquals(LocalWaypointProfiles.ActiveReason.FINGERPRINT, reloaded.activeReason());
        reloaded.joinMultiplayer(account, "proxy", fingerprint(20));
        assertEquals(creative, reloaded.active().id());
        reloaded.joinMultiplayer(account, "proxy", fingerprint(30));
        reloaded.use(creative);
        assertEquals(creative, reloaded.active().id());
        reloaded.joinMultiplayer(account, "proxy", fingerprint(30));
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
    }

    @Test
    void aCollisionWaitsForAPassiveTieBreakerAndHandshakeOverridesTheGuess() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        var fingerprint = fingerprint(10);
        profiles.joinMultiplayer(account, "proxy", fingerprint);
        UUID first = profiles.active().id();
        profiles.observeFingerprint("spawn", "0,64,0");
        profiles.rememberFingerprint(first);
        profiles.joinMultiplayer(account, "proxy", fingerprint);
        profiles.observeFingerprint("spawn", "64,64,64");
        UUID second = profiles.create("Second").id();
        profiles.rememberFingerprint(second);

        profiles.joinMultiplayer(account, "proxy", fingerprint);
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        profiles.observeFingerprint("spawn", "64,64,64");
        assertEquals(second, profiles.active().id());
        profiles.onBackendIdentity(123);
        assertEquals(first, profiles.active().id());
        assertEquals(LocalWaypointProfiles.ActiveReason.BACKEND, profiles.activeReason());
    }

    @Test
    void onlyAPlayerConfirmedRouteCanMatchAChangedJoinFingerprint() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        UUID first = profiles.active().id();
        profiles.observeFingerprint("id:velocity", "survival");
        profiles.rememberFingerprint(first);
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        profiles.rememberFingerprint(first);

        profiles.joinMultiplayer(account, "proxy", fingerprint(99));
        assertTrue(profiles.needsFingerprintChoice());
        profiles.observeFingerprint("id:velocity", "survival");
        assertEquals(first, profiles.active().id());
        assertTrue(collections.ready(ClientWaypointSource.LOCAL));

        profiles.joinMultiplayer(account, "proxy", fingerprint(99));
        assertTrue(profiles.needsFingerprintChoice());
        UUID other = profiles.create("Other").id();
        profiles.observeFingerprint("id:velocity", "survival");
        assertEquals(other, profiles.active().id());
    }

    @Test
    void copiedMapIdsCannotOverrideDifferentWorldFingerprints() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy", fingerprint(10));
        UUID first = profiles.active().id();
        profiles.observeFingerprint("id:worldinfo", "copied-world-id");
        profiles.rememberFingerprint(first);

        profiles.joinMultiplayer(account, "proxy", fingerprint(99));
        profiles.observeFingerprint("id:worldinfo", "copied-world-id");
        assertTrue(profiles.needsFingerprintChoice());
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));

        profiles.onBackendIdentity(123);
        assertEquals(first, profiles.active().id());
        assertTrue(collections.ready(ClientWaypointSource.LOCAL));
    }

    @Test
    void firstJoinCreatesDefaultAndRestoresWaypointsAndCommandWithoutHandshake() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "Example.ORG");
        assertEquals("Default", profiles.active().name());
        assertTrue(collections.ready(ClientWaypointSource.LOCAL));
        assertFalse(collections.ready(ClientWaypointSource.PRIVATE));
        UUID id = profiles.active().id();
        Path directory = profiles.directory();
        add(profiles, collections, "Base");
        profiles.setTeleportCommand("/tp @s {x} {y} {z}");
        profiles.leave();
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        var reloaded = new LocalWaypointProfiles(root, collections);
        reloaded.joinMultiplayer(account, "example.org:25565");
        assertEquals(directory, reloaded.directory());
        assertEquals(id, reloaded.active().id());
        assertEquals("/tp @s {x} {y} {z}", reloaded.active().teleportCommand());
        assertNotNull(collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("Homes").getWaypointByName("Base"));
        assertTrue(collections.files(ClientWaypointSource.SHARED).getFileManagerMap().isEmpty());
    }

    @Test
    void accountHostPortAndSingleplayerSavesHaveIndependentRoots() throws Exception {
        var profiles = new LocalWaypointProfiles(root, collections());
        profiles.joinMultiplayer(account, "example.org:25565");
        Path first = profiles.directory();
        profiles.joinMultiplayer(account, "example.org:25566");
        assertNotEquals(first, profiles.directory());
        profiles.joinMultiplayer(account, "example-org:25565");
        assertNotEquals(first, profiles.directory());
        profiles.joinMultiplayer(UUID.randomUUID(), "example.org:25565");
        assertNotEquals(first, profiles.directory());
        profiles.joinSingleplayer(account, root.resolve("saves/one"), "one");
        assertEquals(root.resolve("saves/one/server_waypoint/client-local").resolve(account.toString()), profiles.directory());
        UUID one = profiles.active().id();
        profiles.joinSingleplayer(account, root.resolve("saves/two"), "two");
        assertNotEquals(one, profiles.active().id());
        profiles.joinSingleplayer(account, root.resolve("saves/one"), "one");
        assertEquals(one, profiles.active().id());
    }

    @Test
    void placeIsTheAddressOrWorldNameUntilLeaving() throws Exception {
        var profiles = new LocalWaypointProfiles(root, collections());
        profiles.joinMultiplayer(account, " Example.ORG:25566 ");
        assertEquals("Example.ORG:25566", profiles.place());
        profiles.joinSingleplayer(account, root.resolve("saves/one"), "My World");
        assertEquals("My World", profiles.place());
        profiles.leave();
        assertNull(profiles.place());
        assertNull(profiles.activeReason());
    }

    @Test
    void activeReasonSaysHowTheActiveProfileWasChosen() throws Exception {
        var profiles = new LocalWaypointProfiles(root, collections());
        profiles.joinMultiplayer(account, "example.org");
        assertEquals(LocalWaypointProfiles.ActiveReason.FALLBACK, profiles.activeReason());
        profiles.onBackendIdentity(10);
        assertEquals(LocalWaypointProfiles.ActiveReason.BACKEND, profiles.activeReason());
        profiles.create("Other");
        assertEquals(LocalWaypointProfiles.ActiveReason.MANUAL, profiles.activeReason());
        profiles.leave();
        profiles.joinMultiplayer(account, "example.org");
        assertEquals(LocalWaypointProfiles.ActiveReason.FALLBACK, profiles.activeReason());
        profiles.onBackendIdentity(10);
        assertEquals(LocalWaypointProfiles.ActiveReason.BACKEND, profiles.activeReason());
        profiles.delete(profiles.active().id());
        assertEquals(LocalWaypointProfiles.ActiveReason.MANUAL, profiles.activeReason());
    }

    @Test
    void normalizedIpv6AndIdnAddressesReconnectToTheSameProfile() throws Exception {
        var profiles = new LocalWaypointProfiles(root, collections());
        profiles.joinMultiplayer(account, "[2001:DB8::1]");
        UUID ipv6 = profiles.active().id();
        profiles.joinMultiplayer(account, "[2001:db8::1]:25565");
        assertEquals(ipv6, profiles.active().id());
        profiles.joinMultiplayer(account, "BÜCHER.example.");
        UUID idn = profiles.active().id();
        profiles.joinMultiplayer(account, "xn--bcher-kva.example:25565");
        assertEquals(idn, profiles.active().id());
    }

    @Test
    void identitiesBindFallbackOnceThenCreateEmptyProfilesAndRestoreKnownBindings() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        UUID fallback = profiles.active().id();
        add(profiles, collections, "First");
        profiles.onBackendIdentity(10);
        assertEquals(fallback, profiles.active().id());
        profiles.joinMultiplayer(account, "proxy");
        profiles.onBackendIdentity(20);
        UUID second = profiles.active().id();
        assertNotEquals(fallback, second);
        assertTrue(collections.files(ClientWaypointSource.LOCAL).getFileManagerMap().isEmpty());
        profiles.onBackendIdentity(10);
        assertEquals(fallback, profiles.active().id());
        assertNotNull(collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld"));
        profiles.leave();
        profiles.joinMultiplayer(account, "proxy");
        profiles.onBackendIdentity(20);
        assertEquals(second, profiles.active().id());
    }

    @Test
    void manualChoiceWinsLateHandshakeAndPersistsFallbackAndBackendBindings() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        UUID initial = profiles.active().id();
        profiles.onBackendIdentity(10);
        var manual = profiles.create("My world");
        profiles.select(initial);
        profiles.leave();
        profiles.joinMultiplayer(account, "proxy");
        profiles.use(manual.id());
        add(profiles, collections, "Before handshake");
        Path original = collections.files(ClientWaypointSource.LOCAL).getWaypointFilesDir();
        profiles.onBackendIdentity(10);
        assertEquals(manual.id(), profiles.active().id());
        profiles.onBackendIdentity(20);
        assertEquals(manual.id(), profiles.active().id());
        assertEquals(original, collections.files(ClientWaypointSource.LOCAL).getWaypointFilesDir());
        profiles.leave();
        profiles.joinMultiplayer(account, "proxy");
        assertEquals(manual.id(), profiles.active().id());
        profiles.onBackendIdentity(10);
        assertEquals(manual.id(), profiles.active().id());
    }

    @Test
    void createRenameDeleteUseUuidPathsAndRemoveBindingsAndLastDeletionCreatesDefault() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        UUID first = profiles.active().id();
        profiles.onBackendIdentity(10);
        var second = profiles.create("../../outside");
        Path files = collections.files(ClientWaypointSource.LOCAL).getWaypointFilesDir();
        assertEquals(profiles.directory().resolve("profiles").resolve(second.id().toString()), files);
        profiles.rename(second.id(), "Renamed");
        assertEquals("Renamed", profiles.active().name());
        assertEquals(files, collections.files(ClientWaypointSource.LOCAL).getWaypointFilesDir());
        profiles.delete(second.id());
        assertEquals(first, profiles.active().id());
        assertFalse(Files.exists(files));
        profiles.delete(first);
        assertEquals("Default", profiles.active().name());
        assertNotEquals(first, profiles.active().id());
        assertEquals(1, profiles.profiles().size());
        UUID replacement = profiles.active().id();
        profiles.leave();
        profiles.joinMultiplayer(account, "proxy");
        profiles.onBackendIdentity(10);
        assertEquals(replacement, profiles.active().id());
    }

    @Test
    void failedOutgoingSaveKeepsProfileAndRejectsSwitchTransferDeleteAndLeave() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        UUID first = profiles.active().id();
        var second = profiles.create("Second");
        profiles.select(first);
        add(profiles, collections, "Base");
        Path dimension = collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld").getDimensionFile();
        Files.delete(dimension);
        Files.createDirectory(dimension);
        var selection = collections.selection(ClientWaypointSource.LOCAL, "minecraft:overworld", "Homes", "Base");
        assertThrows(IOException.class, () -> profiles.select(second.id()));
        assertThrows(IOException.class, () -> profiles.joinMultiplayer(account, "other"));
        assertThrows(IOException.class, () -> profiles.delete(first));
        assertThrows(IOException.class, profiles::leave);
        assertEquals(first, profiles.active().id());
        assertTrue(collections.valid(selection));
        Files.delete(dimension);
        profiles.select(second.id());
        assertFalse(collections.valid(selection));
    }

    @Test
    void transferWithoutDisconnectFlushesBeforeBindingAndInvalidatesQueuedSelection() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        profiles.onBackendIdentity(1);
        UUID first = profiles.active().id();
        var selection = collections.selection(ClientWaypointSource.LOCAL, "minecraft:overworld", "Homes", null);
        // Existing mutation machinery can be flushed at lifecycle boundaries too.
        collections.files(ClientWaypointSource.LOCAL).addWaypoint("minecraft:overworld", "Homes", waypoint("Outgoing"), ignored -> {});
        profiles.onBackendIdentity(2);
        assertNotEquals(first, profiles.active().id());
        assertThrows(IllegalStateException.class, () -> profiles.mutate(selection, files -> files.addWaypoint(
                "minecraft:overworld", "Homes", waypoint("Late"), ignored -> {})));
        profiles.onBackendIdentity(1);
        assertNotNull(collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("Homes").getWaypointByName("Outgoing"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "teleportCommand"})
    void invalidProfileRecordsReportStorageErrorsWithoutOverwritingTheIndex(String field) throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        Path index = profiles.directory().resolve("index.json");
        profiles.leave();
        var json = JsonParser.parseString(Files.readString(index)).getAsJsonObject();
        var profile = json.getAsJsonArray("profiles").get(0).getAsJsonObject();
        if (field.equals("name")) profile.addProperty(field, " ");
        else profile.remove(field);
        String damaged = json.toString();
        Files.writeString(index, damaged);

        assertThrows(IOException.class, () -> profiles.joinMultiplayer(account, "proxy"));
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        assertEquals(damaged, Files.readString(index));
    }

    @Test
    void malformedIndexAndWaypointFileFailClosedWithoutOverwritingThem() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        add(profiles, collections, "Saved");
        Path directory = profiles.directory();
        Path file = collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld").getDimensionFile();
        profiles.leave();
        Files.writeString(directory.resolve("index.json"), "{broken");
        assertThrows(IOException.class, () -> profiles.joinMultiplayer(account, "proxy"));
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        assertEquals("{broken", Files.readString(directory.resolve("index.json")));
        Files.delete(directory.resolve("index.json"));
        // An absent index beside existing profiles is corruption, not a fresh installation.
        assertThrows(IOException.class, () -> profiles.joinMultiplayer(account, "proxy"));
        assertTrue(Files.exists(file));
    }

    @Test
    void corruptDimensionNeverBecomesAnEmptyWritableProfile() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        add(profiles, collections, "Saved");
        Path file = collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld").getDimensionFile();
        profiles.leave();
        Files.writeString(file, "null");
        assertThrows(IOException.class, () -> profiles.joinMultiplayer(account, "proxy"));
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        assertEquals("null", Files.readString(file));
    }

    @Test
    void leaveWaitsForMutationAndDelayedWorkCannotResurrectClosedStore() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        var selection = collections.selection(ClientWaypointSource.LOCAL, "minecraft:overworld", "Homes", null);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var mutation = executor.submit(() -> profiles.mutate(selection, files -> {
                entered.countDown();
                try { assertTrue(release.await(5, TimeUnit.SECONDS)); }
                catch (InterruptedException exception) { throw new RuntimeException(exception); }
                return files.addWaypoint("minecraft:overworld", "Homes", waypoint("Saved"), ignored -> {});
            }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            var leave = executor.submit(() -> { profiles.leave(); return null; });
            assertThrows(TimeoutException.class, () -> leave.get(50, TimeUnit.MILLISECONDS));
            release.countDown();
            mutation.get(5, TimeUnit.SECONDS);
            leave.get(5, TimeUnit.SECONDS);
            assertFalse(collections.ready(ClientWaypointSource.LOCAL));
            assertThrows(IllegalStateException.class, () -> profiles.mutate(selection, files -> null));
            profiles.joinMultiplayer(account, "proxy");
            assertNotNull(collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld")
                    .getWaypointListByName("Homes").getWaypointByName("Saved"));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void detachedOutgoingStoreCannotBeReactivatedByLateIdentityOrProfileControls() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "old-server");
        UUID old = profiles.active().id();
        collections.beginConnection(UUID.randomUUID(), "new-server");
        assertThrows(IllegalStateException.class, () -> profiles.onBackendIdentity(99));
        assertThrows(IllegalStateException.class, () -> profiles.select(old));
        assertThrows(IllegalStateException.class, () -> profiles.create("Wrong world"));
        assertFalse(collections.ready(ClientWaypointSource.LOCAL));
        profiles.joinMultiplayer(account, "new-server");
        assertNotEquals(old, profiles.active().id());
    }

    @Test
    void failedIndexWriteRetainsSelectionAndMetadata() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        UUID first = profiles.active().id();
        var second = profiles.create("Second");
        profiles.select(first);
        Path index = profiles.directory().resolve("index.json");
        Files.delete(index);
        Files.createDirectory(index);
        assertThrows(IOException.class, () -> profiles.select(second.id()));
        assertThrows(IOException.class, () -> profiles.rename(first, "Lost rename"));
        assertEquals(first, profiles.active().id());
        assertEquals("Default", profiles.active().name());
        assertEquals(2, profiles.profiles().size());
    }

    @Test
    void invalidBindingsAndMissingProfileDirectoriesFailClosed() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        UUID id = profiles.active().id();
        profiles.onBackendIdentity(1);
        Path directory = profiles.directory();
        profiles.leave();
        Path index = directory.resolve("index.json");
        String valid = Files.readString(index);
        String unknown = UUID.randomUUID().toString();
        Files.writeString(index, valid.replace("\"1\": \"" + id + "\"", "\"1\": \"" + unknown + "\""));
        assertThrows(IOException.class, () -> profiles.joinMultiplayer(account, "proxy"));
        Files.writeString(index, valid);
        Files.delete(directory.resolve("profiles").resolve(id.toString()));
        assertThrows(IOException.class, () -> profiles.joinMultiplayer(account, "proxy"));
        assertEquals(valid, Files.readString(index));
    }

    @Test
    void mutationSaveFailureAndBackendSaveFailureNeverClaimDurableSuccess() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        profiles.onBackendIdentity(1);
        UUID first = profiles.active().id();
        add(profiles, collections, "Before");
        Path file = collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld").getDimensionFile();
        Files.delete(file);
        Files.createDirectory(file);
        assertThrows(IOException.class, () -> add(profiles, collections, "Retry me"));
        assertThrows(IOException.class, () -> profiles.onBackendIdentity(2));
        assertEquals(first, profiles.active().id());
        Files.delete(file);
        profiles.onBackendIdentity(2);
        profiles.onBackendIdentity(1);
        assertNotNull(collections.files(ClientWaypointSource.LOCAL).getWaypointFileManager("minecraft:overworld")
                .getWaypointListByName("Homes").getWaypointByName("Retry me"));
    }

    @Test
    void deletingAnInactiveProfileDoesNotSuppressAutomaticBackendSelection() throws Exception {
        var collections = collections();
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        UUID initial = profiles.active().id();
        var unused = profiles.create("Unused");
        profiles.select(initial);
        profiles.leave();
        profiles.joinMultiplayer(account, "proxy");
        profiles.onBackendIdentity(1);
        profiles.delete(unused.id());
        profiles.onBackendIdentity(2);
        assertNotEquals(initial, profiles.active().id());
    }

    @Test
    void localLifecycleAndMutationsNeverWriteToSharedOrPrivateFiles() throws Exception {
        var collections = collections();
        collections.beginConnection(account, "proxy");
        collections.bindServer(root, 1);
        long generation = collections.generation();
        collections.files(ClientWaypointSource.SHARED).putWaypointList("minecraft:overworld", WaypointList.build("Homes", 5));
        collections.apply(new _959.server_waypoint.core.network.message.WaypointCollectionStateMessage(
                _959.server_waypoint.core.collection.WaypointScope.PRIVATE, true), generation);
        collections.apply(_959.server_waypoint.core.network.data.WaypointData.world(
                _959.server_waypoint.core.collection.WaypointScope.PRIVATE,
                java.util.List.of(new _959.server_waypoint.core.network.data.DimensionWaypointData("minecraft:overworld",
                        java.util.List.of(WaypointList.build("Homes", 6))))), generation);
        var privateFiles = collections.files(ClientWaypointSource.PRIVATE);
        var profiles = new LocalWaypointProfiles(root, collections);
        profiles.joinMultiplayer(account, "proxy");
        add(profiles, collections, "Local");
        profiles.create("Other");
        profiles.leave();
        assertSame(privateFiles, collections.files(ClientWaypointSource.PRIVATE));
        assertTrue(collections.ready(ClientWaypointSource.PRIVATE));
        for (var source : java.util.List.of(ClientWaypointSource.SHARED, ClientWaypointSource.PRIVATE)) {
            var list = collections.files(source).getWaypointFileManager("minecraft:overworld").getWaypointListByName("Homes");
            assertEquals(source == ClientWaypointSource.SHARED ? 5 : 6, list.getSyncNum());
            assertTrue(list.simpleWaypoints().isEmpty());
        }
    }

    private void add(LocalWaypointProfiles profiles, ClientWaypointCollections collections, String name) throws IOException {
        profiles.mutate(collections.selection(ClientWaypointSource.LOCAL, "minecraft:overworld", "Homes", null),
                files -> files.addWaypoint("minecraft:overworld", "Homes", waypoint(name), ignored -> {}));
    }

    private static SimpleWaypoint waypoint(String name) {
        return new SimpleWaypoint(name, "B", new WaypointPos(1, 64, -2), 0xffffff, 0, false);
    }
}
