package com.mcdev.signalworks.mixin;

import com.george_vi.electroenergetics.devices.device.SimulatedDevice;
import com.george_vi.electroenergetics.simulation.simulator.SimulationTicker;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mcdev.signalworks.AcSampling;
import java.util.Collection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SimulationTicker.class, remap = false)
abstract class AcSamplingMixin {
    @Unique private int signalworks$minimum = 1;
    @Unique private int signalworks$refresh;

    @ModifyExpressionValue(method = "tick", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/george_vi/electroenergetics/devices/device/DevicesSavedData;getDevices(Lcom/george_vi/electroenergetics/devices/device/DeviceFeatureType;)Ljava/util/Collection;"))
    private Collection<SimulatedDevice> signalworks$sampleRate(Collection<SimulatedDevice> devices) {
        if (signalworks$refresh++ % 5 == 0) signalworks$minimum = AcSampling.minimum(devices);
        var ticker = (SimulationTicker)(Object)this;
        ticker.microTicks = Math.max(ticker.microTicks, signalworks$minimum);
        return devices;
    }
}
