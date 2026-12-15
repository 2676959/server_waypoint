package _959.server_waypoint.common.client.gui.widgets;

import net.minecraft.client.gui.components.AbstractWidget;

/** Visibility is independent of whether the widget currently accepts input. */
public final class WidgetVisibility {
    private WidgetVisibility() {
    }

    public static boolean isVisible(AbstractWidget widget) {
        //? if >=26.4 {
        /*return widget.isVisible();
        *///?} else {
        return widget.visible;
        //?}
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        //? if >=26.4 {
        /*widget.setVisible(visible);
        *///?} else {
        widget.visible = visible;
        //?}
    }

    public static void setVisibleAndActive(AbstractWidget widget, boolean visible) {
        widget.active = visible;
        setVisible(widget, visible);
    }
}
