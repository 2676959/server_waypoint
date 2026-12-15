//~ gui_graphics_26
package _959.server_waypoint.common.client.gui.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;

/** A non-widget renderer that also accepts the pointer chosen by its parent layout. */
@FunctionalInterface
public interface GuiRenderable extends Renderable {
    //? if >=26.4 {
    /*void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks);

    @Override
    default void extractRenderState(GuiGraphicsExtractor context) {
        extractRenderState(context, context.mouseX(), context.mouseY(), context.partialTicks());
    }
    *///?}
}
