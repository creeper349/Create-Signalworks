package com.mcdev.signalworks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class TowerBlock extends Block {
    private static final MapCodec<TowerBlock> CODEC = simpleCodec(TowerBlock::new);
    private static final VoxelShape POSTS = Shapes.or(
            box(1, 0, 1, 3, 16, 3), box(13, 0, 1, 15, 16, 3),
            box(1, 0, 13, 3, 16, 15), box(13, 0, 13, 15, 16, 15));
    private static final VoxelShape FRAME = Shapes.or(POSTS,
            box(2, 0, 2, 14, 1.5, 14), box(2, 14.5, 2, 14, 16, 14));

    TowerBlock() { this(Properties.of().strength(3, 8).sound(SoundType.METAL).noOcclusion()); }
    private TowerBlock(Properties properties) { super(properties); }

    @Override
    protected MapCodec<TowerBlock> codec() { return CODEC; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return FRAME; }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }
}
