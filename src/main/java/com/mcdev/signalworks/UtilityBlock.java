package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEESimulatedDevices;
import com.george_vi.electroenergetics.content.connector.ConnectorDevice;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

final class UtilityBlock extends SimpleElectricalDeviceBlock<ConnectorDevice> {
    enum Style {
        PIN_INSULATOR(5, 0, 5, 11, 11, 11, 8, 10.5, 8),
        SUSPENSION_STRING(5, 0, 5, 11, 16, 11, 8, 1, 8),
        TENSION_STRING(5, 5, 0, 11, 11, 16, 8, 8, 1),
        THREE_PHASE_ARM(0, 0, 5, 16, 15, 11, 2, 13, 8, 8, 14.5, 8, 14, 13, 8),
        FOUR_WIRE_ARM(0, 0, 5, 16, 16, 11, 11.35, 12, 8, 1.6, 12, 8, 4.65, 12, 8, 14.4, 12, 8),
        SERVICE_BRACKET(1, 2, 5, 15, 14, 16, 4, 12, 7, 12, 12, 7),
        SERVICE_BOX(2, 2, 12, 14, 14, 16, 5, 9.5, 12, 11, 9.5, 12),
        DISTRIBUTION_BOX(1, 0, 8, 15, 16, 16, 12.5, 3, 8, 3.5, 3, 8, 6.5, 3, 8, 9.5, 3, 8);

        private final EnumMap<Direction, Map<Integer, Vec3>> pins = new EnumMap<>(Direction.class);
        private final EnumMap<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

        Style(int x, int y, int z, int x2, int y2, int z2, double... contacts) {
            for (var dir : Direction.Plane.HORIZONTAL) {
                var a = point(dir, x, y, z);
                var b = point(dir, x2, y2, z2);
                shapes.put(dir, Shapes.box(Math.min(a.x, b.x), a.y, Math.min(a.z, b.z), Math.max(a.x, b.x), b.y, Math.max(a.z, b.z)));
                var ports = new HashMap<Integer, Vec3>();
                for (int i = 0; i < contacts.length; i += 3)
                    ports.put(i/3, point(dir, contacts[i], contacts[i+1], contacts[i+2]));
                pins.put(dir, Map.copyOf(ports));
            }
        }

        private static Vec3 point(Direction direction, double x, double y, double z) {
            return HardwarePorts.point(direction, BlockPos.ZERO, x, y, z);
        }
        String id() { return name().toLowerCase(Locale.ROOT); }
    }

    private static final MapCodec<UtilityBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.xmap(Style::valueOf, Style::name).fieldOf("style").forGetter(block -> block.style),
            propertiesCodec()).apply(instance, UtilityBlock::new));
    final Style style;
    UtilityBlock(Style style) { this(style, Properties.of().strength(2, 5).sound(SoundType.METAL).noOcclusion()); }

    private UtilityBlock(Style style, Properties properties) {
        super(properties);
        this.style = style;
        registerDefaultState(stateDefinition.any().setValue(HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override protected MapCodec<UtilityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(HORIZONTAL_FACING); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        boolean wall = switch(style) {
            case TENSION_STRING, SERVICE_BOX, DISTRIBUTION_BOX, SERVICE_BRACKET -> true;
            default -> false;
        };
        return defaultBlockState().setValue(HORIZONTAL_FACING, wall && face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite());
    }
    @Override public BlockState getRotatedBlockState(BlockState state, Direction side) { return rotate(state, Rotation.CLOCKWISE_90); }
    @Override protected BlockState rotate(BlockState state, Rotation rot) { return state.setValue(HORIZONTAL_FACING, rot.rotate(state.getValue(HORIZONTAL_FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(HORIZONTAL_FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return style.shapes.get(state.getValue(HORIZONTAL_FACING));
    }

    @Override public SimulatedDeviceType<ConnectorDevice> getDevice() { return CEESimulatedDevices.CONNECTOR.get(); }
    @Override public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        return style.pins.get(state.getValue(HORIZONTAL_FACING));
    }
    @Override public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return getNodePositions(level, pos, state).get(id);
    }
    @Override public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return switch (style) {
            case FOUR_WIRE_ARM, DISTRIBUTION_BOX -> Component.literal(id == 0 ? "N" : "L" + id);
            case THREE_PHASE_ARM -> Component.literal("L" + (id + 1));
            case SERVICE_BOX, SERVICE_BRACKET -> Component.literal(id == 0 ? "L / +" : "N / −");
            default -> Component.translatable(getDescriptionId());
        };
    }
    @Override public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) { return .145f; }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (level instanceof ServerLevel server) {
            ensureNodesExist(server, pos, state);
            if (style == Style.SERVICE_BOX) SignalNetwork.level(server).addJack(pos, 1);
            if (old.is(this)) SignalNetwork.level(server).reorient(pos, state);
        }
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (level instanceof ServerLevel server && !next.is(this) && style == Style.SERVICE_BOX) SignalNetwork.level(server).removePart(pos);
        super.onRemove(state, level, pos, next, moved);
    }
}
