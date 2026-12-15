//~ gui_graphics_26
//~ resource_location_import
package _959.server_waypoint.common.client;

import _959.server_waypoint.common.client.gui.render.DrawContextHelper;
import _959.server_waypoint.common.client.gui.render.WaypointIconRenderer;
import _959.server_waypoint.common.client.gui.render.WaypointRowRenderer;
import _959.server_waypoint.core.waypoint.SimpleWaypoint;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
//? if >=1.21.2 {
import net.minecraft.client.gui.components.toasts.ToastManager;
//?} else {
/*import net.minecraft.client.gui.components.toasts.ToastComponent;
*///?}
//? if >=26.4 {
/*import net.minecraft.client.gui.GuiPipeline;
*///?} elif >=1.21.6 {
import net.minecraft.client.renderer.RenderPipelines;
//?} elif >1.21 {
/*import net.minecraft.client.renderer.RenderType;
*///?}
import net.minecraft.network.chat.Component;
//? if >1.20.1
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import static _959.server_waypoint.common.util.ResourceLocationHelper.mcId;
import static _959.server_waypoint.util.ColorUtils.getSafeTextColor;

/** Uses vanilla's advancement background and layout for a client-side waypoint notification. */
final class WaypointSyncToast implements Toast {
    //? if >1.20.1 {
    private static final
    //$ resource_location_type_swap
    Identifier
    BACKGROUND = mcId("minecraft", "toast/advancement");
    //?}
    private static final int ICON_X = 8;
    private static final int ICON_Y = 8;
    private static final int ICON_SIZE = 16;
    private static final int TEXT_X = 30;
    private static final int TEXT_WIDTH = 125;
    private static final int LINES_PER_PAGE = 3;
    private static final int TITLE_TIME_MS = 1500;
    private static final int PAGE_TIME_MS = AdvancementToast.DISPLAY_TIME - TITLE_TIME_MS;
    private static final int FADE_TIME_MS = 300;
    private static final int TITLE_COLOR = 0xFF87CEEB;
    private static final int MESSAGE_COLOR = 0xFFFFFFFF;

    private final ItemStack compass = new ItemStack(Items.COMPASS);
    private final @Nullable WaypointIcon waypointIcon;
    private final List<FormattedCharSequence> titleLines;
    private final List<FormattedCharSequence> messageLines;
    private final int pageCount;
    private final long durationMs;
    private long displayTimeMs;
    private Visibility visibility = Visibility.HIDE;

    /** A waypoint's icon handle, with the initials and colour of the badge it falls back to. */
    private record WaypointIcon(WaypointIconRenderer.ResolvedIcon icon, String initials, int rgb) {
    }

    /** Shows the waypoint's icon, or its initials badge, instead of the compass when a waypoint is given. */
    WaypointSyncToast(Font font, Component message, @Nullable SimpleWaypoint waypoint) {
        this.titleLines = font.split(Component.translatable("server_waypoint.mod_name"), TEXT_WIDTH);
        this.messageLines = font.split(message, TEXT_WIDTH);
        this.pageCount = Math.max(1, (this.messageLines.size() + LINES_PER_PAGE - 1) / LINES_PER_PAGE);
        this.durationMs = TITLE_TIME_MS + (long) this.pageCount * PAGE_TIME_MS;
        // Toasts are created on the client thread, where icon resources resolve.
        this.waypointIcon = waypoint == null ? null : new WaypointIcon(
                WaypointIconRenderer.resolve(waypoint.icon()), waypoint.initials(), waypoint.rgb());
    }

    //? if >=1.21.2 {
    @Override
    public Visibility getWantedVisibility() {
        return this.visibility;
    }

    @Override
    public void update(ToastManager manager, long fullyVisibleForMs) {
        this.updateDisplayTime(fullyVisibleForMs, manager.getNotificationDisplayTimeMultiplier());
    }

    @Override
    public void
    //$ render_method_swap
    extractRenderState
            (GuiGraphicsExtractor graphics, Font font, long fullyVisibleForMs) {
        this.drawToast(graphics, font);
    }
    //?} else {
    /*@Override
    public Visibility render(GuiGraphics graphics, ToastComponent manager, long fullyVisibleForMs) {
        this.updateDisplayTime(fullyVisibleForMs, manager.getNotificationDisplayTimeMultiplier());
        this.drawToast(graphics, manager.getMinecraft().font);
        return this.visibility;
    }
    *///?}

    private void updateDisplayTime(long fullyVisibleForMs, double multiplier) {
        this.displayTimeMs = multiplier > 0 ? (long) (fullyVisibleForMs / multiplier) : this.durationMs;
        this.visibility = this.displayTimeMs < this.durationMs ? Visibility.SHOW : Visibility.HIDE;
    }

    private void drawToast(GuiGraphicsExtractor graphics, Font font) {
        //? if >=26.4 {
        /*graphics.blitSprite(GuiPipeline.TEXTURED, BACKGROUND, 0, 0, this.width(), this.height());
        *///?} elif >=1.21.6 {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, this.width(), this.height());
        //?} elif >1.21 {
        /*graphics.blitSprite(RenderType::guiTextured, BACKGROUND, 0, 0, this.width(), this.height());
        *///?} elif >1.20.1 {
        /*graphics.blitSprite(BACKGROUND, 0, 0, this.width(), this.height());
        *///?} else {
        /*graphics.blit(Toast.TEXTURE, 0, 0, 0, 0, this.width(), this.height());
        *///?}
        this.drawIcon(graphics, font);

        if (this.titleLines.size() == 1 && this.messageLines.size() == 1) {
            DrawContextHelper.drawText(graphics, font, this.titleLines.get(0), TEXT_X, 7, TITLE_COLOR, false);
            DrawContextHelper.drawText(graphics, font, this.messageLines.get(0), TEXT_X, 18, MESSAGE_COLOR, false);
        } else if (this.displayTimeMs < TITLE_TIME_MS || this.messageLines.isEmpty()) {
            long fadeTime = this.messageLines.isEmpty() ? FADE_TIME_MS : TITLE_TIME_MS - this.displayTimeMs;
            this.drawPage(graphics, font, this.titleLines, 0, fade(TITLE_COLOR, fadeTime));
        } else {
            long messageTime = Math.min(this.displayTimeMs, this.durationMs - 1) - TITLE_TIME_MS;
            int page = (int) (messageTime / PAGE_TIME_MS);
            this.drawPage(graphics, font, this.messageLines, page, fade(MESSAGE_COLOR, messageTime % PAGE_TIME_MS));
        }
    }

    private void drawIcon(GuiGraphicsExtractor graphics, Font font) {
        WaypointIcon waypoint = this.waypointIcon;
        if (waypoint == null) {
            DrawContextHelper.drawItem(graphics, this.compass, ICON_X, ICON_Y);
        } else if (waypoint.icon().kind() != WaypointIconRenderer.Kind.INITIALS) {
            WaypointIconRenderer.drawForWaypoint(graphics, waypoint.icon(), ICON_X, ICON_Y, ICON_SIZE, waypoint.rgb());
        } else {
            // The badge keeps its list-row size inside vanilla's 16-pixel icon slot; wider initials shrink to fit.
            int width = Math.max(font.width(waypoint.initials()) + 2, font.lineHeight);
            float scale = Math.min(1.0F, (float) ICON_SIZE / width);
            DrawContextHelper.push(graphics);
            DrawContextHelper.translate(graphics, ICON_X + (ICON_SIZE - Math.round(width * scale)) / 2,
                    ICON_Y + (ICON_SIZE - Math.round(font.lineHeight * scale)) / 2);
            DrawContextHelper.scale(graphics, scale, scale);
            WaypointRowRenderer.initials(graphics, font, waypoint.initials(), 0, 0,
                    0xFF000000 | waypoint.rgb(), getSafeTextColor(waypoint.rgb()));
            DrawContextHelper.pop(graphics);
        }
    }

    private void drawPage(GuiGraphicsExtractor graphics, Font font, List<FormattedCharSequence> lines,
                          int page, int color) {
        int start = page * LINES_PER_PAGE;
        int end = Math.min(start + LINES_PER_PAGE, lines.size());
        int y = (this.height() - (end - start) * font.lineHeight) / 2;
        for (int index = start; index < end; index++) {
            DrawContextHelper.drawText(graphics, font, lines.get(index), TEXT_X, y, color, false);
            y += font.lineHeight;
        }
    }

    private static int fade(int color, long fadeTime) {
        // Legacy fonts interpret alpha below 4 as opaque.
        int alpha = (int) Math.min(255, 4 + fadeTime * 251 / FADE_TIME_MS);
        return (alpha << 24) | (color & 0xFFFFFF);
    }
}
