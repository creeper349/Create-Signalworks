package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.mojang.logging.LogUtils;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(Signalworks.ID)
public final class Signalworks {
    public static final String ID = "signalworks";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<FurnaceMenu>> FURNACE_MENU =
            MENUS.register("electric_furnace", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(FurnaceMenu::new));
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    private static final DeferredRegister<SimulatedDeviceType<?>> ELECTRICAL_DEVICES =
            DeferredRegister.create(CEERegistries.SIMULATED_DEVICE_TYPE, ID);
    private static final Map<DeviceKind, DeferredHolder<Block, ? extends Block>> DEVICES = new EnumMap<>(DeviceKind.class);

    private static final Map<UtilityBlock.Style, DeferredHolder<Block, UtilityBlock>> UTILITIES = new EnumMap<>(UtilityBlock.Style.class);
    private static final Map<FixtureBlock.Style, DeferredHolder<Block, FixtureBlock>> FIXTURES = new EnumMap<>(FixtureBlock.Style.class);
    static final DeferredHolder<Item, Item> DATA_DRIVE = ITEMS.registerSimpleItem("data_drive", new Item.Properties().stacksTo(1));
    static final DeferredHolder<Item, Item> ACCESS_CARD = ITEMS.registerSimpleItem("access_card", new Item.Properties().stacksTo(1));
    static final DeferredHolder<Item, RobotItem> ROBOT_ITEM = ITEMS.register("robot", RobotItem::new);
    static final DeferredHolder<Item, SurveyScanner> SCANNER = ITEMS.register("scanner", SurveyScanner::new);
    static final DeferredHolder<Item, Item> BLUEPRINT = ITEMS.registerSimpleItem("blueprint", new Item.Properties().stacksTo(1));
    static final DeferredHolder<Item, Item> BATTERY_PACK = ITEMS.registerSimpleItem("battery_pack", new Item.Properties().stacksTo(8));
    static final DeferredHolder<Item, ConduitTool> INSTALLER = ITEMS.register("conduit_reel", ConduitTool::new);
    static final DeferredHolder<Item, LineBuilder> LINE_BUILDER = ITEMS.register("line_builder", LineBuilder::new);
    static final DeferredHolder<Item, DiagnosticTool> DIAGNOSTIC = ITEMS.register("diagnostic_tool", DiagnosticTool::new);
    public static final DeferredHolder<Item, HandsetItem> HANDSET = ITEMS.register("handset",
            () -> new HandsetItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, FiberSpoolItem> FIBER_SPOOL = ITEMS.register("fiber_spool",
            () -> new FiberSpoolItem(new Item.Properties().durability(512)));
    public static final DeferredHolder<Item, Item> CAMERA_MODULE = ITEMS.registerSimpleItem("camera_module");
    public static final DeferredHolder<Item, Item> RADIO_CARD = ITEMS.registerSimpleItem("radio_card");
    public static final DeferredHolder<Item, PrintedNoteItem> NOTE = ITEMS.register("printed_note",
            () -> new PrintedNoteItem(new Item.Properties().stacksTo(16)));
    public static final DeferredHolder<Item, Item> CIRCUIT_BOARD = ITEMS.registerSimpleItem("circuit_board");
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MachineEntity>> MACHINE = ENTITIES.register("machine",
            () -> BlockEntityType.Builder.of(MachineEntity::new, DEVICES.entrySet().stream()
                    .filter(entry -> entry.getKey().poweredDevice())
                    .map(entry -> entry.getValue().get()).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<ElectricalLoad>> LOAD =
            ELECTRICAL_DEVICES.register("load", () -> new SimulatedDeviceType<>(id("load"), ElectricalLoad::new));

    static {
        for (DeviceKind kind : DeviceKind.values()) {
            var block = BLOCKS.register(kind.id, () -> switch (kind) {
                case FIBER -> new FiberBlock();
                case FIBER_JACK -> new FiberJackBlock();
                case TOWER -> new TowerBlock();
                default -> new MachineBlock(kind);
            });
            DEVICES.put(kind, block);
            ITEMS.register(kind.id, () -> kind == DeviceKind.FIBER_JACK ? new FiberJackItem(block.get(), new Item.Properties())
                    : new BlockItem(block.get(), new Item.Properties()));
        }
        for (var style : FixtureBlock.Style.values()) {
            var block = BLOCKS.register(style.id(), () -> new FixtureBlock(style));
            FIXTURES.put(style, block);
            ITEMS.register(style.id(), () -> new BlockItem(block.get(), new Item.Properties()));
        }
        for (var style : UtilityBlock.Style.values()) {
            var block = BLOCKS.register(style.id(), () -> new UtilityBlock(style));
            UTILITIES.put(style, block);
            ITEMS.register(style.id(), () -> new BlockItem(block.get(), new Item.Properties()));
        }
        TABS.register("equipment", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.signalworks"))
                .icon(() -> HANDSET.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    output.accept(HANDSET.get());
                    for (DeviceKind kind : DeviceKind.values()) if (kind != DeviceKind.FIBER && !kind.wireless()) output.accept(block(kind));
                    output.accept(FIBER_SPOOL.get());
                    output.accept(CIRCUIT_BOARD.get());
                    output.accept(RADIO_CARD.get());
                    output.accept(NOTE.get());
                    output.accept(DIAGNOSTIC.get());
                    output.accept(LINE_BUILDER.get());
                    output.accept(INSTALLER.get());
                    output.accept(CAMERA_MODULE.get());
                    output.accept(ROBOT_ITEM.get());
                    output.accept(SCANNER.get());
                    output.accept(BATTERY_PACK.get());
                    output.accept(ACCESS_CARD.get());
                    output.accept(DATA_DRIVE.get());
                    for (var block : UTILITIES.values()) output.accept(block.get());
                    for (var block : FIXTURES.values()) output.accept(block.get());
                }).build());
    }

    public Signalworks(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, SignalConfig.SPEC);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        ELECTRICAL_DEVICES.register(modBus);
        TABS.register(modBus);
        RobotRegistration.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(SignalPackets::register);
        modBus.addListener((net.neoforged.neoforge.event.AddPackFindersEvent event) ->
                event.addPackFinders(id("resourcepacks/distribution"), net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                        Component.translatable("signalworks.cee_style"), net.minecraft.server.packs.repository.PackSource.BUILT_IN, false,
                        net.minecraft.server.packs.repository.Pack.Position.TOP));
        modBus.addListener(MachineEntity::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(HiddenPower::join);
        NeoForge.EVENT_BUS.addListener(HiddenPower::finish);
        NeoForge.EVENT_BUS.addListener(SignalNetwork::onServerStarted);
        NeoForge.EVENT_BUS.addListener(SignalNetwork::onServerTick);
        NeoForge.EVENT_BUS.addListener(SignalNetwork::onServerStopping);
        NeoForge.EVENT_BUS.addListener(SignalNetwork::onLogout);
        NeoForge.EVENT_BUS.addListener(SignalNetwork::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(TerrainEvents::load);
        NeoForge.EVENT_BUS.addListener(TerrainEvents::unload);
        NeoForge.EVENT_BUS.addListener(PhoneLifetime::join);
        NeoForge.EVENT_BUS.addListener(PhoneLifetime::leave);
        NeoForge.EVENT_BUS.addListener(PhoneLifetime::pickup);
        NeoForge.EVENT_BUS.addListener(PhoneLifetime::closeContainer);
        NeoForge.EVENT_BUS.addListener(PhoneLifetime::stopping);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    static UtilityBlock utility(UtilityBlock.Style style) { return UTILITIES.get(style).get(); }

    static Block fixture(FixtureBlock.Style style) { return FIXTURES.get(style).get(); }

    public static Block block(DeviceKind kind) {
        return DEVICES.get(kind).get();
    }
}
