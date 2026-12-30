package com.mcdev.signalworks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class FiberJackBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<FiberJackBlock> CODEC = simpleCodec(FiberJackBlock::new);
    static final BooleanProperty[] PORTS = new BooleanProperty[HardwarePorts.SLOTS];
    private static final VoxelShape[][] SHAPES = new VoxelShape[4][256];

    static {
        for (int port = 0; port < PORTS.length; port++) PORTS[port] = BooleanProperty.create("port_" + (port + 1));
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var shapes = SHAPES[facing.get2DDataValue()];
            shapes[0] = Shapes.empty();
            for (int mask = 1; mask < shapes.length; mask++) {
                int added = Integer.numberOfTrailingZeros(mask);
                double x = HardwarePorts.slotX(added);
                double y = HardwarePorts.slotY(added);
                Vec3 a = HardwarePorts.point(facing, BlockPos.ZERO, x - 1.15, y - 1.05, 10.5);
                Vec3 b = HardwarePorts.point(facing, BlockPos.ZERO, x + 1.15, y + 1.05, 16);
                shapes[mask] = Shapes.or(shapes[mask & (mask - 1)], Shapes.box(Math.min(a.x, b.x), a.y, Math.min(a.z, b.z),
                        Math.max(a.x, b.x), b.y, Math.max(a.z, b.z)));
            }
        }
    }

    FiberJackBlock() { this(Properties.of().strength(1.3F).sound(SoundType.METAL).noOcclusion()); }

    private FiberJackBlock(Properties props) {
        super(props);
        BlockState defaults = stateDefinition.any().setValue(FACING, Direction.NORTH);
        for (var port : PORTS) defaults = defaults.setValue(port, true); // v0.2 housings load with their eight legacy ports
        registerDefaultState(defaults);
    }

    static int mask(BlockState state) {
        int mask = 0;
        for (int port = 0; port < PORTS.length; port++) if (state.getValue(PORTS[port])) mask |= 1 << port;
        return mask;
    }

    static int nearest(BlockState state, BlockPos pos, Vec3 hit, boolean installed) {
        int best = -1;
        double distance = Double.POSITIVE_INFINITY;
        for (int port = 0; port < PORTS.length; port++) {
            if (state.getValue(PORTS[port]) != installed) continue;
            double next = HardwarePorts.optical(DeviceKind.FIBER_JACK, state.getValue(FACING), pos, port).distanceToSqr(hit);
            if (next < distance) { best = port; distance = next; }
        }
        return best;
    }

    @Override
    protected MapCodec<FiberJackBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
        builder.add(PORTS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (!face.getAxis().isHorizontal()) face = context.getHorizontalDirection().getOpposite();
        BlockState next = defaultBlockState().setValue(FACING, face);
        for (var port : PORTS) next = next.setValue(port, false);
        int choice = nearest(next, context.getClickedPos(), context.getClickLocation(), false);
        return next.setValue(PORTS[choice], true);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) { return rotate(state, mirror.getRotation(state.getValue(FACING))); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()][mask(state)];
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (level instanceof ServerLevel server) SignalNetwork.level(server).addJack(pos, mask(state));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel server && !replacement.is(this)) SignalNetwork.level(server).removePart(pos);
        super.onRemove(state, level, pos, replacement, moving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer user) {
            int port = nearest(state, pos, hit.getLocation(), true);
            if (port < 0) return InteractionResult.PASS;
            SignalNetwork.level(server).disconnect(new FiberLink.Socket(pos, port));
            if (Integer.bitCount(mask(state)) == 1) server.removeBlock(pos, false);
            else server.setBlockAndUpdate(pos, state.setValue(PORTS[port], false));
            if (!user.getAbilities().instabuild) user.getInventory().placeItemBackInInventory(new ItemStack(this));
            MachineEntity.tell(user, "jack_removed", port + 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> drops = super.getDrops(state, builder);
        for (ItemStack stack : drops) if (stack.is(asItem())) stack.setCount(Integer.bitCount(mask(state)));
        return drops;
    }
}
