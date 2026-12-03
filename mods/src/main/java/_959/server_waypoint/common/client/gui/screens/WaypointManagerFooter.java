//~ gui_graphics_26
package _959.server_waypoint.common.client.gui.screens;

import _959.server_waypoint.ProtocolVersion;
import _959.server_waypoint.common.client.ClientWaypointCollections;
import _959.server_waypoint.common.client.ClientWaypointSource;
import _959.server_waypoint.common.client.WaypointClientMod;
import _959.server_waypoint.common.client.WaypointClientMod.ClientNetworkState;
import _959.server_waypoint.common.client.gui.layout.LayoutFlow;
import _959.server_waypoint.common.client.gui.render.WidgetThemeManager;
import _959.server_waypoint.common.client.gui.render.WidgetThemeVariable;
import _959.server_waypoint.common.client.gui.screens.WaypointManagerScreen.ManagerLayoutGeometry;
import _959.server_waypoint.common.client.gui.widgets.ScalableText;
import _959.server_waypoint.common.client.gui.widgets.ServerListWidget;
import _959.server_waypoint.common.client.gui.widgets.ShiftableClickableWidget;
import _959.server_waypoint.common.client.local.LocalWaypointProfiles.Profile;
import _959.server_waypoint.crossserver.RemoteCatalogState;
import _959.server_waypoint.crossserver.catalog.CatalogReceiver;
import _959.server_waypoint.text.feedback.RemoteRefs;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import static _959.server_waypoint.common.client.gui.render.DrawContextHelper.nextItemOverlayLayer;
import static _959.server_waypoint.common.client.gui.render.DrawContextHelper.previousItemOverlayLayer;
import static _959.server_waypoint.common.client.gui.render.DrawContextHelper.renderOutline;
import static _959.server_waypoint.common.client.gui.render.WidgetThemeVariable.*;

final class WaypointManagerFooter {
    static final int HEIGHT = 12;
    private static final int INSET = 4;
    private static final int ITEM_GAP = 4;
    private static final int MARKER_SIZE = 4;
    private static final int STATUS_TEXT_X = INSET + MARKER_SIZE + ITEM_GAP;
    private static final int MIN_PROFILE_WIDTH = 112;
    private static final int MAX_POPUP_ROWS = 8;
    private static final String STATUS_KEY = "waypoint.manager.footer.";

    private final Font font;
    private final WaypointClientMod client;
    private final Runnable manageProfiles;
    private final StatusWidget status;
    private final ProfileMenu profileMenu;
    private final ScalableText errorText;
    private @Nullable ProfileError error;
    private @Nullable ProfileRows profileRows;
    private int width;
    private int x;
    private int y;

    WaypointManagerFooter(Font font, WaypointClientMod client, Runnable manageProfiles) {
        this.font = font;
        this.client = client;
        this.manageProfiles = manageProfiles;
        this.status = new StatusWidget();
        this.profileMenu = new ProfileMenu();
        this.errorText = new ScalableText(0, 0, Component.empty(), DANGER, font);
    }

    ShiftableClickableWidget statusWidget() {
        return this.status;
    }

    TextChoiceDropdown profileMenu() {
        return this.profileMenu;
    }

    void refresh(ManagerLayoutGeometry geometry, boolean integrated, @Nullable String place,
            @Nullable CatalogReceiver.View remoteServer) {
        int x = geometry.leftPanelX();
        int y = geometry.footerY();
        int width = geometry.completeWidth();
        Integer serverProtocol = this.client.incompatibleServerProtocol();
        Status state = status(WaypointClientMod.getNetworkState(), integrated, serverProtocol);
        var profiles = this.client.localProfiles();
        boolean choose = profiles.needsFingerprintChoice();
        boolean ready = this.client.collections().ready(ClientWaypointSource.LOCAL);
        Profile current = ready && !choose ? profiles.active() : null;
        boolean available = choose || current != null;
        ProfileContext context = this.context();
        if (this.error != null && !context.equals(this.error.context())) this.error = null;
        ProfileRows rows = new ProfileRows(context, available ? profiles.profiles() : List.of(),
                current == null ? null : current.id(),
                current != null ? Component.translatable("waypoint.profile.current", current.name())
                        : Component.translatable(STATUS_KEY + (choose ? "choose_profile" : "profiles_unavailable")));
        int desiredWidth = TextChoiceDropdown.triggerWidth(this.font.width(rows.label()));
        int profileWidth = Math.max(1, Math.min(width / 2, Math.max(MIN_PROFILE_WIDTH, desiredWidth)));
        boolean boundsChanged = this.width != width || this.x != x || this.y != y;
        boolean profileWidthChanged = this.profileMenu.getWidth() != profileWidth;
        if (!rows.equals(this.profileRows) || profileWidthChanged) {
            this.profileRows = rows;
            this.profileMenu.update(rows, profileWidth);
        }
        if (boundsChanged || profileWidthChanged) {
            this.width = width;
            this.x = x;
            this.y = y;
            this.profileMenu.setPosition(x + Math.max(0, width - profileWidth - INSET),
                    y + (HEIGHT - this.profileMenu.getHeight()) / 2);
            this.profileMenu.setMaxPopupHeight(Math.max(1, Math.min(this.profileMenu.getY(),
                    this.profileMenu.getHeight() * MAX_POPUP_ROWS)));
        }
        this.profileMenu.setTooltip(this.error == null ? rows.label()
                : rows.label().copy().append("\n").append(this.error.message()));
        int statusWidth = Math.max(1, this.profileMenu.getX() - x - ITEM_GAP);
        Component label = state.label();
        Component tooltip = statusTooltip(state, serverProtocol, place, this.client.collections());
        WidgetThemeVariable marker = state.marker();
        if (remoteServer != null) {
            RemoteCatalogState remoteState = remoteServer.state();
            Component remoteLabel = Component.translatable("waypoint.remote.gui.server_status",
                    coloredStatus(Component.literal(remoteServer.displayName()), TEXT_MUTED),
                    Component.translatable(ServerListWidget.stateTranslationKey(remoteState))
                            .withStyle(style -> style.withColor(RemoteRefs.stateColor(remoteState).value())));
            Component combined = label.copy().append("  |  ").append(remoteLabel);
            if (this.font.width(combined) <= statusWidth - STATUS_TEXT_X - INSET) {
                label = combined;
            } else {
                label = remoteLabel;
                marker = remoteState == RemoteCatalogState.AVAILABLE ? SUCCESS : ServerListWidget.stateColor(remoteState);
            }
            tooltip = Component.empty().append(remoteLabel).append("\n").append(tooltip);
        }
        this.status.update(label, tooltip, marker);
        this.status.setWidth(Math.min(statusWidth, STATUS_TEXT_X + this.font.width(label) + INSET));
        this.status.setPosition(x, y);
    }

    static Component statusTooltip(Status state, @Nullable Integer serverProtocol, @Nullable String place,
            ClientWaypointCollections collections) {
        var text = Component.empty().append(coloredStatus(state.label().copy(), state.marker()));
        if (place != null && !place.isBlank()) text.append("\n").append(Component.literal(place));
        switch (state) {
            case OUTDATED_CLIENT, OUTDATED_SERVER -> text.append("\n")
                    .append(Component.translatable(STATUS_KEY + "protocols", ProtocolVersion.PROTOCOL_VERSION, serverProtocol))
                    .append("\n").append(Component.translatable(STATUS_KEY + state.key() + ".details"));
            case INCOMPATIBLE -> text.append("\n").append(Component.translatable(STATUS_KEY + "incompatible.details"));
            default -> { }
        }
        for (var source : ClientWaypointSource.values()) {
            String sourceKey = source.name().toLowerCase(Locale.ROOT);
            var collectionState = collections.state(source);
            var color = switch (collectionState) {
                case READY -> SUCCESS;
                case LOADING -> WARNING;
                case DENIED -> DANGER;
                case UNAVAILABLE -> TEXT_MUTED;
            };
            String stateKey = collectionState.name().toLowerCase(Locale.ROOT);
            text.append("\n").append(Component.translatable("waypoint.collection." + sourceKey))
                    .append(": ").append(coloredStatus(Component.translatable("waypoint.collection.state." + stateKey), color));
        }
        return text;
    }

    private static Component coloredStatus(MutableComponent label, WidgetThemeVariable color) {
        return label.withStyle(style -> style.withColor(WidgetThemeManager.getColor(color) & 0xFFFFFF));
    }

    void render(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int right = this.x + this.width;
        context.fill(this.x, this.y, right, this.y + HEIGHT, WidgetThemeManager.getColor(PANEL_BACKGROUND));
        context.fill(this.x, this.y, right, this.y + 1, WidgetThemeManager.getColor(BORDER));
        this.status.
        //$ render_method_swap
        extractRenderState
                (context, mouseX, mouseY, delta);
        this.profileMenu.
        //$ render_method_swap
        extractRenderState
                (context, mouseX, mouseY, delta);
        if (this.error != null && !this.profileMenu.isExpanded()) {
            int availableWidth = Math.max(0, this.width - INSET * 2);
            this.errorText.setText(AbstractWaypointPropertiesScreen.cutToWidth(this.font, this.error.message(), availableWidth));
            this.errorText.setPosition(Math.max(this.x + INSET, right - INSET - this.errorText.getWidth()),
                    this.y + HEIGHT + 2);
            this.errorText.
            //$ render_method_swap
            extractRenderState
                    (context, mouseX, mouseY, delta);
        }
        if (this.profileMenu.isExpanded()) {
            nextItemOverlayLayer(context);
            try {
                this.profileMenu.renderPopup(context, mouseX, mouseY, delta);
            } finally {
                previousItemOverlayLayer(context);
            }
        }
    }

    private ProfileContext context() {
        return new ProfileContext(this.client.connectionGeneration(), this.client.collections().generation());
    }

    private void useProfile(ProfileContext context, UUID id) {
        if (!context.equals(context())) {
            this.showError(STATUS_KEY + "profiles_changed");
            return;
        }
        if (Objects.equals(id, this.profileRows.active())) return;
        try {
            this.client.localProfiles().use(id);
            this.error = null;
        } catch (IOException exception) {
            WaypointClientMod.LOGGER.error("Could not switch Local waypoint profile", exception);
            this.showError("waypoint.local.storage_failed");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            this.showError(STATUS_KEY + "profiles_changed");
        }
    }

    private void openProfiles(ProfileContext context) {
        if (context.equals(context())) {
            this.manageProfiles.run();
        } else {
            this.showError(STATUS_KEY + "profiles_changed");
        }
    }

    private void showError(String key) {
        this.error = new ProfileError(this.context(), Component.translatable(key));
    }

    static Status status(ClientNetworkState state, boolean integrated, @Nullable Integer serverProtocol) {
        if (state == ClientNetworkState.INCOMPATIBLE_PROTOCOL) {
            if (serverProtocol == null || serverProtocol < 0 || serverProtocol == ProtocolVersion.PROTOCOL_VERSION) {
                return Status.INCOMPATIBLE;
            }
            return serverProtocol > ProtocolVersion.PROTOCOL_VERSION ? Status.OUTDATED_CLIENT : Status.OUTDATED_SERVER;
        }
        if (integrated) return Status.SINGLEPLAYER;
        return switch (state) {
            case NOT_READY -> Status.CHECKING;
            case HANDSHAKE_FINISHED -> Status.SYNCING;
            case SYNC_FINISHED -> Status.READY;
            case NO_SERVERSIDE_SUPPORT -> Status.LOCAL_ONLY;
            case INCOMPATIBLE_PROTOCOL -> Status.INCOMPATIBLE;
        };
    }

    enum Status {
        SINGLEPLAYER(TEXT_MUTED),
        CHECKING(WARNING),
        SYNCING(WARNING),
        READY(SUCCESS),
        LOCAL_ONLY(TEXT_MUTED),
        INCOMPATIBLE(DANGER),
        OUTDATED_CLIENT(DANGER),
        OUTDATED_SERVER(DANGER);

        private final String key = name().toLowerCase(Locale.ROOT);
        private final WidgetThemeVariable marker;

        Status(WidgetThemeVariable marker) {
            this.marker = marker;
        }

        String key() {
            return this.key;
        }

        Component label() {
            return Component.translatable(STATUS_KEY + this.key);
        }

        WidgetThemeVariable marker() {
            return this.marker;
        }
    }

    private record ProfileContext(long connection, long collection) { }

    private record ProfileError(ProfileContext context, Component message) { }

    private record ProfileRows(ProfileContext context, List<Profile> profiles, @Nullable UUID active, Component label) { }

    private final class ProfileMenu extends TextChoiceDropdown {
        private Component label = Component.empty();

        ProfileMenu() {
            super(1, Component.empty(), WaypointManagerFooter.this.font);
            this.setExpansionDirection(LayoutFlow.Direction.REVERSE);
            this.setRenderPopupSeparately(true);
        }

        void update(ProfileRows rows, int width) {
            this.clearMenuItems();
            this.setWidth(width);
            this.active = !rows.profiles().isEmpty();
            this.label = AbstractWaypointPropertiesScreen.cutToWidth(font, rows.label(),
                    Math.max(0, width - TextChoiceDropdown.triggerWidth(0)));
            this.setMessage(this.label);
            if (!this.active) return;
            List<TextChoice> choices = new ArrayList<>();
            for (Profile profile : rows.profiles()) {
                boolean current = profile.id().equals(rows.active());
                Component name = Component.literal(profile.name());
                Component title = current ? Component.literal("✔ ").append(name) : name;
                var choice = this.choice(title, () -> useProfile(rows.context(), profile.id()), width);
                choice.setTooltip(current ? Component.translatable("waypoint.manager.footer.in_use", name) : name);
                choices.add(choice);
            }
            Component manage = Component.translatable(STATUS_KEY + "manage_profiles");
            var manageChoice = this.choice(manage, () -> openProfiles(rows.context()), width);
            manageChoice.setTooltip(manage);
            choices.add(manageChoice);
            this.replaceMenuItems(choices);
        }

        private TextChoice choice(Component label, Runnable action, int width) {
            // Reserve the text insets and the scrollbar lane even when every row fits.
            return this.new TextChoice(AbstractWaypointPropertiesScreen.cutToWidth(font, label, Math.max(0, width - 8)), action);
        }

        @Override
        public boolean scrollPopupIfOver(double mouseX, double mouseY, double verticalAmount) {
            return this.isMouseOverPopup(mouseX, mouseY) && this.mouseScrolled(mouseX, mouseY, 0, verticalAmount);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            int highlighted = this.getHighlightedItemIndex();
            if (this.isExpanded() && highlighted >= 0) {
                this.getMenuItems().get(highlighted).updateNarration(output);
            } else {
                super.updateWidgetNarration(output);
            }
        }

        @Override
        protected Component triggerLabel() {
            return this.label;
        }
    }

    private final class StatusWidget extends ShiftableClickableWidget {
        private final ScalableText text;
        private WidgetThemeVariable marker = TEXT_MUTED;

        StatusWidget() {
            super(0, 0, 1, HEIGHT, Component.empty());
            this.text = new ScalableText(0, 0, Component.empty(), TEXT_PRIMARY, WaypointManagerFooter.this.font);
        }

        void update(Component label, Component tooltip, WidgetThemeVariable marker) {
            this.setMessage(label);
            this.setTooltip(tooltip);
            this.marker = marker;
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return false;
        }

        @Override
        public void
        //$ render_widget_method_swap
        extractWidgetRenderState
                (GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
            int textWidth = Math.max(0, this.getWidth() - STATUS_TEXT_X - INSET);
            this.text.setText(AbstractWaypointPropertiesScreen.cutToWidth(font, this.getMessage(), textWidth));
            this.text.setPosition(this.getX() + STATUS_TEXT_X, this.getY() + (HEIGHT - font.lineHeight) / 2 + 1);
            int markerY = this.getY() + (HEIGHT - MARKER_SIZE) / 2;
            if (this.getWidth() >= INSET + MARKER_SIZE) {
                context.fill(this.getX() + INSET, markerY, this.getX() + INSET + MARKER_SIZE, markerY + MARKER_SIZE,
                        WidgetThemeManager.getColor(this.marker));
            }
            if (textWidth >= font.width("…")) {
                this.text.
                //$ render_method_swap
                extractRenderState
                        (context, mouseX, mouseY, delta);
            }
            if (this.isFocused()) {
                renderOutline(context, this.getX(), this.getY() + 1, this.getWidth(), HEIGHT - 1,
                        WidgetThemeManager.getColor(FOCUS_RING));
            }
            this.scheduleTooltip(mouseX, mouseY);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, this.getMessage());
            this.narrateTooltip(output);
        }
    }
}
