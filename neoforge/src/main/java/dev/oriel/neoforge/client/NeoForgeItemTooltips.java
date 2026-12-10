package dev.oriel.neoforge.client;

//? if >=26.4 {
/*import com.mojang.datafixers.util.Either;
import dev.oriel.mod.internal.client.render.mixin.DeferredTooltipAccessor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

final class NeoForgeItemTooltips {
    private static final int ITEM_TOOLTIP_WIDTH = 170; // Vanilla Tooltip's width for split_lines.

    private NeoForgeItemTooltips() {}

    static void set(GuiGraphicsExtractor gui, Font fallbackFont, List<Component> lines, ItemStack stack, int x, int y) {
        // Follow ClientHooks' element order and dispatch before converting text or resolving component factories.
        var elements = new ArrayList<Either<FormattedText, TooltipComponent>>(lines.size() + 1);
        for (Component line : lines) elements.add(Either.left(line));
        stack.getTooltipImage().ifPresent(image -> elements.add(elements.isEmpty() ? 0 : 1, Either.right(image)));
        var event = new RenderTooltipEvent.GatherComponents(stack, gui.guiWidth(), gui.guiHeight(), elements, -1);
        NeoForge.EVENT_BUS.post(event);
        var deferred = (DeferredTooltipAccessor) gui;
        if (event.isCanceled() || event.getTooltipElements().isEmpty() || deferred.oriel$getDeferredTooltip() != null) return;

        Font font = ClientHooks.getTooltipFont(stack, fallbackFont);
        boolean splitLines = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).splitLines();
        int width = event.getMaxWidth() > 0 ? event.getMaxWidth() : Integer.MAX_VALUE;
        if (splitLines) {
            int available = Math.max(x - 20, gui.guiWidth() - x - 16); // Mouse offsets and margins used by NeoForge.
            width = Math.max(1, Math.min(width, Math.min(ITEM_TOOLTIP_WIDTH, available)));
        }
        var components = new ArrayList<ClientTooltipComponent>();
        int titleLines = 0;
        for (var element : event.getTooltipElements()) {
            FormattedText text = element.left().orElse(null);
            if (text == null) {
                components.add(ClientTooltipComponent.create(element.right().orElseThrow()));
                continue;
            }
            boolean wrap = splitLines || (width != Integer.MAX_VALUE && font.width(text) > width);
            if (wrap && !text.getString(1).isEmpty()) {
                for (var line : font.split(text, width)) components.add(ClientTooltipComponent.create(line));
            } else {
                components.add(ClientTooltipComponent.create(Language.getInstance().getVisualOrder(text)));
            }
            if (titleLines == 0) titleLines = components.size();
        }
        if (components.isEmpty()) return;

        // The public gathered overloads cannot queue pre-built components with a title gap and item context.
        int linesBeforeExtraSpace = titleLines;
        var style = stack.get(DataComponents.TOOLTIP_STYLE);
        deferred.oriel$setDeferredTooltip(() -> gui.tooltip(font, components, x, y, DefaultTooltipPositioner.INSTANCE,
                style, linesBeforeExtraSpace, stack));
    }
}
*///?}
