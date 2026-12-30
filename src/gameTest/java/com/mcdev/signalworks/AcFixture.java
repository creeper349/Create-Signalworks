package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.rotor.StatorBlock;
import com.george_vi.electroenergetics.content.rotor.ThreePhaseAlternatorBrushesDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class AcFixture {
    final ServerLevel level;
    final BlockPos brush;
    final BlockPos motor;
    final InfrastructureSavedData grid;

    private static BlockState state(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState(); }

    AcFixture(ServerLevel level, BlockPos brush) { this(level, brush, 2); }

    AcFixture(ServerLevel level, BlockPos brush, int segments) {
        this.level = level;
        this.grid = InfrastructureSavedData.load(level);
        this.brush = brush;
        motor = brush.west(segments+1);
        for (int i = 1; i <= segments; i++) {
            var rotor = brush.west(i);
            level.setBlockAndUpdate(rotor, state("electroenergetics:alternator_rotor").setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            for (var dir : new Direction[]{Direction.UP, Direction.DOWN, Direction.SOUTH}) {
                var stator = state("electroenergetics:stator").setValue(StatorBlock.FACING, dir.getOpposite()).setValue(StatorBlock.ROLL, true);
                level.setBlockAndUpdate(rotor.relative(dir), stator);
            }
        }
        var state = state("electroenergetics:three_phase_alternator_brushes").setValue(BlockStateProperties.FACING, Direction.EAST);
        level.setBlockAndUpdate(brush, state);
        ((ElectricalDeviceBlock<?>)state.getBlock()).ensureNodesExist(level, brush, state);
        level.setBlockAndUpdate(motor, state("create:creative_motor").setValue(BlockStateProperties.FACING, Direction.EAST));
        speed(36);
    }

    void speed(int rpm) {
        var drive = (CreativeMotorBlockEntity)level.getBlockEntity(motor);
        drive.generatedSpeed.setValue(rpm);
        drive.updateGeneratedRotation();
    }

    ThreePhaseAlternatorBrushesDevice generator() {
        return DevicesSavedData.load(level).getDevice(brush, ThreePhaseAlternatorBrushesDevice.class);
    }

    void wire(int source, BlockPos destination, int pin) {
        grid.connect(new InWorldNode(source, brush), new InWorldNode(pin, destination), CEEWireTypes.COPPER.get());
    }

    MachineEntity attach(BlockPos point, DeviceKind type, int phase, int neutral) {
        SignalworksUpgradeTests.place(level, point, type);
        wire(phase, point, 0);
        wire(neutral, point, 1);
        return (MachineEntity)level.getBlockEntity(point);
    }
}
