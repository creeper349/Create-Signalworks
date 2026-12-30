package com.mcdev.signalworks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class FiberSpoolItem extends Item {
    FiberSpoolItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState state = context.getLevel().getBlockState(pos);
        if (portCount(state) == 0) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player) || !(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        WorldNetwork network = SignalNetwork.level(level);
        int port = nearest(state, pos, context.getClickLocation());
        if (port < 0) return InteractionResult.PASS;
        FiberLink.Socket socket = new FiberLink.Socket(pos, port);
        ItemStack stack = context.getItemInHand();
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (player.isShiftKeyDown()) {
            if (data.contains("First")) clear(stack);
            else if (network.disconnect(socket,false)) MachineEntity.tell(player, "fiber_removed");
            return InteractionResult.CONSUME;
        }

        String dimension = level.dimension().location().toString();
        if (!data.contains("First") || !dimension.equals(data.getString("Dimension"))) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.put("First", socket.save());
                tag.putString("Dimension", dimension);
                Vec3 selected = point(state, pos, socket.port());
                tag.putDouble("X", selected.x);
                tag.putDouble("Y", selected.y);
                tag.putDouble("Z", selected.z);
            });
            MachineEntity.tell(player, "fiber_selected", pos.toShortString(), socket.port() + 1);
            return InteractionResult.CONSUME;
        }

        FiberLink.Socket first = FiberLink.Socket.load(data.getCompound("First"));
        BlockPos firstPos = BlockPos.of(first.position());
        boolean loaded = level.hasChunkAt(firstPos);
        if (!network.know(first) || loaded && !hasPort(level.getBlockState(firstPos), first.port())) {
            clear(stack);
            MachineEntity.tell(player, "fiber_bad_endpoint");
            return InteractionResult.CONSUME;
        }
        Vec3 start = loaded ? point(level.getBlockState(firstPos), firstPos, first.port())
                : new Vec3(data.getDouble("X"), data.getDouble("Y"), data.getDouble("Z"));
        Vec3 end = point(state, pos, socket.port());
        int length = Math.max(1, (int) Math.ceil(start.distanceTo(end)));
        if (length > FiberLink.MAX_LENGTH || !player.getAbilities().instabuild && length > stack.getMaxDamage() - stack.getDamageValue()) {
            MachineEntity.tell(player, "fiber_short");
            return InteractionResult.CONSUME;
        }
        String result = network.connect(new FiberLink(first, socket, start, end));
        if (result.equals("fiber_connected")) {
            clear(stack);
            if (!player.getAbilities().instabuild) stack.hurtAndBreak(length, player,
                    context.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        }
        MachineEntity.tell(player, result, length);
        return InteractionResult.CONSUME;
    }

    private static void clear(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove("First");
            tag.remove("Dimension");
            tag.remove("X");
            tag.remove("Y");
            tag.remove("Z");
        });
    }

    static int portCount(BlockState state) {
        if (state.getBlock() instanceof FiberJackBlock) return 8;
        if (state.getBlock() instanceof FixtureBlock clamp && clamp.style == FixtureBlock.Style.FIBER_CROSSARM) return 2;
        if (state.getBlock() instanceof UtilityBlock box && box.style == UtilityBlock.Style.SERVICE_BOX) return 1;
        if (state.getBlock() instanceof MachineBlock machine && machine.kind().wired()) return machine.kind().ports();
        return 0;
    }

    static boolean hasPort(BlockState state, int port) {
        return port >= 0 && port < portCount(state) && (!(state.getBlock() instanceof FiberJackBlock) || state.getValue(FiberJackBlock.PORTS[port]));
    }

    static int nearest(BlockState state, BlockPos pos, Vec3 clicked) {
        if (state.getBlock() instanceof FiberJackBlock) return FiberJackBlock.nearest(state, pos, clicked, true);
        int index = 0;
        double distance = Double.POSITIVE_INFINITY;
        for (int port = 0; port < portCount(state); port++) {
            double next = point(state, pos, port).distanceToSqr(clicked);
            if (next < distance) {
                distance = next;
                index = port;
            }
        }
        return index;
    }

    static Vec3 point(BlockState state, BlockPos pos, int port) {

        if (state.getBlock() instanceof FixtureBlock)
            return HardwarePorts.point(state.getValue(MachineBlock.FACING), pos, port == 0 ? 2 : 14, 7, 3);
        if (state.getBlock() instanceof UtilityBlock)
            return HardwarePorts.point(state.getValue(MachineBlock.FACING), pos, 8, 5, 12);
        DeviceKind kind = state.getBlock() instanceof MachineBlock machine ? machine.kind() : DeviceKind.FIBER_JACK;
        return HardwarePorts.optical(kind, state.getValue(MachineBlock.FACING), pos, port);
    }
}
