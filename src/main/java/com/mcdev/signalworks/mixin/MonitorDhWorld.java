package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.CameraLevel;
import com.mcdev.signalworks.NativeMonitorContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Mapping mods key caches by dimension. Closing a monitor must not unload the real overworld.
@Pseudo
@Mixin(targets = "loaderCommon.neoforge.com.seibel.distanthorizons.common.wrappers.world.ClientLevelWrapper", remap = false)
abstract class MonitorDhWorld {
    @Inject(method = "getWrapper", at = @At("HEAD"), cancellable = true, require = 0)
    private static void signalworks$ignoreLens(ClientLevel level, CallbackInfoReturnable<Object> result) {
        if (level instanceof CameraLevel) result.setReturnValue(null);
    }
}

@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
abstract class MonitorDhTerrain {
    @Inject(method = {"renderLods", "renderDeferredLods"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void signalworks$skipDistantTerrain(CallbackInfo ci) {
        if (NativeMonitorContext.active()) ci.cancel();
    }
}

@Pseudo
@Mixin(targets = "journeymap.client.event.NeoForgeWorldEvent", remap = false)
abstract class MonitorJourneyMapWorld {
    @Inject(method = "onUnload", at = @At("HEAD"), cancellable = true, require = 0)
    private void signalworks$keepMapping(LevelEvent.Unload event, CallbackInfo ci) {
        if (event.getLevel() instanceof CameraLevel) ci.cancel();
    }
}
