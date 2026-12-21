package _959.server_waypoint.common.client.gui.screens;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientConfigTranslationTest {
    private static final List<String> LOCALES = List.of("en_us", "es_es", "he_il", "zh_cn", "zh_hk", "zh_tw");
    // As Minecraft reads a translation: %% is a literal percent sign, %s takes the next argument and
    // %<n>$s takes argument n.
    private static final Pattern FORMAT_SPECIFIER = Pattern.compile("%(?:(\\d+)\\$)?([s%])");
    private static final List<String> SCREEN_KEYS = List.of(
            "server_waypoint.config.screen.title",
            "server_waypoint.config.on",
            "server_waypoint.config.off",
            "server_waypoint.config.render_waypoints_under_f1",
            "server_waypoint.config.render_waypoints_under_f1.tooltip",
            "server_waypoint.config.enable_waypoint_render",
            "server_waypoint.config.enable_waypoint_render.tooltip",
            "server_waypoint.config.waypoint_scale_factor",
            "server_waypoint.config.waypoint_scale_factor.tooltip",
            "server_waypoint.config.waypoint_vertical_offset",
            "server_waypoint.config.waypoint_vertical_offset.tooltip",
            "server_waypoint.config.waypoint_bg_opacity",
            "server_waypoint.config.waypoint_bg_opacity.tooltip",
            "server_waypoint.config.local_waypoint_view_distance",
            "server_waypoint.config.local_waypoint_view_distance.tooltip",
            "server_waypoint.config.theme",
            "server_waypoint.config.theme.open",
            "server_waypoint.config.theme.tooltip",
            "server_waypoint.config.confirm_sync",
            "server_waypoint.config.section.rendering",
            "server_waypoint.config.section.waypoint_manager",
            "server_waypoint.config.waypoint_update_notifications",
            "server_waypoint.config.waypoint_update_notifications.tooltip",
            "server_waypoint.config.waypoint_update_notifications.off",
            "server_waypoint.config.waypoint_update_notifications.chat",
            "server_waypoint.config.waypoint_update_notifications.toast",
            "server_waypoint.config.teleport_method",
            "server_waypoint.config.teleport_method.tooltip",
            "server_waypoint.config.teleport_method.key",
            "server_waypoint.config.teleport_method.double_click",
            "server_waypoint.config.teleport_method.right_click",
            "server_waypoint.config.teleport_method.middle_click",
            "server_waypoint.config.teleport_key",
            "server_waypoint.config.teleport_key.tooltip",
            "server_waypoint.config.teleport_key.capture",
            "server_waypoint.config.close_waypoint_manager_after_teleport",
            "server_waypoint.config.close_waypoint_manager_after_teleport.tooltip",
            "server_waypoint.config.section.map_mods",
            "server_waypoint.config.sync_notifications",
            "server_waypoint.config.sync_notifications.tooltip",
            "server_waypoint.config.sync_notifications.off",
            "server_waypoint.config.sync_notifications.chat",
            "server_waypoint.config.sync_notifications.toast",
            "server_waypoint.mod_name",
            "server_waypoint.sync.toast.synced.xaero",
            "server_waypoint.sync.toast.synced.voxelmap",
            "server_waypoint.config.section.appearance",
            "server_waypoint.map_mod.xaeros_minimap",
            "server_waypoint.map_mod.voxelmap",
            "server_waypoint.config.xaero_default_list_direct_sync",
            "server_waypoint.config.xaero_default_list_direct_sync.tooltip",
            "server_waypoint.config.xaero_world_map_icons",
            "server_waypoint.config.xaero_world_map_icons.tooltip",
            "server_waypoint.config.sync.default_set_warning",
            "server_waypoint.config.map_mod.auto_sync",
            "server_waypoint.config.map_mod.auto_sync.tooltip",
            "server_waypoint.config.map_mod.sync_now",
            "server_waypoint.config.map_mod.sync_button",
            "server_waypoint.config.map_mod.not_installed",
            "server_waypoint.config.map_mod.not_installed.tooltip",
            "server_waypoint.config.unit.percent",
            "server_waypoint.config.unit.chunks",
            "server_waypoint.config.value.percent",
            "server_waypoint.config.value.chunks",
            "server_waypoint.config.default",
            "server_waypoint.config.reset",
            "server_waypoint.config.reset_all",
            "server_waypoint.config.reset_all.title",
            "server_waypoint.config.reset_all.body",
            "server_waypoint.config.reset_all.confirm",
            "server_waypoint.config.reset_all.done",
            "server_waypoint.config.sync.title",
            "server_waypoint.config.sync.body",
            "server_waypoint.config.sync.stays",
            "server_waypoint.config.sync.stays.detail",
            "server_waypoint.config.sync.lost",
            "server_waypoint.config.sync.lost.detail",
            "server_waypoint.config.sync.done",
            "server_waypoint.config.sync.failed",
            "server_waypoint.config.sync.no_world",
            "server_waypoint.config.sync.map_mod_loading",
            "server_waypoint.manager.loading",
            "server_waypoint.no_serverside_support",
            "server_waypoint.incompatible_protocol_version",
            "server_waypoint.cancel.button",
            "server_waypoint.confirm.button"
    );
    private static final List<String> LABELS_WITHOUT_UNITS = List.of(
            "server_waypoint.config.waypoint_scale_factor",
            "server_waypoint.config.waypoint_vertical_offset",
            "server_waypoint.config.local_waypoint_view_distance"
    );
    private static final List<String> RETIRED_KEYS = List.of(
            "server_waypoint.config.true",
            "server_waypoint.config.false",
            "server_waypoint.config.waypoint_bg_alpha",
            "server_waypoint.config.auto_sync_to_xaeros",
            "server_waypoint.config.sync_to_xaeros",
            "server_waypoint.config.sync_to_xaeros.warn.1",
            "server_waypoint.config.sync_to_xaeros.warn.2",
            "server_waypoint.config.sync_to_xaeros.warn.3",
            "server_waypoint.config.sync_to_xaeros.warn.4",
            "server_waypoint.config.sync_to_xaeros.warn.5"
    );

    @Test
    void allSixLocalesDefineTheScreenKeysWithTheArgumentsOfEnglish() throws Exception {
        JsonObject english = read("en_us");
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            for (String key : SCREEN_KEYS) {
                assertTrue(translated.has(key), locale + ": " + key);
                assertEquals(arguments(english.get(key).getAsString()),
                        arguments(translated.get(key).getAsString()), locale + ": " + key);
            }
        }
    }

    @Test
    void mapSyncMessagesUseTheArgumentsSuppliedByTheClient() throws Exception {
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            for (String destination : List.of("xaeros", "voxelmap", "both_maps")) {
                assertTranslationArguments(translated, locale, "server_waypoint.all.added." + destination, List.of());
                for (String operation : List.of("dimension.waypoint.added", "list.added", "list.removed",
                        "modification.add", "modification.update", "modification.remove")) {
                    assertTranslationArguments(translated, locale,
                            "server_waypoint." + operation + "." + destination, List.of(1));
                }
            }
            for (String destination : List.of("xaero", "voxelmap", "both_maps")) {
                assertTranslationArguments(translated, locale,
                        "server_waypoint.sync.toast.synced." + destination, List.of());
            }
        }
    }

    @Test
    void waypointUpdateMessagesTakeOneNameInEveryLocale() throws Exception {
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            for (String operation : List.of("added", "updated", "removed", "restored",
                    "created_list", "updated_list", "removed_list")) {
                String key = "server_waypoint.update_notification." + operation;
                assertTrue(translated.has(key), locale + ": " + key);
                assertEquals(List.of(1), arguments(translated.get(key).getAsString()), locale + ": " + key);
            }
        }
    }

    @Test
    void waypointUpdateToastsUseTheirChatVerbs() throws Exception {
        // Each locale's verb for added, updated, removed, restored and created.
        Map<String, List<String>> verbs = Map.of(
                "en_us", List.of("added", "updated", "removed", "restored", "created"),
                "es_es", List.of("añad", "actualiz", "elimin", "restaur", "cre"),
                "he_il", List.of("נוספה", "עודכנה", "הוסרה", "שוחזרה", "נוצרה"),
                "zh_cn", List.of("添加", "更新", "移除", "恢复", "创建"),
                "zh_hk", List.of("新增", "更新", "移除", "還原", "建立"),
                "zh_tw", List.of("新增", "更新", "移除", "還原", "建立"));
        Map<String, Integer> operations = Map.of("added", 0, "updated", 1, "removed", 2, "restored", 3,
                "created_list", 4, "updated_list", 1, "removed_list", 2);
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            for (var operation : operations.entrySet()) {
                String verb = verbs.get(locale).get(operation.getValue());
                for (String prefix : List.of("server_waypoint.update_notification.",
                        "server_waypoint.update_notification.chat.")) {
                    String key = prefix + operation.getKey();
                    assertTrue(translated.get(key).getAsString().toLowerCase(Locale.ROOT).contains(verb),
                            locale + ": " + key + " should say " + verb);
                }
            }
        }
    }

    @Test
    void waypointUpdateChatTranslationsContainAllReferences() throws Exception {
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            for (String operation : List.of("added", "updated", "removed", "restored",
                    "created_list", "updated_list", "removed_list")) {
                String key = "server_waypoint.update_notification.chat." + operation;
                assertTrue(translated.has(key), locale + ": " + key);
                assertEquals(List.of("added", "removed", "restored").contains(operation) ? List.of(1, 2) : List.of(1),
                        arguments(translated.get(key).getAsString()), locale + ": " + key);
            }
            for (String key : List.of("wp.count.waypoint.one", "wp.count.waypoint.other", "wp.coordinates.nether",
                    "wp.coordinates.overworld", "wp.teleport.to", "wp.where.in")) {
                assertTrue(translated.has(key), locale + ": " + key);
                assertEquals(List.of(1), arguments(translated.get(key).getAsString()), locale + ": " + key);
            }
            for (String key : List.of("wp.hint.details", "wp.hint.open", "wp.dimension.overworld",
                    "wp.dimension.nether", "wp.dimension.end")) {
                assertTrue(translated.has(key), locale + ": " + key);
                assertEquals(List.of(), arguments(translated.get(key).getAsString()), locale + ": " + key);
            }
        }
    }

    @Test
    void retiredKeysAreRemovedFromEveryLocale() throws Exception {
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            for (String key : RETIRED_KEYS) {
                assertFalse(translated.has(key), locale + ": " + key);
            }
        }
    }

    @Test
    void percentSignsAreEscapedInEveryLocale() throws Exception {
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            assertEquals("%%", translated.get("server_waypoint.config.unit.percent").getAsString(), locale);
            assertTrue(translated.get("server_waypoint.config.value.percent").getAsString().contains("%s%%"), locale);
        }
    }

    @Test
    void labelsLeaveTheirUnitsToTheUnitColumn() throws Exception {
        for (String locale : LOCALES) {
            JsonObject translated = read(locale);
            for (String key : LABELS_WITHOUT_UNITS) {
                String label = translated.get(key).getAsString();
                assertFalse(label.contains("(") || label.contains("（"), locale + ": " + key);
            }
        }
    }

    private static void assertTranslationArguments(JsonObject translated, String locale, String key, List<Integer> expected) {
        assertTrue(translated.has(key), locale + ": " + key);
        assertEquals(expected, arguments(translated.get(key).getAsString()), locale + ": " + key);
    }

    private JsonObject read(String locale) throws Exception {
        var stream = getClass().getResourceAsStream("/assets/server_waypoint/lang/" + locale + ".json");
        assertNotNull(stream, locale);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /**
     * The positions of the arguments a translation shows, sorted, so {@code %s} and {@code %1$s}
     * compare equal. A literal {@code %%} shows none.
     */
    static List<Integer> arguments(String value) {
        List<Integer> arguments = new ArrayList<>();
        int next = 1;
        Matcher matcher = FORMAT_SPECIFIER.matcher(value);
        while (matcher.find()) {
            if (matcher.group(2).equals("%")) {
                continue;
            }
            arguments.add(matcher.group(1) != null ? Integer.parseInt(matcher.group(1)) : next++);
        }
        arguments.sort(null);
        return arguments;
    }
}
