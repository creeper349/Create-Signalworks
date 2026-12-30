package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class PersistenceQa {
    private static final String ROOM = System.getProperty("signalworks.room","Storage");
    private static final BlockPos HUB = new BlockPos(27,-60,22);
    private static final BlockPos SOURCE = HUB.west(4), BOX = HUB.west(2);
    private static final BlockPos PC = HUB.east(2), LCD = HUB.east(4).above(2), ARRAY = HUB.east(7), BASE = HUB.north(3);
    private static int stage, now, next;
    private static boolean reopen;
    private static volatile boolean verified;
    private static int port;

    private static MachineEntity device(RoomWiring rack, BlockPos pos, DeviceKind type) {
        var device = rack.unit(pos,type,Direction.NORTH,type.id);
        rack.power(BOX,pos,BOX.south(),pos.south());
        if (!pos.equals(HUB) && type != DeviceKind.ELECTRIC_FURNACE) rack.data(HUB,port++,pos,HUB.above(),pos.above());
        return device;
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        var rack = new RoomWiring(level);
        OpticsLab.battery(level,SOURCE);
        level.setBlockAndUpdate(BOX,Signalworks.utility(UtilityBlock.Style.SERVICE_BOX).defaultBlockState());
        rack.power(SOURCE,BOX);
        device(rack,HUB,DeviceKind.CORE_SWITCH);
        device(rack,BASE,DeviceKind.BASE_STATION);
        var pc = device(rack,PC,DeviceKind.COMPUTER);
        for (int x=0;x<3;x++) for (int y=0;y<2;y++) {
            var pos = LCD.east(x).below(y);
            level.setBlockAndUpdate(pos.south(),Blocks.WHITE_CONCRETE.defaultBlockState());
            device(rack,pos,DeviceKind.LCD);
        }
        var wall = (MachineEntity)level.getBlockEntity(LCD);
        DisplayWall.refresh(wall);
        DisplayWall.text(wall,"穿墙布线 · 跨区块拼屏");
        var array = device(rack,ARRAY,DeviceKind.FURNACE_ARRAY);
        device(rack,ARRAY.east(),DeviceKind.ELECTRIC_FURNACE);
        device(rack,ARRAY.east(2),DeviceKind.ELECTRIC_FURNACE);
        array.furnace().configure(0,0,"");
        array.furnace().configure(3,3,"");
        array.furnace().automation(Direction.UP).insertItem(0,new ItemStack(Items.RAW_COPPER,5),false);
        var mail = MailStore.of(level.getServer());
        mail.register(pc.identity(),pc.terminalName());
        mail.pair(pc.identity(),SignalNetwork.binding(rack.network,wall.part()),true);
        var bot = RobotRegistration.ROBOT.get().create(level);
        bot.moveTo(Vec3.atBottomCenterOf(LCD.below(2).north(2)));
        bot.initialize(UUID.randomUUID(),bot.blockPosition());
        bot.cargo.setStackInSlot(0,new ItemStack(Items.BRICKS,17));
        level.addFreshEntity(bot);
        bot.program.launch("""
                from signalworks import robot
                print("online")
                for i in range(50):
                    robot.wait(1)
                    print(i)
                """,pc.identity(),true);
        move(player,Vec3.atBottomCenterOf(HUB.east(4).north(9)),0,0);
    }

    private static void check(ServerPlayer player) {
        var level = player.serverLevel();
        var world = SignalNetwork.level(level);
        long route = world.graph().routeAt(HUB.asLong());
        var pc = world.machine(PC.asLong());
        var lcd = world.machine(LCD.asLong());
        var array = world.machine(ARRAY.asLong());
        var state = array.furnace();
        var robot = world.robots.values().stream().findFirst().orElseThrow();
        Signalworks.LOGGER.info("SW_PERSIST reopen={} power={} data={} pc={} route={} wall={} array={} robots={} program={}",
                reopen, world.index.hidden.all().size(), world.index.concealed.size(),pc.supply(),route,lcd.panel().layout(),
                state.members(),world.robots.size(),robot.program.log().replace("\n","/"));
        if (world.index.hidden.all().size()!=26 || world.index.concealed.size()!=9) throw new IllegalStateException("Conduit endpoints missing");
        if (!pc.powered() || !lcd.powered() || !array.powered() || Math.abs(pc.supply().voltage()-220)>2
                || route == FiberGraph.DISCONNECTED || route!=world.routeAt(PC.asLong())
                || route!=world.routeAt(LCD.asLong()) || route!=world.routeAt(ARRAY.asLong())) throw new IllegalStateException("Power or LAN lost");
        var wall = DisplayWall.find(lcd);
        if (wall.tiles().size()!=6 || !wall.root().panel().text().contains("跨区块") || lcd.panel().layout().width()!=3
                || !MailStore.of(level.getServer()).paired(pc.identity(),SignalNetwork.binding(world,lcd.part())))
            throw new IllegalStateException("Panel layout, content or pairing not persistent");
        if (robot.cargo.getStackInSlot(0).getCount()!=17 || !robot.linked() || !robot.program.running()
                || reopen && !robot.program.log().contains("6")) throw new IllegalStateException("Robot checkpoint not running " + robot.program.log());
        if (state.members()!=2 || state.enabled() || state.count(false)!=5 || state.remaining()!=3)
            throw new IllegalStateException("Array config not persistent");
        verified=true;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("signalworks.persistenceQa") || stage<0 || ++now<next) return;
        var game = Minecraft.getInstance();
        if (now>1800) throw new IllegalStateException("Timeout "+stage);
        switch (stage) {
            case 0 -> {
                if (!game.isGameLoadFinished() || game.getOverlay()!=null) return;
                game.options.pauseOnLostFocus=false;
                reopen=Files.isRegularFile(game.gameDirectory.toPath().resolve("saves").resolve(ROOM).resolve("level.dat"));
                if (reopen) game.createWorldOpenFlows().openWorld(ROOM,() -> game.setScreen(new TitleScreen()));
                else create(game,ROOM);
                stage++;
            }
            case 1 -> {
                if (!ready(game)) return;
                if (!reopen) run(game,PersistenceQa::build);
                game.options.hideGui=true;
                next=now+120;
                stage++;
            }
            case 2 -> {
                run(game,PersistenceQa::check);
                stage++;
            }
            case 3 -> {
                if (!verified) return;
                shot(game,reopen ? "02-reopened" : "01-created");
                next=now+12;
                stage++;
            }
            case 4 -> {
                Signalworks.LOGGER.info("Storage QA passed reopen={}",reopen);
                stage=-1;
                game.stop();
            }
        }
    }
}
