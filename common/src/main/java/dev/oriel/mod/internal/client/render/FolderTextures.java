package dev.oriel.mod.internal.client.render;


import com.mojang.blaze3d.platform.NativeImage;
import dev.oriel.mod.internal.Constants;
import dev.oriel.mod.internal.client.OrielResources;
//? if <26.4
import net.minecraft.client.Minecraft;
//? if <26.4 {
import net.minecraft.client.renderer.texture.DynamicTexture;
//?} else {
/*
*///?}
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Images from folder namespaces ({@code OrielPages}), which the texture manager can't load itself: each is read
 * from its file and registered under its own id as a {@code DynamicTexture} the first time a page draws it, and
 * dropped when files change or resources reload. Render thread only.
 */
public final class FolderTextures {
    /** Whether each id read: a missing or unreadable file is remembered too, so it isn't read every frame. */
    private static final Map<Identifier, Boolean> LOADED = new HashMap<>();

    private FolderTextures() {}

    /** Registers the texture for {@code id} if needed; false when its file is missing or isn't a PNG. */
    public static boolean ensure(Identifier id) {
        return LOADED.computeIfAbsent(id, FolderTextures::load);
    }

    private static boolean load(Identifier id) {
        byte[] bytes = OrielResources.loadFolderBytes(id);
        if (bytes == null) return false;
        try {
            //? if <26.4 {
            NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
            DynamicTexture texture = new DynamicTexture(() -> "Oriel " + id, image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
            //?} else {
            /*try (NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes))) {
                DocumentTexture.register(id, image);
            }
            *///?}
            return true;
        } catch (IOException e) {
            Constants.LOG.warn("Oriel: {} is not a PNG image: {}", id, e.toString());
            return false;
        }
    }

    /** Files changed or resources reloaded: every folder image is read again when next drawn. */
    public static void clear() {
        //? if <26.4 {
        var textures = Minecraft.getInstance().getTextureManager();
        for (var e : LOADED.entrySet()) if (e.getValue()) textures.release(e.getKey());
        //?} else {
        /*for (var e : LOADED.entrySet()) if (e.getValue()) DocumentTexture.release(e.getKey());
        *///?}
        LOADED.clear();
    }
}
