//? if >=26.4 {
/*package dev.oriel.mod.internal.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

public final class DocumentTexture {
    private static final Map<Identifier, TextureResources> OWNED = new HashMap<>();

    private DocumentTexture() {}

    public static TextureResources register(Identifier id, NativeImage pixels) {
        TextureResources texture = TextureResources.from2dImage(() -> "Oriel " + id, pixels);
        try {
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        } catch (RuntimeException | Error failure) {
            texture.close();
            throw failure;
        }
        TextureResources previous = OWNED.put(id, texture);
        if (previous != null) previous.close();
        return texture;
    }

    // ExternalTextureProvider retains the same handle across Minecraft's resource reload.
    public static void release(Identifier id) {
        TextureResources texture = OWNED.remove(id);
        if (texture == null) return;
        try {
            Minecraft.getInstance().getTextureManager().release(id);
        } finally {
            texture.close();
        }
    }
}
*///?}
