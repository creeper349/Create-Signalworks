package com.mcdev.signalworks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

final class FurnaceState {
    static final int CAPACITY = 64;
    static final int RATED = 800;
    static final int FAST = 0, ECO = 1, LIMIT = 2;
    private final MachineEntity machine;
    private final boolean array;
    private final RecipeManager.CachedCheck<SingleRecipeInput, SmeltingRecipe> recipes = RecipeManager.createCheck(RecipeType.SMELTING);
    final ItemStackHandler stock = new ItemStackHandler(6) {
        @Override protected void onContentsChanged(int slot) { recipeRefresh = 0; machine.setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            if (slot >= 3 || !(machine.getLevel() instanceof ServerLevel level)) return true;
            return accepts(stack) && recipes.getRecipeFor(new SingleRecipeInput(stack), level).isPresent();
        }
    };
    private final RangedWrapper input = new RangedWrapper(stock, 0, 3) {
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
    };
    private final RangedWrapper product = new RangedWrapper(stock, 3, 6);
    private final RangedWrapper output = new RangedWrapper(stock, 3, 6) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
    };
    private final CombinedInvWrapper both = new CombinedInvWrapper(input, output);
    private final List<FurnaceState> members = new ArrayList<>();
    private BlockPos controller;
    private long nextScan;
    private long recipeRefresh;
    private boolean ready;
    private long permitUntil;
    private float experience;
    private int progress, duration = 100;
    private String recipe = "";
    private int inputSlot;
    private int cursor;
    private int mode;
    private int limit = 5;
    private int remaining = -1;
    private boolean enabled = true;
    private boolean active;
    private boolean blocked;
    private long produced;
    private double joules;
    private String filter = "";

    FurnaceState(MachineEntity machine) {
        this.machine = machine;
        array = machine.kind() == DeviceKind.FURNACE_ARRAY;
    }

    IItemHandler automation(Direction side) {
        return side == null ? both : side == Direction.DOWN ? output : input;
    }

    private boolean accepts(ItemStack stack) {
        return filter.isEmpty() || filter.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    boolean running() { return active; }
    boolean enabled() { return enabled; }
    boolean blocked() { return blocked; }
    int mode() { return mode; }
    int limit() { return limit; }
    int remaining() { return remaining; }
    long produced() { return produced; }
    double energy() { return joules; }
    double totalWatts() {
        double watts = machine.supply().watts();
        for (var member : members) if (!member.machine.isRemoved()) watts += member.machine.supply().watts();
        return watts;
    }

    int eta() {
        if (!array) return active ? (duration - progress + 19) / 20 : 0;
        return members.stream().filter(FurnaceState::running).mapToInt(FurnaceState::eta).min().orElse(0);
    }

    String filter() { return filter; }
    int members() { return array ? members.size() : 1; }
    int engaged() { return array ? (int) members.stream().filter(FurnaceState::running).count() : active ? 1 : 0; }
    int progress() {
        return array ? members.stream().mapToInt(FurnaceState::progress).max().orElse(0) : progress * 100 / duration;
    }
    int count(boolean products) {
        int first = products ? 3 : 0, sum = 0;
        for (int i = first; i < first + 3; i++) sum += stock.getStackInSlot(i).getCount();
        return sum;
    }

    String itemName() {
        if (array) for (var member : members) if (member.active) return member.itemName();
        var stack = stock.getStackInSlot(inputSlot);
        return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    boolean configure(int op, int value, String text) {
        switch (op) {
            case 0 -> enabled = value != 0;
            case 1 -> mode = Math.clamp(value, FAST, LIMIT);
            case 2 -> limit = Math.clamp(value, 1, CAPACITY);
            case 3 -> remaining = value <= 0 ? -1 : Math.min(value, 1_000_000);
            case 4 -> {
                var id = ResourceLocation.tryParse(text.strip());
                if (!text.isBlank() && (id == null || !BuiltInRegistries.ITEM.containsKey(id))) return false;
                filter = text.isBlank() ? "" : id.toString();
            }
            default -> { return false; }
        }
        nextScan = recipeRefresh = 0;
        if (array) for (var member : members) member.permitUntil = 0;
        machine.setChanged();
        return true;
    }

    void tick(ServerLevel level, ElectricalLoad load) {
        long now = level.getGameTime();
        if (array) {
            if (now >= nextScan) {
                scan(level);
                nextScan = now + 20;
            }
            if (now % 4 == 0) distribute(now);
            active = machine.powered() && enabled && engaged() > 0;
            return;
        }
        FurnaceState parent = null;
        if (controller != null && level.hasChunkAt(controller)) {
            if (level.getBlockEntity(controller) instanceof MachineEntity unit && unit.kind() == DeviceKind.FURNACE_ARRAY
                    && Objects.equals(machine.owner(), unit.owner())) {
                parent = unit.furnace();
            } else controller = null;
        }
        active = false;
        if (load == null) return;
        boolean allowed = controller == null || parent != null && parent.enabled && parent.machine.powered()
                && parent.remaining != 0 && permitUntil >= now;
        boolean available = allowed && enabled && remaining != 0 && machine.powered();
        if (available && (now >= recipeRefresh || progress + 1 >= duration)) {
            ready = prepare(level);
            recipeRefresh = now + 20;
        }
        boolean request = available && ready;
        load.demand(request);
        if (!request || load.supply().watts() < RATED * .9) return;
        active = true;
        double use = load.supply().watts() / 20;
        joules += use;
        if (parent != null) parent.joules += use;
        if (++progress < duration) {
            if (progress % 10 == 0) machine.setChanged();
            return;
        }
        var ingredient = new SingleRecipeInput(stock.getStackInSlot(inputSlot));
        var match = recipes.getRecipeFor(ingredient, level).orElseThrow().value();
        var result = match.assemble(ingredient, level.registryAccess());
        ItemHandlerHelper.insertItemStacked(product, result.copy(), false);
        stock.extractItem(inputSlot, 1, false);
        experience += match.getExperience();
        completed(result.getCount());
        if (parent != null) parent.completed(result.getCount());
        progress = 0;
        boolean finished = remaining == 0 || count(false) == 0 || parent != null && parent.remaining == 0;
        if (finished || parent != null && parent.remaining > 0) permitUntil = 0;
        if (finished) load.demand(false);
    }

    private void completed(int count) {
        produced += count;
        if (remaining > 0) remaining--;
        machine.setChanged();
    }

    private boolean prepare(ServerLevel level) {
        blocked = false;
        for (int i = 0; i < 3; i++) {
            int slot = (inputSlot + i) % 3;
            var stack = stock.getStackInSlot(slot);
            if (stack.isEmpty() || !accepts(stack)) continue;
            var input = new SingleRecipeInput(stack);
            var holder = recipes.getRecipeFor(input, level).orElse(null);
            if (holder == null) continue;
            if (!recipe.equals(holder.id().toString())) {
                recipe = holder.id().toString();
                progress = 0;
            }
            inputSlot = slot;
            duration = Math.max(1, holder.value().getCookingTime() / 2);
            var result = holder.value().assemble(input, level.registryAccess());
            blocked = result.isEmpty() || !ItemHandlerHelper.insertItemStacked(product, result.copy(), true).isEmpty();
            return !blocked;
        }
        progress = 0;
        recipe = "";
        return false;
    }

    private void scan(ServerLevel level) {
        var before = List.copyOf(members);
        members.clear();
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var root = machine.getBlockPos();
        seen.add(root);
        queue.add(root);
        while (!queue.isEmpty() && members.size() < CAPACITY) {
            var next = queue.removeFirst();
            for (var dir : Direction.values()) {
                var pos = next.relative(dir);
                if (!seen.add(pos) || !level.hasChunkAt(pos)) continue;
                if (!(level.getBlockEntity(pos) instanceof MachineEntity unit) || unit.kind() != DeviceKind.ELECTRIC_FURNACE
                        || !Objects.equals(machine.owner(), unit.owner())) continue;
                FurnaceState oven = unit.furnace();
                if (oven.controller != null && !oven.controller.equals(root)) continue;
                if (oven.controller == null) {
                    oven.controller = root;
                    unit.setChanged();
                }
                members.add(oven);
                queue.add(pos);
                if (members.size() == CAPACITY) break;
            }
        }
        for (var former : before) {
            if (former.machine.isRemoved() || members.contains(former) || !root.equals(former.controller)) continue;
            former.controller = null;
            former.machine.setChanged();
        }
    }

    private void distribute(long now) {
        if (!machine.powered()) return;
        int budget = mode == LIMIT ? limit : mode == ECO ? Math.max(1, (count(false) + 7) / 8) : CAPACITY;
        if (!enabled) budget = 0;
        if (remaining >= 0) budget = Math.min(budget, remaining);
        blocked = false;
        for (var oven : members) {
            oven.permitUntil = 0;
            if (oven.machine.isRemoved()) continue;
            for (int i = 0; i < 3; i++) {
                ItemStack stack = oven.product.getStackInSlot(i);
                if (stack.isEmpty()) continue;
                int count = stack.getCount();
                ItemStack rest = ItemHandlerHelper.insertItemStacked(product, stack.copy(), false);
                int moved = count - rest.getCount();
                if (moved > 0) {
                    oven.product.extractItem(i, moved, false);
                    experience += oven.experience;
                    oven.experience = 0;
                }
                if (!rest.isEmpty()) blocked = true;
            }
        }
        if (blocked || budget == 0) return;
        // Reserve existing jobs first, then spread new work round-robin.
        for (int pass = 0; pass <= 1 && budget > 0; pass++) {
            int start = cursor;
            for (int i = 0; i < members.size() && budget > 0; i++) {
                int index = (i + start) % members.size();
                var oven = members.get(index);
                if (oven.machine.isRemoved() || !oven.machine.powered() || !oven.enabled || oven.remaining == 0
                        || oven.permitUntil != 0 || !machine.getBlockPos().equals(oven.controller)) continue;
                boolean empty = oven.count(false) == 0;
                if ((pass == 0) == empty) continue;
                if (empty) {
                    for (int slot = 0; slot < 3; slot++) {
                        var stack = stock.getStackInSlot(slot);
                        if (stack.isEmpty() || !accepts(stack)) continue;
                        if (ItemHandlerHelper.insertItemStacked(oven.input, stack.copyWithCount(1), false).isEmpty()) {
                            stock.extractItem(slot, 1, false);
                            break;
                        }
                    }
                }
                if (oven.count(false) == 0) continue;
                oven.permitUntil = now + 4;
                budget--;
                if (empty) cursor = index + 1;
            }
        }
    }

    void collect(ServerPlayer player) {
        pay(player.serverLevel(), player.position());
    }

    private void pay(ServerLevel level, Vec3 pos) {
        if (experience <= 0) return;
        int whole = (int) experience;
        if (level.random.nextFloat() < experience - whole) whole++;
        if (whole > 0) ExperienceOrb.award(level, pos, whole);
        experience = 0;
        machine.setChanged();
    }

    void drop(ServerLevel level) {
        var pos = machine.getBlockPos();
        for (int i = 0; i < stock.getSlots(); i++) {
            var stack = stock.extractItem(i, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
        pay(level, pos.getCenter());
    }

    void save(CompoundTag root, HolderLookup.Provider registries) {
        var t = new CompoundTag();
        t.put("Items", stock.serializeNBT(registries));
        t.putBoolean("Enabled", enabled);
        t.putInt("Progress", progress);
        t.putInt("Duration", duration);
        t.putInt("Slot", inputSlot);
        t.putString("Recipe", recipe);
        t.putString("Filter", filter);
        t.putInt("Mode", mode);
        t.putInt("Limit", limit);
        t.putInt("Remaining", remaining);
        t.putFloat("XP", experience);
        t.putLong("Produced", produced);
        t.putDouble("Joules", joules);
        if (controller != null) t.putLong("Controller", controller.asLong());
        root.put("Furnace", t);
    }

    void load(CompoundTag root, HolderLookup.Provider registries) {
        if (!root.contains("Furnace")) return;
        var t = root.getCompound("Furnace");
        stock.deserializeNBT(registries, t.getCompound("Items"));
        enabled = t.getBoolean("Enabled");
        progress = t.getInt("Progress");
        duration = Math.max(1, t.getInt("Duration"));
        inputSlot = t.getInt("Slot");
        recipe = t.getString("Recipe");
        filter = t.getString("Filter");
        mode = t.getInt("Mode");
        limit = t.getInt("Limit");
        remaining = t.getInt("Remaining");
        experience = t.getFloat("XP");
        produced = t.getLong("Produced");
        joules = t.getDouble("Joules");
        controller = t.contains("Controller") ? BlockPos.of(t.getLong("Controller")) : null;
    }
}
