package com.mcdev.signalworks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

final class DisplayWall {
    private static final int MAX_EDGE = 8;
    private static final int MAX_IMAGES = 4;


    static void refresh(MachineEntity display) {
        Group wall = find(display);
        var old = display.panel().layout;
        if (wall.tiles.size() == 1 && (old.width > 1 || old.height > 1) && display.getLevel() instanceof ServerLevel level) {
            var right = display.getBlockState().getValue(MachineBlock.FACING).getCounterClockWise();
            for (int x=0; x<old.width; x++) for (int y=0; y<old.height; y++) {
                var pos = old.anchor.relative(right, x).below(y);
                if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof MachineEntity tile && tile.panel().layout.equals(old)) {
                    tile.panel().layout = Layout.single(pos);
                    tile.syncPanel();
                }
            }
        }
        retainPicture(wall);
        for (MachineEntity tile : wall.tiles) {
            if (tile.panel().layout.equals(wall.layout)) continue;
            tile.panel().layout = wall.layout;
            tile.syncPanel();
        }
    }

    private static void retainPicture(Group wall) {
        Panel root = wall.root.panel();
        if (!root.isBlank() || wall.tiles.size() == 1) return;
        wall.tiles.stream().filter(tile -> tile.panel().layout.anchor.equals(tile.getBlockPos()) && !tile.panel().isBlank())
                .min(Comparator.<MachineEntity>comparingInt(tile -> -tile.panel().layout.width * tile.panel().layout.height)
                        .thenComparing(MachineEntity::getBlockPos))
                .ifPresent(tile -> {
                    root.text = tile.panel().text;
                    root.images.addAll(tile.panel().images);
                    wall.root.syncPanel();
                });
    }

    static void refreshAround(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos neighbor = pos.relative(side);
            if (level.hasChunkAt(neighbor) && level.getBlockEntity(neighbor) instanceof MachineEntity tile && tile.kind().display()) refresh(tile);
        }
    }

    static void text(MachineEntity display, String text) {
        var root = find(display).root();
        root.panel().text = text;
        root.panel().images.clear();
        root.syncPanel();
    }

    static void image(MachineEntity display, byte[] image) {
        var root = find(display).root();
        Panel panel = root.panel();
        if (panel.images.size() == MAX_IMAGES) panel.images.removeFirst();
        panel.images.add(image.clone());
        if (panel.images.size() == 1) panel.text = "";
        root.syncPanel();
    }

    static void clear(MachineEntity display) { text(display, ""); }

    static void enable(MachineEntity display, boolean enabled) {
        for (MachineEntity tile : find(display).tiles) {
            tile.panel().enabled = enabled;
            tile.syncPanel();
        }
    }

    static void wrench(MachineEntity display) {
        boolean isolate = !display.panel().isolated;
        Group wall = find(display, !isolate);
        for (MachineEntity tile : wall.tiles) {
            tile.panel().isolated = isolate;
            tile.panel().layout = Layout.single(tile.getBlockPos());
            tile.syncPanel();
        }
        if (!isolate) {
            refresh(display);
            if (display.getLevel() instanceof ServerLevel level) refreshAround(level, display.getBlockPos());
        }
    }

    static Group find(MachineEntity start) { return find(start, false); }

    private static Group find(MachineEntity start, boolean isolated) {
        BlockPos origin = start.getBlockPos();
        if (!(start.getLevel() instanceof ServerLevel level) || start.panel().isolated != isolated) return Group.single(start);
        Direction front = start.getBlockState().getValue(MachineBlock.FACING);
        Direction right = front.getCounterClockWise();
        Direction[] directions = {right, right.getOpposite(), Direction.UP, Direction.DOWN};
        Map<BlockPos, MachineEntity> tiles = new HashMap<>();
        var queue = new ArrayDeque<BlockPos>();
        tiles.put(origin, start);
        queue.add(origin);
        int min = 0, max = 0, bottom = origin.getY(), top = bottom;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();
            for (Direction direction : directions) {
                BlockPos added = pos.relative(direction);
                if (tiles.containsKey(added) || !level.hasChunkAt(added)) continue;
                if (!(level.getBlockEntity(added) instanceof MachineEntity tile) || !tile.kind().display() || tile.panel().isolated != isolated
                        || tile.getBlockState().getValue(MachineBlock.FACING) != front
                        || !Objects.equals(start.owner(), tile.owner())) continue;
                int column = (added.getX() - origin.getX()) * right.getStepX() + (added.getZ() - origin.getZ()) * right.getStepZ();
                min = Math.min(min, column);
                max = Math.max(max, column);
                bottom = Math.min(bottom, added.getY());
                top = Math.max(top, added.getY());
                if (max - min >= MAX_EDGE || top - bottom >= MAX_EDGE) return Group.single(start);
                tiles.put(added, tile);
                queue.add(added);
            }
        }
        int width = max - min + 1;
        int height = top - bottom + 1;
        if (tiles.size() != width * height) return Group.single(start);
        BlockPos anchor = origin.relative(right, min).above(top - origin.getY());
        return new Group(new Layout(anchor, width, height), List.copyOf(tiles.values()), tiles.get(anchor));
    }

    record Layout(BlockPos anchor, int width, int height) {
        static Layout single(BlockPos pos) { return new Layout(pos.immutable(), 1, 1); }
    }

    record Group(Layout layout, List<MachineEntity> tiles, MachineEntity root) {
        static Group single(MachineEntity display) {
            return new Group(Layout.single(display.getBlockPos()), List.of(display), display);
        }
    }

    static final class Panel {
        private Layout layout;
        private boolean enabled = true;
        private boolean isolated;
        private String text = "";
        private final List<byte[]> images = new ArrayList<>();

        Panel(BlockPos pos) { layout = Layout.single(pos); }
        Layout layout() { return layout; }
        boolean enabled() { return enabled; }
        boolean isBlank() { return text.isBlank() && images.isEmpty(); }
        String text() { return text; }
        List<byte[]> images() { return images; }

        CompoundTag save(boolean includeLayout) {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("Enabled", enabled);
            tag.putBoolean("Isolated", isolated);
            tag.putString("Text", text);
            if (!images.isEmpty()) {
                ListTag frames = new ListTag();
                for (byte[] image : images) frames.add(new ByteArrayTag(image));
                tag.put("Images", frames);
            }
            if (includeLayout) {
                tag.putLong("Anchor", layout.anchor.asLong());
                tag.putInt("Width", layout.width);
                tag.putInt("Height", layout.height);
            }
            return tag;
        }

        void read(CompoundTag tag) {
            enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
            isolated = tag.getBoolean("Isolated");
            text = tag.getString("Text");
            images.clear();
            for (Tag image : tag.getList("Images", Tag.TAG_BYTE_ARRAY)) images.add(((ByteArrayTag) image).getAsByteArray());
            if (tag.contains("Anchor")) layout = new Layout(BlockPos.of(tag.getLong("Anchor")), tag.getInt("Width"), tag.getInt("Height"));
        }
    }
}
