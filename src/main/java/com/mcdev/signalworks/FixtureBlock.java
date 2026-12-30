package com.mcdev.signalworks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.EnumMap;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class FixtureBlock extends HorizontalDirectionalBlock implements IWrenchable {
    enum Style {
        OPERATOR_DESK(0, 0, 0, 16, 16, 16),
        OFFICE_CHAIR(2, 0, 2, 14, 14, 15),
        DUAL_MONITOR(0, 0, 3, 16, 11, 14),
        KEYBOARD(1, 0, 3, 15, 1, 11),
        SERVER_BAY(0, 0, 0, 16, 16, 16),
        COOLING_UNIT(0, 0, 0, 16, 16, 16),
        FLOOR_PANEL(0, 0, 0, 16, 16, 16),
        VENTED_FLOOR(0, 0, 0, 16, 16, 16),
        CABLE_TRAY(2, 0, 0, 14, 3, 16),
        GLASS_SCREEN(0, 0, 7, 16, 16, 9),
        SECURITY_POST(5, 0, 5, 11, 15, 11),
        CEILING_BAFFLE(0, 13, 0, 16, 16, 16),
        WALL_CONDUIT(6, 0, 13, 10, 16, 16),
        POLE_FOOT(4, 0, 4, 12, 16, 12),
        CONCRETE_SHAFT(5, 0, 5, 11, 16, 11),
        BAND_CLAMP(4, 0, 3, 12, 16, 12),
        FIBER_CROSSARM(0, 0, 3, 16, 16, 12),
        TOWER_FOOT(0, 0, 0, 16, 16, 16),
        STEEL_TRUSS(0, 6, 5, 16, 16, 11),
        ANGLE_COLUMN(5, 0, 5, 11, 16, 11),
        DIAGONAL_BRACE(0, 0, 7, 16, 16, 9),
        CROSS_BRACE(0, 0, 7, 16, 16, 9),
        CANTILEVER(6, 3, 0, 10, 15, 16),
        LINE_SIGN(2, 4, 15, 14, 12, 16);

        private final EnumMap<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        Style(int x, int y, int z, int x2, int y2, int z2) {
            shapes.put(Direction.NORTH, box(x, y, z, x2, y2, z2));
            shapes.put(Direction.EAST, box(16-z2, y, x, 16-z, y2, x2));
            shapes.put(Direction.SOUTH, box(16-x2, y, 16-z2, 16-x, y2, 16-z));
            shapes.put(Direction.WEST, box(z, y, 16-x2, z2, y2, 16-x));
        }
        String id() { return name().toLowerCase(Locale.ROOT); }
    }

    private static final MapCodec<FixtureBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.xmap(Style::valueOf, Style::name).fieldOf("style").forGetter(block -> block.style),
            propertiesCodec()).apply(instance, FixtureBlock::new));
    final Style style;

    FixtureBlock(Style style) {
        this(style, Properties.of().strength(2, 5).sound(style == Style.GLASS_SCREEN ? SoundType.GLASS : SoundType.METAL).noOcclusion());
    }

    private FixtureBlock(Style style, Properties properties) {
        super(properties);
        this.style = style;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override public BlockState getRotatedBlockState(BlockState state, Direction side) { return rotate(state, Rotation.CLOCKWISE_90); }

    @Override protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState old, boolean moved) {
        if (style == Style.FIBER_CROSSARM && level instanceof net.minecraft.server.level.ServerLevel server) {
            var net = SignalNetwork.level(server);
            net.addJack(pos, 3);
            if (old.is(this)) net.reorient(pos, state);
        }
    }

    @Override protected void onRemove(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState next, boolean moved) {
        if (style == Style.FIBER_CROSSARM && !next.is(this) && level instanceof net.minecraft.server.level.ServerLevel server)
            SignalNetwork.level(server).removePart(pos);
        super.onRemove(state, level, pos, next, moved);
    }

    @Override protected MapCodec<FixtureBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) { return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite()); }
    @Override protected BlockState rotate(BlockState state, Rotation rot) { return state.setValue(FACING, rot.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return style.shapes.get(state.getValue(FACING));
    }
}
