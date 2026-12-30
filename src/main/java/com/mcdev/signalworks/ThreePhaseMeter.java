package com.mcdev.signalworks;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class ThreePhaseMeter {
    final BlockPos position;
    private final InWorldNode[] pins = new InWorldNode[4];
    private final double[] squared = new double[6], cross = new double[3];
    private double lastA, lastB, area;
    private int count, ticks;

    ThreePhaseMeter(BlockPos position) {
        this.position = position;
        for (int i = 0; i < pins.length; i++) pins[i] = new InWorldNode(i, position);
    }

    boolean tick(net.minecraft.server.level.ServerLevel level, ServerPlayer player) {
        if (player == null || level != player.serverLevel() || !player.blockPosition().closerThan(position, 16)) return true;
        var grid = InfrastructureSavedData.load(player.serverLevel());
        if (!sample(grid.ticker.lastResults)) {
            player.sendSystemMessage(Component.translatable("signalworks.meter_disconnected"));
            return true;
        }
        if (++ticks < 64) return false;
        player.sendSystemMessage(Component.translatable("signalworks.meter_reading",
                text(volts(0), volts(1), volts(2)), text(volts(3), volts(4), volts(5)),
                text(angle(0), angle(1), angle(2)), sequence()).withColor(0x84E7DA));
        var drive = com.george_vi.electroenergetics.devices.device.DevicesSavedData.load(player.serverLevel())
                .getDevice(position, com.george_vi.electroenergetics.content.rotor.ThreePhaseAlternatorBrushesDevice.class);
        if (drive != null) {
            int required = AcSampling.recommended(drive.rpmSpeed);
            int steps = grid.ticker.microTicks;
            player.sendSystemMessage(Component.translatable(steps < required ? "signalworks.meter_alias" : "signalworks.meter_speed",
                    Math.round(drive.rpmSpeed), steps, required).withColor(steps < required ? 0xFFB968 : 0x84E7DA));
        }
        return true;
    }

    boolean sample(SimulationResults results) {
        if (results == null) return false;
        var raw = new double[4][];
        for (int p = 0; p < 4; p++) {
            raw[p] = results.getVoltages(pins[p]);
            if (raw[p].length == 0) return false;
        }
        for (int i = 0; i < raw[0].length; i++) {
            for (int p = 0; p < 3; p++) {
                double a = raw[p+1][i] - raw[0][i], b = raw[(p+1)%3+1][i] - raw[0][i];
                squared[p] += a*a;
                squared[p+3] += (a-b)*(a-b);
                cross[p] += a*b;
                if (p == 0) {
                    area += lastA*b - lastB*a;
                    lastA = a;
                    lastB = b;
                }
            }
            count++;
        }
        return true;
    }

    double volts(int i) { return Math.sqrt(squared[i] / count); }

    double angle(int i) {
        double product = Math.sqrt(squared[i] * squared[(i+1)%3]);
        return product < count ? Double.NaN : Math.toDegrees(Math.acos(Math.clamp(cross[i]/product, -1, 1)));
    }

    String sequence() {
        if (Math.abs(area) < count || volts(2) < 1) return "—";
        return area < 0 ? "1 → 3 → 2" : "1 → 2 → 3";
    }

    private String text(double a, double b, double c) {
        return String.format(Locale.ROOT, "%.1f / %.1f / %.1f", a, b, c).replace("NaN", "—");
    }
}
