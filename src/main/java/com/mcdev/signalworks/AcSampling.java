package com.mcdev.signalworks;

import com.george_vi.electroenergetics.content.rotor.ThreePhaseAlternatorBrushesDevice;
import com.george_vi.electroenergetics.devices.device.SimulatedDevice;
import java.util.Collection;

public final class AcSampling {
    private AcSampling() { }

    // One CEE electrical cycle advances at approximately RPM / 128 cycles per tick.
    static int recommended(float rpm) { return Math.clamp((int)Math.ceil(Math.abs(rpm) / 56.), 1, 32); }

    public static int minimum(Collection<SimulatedDevice> devices) {
        if (!SignalConfig.ADAPTIVE.get()) return 1;
        int target = 1;
        boolean loads = false;
        for (var device : devices) {
            if (device instanceof ElectricalLoad) loads = true;
            if (device instanceof ThreePhaseAlternatorBrushesDevice brush && brush.voltage > 0)
                target = Math.max(target, recommended(brush.rpmSpeed));
        }
        return loads ? target : 1;
    }
}
