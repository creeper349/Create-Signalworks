package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import com.george_vi.electroenergetics.client.WireRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class WirePerfQa {
    private static final boolean ACTIVE = Boolean.getBoolean("signalworks.wirePerfQa");
    private static final String[] VISITS = {"openbent","hiddenbent","openbent","hiddenbent","hiddenbent","openbent","openbent","hiddenbent"};
    private static final List<Long> frames = new ArrayList<>(), dispatch = new ArrayList<>();
    private static int stage, index, now, next;
    private static volatile boolean ready;
    private static long stamp, start;
    private static boolean measuring;

    private static BlockPos site(boolean hidden) { return new BlockPos(hidden ? 520 : 8, -60, 8); }

    private static void build(ServerPlayer player) {
        var world = player.serverLevel();
        var rules = world.getGameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, player.getServer());
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
        world.setDayTime(5500);
        player.setNoGravity(true);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        for (boolean hidden : new boolean[]{false,true}) {
            var lab = new CableLab(world,hidden ? "hiddenbent" : "openbent");
            lab.setup(site(hidden));
        }
        ready = true;
    }

    private static boolean hidden() { return VISITS[index].startsWith("hidden"); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void before(RenderLevelStageEvent event) {
        if (measuring && event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) start = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void after(RenderLevelStageEvent event) {
        if (measuring && event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) dispatch.add(System.nanoTime()-start);
    }

    @SubscribeEvent public static void rendered(RenderFrameEvent.Post event) {
        if (!measuring) return;
        long time = System.nanoTime();
        if (stamp > 0) frames.add(time-stamp);
        stamp = time;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage < 0 || ++now < next) return;
        var game = Minecraft.getInstance();
        if (now > 3600) throw new IllegalStateException("Frame test timeout " + index + " " + game.screen);
        switch (stage) {
            case 0 -> { if (create(game,"Frames-" + System.currentTimeMillis())) stage++; }
            case 1 -> {
                if (!ready(game)) return;
                game.options.hideGui = true;
                run(game, WirePerfQa::build);
                stage++;
                next = now + 60;
            }
            case 2 -> {
                if (!ready) return;
                var origin = site(hidden());
                run(game, p -> move(p, Vec3.atBottomCenterOf(origin.north(6).above(6)),0,27));
                stage++;
                next = now + (index < 2 ? 110 : 68);
            }
            case 3 -> {
                if (!ready(game)) return;
                if (index < 2) shot(game,"frame-" + VISITS[index]);
                next = now + 15;
                stage++;
            }
            case 4 -> {
                frames.clear();
                dispatch.clear();
                measuring = true;
                stamp = 0;
                next = now + 70;
                stage++;
            }
            case 5 -> {
                measuring = false;
                int cables = WireRenderer.getAllConnections().size();
                Signalworks.LOGGER.info("SW_RENDER scene={} trial={} wires={} vsync={} fpsLimit={} frames={} frame_us={} afterEntities_us={}",
                        VISITS[index],index,cables,game.options.enableVsync().get(),game.getWindow().getFramerateLimit(),frames.size(),
                        TestClock.quantiles(frames),TestClock.quantiles(dispatch));
                if (hidden() ? cables!=0 : cables!=146) throw new IllegalStateException("Incorrect CEE wire count " + cables);
                if (++index == VISITS.length) {
                    stage = -1;
                    game.stop();
                } else stage = 2;
            }
        }
    }
}
