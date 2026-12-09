package dev.oriel.fabric.client;

import dev.oriel.mod.internal.Constants;
import dev.oriel.mod.internal.client.DevAutopilot;
import dev.oriel.mod.internal.client.DevFlags;
import dev.oriel.mod.internal.client.DevPointer;
import dev.oriel.mod.internal.client.TourCursor;
import dev.oriel.mod.internal.client.OrielClient;
import dev.oriel.mod.internal.client.OrielClientCommands;
import dev.oriel.mod.client.OrielHud;
import dev.oriel.mod.client.OrielScreens;
import dev.oriel.mod.internal.net.OrielNetwork;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
//? if <26.4 {
import net.minecraft.client.gui.screens.MenuScreens;
//?} else {
/*
*///?}
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.packs.PackType;
//? if <26.4 {
import net.minecraft.world.inventory.AbstractContainerMenu;
//?} else {
/*
*///?}
import dev.oriel.mod.internal.client.render.GuiSceneRenderer;
import dev.oriel.mod.internal.client.render.LayerRenderer;
import dev.oriel.mod.internal.client.render.Layers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/** Fabric client entrypoint (fabric.mod.json "client"): registration only; the logic lives in common. */
public final class OrielFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        OrielClient.init(payload -> ClientPlayNetworking.canSend(payload.type()), ClientPlayNetworking::send);
        for (OrielNetwork.Clientbound<?> c : OrielNetwork.CLIENTBOUND) register(c);
        //? if >=26.2 {
        PictureInPictureRendererRegistry.register(context -> new GuiSceneRenderer());
        PictureInPictureRendererRegistry.register(context -> new LayerRenderer());
        Layers.renderers(state -> new GuiRenderer(state, Minecraft.getInstance().gameRenderer.featureRenderDispatcher(),
                List.of(new GuiSceneRenderer(), new LayerRenderer())));
        //?} else {
        /*PictureInPictureRendererRegistry.register(context -> new GuiSceneRenderer(context.bufferSource()));
        PictureInPictureRendererRegistry.register(context -> new LayerRenderer(context.bufferSource()));
        Layers.renderers(state -> {
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            var features = Minecraft.getInstance().gameRenderer.getFeatureRenderDispatcher();
            return new GuiRenderer(state, buffers, features.getSubmitNodeStorage(), features,
                    List.of(new GuiSceneRenderer(buffers), new LayerRenderer(buffers)));
        });
        *///?}
        //? if <26.4 {
        HudElementRegistry.attachElementAfter(VanillaHudElements.TITLE_AND_SUBTITLE, Constants.id("hud"), OrielHud::extract);
        //?} else {
        /*HudElementRegistry.attachElementAfter(VanillaHudElements.TITLE_AND_SUBTITLE, Constants.id("hud"), g -> OrielHud.extract(g, Minecraft.getInstance().getDeltaTracker()));
        *///?}
        // Interactive HUD overlays: drawn above every screen and given its pointer input first (per-screen events).
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            //? if <26.4 {
            ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, a) -> OrielHud.extractAboveScreen(g, a));
            //?} else {
            /*ScreenEvents.afterExtract(screen).register((s, g) -> OrielHud.extractAboveScreen(g, g.partialTicks()));
            *///?}
            // The dev tour's cursor, over everything: after the screen's tooltips and the overlays above it.
            //? if <26.4 {
            if (DevFlags.TOUR) ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, a) -> TourCursor.extractAboveScreen(g));
            //?} else {
            /*if (DevFlags.TOUR) ScreenEvents.afterExtract(screen).register((s, g) -> TourCursor.extractAboveScreen(g));
            *///?}
            ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !OrielHud.mouseClicked(e));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> !OrielHud.mouseReleased(e));
            ScreenMouseEvents.allowMouseDrag(screen).register((s, e, dx, dy) -> !OrielHud.mouseDragged(e));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, dx, dy) -> !OrielHud.mouseScrolled(x, y, dx, dy));
        });
        // After every mod's client entrypoint has had the chance to call OrielScreens.registerContainer.
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            //? if <26.4 {
            for (OrielScreens.ContainerBinding<?> b : OrielScreens.takeContainers()) registerMenuScreen(b);
            //?} else {
            /*OrielScreens.takeContainers();
            *///?}
        });
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Constants.id("documents"),
                (ResourceManagerReloadListener) resources -> OrielClient.onResourceReload());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(OrielClientCommands.create()));
        net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(dev.oriel.mod.internal.client.OrielKeys.HOME);
        ClientTickEvents.END_CLIENT_TICK.register(client -> OrielClient.tick());
        if (DevFlags.AUTOPILOT) {
            ClientTickEvents.END_CLIENT_TICK.register(DevAutopilot::tick);
            ScreenEvents.BEFORE_INIT.register((client, screen, width, height) -> {
                DevPointer.beforeScreenChange();
                ScreenEvents.remove(screen).register(s -> DevPointer.beforeScreenChange());
            });
        }
        //? if <26.4 {
        if (DevFlags.TOUR) HudElementRegistry.addLast(Constants.id("tour_cursor"), TourCursor::extractHud);
        //?} else {
        /*if (DevFlags.TOUR) HudElementRegistry.addLast(Constants.id("tour_cursor"), g -> TourCursor.extractHud(g, Minecraft.getInstance().getDeltaTracker()));
        *///?}
    }

    private static <T extends CustomPacketPayload> void register(OrielNetwork.Clientbound<T> c) {
        if (Boolean.getBoolean("oriel.probeMissing") && !System.getProperty("oriel.probeRole", "").isEmpty()) return;
        ClientPlayNetworking.registerGlobalReceiver(c.type(), (payload, context) -> context.client().execute(() -> OrielClient.handle(payload)));
    }

    //? if <26.4 {
    private static <M extends AbstractContainerMenu> void registerMenuScreen(OrielScreens.ContainerBinding<M> b) {
        MenuScreens.register(b.type().get(), b::create);
    }
    //?} else {
    /*
    *///?}
}
