package dev.oriel.mod.internal.client.render;


import com.mojang.blaze3d.vertex.VertexConsumer;
//? if <26.4 {
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//?} else {
/*import net.minecraft.client.gui.GuiPipeline;
*///?}
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * Arbitrary quads with per-vertex colours, for geometry vanilla has no call for: rounded corners, gradients,
 * borders, shadows. The GUI renderer batches them with vanilla elements.
 *
 * @param xy     4 vertices per quad, already in vanilla's winding (GUI pipelines cull back faces)
 * @param colors one ARGB colour per vertex
 * @param bounds the transformed bounding box clipped to the scissor; never null (null elements are dropped)
 */
//? if <26.4 {
public record QuadsRenderState(RenderPipeline pipeline, TextureSetup textureSetup, Matrix3x2fc pose, float[] xy, int[] colors,
//?} else {
/*public record QuadsRenderState(GuiPipeline pipeline, TextureSetup textureSetup, Matrix3x2fc pose, float[] xy, int[] colors,
*///?}
                        @Nullable ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer consumer) {
        for (int i = 0, n = colors.length; i < n; i++) consumer.addVertexWith2DPose(pose, xy[i * 2], xy[i * 2 + 1]).setColor(colors[i]);
    }
}
