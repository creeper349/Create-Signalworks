package com.mcdev.signalworks;

import static com.mcdev.signalworks.FixtureBlock.Style.*;
import static com.mcdev.signalworks.UtilityBlock.Style.*;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class LinePlan {
    static final String[] NAMES = {"pole", "transmission", "radio"};
    final Map<BlockPos, BlockState> parts = new LinkedHashMap<>();
    private final BlockPos base;
    private final Direction front;

    LinePlan(int type, BlockPos base, Direction front) {
        this.base = base;
        this.front = front;
        switch (type) {
            case 1 -> transmission();
            case 2 -> radio();
            default -> pole();
        }
    }

    private void pole() {
        var stack = new Object[]{POLE_FOOT, CONCRETE_SHAFT, CONCRETE_SHAFT, BAND_CLAMP, CONCRETE_SHAFT,
                FIBER_CROSSARM, CONCRETE_SHAFT, FOUR_WIRE_ARM, CONCRETE_SHAFT, THREE_PHASE_ARM};
        for (int i = 0; i < stack.length; i++) put(0,i,0,stack[i],front);
    }

    private void transmission() {
        for (int x : new int[]{-1,1}) for (int z : new int[]{-1,1}) {
            put(x,0,z,TOWER_FOOT,front);
            Direction leg = x > 0 ? front.getCounterClockWise() : front.getOpposite();
            if (z < 0) leg = x > 0 ? front : front.getClockWise();
            for (int y = 1; y <= 6; y++) put(x,y,z,ANGLE_COLUMN,leg);
        }
        for (int side : new int[]{-1,1}) for (int y = 1; y <= 6; y++) {
            var brace = y == 6 ? STEEL_TRUSS : CROSS_BRACE;
            put(0,y,side,brace,front);
            put(side,y,0,brace,front.getClockWise());
        }
        for (int y = 6; y <= 16; y++) put(0,y,0,DeviceKind.TOWER,front);
        for (int y : new int[]{9,12,15}) for (int side : new int[]{-1,1}) {
            int end = y == 12 ? 4 : 3;
            for (int i = 1; i <= end; i++) put(i*side,y,0,STEEL_TRUSS,front);
            put(end*side,y-1,0,SUSPENSION_STRING,front);
        }
        for (int side : new int[]{-1,1}) {
            put(side,16,0,STEEL_TRUSS,front);
            put(side,17,0,PIN_INSULATOR,front);
        }
    }

    private void radio() {
        put(0,0,0,TOWER_FOOT,front);
        for (int y = 1; y <= 7; y++) put(0,y,0,DeviceKind.TOWER,front);
        put(0,8,0,FIBER_CROSSARM,front);
        put(0,9,0,FOUR_WIRE_ARM,front);
        put(0,10,0,DeviceKind.TOWER,front);
    }

    private void put(int x, int y, int z, Object style, Direction facing) {
        var pos = base.relative(front.getClockWise(), x).above(y).relative(front, z);
        Block block = switch (style) {
            case FixtureBlock.Style fixture -> Signalworks.fixture(fixture);
            case UtilityBlock.Style utility -> Signalworks.utility(utility);
            case DeviceKind kind -> Signalworks.block(kind);
            default -> throw new IllegalStateException();
        };
        var state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        parts.put(pos, state);
    }

    Map<Item, Integer> materials() {
        var costs = new LinkedHashMap<Item, Integer>();
        for (var state : parts.values()) costs.merge(state.getBlock().asItem(), 1, Integer::sum);
        return costs;
    }
}
