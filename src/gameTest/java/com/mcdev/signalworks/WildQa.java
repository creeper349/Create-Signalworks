package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import static com.mcdev.signalworks.SignalworksVisualQa.*;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class WildQa {
    private static final boolean ACTIVE = Boolean.getBoolean("signalworks.wildQa");
    private static final int RADIUS = Integer.getInteger("signalworks.wildRadius",6);
    private static final String NAME = "山林观测站";
    private static final int X = 1256, Z = 2284;
    private static final float PITCH = 19;
    private static final Map<BlockPos, BlockState> reference = new HashMap<>();
    private static int stage, now, next, started;
    private static volatile BlockPos lens;
    private static volatile Vec3 eye;
    private static volatile boolean unloaded;

    private static void build(ServerPlayer player) {
        var world = player.serverLevel();
        var wiring = new RoomWiring(world);
        var rules = world.getGameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, player.getServer());
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, player.getServer());
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, player.getServer());
        rules.getRule(GameRules.RULE_RANDOMTICKING).set(0, player.getServer());
        world.setDayTime(1700);
        world.getChunk(X>>4,Z>>4);
        world.getChunk(X>>4,(Z+22)>>4);
        int height = 63;
        for (int i=-5; i<=5; i++) for (int j=0; j<14; j++)
            height = Math.max(height,world.getHeight(Heightmap.Types.MOTION_BLOCKING,X+i,Z+j));
        var landing = new BlockPos(X,height,Z);
        for (int i=-6; i<=6; i++) for (int j=1; j<=13; j++) {
            var p = landing.offset(i,0,j);
            var border = Math.abs(i)==6 || j==13;
            world.setBlockAndUpdate(p.below(),(border ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.SPRUCE_PLANKS).defaultBlockState());
            if (border) world.setBlockAndUpdate(p,(i%3==0 && j%3==1 ? Blocks.SPRUCE_FENCE : Blocks.OAK_FENCE).defaultBlockState());
            if (Math.abs(i)==6 && (j==4 || j==13)) world.setBlockAndUpdate(p.above(),Blocks.LANTERN.defaultBlockState());
        }
        OpticsLab.mob(world,landing,EntityType.LLAMA,3,9,175);
        OpticsLab.mob(world,landing,EntityType.FOX,-3,8,212);
        OpticsLab.mob(world,landing,EntityType.WOLF,0,10,205);
        lens = landing.above(4);
        var windsock = lens.south(22);
        for (int h = 3; h>=-30; h--) {
            var p = windsock.above(h);
            if (world.getBlockState(p).isSolid()) break;
            world.setBlockAndUpdate(p, (h == 3 ? Blocks.RED_CONCRETE : Blocks.STRIPPED_BIRCH_LOG).defaultBlockState());
        }
        for (int dx=1; dx<=5; dx++) for (int h=2; h<=3; h++)
            world.setBlockAndUpdate(windsock.above(h).east(dx),(dx%2==1 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE).defaultBlockState());
        world.setBlockAndUpdate(lens.above(), Blocks.SMOOTH_QUARTZ.defaultBlockState());
        var source = lens.north(3);
        OpticsLab.battery(world,source);
        var tower = source.above(10);
        var hub = source.above(1);
        var head = wiring.unit(lens, DeviceKind.PTZ_CAMERA,Direction.SOUTH,NAME);
        head.setIdentity(player.getUUID(),NAME);
        head.rig().aim(0,PITCH);
        head.setChanged();
        wiring.unit(hub,DeviceKind.SWITCH,Direction.NORTH,"上行");
        wiring.unit(tower,DeviceKind.BASE_STATION,Direction.SOUTH,"观测站基站");
        wiring.power(source,lens);
        wiring.power(source,hub);
        wiring.power(source,tower);
        wiring.data(hub,0,tower);
        head.changeRadio(new ItemStack(Signalworks.RADIO_CARD.get()),player);
        var sensor = lens.north(2);
        wiring.unit(sensor,DeviceKind.SENSOR,Direction.NORTH,"玩家感应");
        wiring.power(source,sensor);
        var phone = new ItemStack(Signalworks.HANDSET.get());
        HandsetItem.setCharge(phone,600);
        var store = MailStore.of(player.getServer());
        var address = HandsetItem.identity(store,phone,"林区巡查");
        store.pair(address,SignalNetwork.binding(wiring.network,wiring.network.index.at(lens.asLong())),true);
        player.setItemInHand(InteractionHand.MAIN_HAND,phone);
        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        eye = head.rig().eye(lens,head.kind(),head.baseYaw());
        move(player,eye.subtract(0,player.getEyeHeight(),0),0,PITCH);
        Signalworks.LOGGER.info("SW_FOREST eye={} biome={}",eye,world.getBiome(landing).unwrapKey().orElseThrow().location());
    }

    private static void compare(CameraRenderer camera) {
        var world = camera.remoteLevel();
        long errors = reference.entrySet().stream().filter(e -> world.getBlockState(e.getKey()) != e.getValue()).count();
        var renderer = (LevelRenderer) field(CameraRenderer.class,camera,"renderer");
        Signalworks.LOGGER.info("SW_FOREST edgeCompiled={} towards={}",renderer.isSectionCompiled(lens.south(22).above(3)),world.getBlockState(lens.south(22).above(3)));
        if (!renderer.isSectionCompiled(lens.south(22).above(3)) || !world.getBlockState(lens.south(22).above(3)).is(Blocks.RED_CONCRETE))
            throw new IllegalStateException("Visible marker missing at radius "+RADIUS);
        if (reference.size()<256 || errors!=0) throw new IllegalStateException("World differences "+errors+" / "+reference.size());
        for (var type : new EntityType[]{EntityType.FOX,EntityType.WOLF,EntityType.LLAMA}) {
            if (world.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,new AABB(lens).inflate(20),
                    e -> e.getType()==type).isEmpty()) throw new IllegalStateException("Lost animal "+type);
        }
        if (camera.scene().eye().distanceTo(eye)>.01 || camera.scene().delay()<=0 || camera.scene().signal()>=65)
            throw new IllegalStateException("Wireless test requires a weak signal and reference angle");
        Signalworks.LOGGER.info("SW_FOREST samples={} mismatches={} entities=3 chunks={} sections={} signal={} delay={} fps={}",
                reference.size(),errors,camera.loadedChunks(),camera.renderedSections(),camera.scene().signal(),
                camera.scene().delay()*50,NativeCameraFeed.fps(camera.scene().signal()));
    }

    private static CameraRenderer camera(Minecraft game) {
        return game.screen instanceof TerminalScreen screen ? (CameraRenderer)field(TerminalScreen.class,screen,"camera") : null;
    }

    private static boolean away(Minecraft game) {
        if (unloaded) return true;
        run(game,p -> unloaded = p.serverLevel().getChunkSource().getChunkNow(X>>4,Z>>4)==null);
        next = now + 10;
        return false;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE || stage<0 || ++now<next) return;
        var game = Minecraft.getInstance();
        if (now>2600) throw new IllegalStateException("Wild camera timeout " + stage + " " + game.screen);
        if (now%100==0) Signalworks.LOGGER.info("SW_FOREST stage={} screen={}",stage,game.screen);
        switch (stage) {
            case 0 -> {
                if (!game.isGameLoadFinished() || game.getOverlay()!=null) return;
                game.options.pauseOnLostFocus=false;
                game.options.renderDistance().set(RADIUS);
                game.options.simulationDistance().set(5);
                game.options.guiScale().set(3);
                game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                game.createWorldOpenFlows().createFreshLevel("Wilderness-"+System.currentTimeMillis(),
                        new LevelSettings("Wildlife",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                        new WorldOptions(208L,false,false), reg -> reg.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),game.screen);
                step(1);
            }
            case 1 -> {
                if (!ready(game)) return;
                game.options.hideGui=true;
                game.player.setNoGravity(true);
                game.player.setDeltaMovement(Vec3.ZERO);
                run(game,WildQa::build);
                step(150);
            }
            case 2 -> {
                if (eye==null || !ready(game)) return;
                if (game.gameRenderer.getMainCamera().getPosition().distanceTo(eye)>.01) {
                    game.player.setNoGravity(true);
                    game.player.setDeltaMovement(Vec3.ZERO);
                    run(game,p -> move(p,eye.subtract(0,p.getEyeHeight(),0),0,PITCH));
                    next = now+20;
                    return;
                }
                run(game,p -> OpticsLab.power(p.serverLevel(),lens.north(3)));
                step(45);
            }
            case 3 -> {
                if (game.gameRenderer.getMainCamera().getPosition().distanceTo(eye)>.01) throw new IllegalStateException("Player moved");
                for (int x=X-48; x<=X+48; x+=2) for (int z=Z+2; z<=Z+66; z+=2) {
                    if (Math.max(Math.abs((x>>4)-(X>>4)),Math.abs((z>>4)-(Z>>4)))>RADIUS || !game.level.hasChunkAt(new BlockPos(x,64,z))) continue;
                    int y = game.level.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z);
                    for (int h=0; h<3; h++) {
                        var p = new BlockPos(x,y-h,z);
                        reference.put(p,game.level.getBlockState(p));
                    }
                }
                shot(game,"01-player");
                step(9);
            }
            case 4 -> {
                game.options.hideGui=false;
                run(game,p -> {
                    if (((MachineEntity)p.serverLevel().getBlockEntity(lens.north(2))).output() != 15)
                        throw new IllegalStateException("Real player was not detected");
                    var remote = new BlockPos(X-452,207,Z);
                    p.serverLevel().setBlockAndUpdate(remote.below(),Blocks.STONE.defaultBlockState());
                    move(p,Vec3.atBottomCenterOf(remote),180,0);
                    var spawner = lens.north(4);
                    var world = p.serverLevel();
                    world.setBlockAndUpdate(spawner,Blocks.SPAWNER.defaultBlockState());
                    var cage = ((SpawnerBlockEntity)world.getBlockEntity(spawner)).getSpawner();
                    CompoundTag tag = cage.save(new CompoundTag());
                    tag.putShort("Delay",(short)999);
                    cage.load(world,spawner,tag);
                });
                step(175);
            }
            case 5 -> {
                if (!away(game)) return;
                Signalworks.LOGGER.info("SW_FOREST unloaded before watch, distance={}",game.player.position().distanceTo(eye));
                game.gameMode.useItem(game.player,InteractionHand.MAIN_HAND);
                step(8);
            }
            case 6 -> {
                if (!(game.screen instanceof TerminalScreen screen) || !screen.connected()) return;
                Signalworks.LOGGER.info("SW_FOREST initial view={}", field(TerminalScreen.class,screen,"view"));
                press(screen,SignalClient.tr("devices"));
                selectDevice(screen,NAME);
                press(screen,SignalClient.tr("watch"));
                started=now;
                step(1);
            }
            case 7 -> {
                var camera=camera(game);
                if (camera==null || !camera.rendered()) return;
                shot(game,"02-first-frame");
                if (camera.loadedChunks()<25 || camera.clearDistance() > RADIUS*16)
                    throw new IllegalStateException("Frame exposed before nearby terrain");
                Signalworks.LOGGER.info("SW_FOREST first distance={}",camera.clearDistance());
                Signalworks.LOGGER.info("SW_FOREST first frame t={} chunks={} sections={}",now-started,camera.loadedChunks(),camera.renderedSections());
                step(1);
            }
            case 8 -> {
                var camera=camera(game);
                if (camera==null || camera.loadedChunks()<(2*RADIUS+1)*(2*RADIUS+1)) return;
                step(92);
            }
            case 9 -> {
                var camera=camera(game);
                shot(game,"03-wireless");
                camera.saveFrame("04-lens.png");
                compare(camera);
                if (camera.clearDistance() < RADIUS*16) throw new IllegalStateException("Stale cold-start fog");
                run(game,p -> {
                    var world=p.serverLevel();
                    int delay = ((SpawnerBlockEntity)world.getBlockEntity(lens.north(4))).getSpawner().save(new CompoundTag()).getShort("Delay");
                    var sensor=(MachineEntity)world.getBlockEntity(lens.north(2));
                    var net=SignalNetwork.level(world);
                    if (delay!=999 || sensor.output()!=0 || !sensor.powered() || net.graph().routeAt(lens.asLong())!=FiberGraph.DISCONNECTED)
                        throw new IllegalStateException("Camera activated sensor or spawner " + delay + " / " + sensor.output());
                    Signalworks.LOGGER.info("SW_FOREST radio endpoints confirmed, spawner {} sensor {}->{}",delay,15,sensor.output());
                });
                press(game.screen,SignalClient.tr("camera_photo"));
                step(9);
            }
            case 10 -> {
                game.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,0);
                step(30);
            }
            case 11 -> {
                shot(game,"05-expanded");
                unloaded=false;
                game.screen.onClose();
                step(90);
            }
            case 12 -> {
                if (!away(game)) return;
                Signalworks.LOGGER.info("SW_FOREST passed, ticket released");
                stage=-1;
                game.stop();
            }
        }
    }

    private static void step(int ticks) { stage++; next=now+ticks; }
}
