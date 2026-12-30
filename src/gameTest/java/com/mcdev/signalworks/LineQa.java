package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class LineQa {
    private static final boolean ACTIVE = Boolean.getBoolean("signalworks.lineQa");
    private static final BlockPos SITE = new BlockPos(25,-60,25);
    private static int stage, now, next;

    static void link(ServerLevel level, BlockPos a, BlockPos b, int count) {
        var grid = InfrastructureSavedData.load(level);
        for (int i = 0; i < count; i++) grid.connect(new InWorldNode(i,a),new InWorldNode(i,b), CEEWireTypes.COPPER.get());
    }

    static void pair(ServerLevel world, BlockPos start, int span, int design, Direction dir) {
        var end = start.relative(dir,span);
        new LinePlan(design,start,dir).parts.forEach(world::setBlockAndUpdate);
        new LinePlan(design,end,dir).parts.forEach(world::setBlockAndUpdate);
        if (design == 0) {
            link(world,start.above(7),end.above(7),4);
            link(world,start.above(9),end.above(9),3);
            for (int i=0;i<2;i++) SignalworksLab.wire(world,start.above(5),i,end.above(5),i);
        } else for (int side : new int[]{-1,1}) {
            for (int y : new int[]{8,11,14,17}) {
                int dx = (y == 17 ? 1 : y == 11 ? 4 : 3) * side;
                link(world,start.above(y).relative(dir.getClockWise(),dx),end.above(y).relative(dir.getClockWise(),dx),1);
            }
        }
    }

    private static void build(ServerPlayer player) {
        var world = player.serverLevel();
        world.setDayTime(2700);
        player.setNoGravity(true);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        pair(world,SITE,19,0,Direction.NORTH);
        pair(world,SITE.west(17),31,1,Direction.NORTH);
        for (int x=-6;x<=7;x++) for (int y=0;y<4;y++) world.setBlockAndUpdate(SITE.offset(x,y,7),
                (y == 0 ? Blocks.POLISHED_ANDESITE : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState());
        var styles = UtilityBlock.Style.values();
        for (int i=0;i<styles.length;i++) {
            var pos=SITE.offset(i-4,2,6);
            world.setBlockAndUpdate(pos, Signalworks.utility(styles[i]).defaultBlockState());
        }
        for (int i=0;i<4;i++) world.setBlockAndUpdate(SITE.offset(6,i,3),
            BuiltInRegistries.BLOCK.get(ResourceLocation.parse("electroenergetics:concrete_pole")).defaultBlockState());
        move(player,Vec3.atBottomCenterOf(SITE.east(6).above(5).south(8)),143,12);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage < 0 || ++now < next) return;
        var game = Minecraft.getInstance();
        if (now > 1800) throw new IllegalStateException("Line QA timeout " + stage + " " + game.screen);
        switch (stage) {
            case 0 -> { if (create(game,"Line-" + System.currentTimeMillis())) step(1); }
            case 1 -> {
                if (!ready(game)) return;
                var resource = game.getResourceManager().getResource(ResourceLocation.parse("electroenergetics:textures/block/concrete_pole.png")).orElseThrow();
                Signalworks.LOGGER.info("SW_PACK provider={}",resource.sourcePackId());
                if (!resource.sourcePackId().contains("distribution")) throw new IllegalStateException("CEE distribution pack inactive");
                game.options.hideGui=true;
                game.player.setNoGravity(true);
                game.player.setDeltaMovement(Vec3.ZERO);
                run(game, LineQa::build);
                step(70);
            }
            case 2 -> {
                shot(game,"01-poles");
                run(game,p -> move(p,Vec3.atBottomCenterOf(SITE.west(9).above(6).south(14)),154,-3));
                step(40);
            }
            case 3 -> {
                shot(game,"02-towers");
                run(game,p -> move(p,Vec3.atBottomCenterOf(SITE.east(2).above(8).south(2)),135,13));
                step(25);
            }
            case 4 -> {
                shot(game,"03-terminals");
                run(game,p -> move(p,Vec3.atBottomCenterOf(SITE.above(1).south(2)),0,1));
                step(24);
            }
            case 5 -> {
                shot(game,"04-components");
                run(game,p -> {
                    move(p,Vec3.atBottomCenterOf(SITE.east(9).south(1)),180,34);
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Signalworks.LINE_BUILDER.get()));
                });
                game.options.hideGui=false;
                step(35);
            }
            case 6 -> { shot(game,"05-placement"); step(11); }
            case 7 -> { stage=-1; Signalworks.LOGGER.info("Utility line QA passed"); game.stop(); }
        }
    }
    private static void step(int delay) { stage++; next = now + delay; }
}
