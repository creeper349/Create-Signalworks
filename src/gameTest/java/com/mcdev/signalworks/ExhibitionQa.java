package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import static com.mcdev.signalworks.Hall.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=Signalworks.ID, value=Dist.CLIENT)
public final class ExhibitionQa {
    static final boolean ACTIVE=Boolean.getBoolean("signalworks.exhibitionQa");
    static final String BUILD=System.getProperty("signalworks.museum","full");
    static final String TOUR=System.getProperty("signalworks.tour","overview");
    static final String SAVE="Signalworks-"+BUILD+"-"+System.currentTimeMillis();
    private static int stage,now,delay,index,builder;
    private static HallGrid grid;
    private static HallField field;
    private static final List<Runnable> jobs=new ArrayList<>();
    private static CompletableFuture<Void> running;
    record View(String name, Vec3 eye, Vec3 aim, int time, int waitTicks) {}
    static final List<View> route=new ArrayList<>();

    private static void shot(String name,double x,double y,double z,double ax,double ay,double az) {
        route.add(new View(name,v(x,y,z),v(ax,ay,az),2400,30));
    }

    private static void night(String name,double x,double y,double z,double ax,double ay,double az) {
        route.add(new View(name,v(x,y,z),v(ax,ay,az),15800,47));
    }

    private static void viewpoints() {
        scenes(TOUR);
        if(TOUR.equals("complete")) for (String section:new String[]{"west","east","yard"}) scenes(section);
    }

    private static void scenes(String tour) {
        if (tour.equals("yard")) {
            shot("41-yard",0,3,-24,0,6,-46);
            shot("42-towers",12,8,-33,0,11,-54);
            shot("43-power",27,3.8,-31,26,3,-41);
            shot("44-brush",23,3.5,-35,22.5,3,-40);
            shot("45-line",39,9,-38,30,7,-47);
            shot("46-range",-27,2.62,-29,-27,3,-43);
            shot("47-shot",-29,3.3,-32,-26,2,-41);
            shot("48-campus",40,50,-84,0,5,-15);
            night("49-night",-16,9,-47,0,5,-19);
            return;
        }
        if (tour.equals("east")) {
            shot("31-lab",17,2.62,-3,44,3,-3);
            shot("32-pair",31,3.8,0,31,2,7);
            shot("33-robot",24,2.62,3,25.5,2.14,7);
            shot("34-courier",40,3,2,36,2,7);
            shot("35-factory",29,4,-4,30,2.5,-15);
            shot("36-kiln",26,2.62,-11,25,3.2,-16);
            shot("37-belt",38,3,-6,37,2.7,-13);
            return;
        }
        if (tour.equals("west")) {
            shot("21-gallery",-17,2.62,-3,-44,3,-3);
            shot("22-house",-25,2.62,-4,-26,2.42,1);
            shot("23-living",-30,3,2,-34,3,11);
            shot("24-dining",-41,3,3,-25,2.45,11);
            shot("25-home",-23,2.62,6,-24,2.8,11);
            shot("26-archive",-25,3.5,-6,-32,3,-15);
            shot("27-stack",-33,3,-8,-40,2,-14);
            shot("28-patch",-21,2.62,-12,-21,3,-17);
            return;
        }
        if (tour.equals("entry")) {
            shot("01-arrival",0,2.62,43,0,9,16);
            return;
        }
        shot("01-arrival",0,2.62,43,0,9,16);
        shot("02-facade",25,10,57,0,7,9);
        shot("03-campus",52,54,76,0,5,-4);
        shot("04-lobby",0,2.62,16,0,5,0);
        shot("05-atrium",-7,3,5,1,7,-4);
        shot("06-sky",-5,3,-2,0,21,-4);
        shot("12-lcd",0,3,-7,0,4,-15);
        shot("13-reception",-3,2.62,14,0,2.3,11);
        shot("07-west",-16,3,-3,-35,4,-3);
        shot("08-east",16,3,-3,35,3,-3);
        shot("09-back",4,6,-34,0,5,-16);
        night("10-night-entry",-18,8,50,0,7,9);
        night("11-night-inside",8,3,12,0,6,-8);
    }

    private static void view(ServerPlayer player,View camera) {
        player.serverLevel().setDayTime(camera.time);
        var delta=camera.aim.subtract(camera.eye);
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
        move(player,camera.eye.subtract(0,player.getEyeHeight(),0),yaw,pitch);
    }

    private static void prepare(ServerPlayer player) {
        var world=player.serverLevel();
        var rules=world.getGameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false,player.server);
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false,player.server);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false,player.server);
        rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true,player.server);
        rules.getRule(GameRules.RULE_MOBGRIEFING).set(false,player.server);
        rules.getRule(GameRules.RULE_SPAWN_RADIUS).set(0,player.server);
        world.setDayTime(2400);
        world.setDefaultSpawnPos(p(0,1,43),180);
        player.setNoGravity(true);
        player.getAbilities().flying=true;
        player.onUpdateAbilities();
        move(player,v(0,27,6),180,44);
        var park=new HallGrounds(world);
        var hall=new HallShell(world);
        jobs.add(park::base);
        jobs.add(park::arrival);
        jobs.add(park::north);
        jobs.add(hall::floors);
        jobs.add(hall::front);
        jobs.add(hall::rear);
        jobs.add(hall::dome);
        if (BUILD.equals("shell")) return;
        grid=new HallGrid(player);
        var main=new HallLobby(grid);
        jobs.add(main::backbone);
        jobs.add(main::lobby);
        jobs.add(main::orbit);
        jobs.add(()->grid.welcome.wired(p(8,9,22),DeviceKind.BASE_STATION,S,"B01 正门微站"));
        var west=new HallWest(grid);
        jobs.add(west::living);
        jobs.add(west::archive);
        if (!BUILD.equals("west")) {
            var east=new HallIndustry(grid);
            jobs.add(east::lab);
            jobs.add(east::foundry);
        }
        if (!BUILD.equals("west") && !BUILD.equals("east")) {
            var yard=new HallYard(grid);
            jobs.add(yard::outdoors);
            jobs.add(yard::generator);
            jobs.add(yard::range);
            field=new HallField(grid);
            jobs.add(()->field.chunks(true));
            jobs.add(field::valley);
            jobs.add(field::lake);
            jobs.add(field::station);
        }
        jobs.add(grid::register);
        grid.setup.add(new HallVisitors(grid)::arrive);
        jobs.add(grid::prime);
    }

    private static void icon(Minecraft game) {
        try(var capture=net.minecraft.client.Screenshot.takeScreenshot(game.getMainRenderTarget());
            var image=new com.mojang.blaze3d.platform.NativeImage(64,64,false)) {
            int side=Math.min(capture.getWidth(),capture.getHeight());
            capture.resizeSubRectTo((capture.getWidth()-side)/2,(capture.getHeight()-side)/2,side,side,image);
            image.writeToFile(game.getSingleplayerServer().getWorldScreenshotFile().orElseThrow());
        } catch(java.io.IOException ex) {throw new IllegalStateException(ex);}
    }

    private static void finish(ServerPlayer player) {
        player.serverLevel().setDayTime(2400);
        if(grid!=null) grid.verify();
        if(field!=null) field.chunks(false);
        player.setNoGravity(false);
        player.getAbilities().flying=false;
        player.onUpdateAbilities();
        move(player,v(0,1,43),180,-12);
        player.setRespawnPosition(player.level().dimension(),p(0,1,43),180,true,false);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage<0 || ++now<delay) return;
        var game=Minecraft.getInstance();
        if (now>5200) throw new IllegalStateException("Exhibition timeout "+stage);
        if (running!=null) {
            if (!running.isDone()) return;
            running.join();
            running=null;
        }
        switch(stage) {
            case 0 -> {
                if (!game.isGameLoadFinished() || game.getOverlay()!=null) return;
                game.options.pauseOnLostFocus=false;
                game.options.renderDistance().set(10);
                game.options.simulationDistance().set(7);
                game.options.guiScale().set(3);
                game.options.fov().set(70);
                game.getTutorial().setStep(TutorialSteps.NONE);
                var startingRules = new GameRules();
                startingRules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false,null);
                game.createWorldOpenFlows().createFreshLevel(SAVE,
                        new LevelSettings("信号工坊  |  光网科技馆  0.5",GameType.CREATIVE,false,Difficulty.NORMAL,true,startingRules,WorldDataConfiguration.DEFAULT),
                        new WorldOptions(20261230L,false,false),reg -> reg.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),game.screen);
                Signalworks.LOGGER.info("SW_HALL world={}",SAVE);
                viewpoints();
                next(1);
            }
            case 1 -> {
                if (!ready(game)) return;
                game.options.hideGui=true;
                game.player.setNoGravity(true);
                game.player.setDeltaMovement(Vec3.ZERO);
                var server=game.getSingleplayerServer();
                var id=game.player.getUUID();
                running=server.submit(()->prepare(server.getPlayerList().getPlayer(id)));
                next(20);
            }
            case 2 -> {
                if (builder<jobs.size()) {
                    int i=builder++;
                    running=game.getSingleplayerServer().submit(()->{
                        long start=System.nanoTime();
                        jobs.get(i).run();
                        Signalworks.LOGGER.info("SW_HALL section={} ms={}",i,(System.nanoTime()-start)/1000000);
                    });
                    delay=now+4;
                    return;
                }
                stage=6;
                delay=now+95;
            }
            case 6 -> {
                if (grid!=null) running=game.getSingleplayerServer().submit(grid::prime);
                stage=7;
                delay=now+8;
            }
            case 7 -> {
                if (grid!=null) running=game.getSingleplayerServer().submit(grid::commission);
                stage=3;
                delay=now+16;
            }
            case 3 -> {
                if (index==route.size()) {
                    run(game,ExhibitionQa::finish);
                    next(35);
                    return;
                }
                var pose=route.get(index);
                run(game,p -> view(p,pose));
                delay=now+pose.waitTicks;
                stage=5;
                if(index==0) delay+=36;
            }
            case 4 -> {
                stage=-1;
                Signalworks.LOGGER.info("SW_HALL complete {}",SAVE);
                game.stop();
            }
            case 5 -> {
                var pose=route.get(index++);
                Signalworks.LOGGER.info("SW_HALL view={} eye={} sections={}",pose.name,game.player.getEyePosition(),game.levelRenderer.countRenderedSections());
                PlayLab.shot(game,pose.name);
                if (pose.name.equals("01-arrival")) icon(game);
                stage=3;
                delay=now+2;
            }
        }
    }

    private static void next(int wait) {stage++;delay=now+wait;}
}
