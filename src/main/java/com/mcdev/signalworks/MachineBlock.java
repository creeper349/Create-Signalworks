package com.mcdev.signalworks;

import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class MachineBlock extends SimpleElectricalDeviceBlock<ElectricalLoad> implements EntityBlock {
    private static final MapCodec<MachineBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.xmap(DeviceKind::byId, kind -> kind.id).fieldOf("kind").forGetter(MachineBlock::kind),
            propertiesCodec()).apply(instance, MachineBlock::new));
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT = BlockStateProperties.LIT;
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty AUXILIARY = net.minecraft.world.level.block.state.properties.BooleanProperty.create("aux_light");
    private static final VoxelShape DISPLAY_NORTH = box(0, 0, 14, 16, 16, 16);
    private static final VoxelShape DISPLAY_EAST = box(0, 0, 0, 2, 16, 16);
    private static final VoxelShape DISPLAY_SOUTH = box(0, 0, 0, 16, 16, 2);
    private static final VoxelShape DISPLAY_WEST = box(14, 0, 0, 16, 16, 16);
    private static final VoxelShape LOW = box(1, 0, 1, 15, 10, 16);
    private static final VoxelShape HANGING_CAMERA = box(3, 4, 3, 13, 16, 16);
    private static final VoxelShape MEDIUM = box(1, 0, 1, 15, 13, 15);
    private static final VoxelShape TALL = box(1, 0, 1, 15, 16, 15);
    private final DeviceKind kind;

    MachineBlock(DeviceKind kind) {
        this(kind, Properties.of().strength(2, 5).sound(SoundType.METAL).noOcclusion().lightLevel(state -> kind == DeviceKind.ELECTRIC_FURNACE && state.getValue(LIT) ? 11 : (kind.display() || kind == DeviceKind.SMART_LIGHT) && state.getValue(LIT) || (kind.camera() || kind.turret()) && state.getValue(AUXILIARY) ? 15 : 0));
    }

    private MachineBlock(DeviceKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false).setValue(AUXILIARY, false));
    }

    @Override
    protected MapCodec<MachineBlock> codec() { return CODEC; }

    public DeviceKind kind() { return kind; }

    @Override
    public SimulatedDeviceType<ElectricalLoad> getDevice() { return Signalworks.LOAD.get(); }

    @Override
    public CompoundTag getDefaultDeviceData(Level level, BlockPos pos, BlockState state) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("NominalWatts", kind.watts);
        if (kind == DeviceKind.ELECTRIC_FURNACE || kind == DeviceKind.ROBOT_DOCK) tag.putBoolean("Switched", true);
        return tag;
    }

    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        return Map.of(0, getNodePosition(level, pos, state, 0), 1, getNodePosition(level, pos, state, 1));
    }

    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        return id == 0 || id == 1 ? HardwarePorts.electric(kind, state.getValue(FACING), id) : null;
    }

    @Override
    public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int id) {
        return Component.translatable(id == 0 ? "signalworks.terminal.a" : "signalworks.terminal.b");
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {
        if (previous.is(this)) {
            if (previous.getValue(FACING) != state.getValue(FACING) && level instanceof ServerLevel server) {
                ensureNodesExist(server, pos, state);
                SignalNetwork.level(server).reorient(pos, state);
            }
            return;
        }
        super.onPlace(state, level, pos, previous, moving);
        if (level instanceof ServerLevel server) ensureNodesExist(server, pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof MachineEntity machine) {
            machine.setIdentity(placer instanceof Player player ? player.getUUID() : null,
                    stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString() : "");
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (level instanceof ServerLevel server && !replacement.is(this)) {
            SignalNetwork.level(server).removePart(pos);
            if (level.getBlockEntity(pos) instanceof MachineEntity machine) {
                machine.dropContents();
                machine.dropUpgrades();
                if (kind == DeviceKind.COMPUTER) MailStore.of(server.getServer()).remove(machine.identity());
            }
            if (kind.controller()) level.updateNeighborsAt(pos, this);
        }
        super.onRemove(state, level, pos, replacement, moving);
        if (kind.display() && level instanceof ServerLevel server && !replacement.is(this)) DisplayWall.refreshAround(server,pos);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, LIT, AUXILIARY); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (kind == DeviceKind.PTZ_CAMERA && context.getClickedFace() != Direction.DOWN) return null;
        Direction front = kind.display() ? context.getClickedFace() : context.getHorizontalDirection().getOpposite();
        if (front.getAxis().isVertical()) return null;
        BlockState chosen = defaultBlockState().setValue(FACING, front);
        return canSurvive(chosen, context.getLevel(), context.getClickedPos()) ? chosen : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        if (kind == DeviceKind.PTZ_CAMERA) {
            BlockPos support = pos.above();
            return level.getBlockState(support).isFaceSturdy(level, support, Direction.DOWN);
        }
        if (!kind.display()) return super.canSurvive(state, level, pos);
        Direction front = state.getValue(FACING);
        BlockPos support = pos.relative(front.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, front);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor,
                                     net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos adjacent) {
        if ((kind.display() && direction == state.getValue(FACING).getOpposite() || kind == DeviceKind.PTZ_CAMERA && direction == Direction.UP)
                && !canSurvive(state, level, pos)) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbor, level, pos, adjacent);
    }

    @Override
    public InteractionResult onWrenched(BlockState state, net.minecraft.world.item.context.UseOnContext context) {
        if (!kind.display()) return super.onWrenched(state, context);
        if (context.getPlayer() instanceof ServerPlayer player && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof MachineEntity display
                && display.mayUse(player)) DisplayWall.wrench(display);
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (kind.furnace()) return net.minecraft.world.phys.shapes.Shapes.block();
        if (kind.display()) return switch (state.getValue(FACING)) {
            case EAST -> DISPLAY_EAST;
            case SOUTH -> DISPLAY_SOUTH;
            case WEST -> DISPLAY_WEST;
            default -> DISPLAY_NORTH;
        };
        if (kind == DeviceKind.PTZ_CAMERA) return HANGING_CAMERA;
        if (kind == DeviceKind.CORE_SWITCH || kind == DeviceKind.DATA_RACK || kind == DeviceKind.SMART_LIGHT || kind == DeviceKind.ROBOT_DOCK) return TALL;
        if (kind.automation()) return MEDIUM;
        if (kind.switchUnit() || kind.turret() || kind.speaker()) return MEDIUM;
        if (kind.range() > 0 || kind == DeviceKind.COMPUTER) return TALL;
        return kind.printer() ? MEDIUM : LOW;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MachineEntity(pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || type != Signalworks.MACHINE.get() ? null
                : (world, pos, block, entity) -> ((MachineEntity) entity).tick((ServerLevel) world);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                               InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof WireSpoolItem || stack.getItem() instanceof FiberSpoolItem || stack.is(Signalworks.DIAGNOSTIC.get())) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (kind == DeviceKind.DATA_RACK && (stack.is(Signalworks.DATA_DRIVE.get()) || stack.is(Signalworks.BLUEPRINT.get()))) {
            if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof MachineEntity machine) machine.rack().transfer(server, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind == DeviceKind.CARD_READER && stack.is(Signalworks.ACCESS_CARD.get())) {
            if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof MachineEntity machine) machine.automation().card(server, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind.radioSlot() && stack.is(Signalworks.RADIO_CARD.get())) {
            if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof MachineEntity machine) machine.changeRadio(stack, serverPlayer);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind.turret() && stack.is(Signalworks.CAMERA_MODULE.get())) {
            if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof MachineEntity machine) machine.changeCameraModule(stack, serverPlayer);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind.turret() && stack.is(TurretControl.AMMUNITION)) {
            if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof MachineEntity machine) machine.loadAmmo(stack, serverPlayer);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind == DeviceKind.CHARGER && stack.is(Signalworks.HANDSET.get())) {
            if (level.getBlockEntity(pos) instanceof MachineEntity machine && player instanceof ServerPlayer serverPlayer) {
                machine.chargeHandset(stack, serverPlayer);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind.printer() && (stack.is(Items.PAPER) || stack.is(Items.BOOK))) {
            if (level.getBlockEntity(pos) instanceof MachineEntity machine && player instanceof ServerPlayer serverPlayer) {
                machine.loadPrinter(stack, serverPlayer);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(Items.NAME_TAG) && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            if (level.getBlockEntity(pos) instanceof MachineEntity machine && player instanceof ServerPlayer serverPlayer) {
                machine.rename(serverPlayer, stack);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof MachineEntity machine) {
            if (kind.radioSlot() && machine.radioInstalled() && player.isShiftKeyDown() && hit.getDirection() == Direction.UP) machine.removeRadio(serverPlayer);
            else if (kind.remote() && player.isShiftKeyDown()) machine.toggleSharing(serverPlayer);
            else if (kind == DeviceKind.SMART_LIGHT && machine.mayUse(serverPlayer)) machine.setOutput(machine.setpoint() > 0 ? 0 : 15);
            else if (kind.furnace() && machine.mayUse(serverPlayer)) FurnaceMenu.open(serverPlayer, machine);
            else if (kind.printer() && machine.takePrints(serverPlayer)) return InteractionResult.CONSUME;
            else if (kind == DeviceKind.COMPUTER && !player.isShiftKeyDown()) SignalNetwork.get(serverPlayer.server).openComputer(serverPlayer, machine);
            else machine.showStatus(serverPlayer);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean isSignalSource(BlockState state) { return kind.signalOutput(); }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction fromReceiver) {
        return kind.signalOutput() && fromReceiver == state.getValue(FACING).getOpposite()
                && level.getBlockEntity(pos) instanceof MachineEntity machine ? machine.output() : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction fromReceiver) {
        return getSignal(state, level, pos, fromReceiver);
    }
}
