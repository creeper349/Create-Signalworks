package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalworksVisualQa.*;
import static com.mcdev.signalworks.PlayLab.*;
import static com.mcdev.signalworks.SignalworksLab.*;
import static com.mcdev.signalworks.SignalClient.tr;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class IndustryQa {
    private static final boolean ACTIVE = Boolean.getBoolean("signalworks.industryQa");
    private static final BlockPos SITE = new BlockPos(42, -60, 42), BATTERY = SITE.south(6), DESK = SITE.west(2).south(2);
    private static int stage, now, next;
    private static volatile RobotEntity bot;
    private static MachineEntity pc, dispatch;
    private static volatile boolean checked;

    private static void buildRoom(ServerPlayer player) {
        var level = player.serverLevel();
        var grid = InfrastructureSavedData.load(level);
        var hub = SITE.south(5).west(1).above();
        var tower = SITE.south(5).west(3).above(3);
        var array = SITE.south(4).east(1);
        for (int x = -6; x <= 6; x++) for (int z = -3; z <= 7; z++) {
            var tile = x == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE;
            level.setBlockAndUpdate(SITE.offset(x, -1, z), tile.defaultBlockState());
            if (z == 7) for (int h = 0; h <= 3; h++)
                level.setBlockAndUpdate(SITE.offset(x, h, z), (h == 2 ? Blocks.CYAN_TERRACOTTA : Blocks.WHITE_CONCRETE).defaultBlockState());
        }
        OpticsLab.battery(level, BATTERY);
        for (int i = 1; i <= 3; i++) level.setBlockAndUpdate(tower.below(i), Signalworks.block(DeviceKind.TOWER).defaultBlockState());
        level.setBlockAndUpdate(hub.below(), Blocks.SMOOTH_STONE.defaultBlockState());
        add(level, grid, BATTERY, hub, DeviceKind.CORE_SWITCH, Direction.NORTH, player, "Core");
        add(level, grid, BATTERY, DESK, DeviceKind.COMPUTER, Direction.NORTH, player, "PC");
        add(level, grid, BATTERY, tower, DeviceKind.BASE_STATION_LONG, Direction.NORTH, player, "Station");
        add(level, grid, BATTERY, array, DeviceKind.FURNACE_ARRAY, Direction.NORTH, player, "Line A");
        for (int i = 1; i <= 4; i++) add(level, grid, BATTERY, array.east(i), DeviceKind.ELECTRIC_FURNACE, Direction.NORTH, player, "Heater " + i);
        add(level, grid, BATTERY, SITE.south(3), DeviceKind.ROBOT_DOCK, Direction.NORTH, player, "DC 01");
        wire(level, hub, 0, DESK, 0);
        wire(level, hub, 8, tower, 0);
        wire(level, hub, 12, array, 0);
        var robot = RobotRegistration.ROBOT.get().create(level);
        robot.initialize(player.getUUID(), SITE.south(2));
        robot.moveTo(SITE.getX() + .5, SITE.getY(), SITE.getZ() + 2.5, 180, 0);
        robot.setYHeadRot(180);
        robot.setYBodyRot(180);
        robot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_PICKAXE));
        robot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        robot.cargo.setStackInSlot(0, new ItemStack(Items.STONE, 32));
        robot.cargo.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 4));
        robot.cargo.setStackInSlot(2, new ItemStack(Items.OAK_LOG, 16));
        robot.cargo.setStackInSlot(3, new ItemStack(Items.IRON_SWORD));
        robot.setCustomName(Component.literal("Atlas 02"));
        level.addFreshEntity(robot);
        pc = (MachineEntity)level.getBlockEntity(DESK);
        dispatch = (MachineEntity)level.getBlockEntity(array);
        dispatch.furnace().stock.setStackInSlot(0, new ItemStack(Items.RAW_IRON, 64));
        dispatch.furnace().stock.setStackInSlot(1, new ItemStack(Items.RAW_GOLD, 32));
        move(player, Vec3.atBottomCenterOf(SITE.north(1)), 0, 10);
        bot = robot;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage < 0 || ++now < next) return;
        var game = Minecraft.getInstance();
        if (now % 80 == 0) Signalworks.LOGGER.info("Industry QA {} : {}", stage, game.screen);
        if (now > 2000) throw new IllegalStateException("Industry QA timeout " + stage + " screen=" + game.screen);
        switch (stage) {
            case 0 -> { if (create(game, "Industry-" + System.currentTimeMillis())) advance(1); }
            case 1 -> {
                if (!ready(game)) return;
                game.options.hideGui = true;
                run(game, IndustryQa::buildRoom);
                advance(24);
            }
            case 2 -> {
                if (bot == null) return;
                run(game, p -> OpticsLab.power(p.serverLevel(), BATTERY));
                advance(65);
            }
            case 3 -> {
                shot(game, "01-workshop");
                game.options.hideGui = false;
                run(game, p -> RobotMenu.open(p, bot));
                advance(14);
            }
            case 4 -> {
                if (!(game.screen instanceof RobotScreen)) return;
                shot(game, "02-cargo");
                game.screen.onClose();
                advance(8);
            }
            case 5 -> {
                run(game, p -> SignalNetwork.get(p.server).openComputer(p, pc));
                advance(15);
            }
            case 6 -> {
                if (!(game.screen instanceof TerminalScreen screen) || !screen.connected()) return;
                press(screen, tr("fleet"));
                advance(17);
            }
            case 7 -> { press(game.screen, tr("pair")); advance(18); }
            case 8 -> {
                shot(game, "03-robots");
                press(game.screen, Component.literal("Python 3"));
                advance(12);
            }
            case 9 -> {
                var editor = game.screen.children().stream().filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast).findFirst().orElseThrow();
                if (editor.getValue().isBlank()) return;
                var path = game.gameDirectory.toPath().resolve("stock-test.py");
                String original = editor.getValue();
                String file = """
                        from signalworks import robot
                        print("Battery", robot.battery(), "%")
                        print("Front", robot.inspect())
                        for item, n in robot.inventory().items():
                            print(item, n)
                        print("Total", sum(robot.inventory().values()))
                        """;
                try { java.nio.file.Files.writeString(path, "\uFEFF" + file.replace("\n","\r\n")); }
                catch (java.io.IOException ex) { throw new IllegalStateException(ex); }
                game.screen.onFilesDrop(java.util.List.of(path));
                if (!file.equals(editor.getValue())) throw new IllegalStateException("File drop failed");
                var panel = ((TerminalScreen)game.screen).scripts;
                if (!panel.undoImport() || !original.equals(editor.getValue())) throw new IllegalStateException("Undo failed");
                game.screen.onFilesDrop(java.util.List.of(path));
                panel.exportFile();
                try (var scripts = java.nio.file.Files.list(game.gameDirectory.toPath().resolve("signalworks/scripts"))) {
                    var newest = scripts.max(java.util.Comparator.comparingLong(p -> p.toFile().lastModified())).orElseThrow();
                    if (!java.nio.file.Files.readString(newest).equals(file)) throw new IllegalStateException("Wrong exported script");
                } catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
                press(game.screen, tr("py_run"));
                advance(28);
            }
            case 10 -> {
                shot(game, "04-program");
                run(game, player -> {
                    if (!bot.program.log().contains("Battery") || !bot.program.log().contains("Front") || !bot.program.log().contains("Total")) throw new IllegalStateException("Python editor failed: " + bot.program.log());
                    checked = true;
                });
                press(game.screen, tr("back"));
                advance(10);
            }
            case 11 -> {
                if (!checked) return;
                press(game.screen, tr("devices"));
                selectDevice((TerminalScreen)game.screen, "Line A");
                press(game.screen, tr("pair"));
                advance(15);
            }
            case 12 -> { press(game.screen, tr("open_console")); advance(22); }
            case 13 -> {
                shot(game, "05-foundry");
                press(game.screen, tr("kiln_pause"));
                advance(15);
            }
            case 14 -> {
                game.screen.onClose();
                checked = false;
                run(game, p -> {
                    if (dispatch.furnace().enabled() || dispatch.furnace().produced() == 0) throw new IllegalStateException("Remote array command failed");
                    move(p, Vec3.atBottomCenterOf(SITE.south(2).east(2)), 0, 20);
                    checked = true;
                });
                advance(8);
            }
            case 15 -> {
                if (!checked) return;
                run(game, p -> FurnaceMenu.open(p, dispatch));
                advance(15);
            }
            case 16 -> {
                if (!(game.screen instanceof FurnaceScreen)) return;
                shot(game, "06-array");
                game.screen.onClose();
                advance(12);
            }
            case 17 -> {
                stage = -1;
                Signalworks.LOGGER.info("Industry QA passed: 500 W dock, robot inventory + pairing + Python editor, 4-heater dispatch.");
                game.stop();
            }
        }
    }

    private static void advance(int delay) { stage++; next = now + delay; }
}
