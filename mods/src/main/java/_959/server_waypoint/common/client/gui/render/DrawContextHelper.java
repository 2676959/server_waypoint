//~ resource_location_import
//~ gui_render_state_26
//~ gui_graphics_26
package _959.server_waypoint.common.client.gui.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
//? if >= 26.4 {
/*import net.minecraft.client.gui.GuiPipeline;
*///?} elif >= 26.3 {
/*import com.mojang.renderpearl.api.pipeline.RenderPipeline;
*///?} elif >= 1.21.6 {
import com.mojang.blaze3d.pipeline.RenderPipeline;
//?}
//? if >= 1.21.6 {
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
//? if < 26.4
import net.minecraft.client.renderer.RenderPipelines;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
//?}
//? if <= 1.21
/*import com.mojang.blaze3d.systems.RenderSystem;*/
//? if < 26.2
import net.minecraft.client.renderer.MultiBufferSource;
//? if < 1.21.6
/*import net.minecraft.client.renderer.RenderType;*/
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public final class DrawContextHelper {
    /**
     * A mouse coordinate outside any screen. Pass it as both coordinates to draw widgets with no
     * hover state or tooltip, as under a dialog.
     */
    public static final int NO_MOUSE = -10_000;
    private static final Matrix4f IDENTITY_MATRIX = new Matrix4f();

    /** Keep vanilla's visibility and hover pass, including when a popup covers this control. */
    public static void render(Renderable part, GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        //? if >=26.4 {
        /*if (part instanceof GuiRenderable layout) {
            layout.extractRenderState(context, mouseX, mouseY, deltaTicks);
        } else if (mouseX == NO_MOUSE || mouseY == NO_MOUSE) {
            context.extractWithoutMouse(() -> part.extractRenderState(context));
        } else {
            part.extractRenderState(context);
        }
        *///?} else {
        part.
        //$ render_method_swap
        extractRenderState
                (context, mouseX, mouseY, deltaTicks);
        //?}
    }

    public static void texture(GuiGraphicsExtractor context,
    //$ resource_location_type_swap
    Identifier
    texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        //? if >= 1.21.6 {
        context.blit(/*? if >=26.4 {*//* GuiPipeline.TEXTURED *//*?} else {*/ RenderPipelines.GUI_TEXTURED /*?}*/,
                texture, x, y, u, v, width, height, textureWidth, textureHeight);
        //?} elif > 1.21 {
        /*context.blit(RenderType::guiTextured, texture, x, y, u, v, width, height, textureWidth, textureHeight);
        *///?} else {
        /*context.blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
        *///?}
    }

    /** Draws {@code texture} with every pixel multiplied by the ARGB {@code color}, such as a theme color. */
    public static void texture(GuiGraphicsExtractor context,
    //$ resource_location_type_swap
    Identifier
    texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight, int color) {
        texture(context, texture, x, y, u, v, width, height, width, height, textureWidth, textureHeight, color);
    }

    /** Draws a tinted source region scaled to the supplied destination dimensions. */
    public static void texture(GuiGraphicsExtractor context,
    //$ resource_location_type_swap
    Identifier
    texture, int x, int y, float u, float v, int width, int height,
    int sourceWidth, int sourceHeight, int textureWidth, int textureHeight, int color) {
        //? if >= 1.21.6 {
        context.blit(/*? if >=26.4 {*//* GuiPipeline.TEXTURED *//*?} else {*/ RenderPipelines.GUI_TEXTURED /*?}*/,
                texture, x, y, u, v, width, height, sourceWidth, sourceHeight, textureWidth, textureHeight, color);
        //?} elif > 1.21 {
        /*context.blit(RenderType::guiTextured, texture, x, y, u, v, width, height, sourceWidth, sourceHeight, textureWidth, textureHeight, color);
        *///?} else {
        /*context.flush();
        float[] previous = RenderSystem.getShaderColor().clone();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F, ((color >>> 24) & 0xFF) / 255.0F);
        try {
            context.blit(texture, x, y, width, height, u, v, sourceWidth, sourceHeight, textureWidth, textureHeight);
            context.flush();
        } finally {
            RenderSystem.setShaderColor(previous[0], previous[1], previous[2], previous[3]);
            RenderSystem.disableBlend();
        }
        *///?}
    }

    public static void drawItem(GuiGraphicsExtractor context, ItemStack itemStack, int x, int y) {
        //? if >= 26 {
        context.fakeItem(itemStack, x, y);
        //?} else {
        /*context.renderFakeItem(itemStack, x, y);
        *///?}
    }

    public static void drawText(GuiGraphicsExtractor context, Font font, String text, int x, int y, int color) {
        drawText(context, font, text, x, y, color, true);
    }

    public static void drawText(GuiGraphicsExtractor context, Font font, String text, int x, int y, int color, boolean shadow) {
        shadow = shadow && WidgetThemeManager.getBoolean(WidgetThemeVariable.TEXT_SHADOW);
        //? if >= 26 {
        context.text(font, text, x, y, color, shadow);
        //?} else {
        /*context.drawString(font, text, x, y, color, shadow);
        *///?}
    }

    public static void drawText(GuiGraphicsExtractor context, Font font, Component text, int x, int y, int color) {
        drawText(context, font, text, x, y, color, true);
    }

    public static void drawText(GuiGraphicsExtractor context, Font font, Component text, int x, int y, int color, boolean shadow) {
        shadow = shadow && WidgetThemeManager.getBoolean(WidgetThemeVariable.TEXT_SHADOW);
        //? if >= 26 {
        context.text(font, text, x, y, color, shadow);
        //?} else {
        /*context.drawString(font, text, x, y, color, shadow);
        *///?}
    }

    public static void drawText(GuiGraphicsExtractor context, Font font, FormattedCharSequence text, int x, int y, int color) {
        drawText(context, font, text, x, y, color, true);
    }

    public static void drawText(GuiGraphicsExtractor context, Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        shadow = shadow && WidgetThemeManager.getBoolean(WidgetThemeVariable.TEXT_SHADOW);
        //? if >= 26 {
        context.text(font, text, x, y, color, shadow);
        //?} else {
        /*context.drawString(font, text, x, y, color, shadow);
        *///?}
    }

    /** Draws text at a screen-space anchor with a smaller or larger font scale. */
    public static void drawScaledText(GuiGraphicsExtractor context, Font font, Component text,
                                      int x, int y, int color, float textScale) {
        push(context);
        translate(context, x, y);
        scale(context, textScale, textScale);
        drawText(context, font, text, 0, 0, color, true);
        pop(context);
    }

    public static void push(GuiGraphicsExtractor context) {
        //? if >= 1.21.6 {
        context.pose().pushMatrix();
        //?} else {
        /*context.pose().pushPose();
        *///?}
    }

    public static void pop(GuiGraphicsExtractor context) {
        //? if >= 1.21.6 {
        context.pose().popMatrix();
        //?} else {
        /*context.pose().popPose();
        *///?}
    }

    public static void translate(GuiGraphicsExtractor context, float x, float y) {
        //? if >= 1.21.6 {
        context.pose().translate(x, y);
        //?} else {
        /*context.pose().translate(x, y, 0.0F);
        *///?}
    }

    public static void scale(GuiGraphicsExtractor context, float x, float y) {
        //? if >= 1.21.6 {
        context.pose().scale(x, y);
        //?} else {
        /*context.pose().scale(x, y, 1.0F);
        *///?}
    }

    public static void nextLayer(GuiGraphicsExtractor context) {
        //? if >= 1.21.6 {
        context.nextStratum();
        //?} else {
        /*context.pose().translate(0.0F, 0.0F, 1.0F);
        *///?}
    }

    public static void previousLayer(GuiGraphicsExtractor context) {
        //? if < 1.21.6 {
        /*context.pose().translate(0.0F, 0.0F, -1.0F);
        *///?}
    }

    /**
     * Moves later drawing above GUI items drawn earlier, such as a badge over an item icon. Newer
     * versions start a new render stratum. Older versions translate past the depth of GUI item
     * models, as vanilla does for item stack counts. Pair each call with
     * {@link #previousItemOverlayLayer}.
     */
    public static void nextItemOverlayLayer(GuiGraphicsExtractor context) {
        //? if >= 1.21.6 {
        context.nextStratum();
        //?} else {
        /*context.pose().translate(0.0F, 0.0F, 200.0F);
        *///?}
    }

    public static void previousItemOverlayLayer(GuiGraphicsExtractor context) {
        //? if < 1.21.6 {
        /*context.pose().translate(0.0F, 0.0F, -200.0F);
        *///?}
    }

    /**
     * Moves the tooltip above everything drawn earlier in the frame. Newer versions start a new render
     * stratum; older versions translate to vanilla's tooltip depth, above GUI item models and the item
     * overlay layer. Pair each call with {@link #previousTooltipLayer}.
     */
    public static void nextTooltipLayer(GuiGraphicsExtractor context) {
        //? if >= 1.21.6 {
        context.nextStratum();
        //?} else {
        /*context.pose().translate(0.0F, 0.0F, 400.0F);
        *///?}
    }

    public static void previousTooltipLayer(GuiGraphicsExtractor context) {
        //? if < 1.21.6 {
        /*context.pose().translate(0.0F, 0.0F, -400.0F);
        *///?}
    }

    public static void renderOutline(GuiGraphicsExtractor context, int x, int y, int width, int height, int color) {
        //? if = 1.21.9 {
        /*renderOutlineWithFill(context, x, y, width, height, color);
        *///?} else {
        //? if >= 26 {
        context.outline(x, y, width, height, color);
        //?} else {
        /*context.renderOutline(x, y, width, height, color);
        *///?}
        //?}
    }

    /** Draws a popup row whose top border is supplied by the preceding control or row. */
    public static void renderOutlineWithoutTop(GuiGraphicsExtractor context, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + 1, y + height - 1, color);
        context.fill(x + width - 1, y, x + width, y + height - 1, color);
        context.fill(x, y + height - 1, x + width, y + height, color);
    }

    /** Draws a popup row whose bottom border is supplied by the following control or row. */
    public static void renderOutlineWithoutBottom(GuiGraphicsExtractor context, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + width, y + 1, color);
        context.fill(x, y + 1, x + 1, y + height, color);
        context.fill(x + width - 1, y + 1, x + width, y + height, color);
    }

    private static void renderOutlineWithFill(GuiGraphicsExtractor context, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + width, y + 1, color);
        context.fill(x, y + height - 1, x + width, y + height, color);
        context.fill(x, y + 1, x + 1, y + height - 1, color);
        context.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public static Matrix4f currentMatrix(GuiGraphicsExtractor context) {
        //? if >= 1.21.6 {
        return IDENTITY_MATRIX;
        //?} else {
        /*return context.pose().last().pose();
        *///?}
    }

    @SuppressWarnings("deprecation")
    public static void withVertexConsumers(GuiGraphicsExtractor context,
            //? if < 26.2 {
            Consumer<MultiBufferSource> consumer
            //?} else {
            /*Consumer<?> consumer
            *///?}
    ) {
        //? if >= 26.2 {
        /*throw new UnsupportedOperationException("Vertex consumers are not available during GUI extraction on Minecraft 26.2");
        *///?} elif >= 1.21.6 {
        MultiBufferSource.BufferSource immediate = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        consumer.accept(immediate);
        immediate.endBatch();
        //?} elif > 1.21 {
        /*context.drawSpecial(consumer);
        *///?} else {
        /*context.drawManaged(() -> consumer.accept(context.bufferSource()));
        *///?}
    }

    public static void drawHorizontalGradient(GuiGraphicsExtractor context, float left, float top, float right, float bottom, int leftColor, int rightColor) {
        drawColorGradient(context, left, top, right, bottom, leftColor, leftColor, rightColor, rightColor);
    }

    public static void drawColorGradient(
            GuiGraphicsExtractor context,
            float left,
            float top,
            float right,
            float bottom,
            int topLeftColor,
            int bottomLeftColor,
            int bottomRightColor,
            int topRightColor
    ) {
        //!TODO should not use linear interpolation
        //? if >= 1.21.6 {
        var pipeline = /*? if >=26.4 {*//* GuiPipeline.DEFAULT *//*?} else {*/ RenderPipelines.GUI /*?}*/;
        //? if forge && < 26.1 {
        /*context.getRenderState().submitGuiElement(new ColoredQuadRenderState(
                pipeline,
                TextureSetup.noTexture(),
                new Matrix3x2f(context.pose()),
                left, top,
                left, bottom,
                right, bottom,
                right, top,
                topLeftColor, bottomLeftColor, bottomRightColor, topRightColor,
                context.getScissorStack().peek()));
        *///?} elif neoforge {
        /*context.submitGuiElementRenderState(new ColoredQuadRenderState(
                pipeline,
                TextureSetup.noTexture(),
                new Matrix3x2f(context.pose()),
                left, top,
                left, bottom,
                right, bottom,
                right, top,
                topLeftColor, bottomLeftColor, bottomRightColor, topRightColor,
                context.peekScissorStack()
        ));
        *///?} else {
        ColoredQuadRenderState renderState = new ColoredQuadRenderState(
                pipeline,
                TextureSetup.noTexture(),
                new Matrix3x2f(context.pose()),
                left, top,
                left, bottom,
                right, bottom,
                right, top,
                topLeftColor, bottomLeftColor, bottomRightColor, topRightColor,
                //? if forge && >= 26.1 {
                /*null
                *///?} else {
                context.scissorStack.peek()
                //?}
        );
        //? if >= 26.1 {
        //? if forge {
        /*context.getRenderState().addGuiElement(renderState);
        *///?} else {
        context.guiRenderState.addGuiElement(renderState);
        //?}
        //?} else {
        /*context.guiRenderState.submitGuiElement(renderState);
        *///?}
        //?}
        //?} else {
        /*withVertexConsumers(context, vertexConsumerProvider -> {
            VertexConsumer vertexConsumer = vertexConsumerProvider.getBuffer(RenderType.gui());
            Matrix4f matrix = currentMatrix(context);
            addColoredVertex(vertexConsumer, matrix, left, top, 0, topLeftColor);
            addColoredVertex(vertexConsumer, matrix, left, bottom, 0, bottomLeftColor);
            addColoredVertex(vertexConsumer, matrix, right, bottom, 0, bottomRightColor);
            addColoredVertex(vertexConsumer, matrix, right, top, 0, topRightColor);
        });
        *///?}
    }

    private static void addColoredVertex(VertexConsumer vertexConsumer, Matrix4f matrix, float x, float y, float z, int color) {
        //? if > 1.20.6 {
        vertexConsumer.addVertex(matrix, x, y, z).setColor(color);
        //?} else {
        /*vertexConsumer.vertex(matrix, x, y, z).color(color).endVertex();
        *///?}
    }

    //? if >= 1.21.6 {
    private record ColoredQuadRenderState(
            /*? if >=26.4 {*//* GuiPipeline *//*?} else {*/ RenderPipeline /*?}*/ pipeline,
            TextureSetup textureSetup,
            Matrix3x2f pose,
            float x0,
            float y0,
            float x1,
            float y1,
            float x2,
            float y2,
            float x3,
            float y3,
            int color0,
            int color1,
            int color2,
            int color3,
            @Nullable ScreenRectangle scissorArea
    ) implements GuiElementRenderState {
        @Override
        //? if >= 1.21.9 {
        public void buildVertices(VertexConsumer vertexConsumer) {
            vertexConsumer.addVertexWith2DPose(this.pose, this.x0, this.y0).setColor(this.color0);
            vertexConsumer.addVertexWith2DPose(this.pose, this.x1, this.y1).setColor(this.color1);
            vertexConsumer.addVertexWith2DPose(this.pose, this.x2, this.y2).setColor(this.color2);
            vertexConsumer.addVertexWith2DPose(this.pose, this.x3, this.y3).setColor(this.color3);
        }
        //?} else {
        /*public void buildVertices(VertexConsumer vertexConsumer, float depth) {
            vertexConsumer.addVertexWith2DPose(this.pose, this.x0, this.y0, depth).setColor(this.color0);
            vertexConsumer.addVertexWith2DPose(this.pose, this.x1, this.y1, depth).setColor(this.color1);
            vertexConsumer.addVertexWith2DPose(this.pose, this.x2, this.y2, depth).setColor(this.color2);
            vertexConsumer.addVertexWith2DPose(this.pose, this.x3, this.y3, depth).setColor(this.color3);
        }
        *///?}

        @Override
        public @Nullable ScreenRectangle bounds() {
            float minX = Math.min(Math.min(this.x0, this.x1), Math.min(this.x2, this.x3));
            float minY = Math.min(Math.min(this.y0, this.y1), Math.min(this.y2, this.y3));
            float maxX = Math.max(Math.max(this.x0, this.x1), Math.max(this.x2, this.x3));
            float maxY = Math.max(Math.max(this.y0, this.y1), Math.max(this.y2, this.y3));
            ScreenRectangle bounds = new ScreenRectangle((int) minX, (int) minY, (int) Math.ceil(maxX - minX), (int) Math.ceil(maxY - minY)).transformMaxBounds(this.pose);
            return this.scissorArea == null ? bounds : this.scissorArea.intersection(bounds);
        }
    }
    //?}
}
