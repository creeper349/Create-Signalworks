package com.mcdev.signalworks;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public final class ElectricalLoad extends SimpleElectricalDevice {
    static final double MIN_VOLTAGE = 110;
    static final double MAX_VOLTAGE = 250;
    private static final double SENSE_RESISTANCE = 100_000_000;
    private final VoltageWindow meter = new VoltageWindow();
    private final InWorldNode a, b;
    private double resistance = SENSE_RESISTANCE;
    private volatile boolean operating = true;
    private int nominalWatts = 9;
    private volatile Supply supply = Supply.OFF;

    ElectricalLoad(SimulatedDeviceType<?> type, Level level, BlockPos pos, DevicesSavedData data) {
        super(level, pos, data, type);
        a = new InWorldNode(0, pos);
        b = new InWorldNode(1, pos);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        double voltage = supply.voltage();
        resistance = operating && inRange(voltage) ? voltage * voltage / nominalWatts : SENSE_RESISTANCE;
        bridges.builder(pos).resistor(0, 1, resistance);
    }

    @Override
    public void postTick(SimulationResults results) {
        double voltage = meter.update(results.getVoltageAt(a, b));
        // This branch is the exact resistor passed to CEE for this step (Irms = Vrms / R).
        double current = voltage / resistance;
        double power = voltage * current;
        supply = Double.isFinite(power) ? new Supply(voltage, current, power) : Supply.OFF;
    }

    @Override
    public void read(CompoundTag tag) {
        if (tag.getInt("NominalWatts") > 0) nominalWatts = tag.getInt("NominalWatts");
        operating = !tag.getBoolean("Switched");
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putInt("NominalWatts", nominalWatts);
        if (nominalWatts == FurnaceState.RATED || nominalWatts == DeviceKind.ROBOT_DOCK.watts) tag.putBoolean("Switched", true);
    }

    static boolean inRange(double voltage) { return voltage >= MIN_VOLTAGE && voltage <= MAX_VOLTAGE; }

    void demand(boolean running) { operating = running; }
    Supply supply() { return supply; }

    record Supply(double voltage, double current, double watts) {
        static final Supply OFF = new Supply(0, 0, 0);

        boolean online() {
            return inRange(voltage) && watts > 0.05;
        }
    }
}
