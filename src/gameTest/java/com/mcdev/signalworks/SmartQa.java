package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalworksVisualQa.*;
import static com.mcdev.signalworks.PlayLab.*;
import static com.mcdev.signalworks.SignalworksLab.*;
import static com.mcdev.signalworks.SignalClient.tr;
import static com.mcdev.signalworks.FixtureBlock.Style.*;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class SmartQa {
    private static final boolean ACTIVE = Boolean.getBoolean("signalworks.smartQa");
    private static final BlockPos SITE = new BlockPos(25, -60, 25), BATTERY = SITE.south(6), DESK = SITE.west(2).south(3).above();
    private static final String[] NAMES = {"P1", "S1", "L1", "R1", "D1"};
    private static final String NOTE = "from signalworks import robot\nprint(robot.position())";
    private static int stage, now, next;
    private static volatile MachineEntity pc;
    private static final MachineEntity[] DEVICES = new MachineEntity[5];
    private static volatile boolean checked;

    private static void buildRoom(ServerPlayer player) {
        var level = player.serverLevel();
        var grid = InfrastructureSavedData.load(level);
        var hub = SITE.south(5).west(1).above();
        var anchor = SITE.south(4);
        for (int x = -6; x <= 6; x++) for (int z = -3; z <= 7; z++) {
            var tile = x == 0 ? VENTED_FLOOR : FLOOR_PANEL;
            level.setBlockAndUpdate(SITE.offset(x, -1, z), Signalworks.fixture(tile).defaultBlockState());
            if (z == 7) for (int h = 0; h <= 4; h++) level.setBlockAndUpdate(SITE.offset(x, h, z),
                    (h == 2 ? Blocks.CYAN_TERRACOTTA : Blocks.WHITE_CONCRETE).defaultBlockState());
        }
        OpticsLab.battery(level, BATTERY);
        for (int x = -5; x <= 4; x++) {
            level.setBlockAndUpdate(SITE.offset(x,0,3), Signalworks.fixture(OPERATOR_DESK).defaultBlockState());
            level.setBlockAndUpdate(SITE.offset(x,3,5), Signalworks.fixture(CABLE_TRAY).defaultBlockState().setValue(FixtureBlock.FACING, Direction.WEST));
        }
        level.setBlockAndUpdate(DESK.west(), Signalworks.fixture(DUAL_MONITOR).defaultBlockState());
        level.setBlockAndUpdate(DESK.west(2), Signalworks.fixture(KEYBOARD).defaultBlockState());
        level.setBlockAndUpdate(SITE.west(3).south(2), Signalworks.fixture(OFFICE_CHAIR).defaultBlockState().setValue(FixtureBlock.FACING, Direction.SOUTH));
        for (int x = -5; x <= -3; x++) for (int h = 0; h <= 2; h++)
            level.setBlockAndUpdate(SITE.offset(x,h,5), Signalworks.fixture(x == -3 ? COOLING_UNIT : SERVER_BAY).defaultBlockState());
        level.setBlockAndUpdate(hub.below(), Signalworks.fixture(SERVER_BAY).defaultBlockState());
        add(level, grid, BATTERY, hub, DeviceKind.CORE_SWITCH, Direction.NORTH, player, "Core");
        add(level, grid, BATTERY, DESK, DeviceKind.COMPUTER, Direction.NORTH, player, "PC");
        wire(level, hub, 0, DESK, 0);
        var machine = (MachineEntity)level.getBlockEntity(DESK);
        var world = SignalNetwork.level(level);
        MailStore.of(player.server).register(machine.identity(), machine.terminalName());
        DeviceKind[] kinds = {DeviceKind.LOGIC_UNIT, DeviceKind.SENSOR, DeviceKind.SMART_LIGHT, DeviceKind.CARD_READER, DeviceKind.DATA_RACK};
        for (int i = 0; i < kinds.length; i++) {
            var pos = DESK.east(i + 1);
            add(level, grid, BATTERY, pos, kinds[i], Direction.NORTH, player, NAMES[i]);
            DEVICES[i] = (MachineEntity)level.getBlockEntity(pos);
            wire(level, hub, 1 + i, pos, 0);
            MailStore.of(player.server).pair(machine.identity(), SignalNetwork.binding(world, world.index.at(pos.asLong())), true);
        }
        DEVICES[1].automation().configure(player, machine.identity(), -9, "");
        move(player, Vec3.atBottomCenterOf(SITE.north(3)), 0, 6);
        pc = machine;
    }

    private static void open(Minecraft game, int index, String command) {
        var screen = (TerminalScreen)game.screen;
        selectDevice(screen, NAMES[index]);
        press(screen, tr(command));
        advance(15);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage < 0 || ++now < next) return;
        var game = Minecraft.getInstance();
        if (now % 80 == 0) Signalworks.LOGGER.info("Smart QA {} : {}", stage, game.screen);
        if (now > 1800) throw new IllegalStateException("Smart QA timeout " + stage + " screen=" + game.screen);
        switch (stage) {
            case 0 -> { if (create(game, "Smart-" + System.currentTimeMillis())) advance(1); }
            case 1 -> {
                if (!ready(game)) return;
                game.options.hideGui = true;
                run(game, SmartQa::buildRoom);
                advance(24);
            }
            case 2 -> {
                if (pc == null) return;
                run(game, p -> OpticsLab.power(p.serverLevel(), BATTERY));
                advance(55);
            }
            case 3 -> {
                shot(game, "01-office");
                game.options.hideGui = false;
                run(game, p -> SignalNetwork.get(p.server).openComputer(p, pc));
                advance(14);
            }
            case 4 -> {
                if (!(game.screen instanceof TerminalScreen screen) || !screen.connected()) return;
                press(screen, tr("devices"));
                open(game, 0, "io_console");
            }
            case 5 -> { press(game.screen, tr("save")); advance(28); }
            case 6 -> {
                shot(game, "02-plc");
                run(game, p -> {
                    if (DEVICES[2].output() != 15) throw new IllegalStateException("Motion rule did not switch light");
                    checked = true;
                });
                press(game.screen, tr("devices"));
                open(game, 1, "io_console");
            }
            case 7 -> { shot(game, "03-detector"); press(game.screen, tr("devices")); open(game, 4, "rack_open"); }
            case 8 -> {
                if (!checked) return;
                game.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue("check.py");
                game.screen.children().stream().filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast).findFirst().orElseThrow().setValue(NOTE);
                press(game.screen, tr("save"));
                advance(18);
            }
            case 9 -> {
                shot(game, "04-storage");
                game.screen.children().stream().filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast).findFirst().orElseThrow().setValue("");
                press(game.screen, tr("rack_get"));
                advance(10);
            }
            case 10 -> {
                var field = game.screen.children().stream().filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast).findFirst().orElseThrow();
                if (!NOTE.equals(field.getValue())) throw new IllegalStateException("Storage download mismatch");
                game.screen.onClose();
                game.options.hideGui = true;
                advance(13);
            }
            case 11 -> { shot(game, "05-linked"); advance(8); }
            case 12 -> {
                stage = -1;
                Signalworks.LOGGER.info("Smart QA passed: motion, logic controller, smart light and program upload/download.");
                game.stop();
            }
        }
    }

    private static void advance(int delay) { stage++; next = now + delay; }
}
