package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import static com.mcdev.signalworks.FixtureBlock.Style.*;
import net.minecraft.client.Minecraft;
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
public final class CableQa {
    private static final boolean ACTIVE = Boolean.getBoolean("signalworks.cableQa");
    private static final BlockPos SITE = new BlockPos(25,-60,25), SOURCE = SITE.east(4).south().above();
    private static int stage, now, next;
    private static volatile MachineEntity pc;

    private static void build(ServerPlayer player) {
        var world = player.serverLevel();
        var wiring = new RoomWiring(world);
        for (int x=-8;x<=8;x++) {
            for (int y=0;y<6;y++) world.setBlockAndUpdate(SITE.offset(x,y,1),
                    (y==0 ? Blocks.POLISHED_DEEPSLATE : Math.abs(x)==5 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.WHITE_CONCRETE).defaultBlockState());
            for (int z=-8;z<=1;z++) world.setBlockAndUpdate(SITE.offset(x,-1,z), Signalworks.fixture(FLOOR_PANEL).defaultBlockState());
        }
        for (int x=-4;x<=4;x++) world.setBlockAndUpdate(SITE.east(x),Signalworks.fixture(OPERATOR_DESK).defaultBlockState());
        var hub = SITE.east(3).above();
        var box = SITE.east(4).above(2);
        var terminal = SITE.above();
        var speaker = SITE.west(4).above();
        var camera = SITE.west(3).above(3);
        world.setBlockAndUpdate(box,Signalworks.utility(UtilityBlock.Style.SERVICE_BOX).defaultBlockState());
        OpticsLab.battery(world,SOURCE);
        wiring.power(SOURCE,box);
        wiring.unit(hub,DeviceKind.SWITCH,Direction.NORTH,"LAN");
        wiring.unit(speaker,DeviceKind.SPEAKER,Direction.NORTH,"AUDIO");
        wiring.unit(camera,DeviceKind.CAMERA,Direction.NORTH,"CAM");
        pc=wiring.unit(terminal,DeviceKind.COMPUTER,Direction.NORTH,"PC");
        world.setBlockAndUpdate(terminal.west(),Signalworks.fixture(DUAL_MONITOR).defaultBlockState());
        world.setBlockAndUpdate(terminal.east(),Signalworks.fixture(KEYBOARD).defaultBlockState());
        int port = 0;
        for (var load : new BlockPos[]{hub,terminal,speaker,camera}) {
            wiring.power(box,load,box.south(),new BlockPos(load.getX(),box.getY(),box.getZ()+1), load.south());
            if (!load.equals(hub)) wiring.data(hub,port++,load,hub.south(),new BlockPos(load.getX(),hub.getY(),hub.getZ()+1),load.south());
        }
        move(player,Vec3.atBottomCenterOf(SITE.north(6)),0,-5);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage < 0 || ++now < next) return;
        var game = Minecraft.getInstance();
        if (now > 1800) throw new IllegalStateException("Conduit QA timeout " + stage + " " + game.screen);
        switch (stage) {
            case 0 -> { if (create(game,"Cable-" + System.currentTimeMillis())) step(1); }
            case 1 -> {
                if (!ready(game)) return;
                game.options.hideGui=true;
                run(game, CableQa::build);
                step(20);
            }
            case 2 -> {
                if (pc == null) return;
                run(game,p -> OpticsLab.power(p.serverLevel(),SOURCE));
                step(55);
            }
            case 3 -> {
                if (!pc.powered()) throw new IllegalStateException("Unpowered workstation " + pc.supply());
                shot(game,"01-flush");
                run(game,p -> p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Signalworks.DIAGNOSTIC.get())));
                step(27);
            }
            case 4 -> {
                shot(game,"02-diagnostics");
                run(game,p -> p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY));
                step(19);
            }
            case 5 -> { shot(game,"03-restored"); step(11); }
            case 6 -> { stage=-1; Signalworks.LOGGER.info("Conduit QA passed"); game.stop(); }
        }
    }
    private static void step(int delay) { stage++; next = now + delay; }
}
