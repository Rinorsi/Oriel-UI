package dev.oriel.mod.internal.client.render.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface DeferredTooltipAccessor {
    @Accessor("deferredTooltip")
    Runnable oriel$getDeferredTooltip();

    @Accessor("deferredTooltip")
    void oriel$setDeferredTooltip(Runnable tooltip);
}
