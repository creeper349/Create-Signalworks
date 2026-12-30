package com.mcdev.signalworks;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class RobotEntity extends PathfinderMob {
    static final int CAPACITY = 500_000;
    static final EquipmentSlot[] EQUIPMENT = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EntityDataAccessor<Integer> INDICATOR = SynchedEntityData.defineId(RobotEntity.class, EntityDataSerializers.INT);
    final ItemStackHandler cargo = new ItemStackHandler(27) {
        @Override protected void onContentsChanged(int slot) {
            PhoneLifetime.stored(RobotEntity.this, getStackInSlot(slot));
        }
    };
    final RobotJob job = new RobotJob(this);
    final RobotPython program = new RobotPython(this);
    final RobotActions actions = new RobotActions(this);
    private final WorldNetwork.RadioQuery receiver = new WorldNetwork.RadioQuery();
    private UUID owner;
    private double battery = CAPACITY * .5;
    private RadioCoverage radio = RadioCoverage.NONE;
    private int lost;
    private BlockPos dock;
    private int consumption;
    private int workTicks;
    private String status = "idle";
    private boolean charging;

    RobotEntity(EntityType<? extends RobotEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (var slot : EQUIPMENT) setGuaranteedDrop(slot);
    }

    void initialize(UUID id, BlockPos pos) {
        owner = id;
        job.home = pos.immutable();
        yBodyRot = yHeadRot = getYRot();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(INDICATOR, 0);
    }

    int indicator() { return entityData.get(INDICATOR); }
    UUID owner() { return owner; }
    boolean mayUse(ServerPlayer player) { return owner == null || player.getUUID().equals(owner) || player.hasPermissions(2); }
    void claim(ServerPlayer operator) { if (owner == null) owner = operator.getUUID(); }
    int percent() { return (int) Math.ceil(battery * 100 / CAPACITY); }
    int energy() { return (int) battery; }
    int watts() { return consumption; }
    int signal() { return radio.strength(); }
    long route() { return radio.route(); }
    boolean linked() { return battery > 0 && route() != FiberGraph.DISCONNECTED; }
    String status() { return status; }
    void status(String state) { status = state; }
    void work(int watts, int ticks) { consumption = watts; workTicks = ticks; }
    void energy(double joules) { battery = Math.clamp(joules, 0, CAPACITY); }
    String label() { return hasCustomName() ? getCustomName().getString() : "R-" + getStringUUID().substring(0, 6); }

    void bindDock(BlockPos location) { dock = location == null ? null : location.immutable(); }
    BlockPos dock() { return dock; }

    @Override public void setItemSlot(EquipmentSlot slot, ItemStack item) {
        super.setItemSlot(slot, item);
        if (slot.getType() == EquipmentSlot.Type.HAND) PhoneLifetime.stored(this,item);
    }

    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level() instanceof ServerLevel server) {
            SignalNetwork.level(server).addRobot(this);
            for (int i=0; i<cargo.getSlots(); i++) PhoneLifetime.stored(this,cargo.getStackInSlot(i));
            for (var stack:getHandSlots()) PhoneLifetime.stored(this,stack);
        }
    }

    @Override public void onRemovedFromLevel() {
        if (level() instanceof ServerLevel server) {
            var world = SignalNetwork.existing(server);
            if (world != null) world.removeRobot(this);
        }
        super.onRemovedFromLevel();
    }

    boolean accepts(MachineEntity source) {
        return source.getLevel() == level() && isAlive() && battery < CAPACITY && distanceToSqr(source.getBlockPos().getCenter()) <= 5
                && (source.owner() == null || source.owner().equals(owner)) && (dock == null || dock.equals(source.getBlockPos()));
    }

    boolean charge(MachineEntity source, double joules) {
        if (!accepts(source)) return false;
        bindDock(source.getBlockPos());
        energy(battery + joules);
        charging = true;
        return true;
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        var world = SignalNetwork.level(level);
        if (tickCount % 5 == 1) radio = world.sample(receiver, blockPosition());
        if (tickCount % 5 == 1 && (job.busy() || tickCount % 40 == 1)) world.keepRobot(this, battery > 0 && job.busy());
        int draw = workTicks > 0 ? consumption : getNavigation().isDone() ? 10 : 40;
        if (workTicks > 0) workTicks--;
        consumption = draw;
        if (charging && job.returning()) {
            status = "charging";
            getNavigation().stop();
            if (battery >= CAPACITY * .99) job.resume();
        } else if (battery <= 0) {
            getNavigation().stop();
            status = "empty";
            consumption = 0;
        } else {
            if (battery < CAPACITY * .1 && !job.returning() && dock != null) job.recall();
            if (linked()) lost = 0;
            else lost++;
            if (lost > 100 && dock != null && !job.returning() && job.busy()) job.recall();
            if (linked() || job.returning()) job.tick(level);
            else {
                getNavigation().stop();
                status = "no_signal";
            }
        }
        if (!charging || battery < CAPACITY) energy(battery - consumption / 20.0);
        entityData.set(INDICATOR, battery <= 0 ? 0 : charging ? 3 : !linked() ? 1 : 2);
        charging = false;
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
        if (!mayUse(server)) {
            MachineEntity.tell(server, "denied");
            return InteractionResult.CONSUME;
        }
        var held = player.getItemInHand(hand);
        if (held.is(Signalworks.DATA_DRIVE.get())) {
            DataRack.robot(server, this, held);
        } else if (held.is(Signalworks.BATTERY_PACK.get()) && battery < CAPACITY) {
            energy(battery + 100_000);
            held.consume(1, player);
        } else if (held.is(Items.IRON_INGOT) && getHealth() < getMaxHealth()) {
            heal(6);
            held.consume(1, player);
        } else if (held.isEmpty() || held.is(Signalworks.HANDSET.get())) {
            claim(server);
            RobotMenu.open(server, this);
        } else return InteractionResult.PASS;
        return InteractionResult.CONSUME;
    }

    @Override public boolean canAttack(net.minecraft.world.entity.LivingEntity other) {
        return !(other instanceof Player || other instanceof RobotEntity) && super.canAttack(other);
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        for (int i = 0; i < cargo.getSlots(); i++) {
            var stack = cargo.extractItem(i, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) spawnAtLocation(stack);
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("RobotOwner", owner);
        if (dock != null) tag.putLong("Dock", dock.asLong());
        tag.putDouble("RobotCharge", battery);
        tag.put("Cargo", cargo.serializeNBT(registryAccess()));
        job.save(tag);
        program.save(tag);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("RobotOwner")) owner = tag.getUUID("RobotOwner");
        if (tag.contains("Dock")) dock = BlockPos.of(tag.getLong("Dock"));
        if (tag.contains("RobotCharge")) energy(tag.getDouble("RobotCharge"));
        if (tag.contains("Cargo")) cargo.deserializeNBT(registryAccess(), tag.getCompound("Cargo"));
        job.load(tag);
        program.load(tag);
    }
}
