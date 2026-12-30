package com.mcdev.signalworks.mixin;

import com.george_vi.electroenergetics.client.WireRenderer;
import com.george_vi.electroenergetics.content.railway_electrification.catenary.CatenaryConnection;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mcdev.signalworks.NativeMonitorContext;
import java.util.List;
import net.createmod.catnip.data.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = WireRenderer.class, remap = false)
abstract class MonitorWires {
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/george_vi/electroenergetics/client/WireRenderer;getAllConnections()Ljava/util/List;"))
    private static List<Pair<InWorldNodeConnection, WireData>> signalworks$cameraLines() {
        return NativeMonitorContext.active() ? NativeMonitorContext.electric() : WireRenderer.getAllConnections();
    }

    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD",
            target = "Lcom/george_vi/electroenergetics/client/WireRenderer;CATENARY:Ljava/util/List;"))
    private static List<CatenaryConnection> signalworks$cameraRails(List<CatenaryConnection> nearby) {
        return NativeMonitorContext.active() ? NativeMonitorContext.catenary() : nearby;
    }

    // Only the real player level has a Flywheel wire cache. Use CEE's immediate path inside the lens.
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Ldev/engine_room/flywheel/api/visualization/VisualizationManager;supportsVisualization(Lnet/minecraft/world/level/LevelAccessor;)Z"))
    private static boolean signalworks$immediate(boolean flywheel) {
        return flywheel && !NativeMonitorContext.active();
    }
}
