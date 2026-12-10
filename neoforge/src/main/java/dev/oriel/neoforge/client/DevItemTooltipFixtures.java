package dev.oriel.neoforge.client;

//? if >=26.4 {
/*import com.mojang.datafixers.util.Either;
import dev.oriel.mod.internal.client.DevAutopilot;
import dev.oriel.mod.internal.client.replaced.ItemTooltips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientBundleTooltip;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;

final class DevItemTooltipFixtures {
    private DevItemTooltipFixtures() {}

    static void run() {
        var mc = Minecraft.getInstance();
        var item = new ItemStack(Items.STONE);
        item.set(DataComponents.CUSTOM_NAME, Component.literal("A long title ".repeat(15)));
        var extra = Component.literal("Oriel extra");
        List<Component> extras = List.of(Component.literal("first line\nsecond line"), extra);
        var raw = new ArrayList<>(Screen.getTooltipFromItem(mc, item));
        raw.addAll(extras);
        var wrapped = ItemTooltips.layout(mc, raw, item);
        var gathered = new ArrayList<RenderTooltipEvent.GatherComponents>();
        var rendered = new ArrayList<RenderTooltipEvent.Pre>();
        Consumer<RenderTooltipEvent.GatherComponents> gather = event -> {
            if (event.getItemStack() != item) return;
            gathered.add(event);
            if (gathered.size() == 1) {
                if (event.getTooltipElements().remove(Either.left(extra))) {
                    event.getTooltipElements().add(Either.right(new BundleTooltip(BundleContents.EMPTY)));
                }
            } else if (gathered.size() == 3) {
                event.setCanceled(true);
            }
        };
        Consumer<RenderTooltipEvent.Pre> pre = event -> {
            if (event.getItemStack() == item) rendered.add(event);
        };
        NeoForge.EVENT_BUS.addListener(gather);
        NeoForge.EVENT_BUS.addListener(pre);
        try {
            extract(mc, item, extras);
            DevAutopilot.checkItemTooltip(gathered.size() == 1 && rendered.size() == 1
                            && rendered.getFirst().getComponents().stream().anyMatch(ClientBundleTooltip.class::isInstance),
                    "NeoForge GatherComponents received the raw tooltip and replaced an extra line with a component",
                    "NeoForge GatherComponents did not modify the rendered tooltip");
            DevAutopilot.checkItemTooltip(rendered.size() == 1
                            && rendered.getFirst().getComponents().size() == wrapped.lines().size()
                            && rendered.getFirst().getComponents().getFirst().getWidth(mc.font) == mc.font.width(wrapped.lines().getFirst()),
                    "NeoForge deferred tooltip wraps the title and preserves the body newline after GatherComponents",
                    "NeoForge deferred tooltip did not preserve the wrapped layout");

            item.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, false, new LinkedHashSet<>()));
            rendered.clear();
            extract(mc, item, extras);
            DevAutopilot.checkItemTooltip(rendered.size() == 1 && rendered.getFirst().getComponents().size() == raw.size()
                            && rendered.getFirst().getComponents().getFirst().getWidth(mc.font) == mc.font.width(raw.getFirst()),
                    "NeoForge deferred tooltip respects split_lines=false after GatherComponents",
                    "NeoForge deferred tooltip wrapped an item with split_lines=false");

            rendered.clear();
            extract(mc, item, extras);
            DevAutopilot.checkItemTooltip(gathered.size() == 3 && rendered.isEmpty(),
                    "NeoForge GatherComponents cancellation suppressed the tooltip and Pre event",
                    "NeoForge GatherComponents cancellation was not honored");
        } finally {
            NeoForge.EVENT_BUS.unregister(gather);
            NeoForge.EVENT_BUS.unregister(pre);
        }
    }

    private static void extract(Minecraft mc, ItemStack item, List<Component> extras) {
        var gui = new GuiGraphicsExtractor(mc, new GuiRenderState(), 32, 32);
        ItemTooltips.show(gui, item, extras, 32, 32);
        gui.extractDeferredElements();
    }
}
*///?}
