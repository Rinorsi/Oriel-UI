package dev.oriel.mod.internal.client.render.mixin;

import net.minecraft.client.gui.screens.MenuScreens;
import org.spongepowered.asm.mixin.Mixin;

//? if >=26.4 {
/*import dev.oriel.mod.client.OrielScreens;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

@Mixin(MenuScreens.class)
abstract class MenuScreensMixin {
    //? if >=26.4 {
    /*// Both loaders freeze the client menu registry before Fabric's CLIENT_STARTED callback.
    @Inject(method = "getConstructor", at = @At("RETURN"), cancellable = true)
    private static void oriel$lookupMenu(MenuType<?> type, CallbackInfoReturnable<MenuScreens.ScreenConstructor<?, ?>> callback) {
        if (callback.getReturnValue() != null) return;
        var factory = OrielScreens.menuScreen(type);
        if (factory != null) callback.setReturnValue(factory);
    }
    *///?}
}
