package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

final class SurveyScanner extends Item {
    static final int MAX_VOLUME = 4096;
    record Piece(BlockPos offset, BlockState state) { }

    SurveyScanner() { super(new Properties().stacksTo(1)); }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        var level = player.serverLevel();
        var tool = context.getItemInHand();
        var pos = context.getClickedPos();
        var data = tool.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var dimension = level.dimension().location().toString();
        if (player.isShiftKeyDown() || !data.contains("First") || !dimension.equals(data.getString("Dimension"))) {
            CustomData.update(DataComponents.CUSTOM_DATA, tool, tag -> {
                tag.putLong("First", pos.asLong());
                tag.putString("Dimension", dimension);
            });
            MachineEntity.tell(player, "scan_start", pos.toShortString());
        } else {
            var first = BlockPos.of(data.getLong("First"));
            if (!validBox(first, pos)) {
                MachineEntity.tell(player, "scan_large");
                return InteractionResult.CONSUME;
            }
            var plan = capture(level, first, pos);
            if (plan.isEmpty()) MachineEntity.tell(player, "scan_empty");
            else {
                player.getInventory().placeItemBackInInventory(plan);
                MachineEntity.tell(player, "scan_done");
            }
            CustomData.update(DataComponents.CUSTOM_DATA, tool, t -> t.remove("First"));
        }
        return InteractionResult.CONSUME;
    }

    static boolean validBox(BlockPos a, BlockPos b) {
        if (a.distSqr(b) > 96 * 96) return false;
        return (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getY() - b.getY()) + 1)
                * (Math.abs(a.getZ() - b.getZ()) + 1) <= MAX_VOLUME;
    }

    static ItemStack capture(ServerLevel level, BlockPos a, BlockPos b) {
        if (!validBox(a, b)) return ItemStack.EMPTY;
        var base = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        Map<BlockState, Integer> ids = new java.util.LinkedHashMap<>();
        List<Integer> layout = new ArrayList<>();
        for (var pos : BlockPos.betweenClosed(a, b)) {
            if (!level.hasChunkAt(pos)) return ItemStack.EMPTY;
            var state = level.getBlockState(pos);
            if (state.isAir() || state.hasBlockEntity() || state.getBlock().asItem() == net.minecraft.world.item.Items.AIR
                    || state.getDestroySpeed(level, pos) < 0 || state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) continue;
            var rel = pos.subtract(base);
            layout.add(rel.getX() | rel.getY() << 7 | rel.getZ() << 14);
            layout.add(ids.computeIfAbsent(state, s -> ids.size()));
        }
        if (layout.isEmpty()) return ItemStack.EMPTY;
        var result = new ItemStack(Signalworks.BLUEPRINT.get());
        var palette = new ListTag();
        ids.keySet().forEach(state -> palette.add(NbtUtils.writeBlockState(state)));
        CustomData.update(DataComponents.CUSTOM_DATA, result, tag -> {
            tag.put("Palette", palette);
            tag.putIntArray("Layout", layout);
        });
        result.set(DataComponents.CUSTOM_NAME, Component.translatable("signalworks.plan_named", layout.size() / 2));
        return result;
    }

    static List<Piece> read(ServerLevel level, ItemStack plan) {
        if (!plan.is(Signalworks.BLUEPRINT.get())) return List.of();
        var data = plan.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var palette = data.getList("Palette", Tag.TAG_COMPOUND);
        var registry = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        var states = new ArrayList<BlockState>();
        for (var value : palette) states.add(NbtUtils.readBlockState(registry, (CompoundTag) value));
        var layout = data.getIntArray("Layout");
        var result = new ArrayList<Piece>();
        for (int i = 0; i + 1 < layout.length && i < MAX_VOLUME * 2; i += 2) {
            int id = layout[i + 1], coord = layout[i];
            if (id >= 0 && id < states.size()) result.add(new Piece(new BlockPos(coord & 127, coord >> 7 & 127, coord >> 14 & 127), states.get(id)));
        }
        result.sort(java.util.Comparator.comparingInt(piece -> piece.offset().getY()));
        return result;
    }
}
