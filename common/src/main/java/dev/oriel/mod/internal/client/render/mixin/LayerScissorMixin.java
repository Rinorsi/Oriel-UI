package dev.oriel.mod.internal.client.render.mixin;

//? if >=26.3 {
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
//?} else {
/*import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
*///?}
import dev.oriel.mod.internal.client.render.Layers;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
//? if <26.4 {
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//?} else {
//import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

@Mixin(value = GuiRenderer.class, priority = 1100)
abstract class LayerScissorMixin {
    @Shadow @Final private Projection guiProjection;
    @Shadow @Final private ProjectionMatrixBuffer guiProjectionMatrixBuffer;

    //? if >=26.3 {
    @ModifyArg(method = "draw", index = 0, at = @At(value = "INVOKE", target =
            "Lcom/mojang/blaze3d/systems/RenderSystem;setProjectionMatrix(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/ProjectionType;)V"))
    //?} else {
    /*@ModifyArg(method = "draw", index = 0, at = @At(value = "INVOKE", target =
            "Lcom/mojang/blaze3d/systems/RenderSystem;setProjectionMatrix(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/ProjectionType;)V"))
    *///?}
    private GpuBufferSlice oriel$useLayerProjection(GpuBufferSlice projection) {
        if (!Layers.isDrawingLayer((GuiRenderer) (Object) this)) return projection;
        return guiProjectionMatrixBuffer.getBuffer(guiProjection);
    }

    //? if <26.4 {
    @Inject(method = "enableScissor", at = @At("HEAD"), cancellable = true, order = 950)
    private void oriel$applyLayerScissor(ScreenRectangle clip, RenderPass pass, CallbackInfo callback) {
        var scissor = Layers.scissorFor((GuiRenderer) (Object) this, clip);
        if (scissor == null) return;
        pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
        callback.cancel();
    }
    //?} else {
    /*@Inject(method = "tryEnableScissor", at = @At("HEAD"), cancellable = true, order = 950)
    private void oriel$applyLayerScissor(ScreenRectangle clip, RenderPass pass, CallbackInfoReturnable<Boolean> callback) {
        var scissor = Layers.scissorFor((GuiRenderer) (Object) this, clip);
        if (scissor == null) return;
        boolean visible = scissor.width() > 0 && scissor.height() > 0;
        if (visible) pass.enableScissor(scissor.x(), scissor.y(), scissor.width(), scissor.height());
        callback.setReturnValue(visible);
    }
    *///?}
}
