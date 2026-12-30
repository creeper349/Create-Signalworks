package com.mcdev.signalworks;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RangedWrapper;

public final class MachineEntity extends BlockEntity {
    private static final int INPUTS = 2;
    private static final int SLOTS = 8;
    private final DisplayWall.Panel panel;
    private final SpeakerState speaker;
    private final FurnaceState furnace;
    private final AutomationState automation;
    private final DataRack rack;
    private ElectricalLoad switchedLoad;
    private RobotEntity chargingRobot;
    private final CameraRig rig = new CameraRig();
    private boolean radioInstalled;
    long nextTurretShot;
    private final ItemStackHandler ammunition = new ItemStackHandler(1) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack item) { return item.is(TurretControl.AMMUNITION); }
    };
    private final ItemStackHandler stock = new ItemStackHandler(SLOTS) {
        @Override
        protected void onContentsChanged(int slot) { setChanged(); }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && stack.is(Items.PAPER) || slot == 1 && stack.is(Items.BOOK);
        }
    };
    private final IItemHandler inputs = new RangedWrapper(stock, 0, INPUTS) {
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
    };
    private final IItemHandler outputs = new RangedWrapper(stock, INPUTS, SLOTS);
    private UUID owner;
    private UUID identity = UUID.randomUUID();
    private String label = "";
    private boolean shared;
    private ElectricalLoad.Supply supply = ElectricalLoad.Supply.OFF;
    private double buffer;
    private int setpoint;
    private int output;
    private PrintJob job;

    MachineEntity(BlockPos pos, BlockState state) {
        super(Signalworks.MACHINE.get(), pos, state);
        panel = new DisplayWall.Panel(pos);
        rack = kind() == DeviceKind.DATA_RACK ? new DataRack(this) : null;
        automation = kind().automation() ? new AutomationState(this) : null;
        furnace = kind().furnace() ? new FurnaceState(this) : null;
        speaker = kind().speaker() ? new SpeakerState() : null;
        radioInstalled = ((MachineBlock) state.getBlock()).kind().wireless();
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, Signalworks.MACHINE.get(), (machine, side) -> {
            if (machine.furnace != null) return machine.furnace.automation(side);
            if (machine.kind().turret()) return machine.ammunition;
            if (!machine.kind().printer()) return null;
            return side == net.minecraft.core.Direction.DOWN ? machine.outputs : machine.inputs;
        });
    }

    DeviceKind kind() { return ((MachineBlock) getBlockState().getBlock()).kind(); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            SignalNetwork.level(server).attach(this);
            if (kind().display()) DisplayWall.refresh(this);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) {
            if (switchedLoad != null) switchedLoad.demand(false);
            if (speaker != null) speaker.stop(server, worldPosition);
            SignalNetwork.detach(server, this);
        }
        super.setRemoved();
    }

    void tick(ServerLevel server) {
        ElectricalLoad load = DevicesSavedData.load(server).getDevice(worldPosition, ElectricalLoad.class);
        supply = load == null ? ElectricalLoad.Supply.OFF : load.supply();
        if (kind() == DeviceKind.ELECTRIC_FURNACE || kind() == DeviceKind.ROBOT_DOCK) switchedLoad = load;
        if (kind() == DeviceKind.ROBOT_DOCK && load != null) dockTick(server, load);
        if (furnace != null) furnace.tick(server, load);
        if (automation != null) automation.tick(server);
        boolean lit = kind() == DeviceKind.ELECTRIC_FURNACE ? furnace.running() : powered()
                && (!kind().display() || panel.enabled()) && (kind() != DeviceKind.SMART_LIGHT || setpoint > 0);
        boolean light = powered() && cameraAvailable() && rig.light();
        if (getBlockState().getValue(MachineBlock.LIT) != lit || getBlockState().getValue(MachineBlock.AUXILIARY) != light) {
            server.setBlock(worldPosition, getBlockState().setValue(MachineBlock.LIT, lit).setValue(MachineBlock.AUXILIARY, light), 2);
        }
        if (kind().display() && (server.getGameTime() + worldPosition.asLong()) % 32 == 0
                && (panel.layout().anchor().equals(worldPosition) || !server.hasChunkAt(panel.layout().anchor()))) DisplayWall.refresh(this);
        if (kind().signalOutput() || kind() == DeviceKind.SMART_LIGHT) applyOutput();
        if (speaker != null) speaker.tick(server, worldPosition, powered());
        if (!powered()) return;
        if (kind() == DeviceKind.CHARGER && buffer < HandsetItem.CAPACITY) {
            buffer = Math.min(HandsetItem.CAPACITY, buffer + supply.watts() / 20.0);
            if (server.getGameTime() % 20 == 0) setChanged();
        }
        if (kind().printer() && job != null) advancePrintJob();
        if (kind().turret()) TurretControl.autoTick(server, this);
    }

    private void dockTick(ServerLevel server, ElectricalLoad load) {
        if (chargingRobot != null && !chargingRobot.accepts(this)) chargingRobot = null;
        if (chargingRobot == null && (server.getGameTime() + worldPosition.asLong()) % 10 == 0) {
            var center = worldPosition.getCenter();
            chargingRobot = server.getEntitiesOfClass(RobotEntity.class, new net.minecraft.world.phys.AABB(worldPosition).inflate(2),
                    bot -> bot.accepts(this)).stream().min(java.util.Comparator.comparingDouble(bot -> bot.distanceToSqr(center))).orElse(null);
        }
        load.demand(chargingRobot != null);
        if (supply.online() && chargingRobot != null) chargingRobot.charge(this, Math.min(kind().watts, supply.watts()) / 20.);
    }

    ElectricalLoad.Supply supply() { return supply; }
    DataRack rack() { return rack; }
    AutomationState automation() { return automation; }
    FurnaceState furnace() { return furnace; }
    boolean powered() {
        return kind() == DeviceKind.ELECTRIC_FURNACE || kind() == DeviceKind.ROBOT_DOCK ? ElectricalLoad.inRange(supply.voltage()) : supply.online();
    }

    void setIdentity(UUID owner, String label) {
        this.owner = owner;
        this.label = limit(label, 48);
        syncIdentity();
        if (kind().display() && level instanceof ServerLevel server) {
            DisplayWall.refresh(this);
            DisplayWall.refreshAround(server, worldPosition);
        }
    }

    private void syncIdentity() {
        if (level instanceof ServerLevel server) SignalNetwork.level(server).attach(this);
        setChanged();
    }

    NetworkIndex.Part part() { return new NetworkIndex.Part(kind(), owner, label, shared, identity, radioInstalled, cameraAvailable(), 0); }

    UUID identity() { return identity; }
    CameraRig rig() { return rig; }
    ItemStackHandler ammunition() { return ammunition; }
    float baseYaw() { return getBlockState().getValue(MachineBlock.FACING).toYRot(); }
    boolean cameraAvailable() { return kind().camera() || kind().turret() && rig.installed(); }
    boolean radioInstalled() { return radioInstalled; }

    void changeRadio(ItemStack card, ServerPlayer player) {
        if (!ownerAccess(player)) { deny(player); return; }
        if (radioInstalled && player.isShiftKeyDown()) {
            removeRadio(player);
            return;
        } else if (!radioInstalled) {
            radioInstalled = true;
            if (!player.getAbilities().instabuild) card.shrink(1);
        }
        syncIdentity();
        tell(player, radioInstalled ? "radio_installed" : "radio_removed");
    }

    void changeCameraModule(ItemStack module, ServerPlayer player) {
        if (!ownerAccess(player)) { deny(player); return; }
        if (rig.installed() && player.isShiftKeyDown()) {
            rig.installed(false);
            rig.light(false);
            if (!player.getAbilities().instabuild) player.getInventory().placeItemBackInInventory(new ItemStack(Signalworks.CAMERA_MODULE.get()));
        } else if (!rig.installed()) {
            rig.installed(true);
            if (!player.getAbilities().instabuild) module.shrink(1);
        }
        syncIdentity();
        syncPanel();
        tell(player, rig.installed() ? "module_installed" : "module_removed");
    }

    void loadAmmo(ItemStack stack, ServerPlayer player) {
        if (!mayUse(player)) { deny(player); return; }
        ItemStack offered = stack.copyWithCount(player.isShiftKeyDown() ? stack.getCount() : 1);
        int accepted = offered.getCount() - ammunition.insertItem(0, offered, false).getCount();
        if (!player.getAbilities().instabuild) stack.shrink(accepted);
        tell(player, "turret_stock", ammunition.getStackInSlot(0).getCount());
    }
    UUID owner() { return owner; }
    DisplayWall.Panel panel() { return panel; }
    SpeakerState speaker() { return speaker; }

    void syncPanel() {
        setChanged();
        if (level instanceof ServerLevel server) {
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return kind().display() || kind().motorized() ? net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this) : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        if (kind().display()) return panel.save(true);
        CompoundTag tag = super.getUpdateTag(registries);
        if (kind().motorized()) rig.save(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        if (kind().display()) panel.read(tag);
        else if (kind().motorized()) rig.read(tag);
        else super.handleUpdateTag(tag, registries);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection,
                             net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        if (kind().display() || kind().motorized()) handleUpdateTag(packet.getTag(), registries);
        else super.onDataPacket(connection, packet, registries);
    }
    String terminalName() { return label.isBlank() ? "Workstation " + worldPosition.toShortString() : label; }

    void rename(ServerPlayer player, ItemStack nameTag) {
        if (!ownerAccess(player)) { deny(player); return; }
        label = limit(nameTag.getHoverName().getString(), 48);
        if (!player.getAbilities().instabuild) nameTag.shrink(1);
        syncIdentity();
        showStatus(player);
    }

    void toggleSharing(ServerPlayer player) {
        if (!ownerAccess(player)) { deny(player); return; }
        shared = !shared;
        syncIdentity();
        tell(player, shared ? "shared" : "private");
    }

    boolean ownerAccess(ServerPlayer player) {
        return owner == null || owner.equals(player.getUUID()) || player.hasPermissions(2);
    }

    boolean mayUse(ServerPlayer player) { return shared || ownerAccess(player); }

    void showStatus(ServerPlayer player) {
        String voltage = String.format(java.util.Locale.ROOT, "%.1f", supply.voltage());
        String current = String.format(java.util.Locale.ROOT, "%.2f", supply.current());
        String watts = String.format(java.util.Locale.ROOT, "%.1f", supply.watts());
        Component name = label.isBlank() ? Component.translatable(kind().translationKey()) : Component.literal(label);
        Component state = Component.translatable(powered() ? "signalworks.online" : "signalworks.no_power");
        tell(player, kind() == DeviceKind.CHARGER ? "charger_status" : "power_status", name, state, voltage, current, watts,
                Math.round(buffer));
    }

    void chargeHandset(ItemStack stack, ServerPlayer player) {
        if (!powered()) { tell(player, "no_power"); return; }
        int oldCharge = HandsetItem.charge(stack);
        int transferred = Math.min((int) buffer, HandsetItem.CAPACITY - oldCharge);
        buffer -= transferred;
        HandsetItem.setCharge(stack, oldCharge + transferred);
        setChanged();
        tell(player, "battery", HandsetItem.percent(stack));
    }

    int output() { return output; }

    int setpoint() { return setpoint; }

    void setOutput(int value) {
        setpoint = Mth.clamp(value, 0, 15);
        setChanged();
        applyOutput();
    }

    private void applyOutput() {
        int next = powered() ? setpoint : 0;
        if (next == output) return;
        output = next;
        var block = getBlockState().getBlock();
        var facing = getBlockState().getValue(MachineBlock.FACING);
        Objects.requireNonNull(level).updateNeighborsAt(worldPosition, block);
        level.updateNeighborsAt(worldPosition.relative(facing), block);
    }

    void loadPrinter(ItemStack stack, ServerPlayer player) {
        if (!mayUse(player)) { deny(player); return; }
        int slot = stack.is(Items.PAPER) ? 0 : 1;
        ItemStack offered = player.isShiftKeyDown() ? stack.copy() : stack.copyWithCount(1);
        int accepted = offered.getCount() - stock.insertItem(slot, offered, false).getCount();
        if (!player.getAbilities().instabuild) stack.shrink(accepted);
        tell(player, "paper_status", stock.getStackInSlot(0).getCount(), stock.getStackInSlot(1).getCount());
    }

    boolean takePrints(ServerPlayer player) {
        if (!mayUse(player)) { deny(player); return true; }
        boolean took = false;
        for (int slot = INPUTS; slot < SLOTS; slot++) {
            ItemStack result = stock.extractItem(slot, 64, false);
            if (result.isEmpty()) continue;
            player.getInventory().placeItemBackInInventory(result);
            took = true;
        }
        if (!took) tell(player, "paper_status", stock.getStackInSlot(0).getCount(), stock.getStackInSlot(1).getCount());
        return true;
    }

    String queuePrint(ServerPlayer player, String text, boolean book) {
        if (job != null) return "printer_busy";
        if (stock.getStackInSlot(book ? 1 : 0).isEmpty()) return book ? "missing_book" : "missing_paper";
        job = new PrintJob(text, player.getGameProfile().getName(), book, book ? 40 : 20);
        setChanged();
        return "print_queued";
    }

    boolean printing() { return job != null; }

    private void advancePrintJob() {
        if (job.ticks > 0) {
            job = new PrintJob(job.text, job.author, job.book, job.ticks - 1);
            if (job.ticks > 0) return;
            setChanged();
        }
        int input = job.book ? 1 : 0;
        if (stock.getStackInSlot(input).isEmpty()) return;
        ItemStack result = job.book ? writtenBook(job) : PrintedNoteItem.create(job.text, job.author);
        for (int slot = INPUTS; slot < SLOTS; slot++) {
            var existing = stock.getStackInSlot(slot);
            if (!existing.isEmpty() && (!ItemStack.isSameItemSameComponents(existing, result) || existing.getCount() >= existing.getMaxStackSize())) continue;
            stock.setStackInSlot(slot, result.copyWithCount(existing.getCount() + 1));
            stock.extractItem(input, 1, false);
            job = null;
            setChanged();
            return;
        }
    }

    static ItemStack writtenBook(PrintJob job) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        String title = limit(job.text.lines().findFirst().orElse("Signalworks"), 32);
        List<Filterable<Component>> pages = new ArrayList<>();
        int at = 0;
        while (at < job.text.length()) {
            int remaining = job.text.codePointCount(at, job.text.length());
            int end = job.text.offsetByCodePoints(at, Math.min(126, remaining));
            int newlines = 0;
            for (int i = at; i < end; i++) {
                if (job.text.charAt(i) == '\n' && ++newlines == 12) { end = i + 1; break; }
            }
            pages.add(Filterable.passThrough(Component.literal(job.text.substring(at, end))));
            at = end;
        }
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), job.author, 0, pages, true));
        return book;
    }

    void dropContents() {
        if (level == null) return;
        if (furnace != null && level instanceof ServerLevel server) furnace.drop(server);
        if (kind().turret()) drop(ammunition.extractItem(0, 64, false));
        if (!kind().printer()) return;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = stock.extractItem(slot, 64, false);
            if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    private void drop(ItemStack stack) {
        if (!stack.isEmpty() && level != null) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
    }


    void dropUpgrades() {
        if (radioInstalled) drop(new ItemStack(Signalworks.RADIO_CARD.get()));
        if (kind().turret() && rig.installed()) drop(new ItemStack(Signalworks.CAMERA_MODULE.get()));
    }

    void removeRadio(ServerPlayer player) {
        if (!ownerAccess(player)) { deny(player); return; }
        radioInstalled = false;
        if (!player.getAbilities().instabuild) player.getInventory().placeItemBackInInventory(new ItemStack(Signalworks.RADIO_CARD.get()));
        syncIdentity();
        tell(player, "radio_removed");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putUUID("Identity", identity);
        tag.putString("Label", label);
        tag.putBoolean("Shared", shared);
        tag.putDouble("ChargerBuffer", buffer);
        tag.putInt("Setpoint", setpoint);
        tag.putBoolean("Radio", radioInstalled);
        if (kind().camera() || kind().turret()) rig.save(tag);
        if (kind().turret()) tag.put("Ammunition", ammunition.serializeNBT(registries));
        if (kind().display()) tag.put("Panel", panel.save(false));
        if (speaker != null) speaker.save(tag);
        if (automation != null) automation.save(tag);
        if (rack != null) rack.save(tag);
        if (furnace != null) furnace.save(tag, registries);
        if (kind().printer()) {
            tag.put("Stock", stock.serializeNBT(registries));
            if (job != null) {
                CompoundTag print = new CompoundTag();
                print.putString("Text", job.text);
                print.putString("Author", job.author);
                print.putBoolean("Book", job.book);
                print.putInt("Ticks", job.ticks);
                tag.put("Job", print);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        if (tag.hasUUID("Identity")) identity = tag.getUUID("Identity");
        label = limit(tag.getString("Label"), 48);
        shared = tag.getBoolean("Shared");
        buffer = Mth.clamp(tag.getDouble("ChargerBuffer"), 0, HandsetItem.CAPACITY);
        setpoint = Mth.clamp(tag.getInt("Setpoint"), 0, 15);
        radioInstalled = tag.contains("Radio") ? tag.getBoolean("Radio") : kind().wireless();
        if (kind().camera() || kind().turret()) rig.read(tag);
        if (kind().turret() && tag.contains("Ammunition")) ammunition.deserializeNBT(registries, tag.getCompound("Ammunition"));
        if (kind().display()) panel.read(tag.getCompound("Panel"));
        if (speaker != null) speaker.load(tag);
        if (automation != null) automation.load(tag);
        if (rack != null) rack.load(tag);
        if (furnace != null) furnace.load(tag, registries);
        if (kind().printer() && tag.contains("Stock")) stock.deserializeNBT(registries, tag.getCompound("Stock"));
        if (kind().printer() && tag.contains("Job")) {
            CompoundTag print = tag.getCompound("Job");
            job = new PrintJob(print.getString("Text"), print.getString("Author"), print.getBoolean("Book"), print.getInt("Ticks"));
        }
    }

    static String limit(String text, int points) {
        int length = text.codePointCount(0, text.length());
        return length <= points ? text : text.substring(0, text.offsetByCodePoints(0, points));
    }

    static void tell(ServerPlayer player, String key, Object... values) {
        player.displayClientMessage(Component.translatable("signalworks." + key, values), true);
    }

    private static void deny(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("signalworks.denied").withStyle(ChatFormatting.RED), true);
    }

    record PrintJob(String text, String author, boolean book, int ticks) { }
}
