package com.mcdev.swprobe;

import static com.mcdev.swprobe.Guest.*;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

final class Tour {
    private static final String ROOM=System.getProperty("signalworks.gallery");
    private static final String MODE=System.getProperty("signalworks.tour","entry");
    private static final BlockPos BASE=new BlockPos(8,-58,8);
    private record Step(String name,int ticks,Consumer<Minecraft> body) {}
    private final Queue<Step> steps=new ArrayDeque<>();
    private boolean started,ready,done;
    private int now,next;
    private CompletableFuture<Void> running;

    static BlockPos p(int x,int y,int z) { return BASE.offset(x,y,z); }

    static void require(boolean good,String message) {
        if (!good) throw new IllegalStateException(message);
    }

    private static String tr(String name) { return Component.translatable("signalworks."+name).getString(); }

    private void doStep(String name,int wait,Consumer<Minecraft> body) {
        steps.add(new Step(name,wait,body));
    }

    private void server(String name,int wait,Consumer<ServerPlayer> task) {
        doStep(name,wait,game->{
            var server=game.getSingleplayerServer();
            var id=game.player.getUUID();
            running=server.submit(()->task.accept(server.getPlayerList().getPlayer(id)));
        });
    }

    private void position(int x,int z,float yaw,float pitch) {
        server("walk "+x+" "+z,24,player->{
            var location=Vec3.atBottomCenterOf(p(x,1,z));
            player.connection.teleport(location.x,location.y,location.z,yaw,pitch);
        });
    }

    private void press(String key,int wait) { doStep(key,wait,game->click(game.screen,tr(key))); }

    private void snap(String name,int wait) { doStep(name,wait,game->shot(game,name)); }

    private void close() { doStep("close",8,game->game.screen.onClose()); }

    private void slot(int i) { doStep("slot "+i,6,game->game.player.getInventory().selected=i); }

    private void use() { doStep("use",20,game->game.gameMode.useItem(game.player,InteractionHand.MAIN_HAND)); }

    private void device(String title) {
        doStep(title,8,game->{
            var search=game.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
            search.setValue(title.split(" ")[0]);
            click(game.screen,title);
        });
    }

    private void hit(BlockPos pos,Direction face,int wait) {
        doStep("activate "+pos.toShortString(),wait,game->{
            var hit=new BlockHitResult(pos.getCenter().relative(face,.44),face,pos,false);
            var result=game.gameMode.useItemOn(game.player,InteractionHand.MAIN_HAND,hit);
            require(result.consumesAction(),"No interaction "+pos+" "+result);
        });
    }

    static CompoundTag data(ServerPlayer player,int x,int y,int z) {
        var be=player.serverLevel().getBlockEntity(p(x,y,z));
        require(be!=null,"Missing machine "+p(x,y,z));
        return be.saveWithoutMetadata(player.registryAccess());
    }

    private void arrival() {
        doStep("check spawn",5,game->{
            var actor=game.player;
            var bag=actor.getInventory();
            var position=actor.blockPosition();
            LOG.info("SW_VISIT user={} spawn={} access={} phone={}", actor.getGameProfile().getName(),position,bag.getItem(2),bag.getItem(0));
            require(actor.getGameProfile().getName().equals("Visitor") && position.equals(p(0,1,43)), "Wrong visitor or spawn");
            var handset=BuiltInRegistries.ITEM.getKey(bag.getItem(0).getItem());
            require(handset.toString().equals("signalworks:handset"),"No guest handset");
            var guide=bag.getItem(1).get(DataComponents.WRITTEN_BOOK_CONTENT).getPages(false);
            int overflow=0;
            for(var page:guide) {
                int n=game.font.split(page,114).size();
                if(n>14) {
                    LOG.warn("SW_VISIT overlong page ({}): {}",n,page.getString().lines().findFirst().orElseThrow());
                    overflow++;
                }
            }
            require(overflow==0 && guide.size()==12,"Guide: "+guide.size()+" overflow="+overflow);
        });
        server("world inspection",6,player->{
            var world=player.serverLevel();
            var moving=world.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,new AABB(p(0,3,-1)).inflate(6),
                    e->e.getType().toString().contains("contraption"));
            int tiles=0;
            for(int x=-3;x<=3;x++)for(int y=3;y<=5;y++) if (world.getBlockState(p(x,y,-15)).getLightEmission(world,p(x,y,-15))==15) tiles++;
            var lamp=data(player,30,2,-40);
            LOG.info("SW_VISIT orbit={} lcd={} lamp={} kit={}",moving.size(),tiles,lamp.getString("Label"),player.getInventory().getItem(1).getHoverName().getString());
            require(!moving.isEmpty() && tiles==21,"Display or sculpture did not reload");
        });
    }

    private void openLetter() {
        doStep("open letter", 5, game -> {
            var target = game.screen.children().stream().filter(EditBox.class::isInstance)
                    .map(EditBox.class::cast).findFirst().orElseThrow();
            require(game.screen.mouseClicked(target.getX() + 10, target.getY() + 32, 0), "Cannot read letter");
        });
    }

    private void checkReply() {
        openLetter();
        snap("08c-welcome", 5);
        press("mail_reply", 6);
        doStep("private draft", 7, game -> {
            var fields = game.screen.children().stream().filter(EditBox.class::isInstance)
                    .map(EditBox.class::cast).toList();
            var recipient = java.util.UUID.fromString(fields.getFirst().getValue());
            require(!recipient.equals(new java.util.UUID(0,0)), "Missing private address");
            var text = new StringBuilder("服务台，你好。以下是我的参观笔记。");
            for (int n = 1; n <= 14; n++)
                text.append("（").append(n).append("）沿中庭向北可到试验场，东侧工坊里有两台作业机器人。");
            text.append("【完】");
            fields.getLast().setValue(text.toString());
            LOG.info("SW_VISIT private reply address={} length={}", recipient, fields.getLast().getValue().length());
        });
        press("send", 20);
        openLetter();
        snap("08d-reading", 4);
        doStep("last page", 6, game -> {
            click(game.screen, "↓");
            for (int i = 0; i < 10; i++) game.screen.mouseScrolled(100, 120, 0, -1);
        });
        snap("08e-end", 6);
        doStep("return to mail", 4, game -> game.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        doStep("draft cleared", 4, game -> {
            var fields = game.screen.children().stream().filter(EditBox.class::isInstance)
                    .map(EditBox.class::cast).toList();
            require(fields.size() == 2 && fields.getLast().getValue().isBlank(), "Mailbox unavailable");
        });
    }

    private void entry() {
        snap("01-visitor",4);
        slot(1);
        use();
        snap("02-guide",6);
        close();
        slot(0);
        use();
        press("mail_inbox",14);
        snap("03-welcome",5);
        openLetter();
        snap("03b-reading", 6);
        press("mail_back", 5);
        press("devices",10);
        device("C01 中庭云台");
        snap("04-camera-control",8);
        press("watch",105);
        snap("05-camera",6);
        cost("camera");
        press("camera_photo",20);
        doStep("fullscreen",35,game->game.screen.keyPressed(GLFW.GLFW_KEY_F,0,0));
        snap("06-full",10);
        doStep("stop fullscreen",5,game->game.screen.keyPressed(GLFW.GLFW_KEY_F,0,0));
        press("stop_watch",14);
        device("C03 机器人云台");
        press("watch",95);
        snap("07-robots",6);
        press("camera_photo",15);
        press("stop_watch",10);
        device("C05 靶场全景");
        press("watch",95);
        snap("08-range",4);
        press("camera_photo",15);
        press("stop_watch",10);
        close();
        doStep("saved photo",3,game->{
            var files=game.gameDirectory.toPath().resolve("screenshots").toFile().list((dir,name)->name.startsWith("signalworks-camera-"));
            require(files!=null && files.length>=3,"No saved photo");
        });
    }

    private void checkLake(String label, boolean loaded) {
        server(label,3,player->{
            var at=p(0,6,-544);
            var level=player.serverLevel();
            var chunks=level.getChunkSource();
            int x=at.getX()>>4,z=at.getZ()>>4;
            int near=0,all=0;
            for(int i=-4;i<=4;i++) for(int j=-4;j<=4;j++) if(chunks.hasChunk(x+i,z+j)) {
                if(Math.abs(i)<=2 && Math.abs(j)<=2) near++;
                all++;
            }
            int bears=level.getEntitiesOfClass(net.minecraft.world.entity.animal.Panda.class,new AABB(at).inflate(24)).size();
            int fish=level.getEntitiesOfClass(net.minecraft.world.entity.animal.Salmon.class,new AABB(at).inflate(24)).size();
            LOG.info("SW_VISIT lake={} player={} distance={} near={} full={} forced={} pandas={} salmon={}",label,
                    player.blockPosition(),Math.round(Math.sqrt(at.distSqr(player.blockPosition()))),
                    near,all,level.getForcedChunks().size(),bears,fish);
            require(player.blockPosition().equals(p(0,1,43)), "Player transported to remote camera");
            require(level.getForcedChunks().isEmpty(),"Unexpected permanent chunk tickets");
            require(loaded ? near==25 && all==81 && bears==2 && fish>0 : all==0 && bears==0,"Remote site "+label);
        });
    }

    private void field() {
        checkLake("cold",false);
        slot(0);
        use();
        press("devices",10);
        if (MODE.equals("compact")) {
            press("mail_inbox", 15);
            snap("08b-mail", 5);
            checkReply();
            press("devices", 10);
        }
        device("C07 湖畔观测");
        press("watch",154);
        checkLake("active",true);
        snap("09-lake",5);
        cost("lake");
        press("camera_photo",16);
        doStep("lake fullscreen",21,game->game.screen.keyPressed(GLFW.GLFW_KEY_F,0,0));
        snap("10-lake-full",7);
        doStep("leave lake",4,game->game.screen.keyPressed(GLFW.GLFW_KEY_F,0,0));
        press("stop_watch",14);
        close();
        doStep("lake cooldown",147,game->{});
        checkLake("released",false);
    }

    private void activateRobot(String id) {
        doStep("open "+id,20,game->click(game.screen,"Python 3"));
        doStep("F5 "+id,23,game->{
            var input=editor(game);
            require(input.getValue().contains(id+" done"),"Missing program "+id+" in "+input.getValue());
            game.screen.keyPressed(GLFW.GLFW_KEY_F5,0,0);
        });
    }

    private static MultiLineEditBox editor(Minecraft game) {
        return game.screen.children().stream().filter(MultiLineEditBox.class::isInstance).map(MultiLineEditBox.class::cast).findFirst().orElseThrow();
    }

    private static int stored(ServerPlayer player,int x,int y,int z,net.minecraft.world.item.Item type) {
        return ((Container)player.serverLevel().getBlockEntity(p(x,y,z))).countItem(type);
    }

    private void robotLab() {
        position(25,3,0,8);
        slot(0);
        use();
        press("fleet",22);
        snap("20-fleet",4);
        activateRobot("R01");
        server("robot lamp",4,actor->{
            var lamp=actor.serverLevel().getBlockState(p(28,2,11));
            require(lamp.getValue(BlockStateProperties.LIT),"R01 did not turn on the status lamp");
        });
        snap("21-script",4);
        press("back",14);
        doStep("next robot",6,game->click(game.screen,"›"));
        activateRobot("R02");
        snap("22-haul",9);
        press("back",10);
        close();
        position(37,3,0,5);
        snap("23-motion",168);
        cost("robots");
        server("deliveries",4,actor->{
            var world=actor.serverLevel();
            var bots=world.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(p(31,1,7)).inflate(15),
                    e->BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("signalworks:robot"));
            int copper=stored(actor,41,1,6,Items.COPPER_INGOT), remaining=stored(actor,33,1,6,Items.COPPER_INGOT);
            LOG.info("SW_VISIT found bots={} arrived={} remaining={}",bots.size(),copper,remaining);
            require(bots.size()==2,"Robot count");
            for(var entity:bots) {
                var state=entity.saveWithoutId(new CompoundTag());
                var py=state.getCompound("Python");
                String program=py.getString("Log");
                String id=entity.getName().getString().substring(0,3);
                LOG.info("SW_VISIT bot={} battery={} owner={} log={}",id,state.getDouble("RobotCharge"),state.getUUID("RobotOwner"),program.replace('\n',' '));
                require(state.getUUID("RobotOwner").equals(actor.getUUID()) && program.contains(id+" done"),"Incomplete delivery "+id);
                if (id.equals("R01")) require(program.lines().filter(line->line.contains("True")).count()==3,"Missing drops: "+program);
            }
            require(copper==8 && remaining==56,"Net movement "+copper);
            for (int z=6;z<=8;z++) require(world.getBlockState(p(27,1,z)).is(Blocks.COBBLESTONE),"Missing rebuilt block");
        });
    }

    private long beltStart, produced, received;
    private final long[] time=new long[4];

    void clock(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if(beltStart==0||received==3) return;
        var actor=event.getServer().getPlayerList().getPlayers().getFirst();
        long t=actor.level().getGameTime()-beltStart;
        var count=data(actor,34,3,-13).getCompound("Furnace").getLong("Produced");
        if(count>produced) {
            time[(int)count]=t;
            produced=count;
        }
        int arrived=stored(actor,42,2,-13,Items.GOLD_INGOT);
        if(arrived>received) {
            LOG.info("SW_VISIT belt ingot={} finished={} stored={} transfer={}",arrived,time[arrived],t,t-time[arrived]);
            received=arrived;
        }
    }

    private void furnaceLab() {
        position(38,-7,173,3);
        slot(0);
        use();
        press("devices",10);
        device("F02 独立电炉");
        press("open_console",20);
        server("start conveyor timing",2,actor->beltStart=actor.level().getGameTime());
        press("kiln_start",16);
        snap("24-belt-control",5);
        press("devices",6);
        device("F01 六炉阵列");
        press("open_console",20);
        press("kiln_start",32);
        snap("25-array-active",18);
        close();
        snap("26-ingot",42);
        snap("26b-transfer",5);
        position(25,-12,180,-5);
        snap("27-array",287);
        cost("production");
        server("product counts",3,actor->{
            var main=data(actor,24,2,-16).getCompound("Furnace");
            var furnace=data(actor,34,3,-13).getCompound("Furnace");
            int delivered=stored(actor,42,2,-13,Items.GOLD_INGOT);
            LOG.info("SW_VISIT iron={} gold={} barrel={} arrayRemaining={} singleRemaining={}",
                main.getLong("Produced"),furnace.getLong("Produced"),delivered,main.getInt("Remaining"),furnace.getInt("Remaining"));
            require(main.getLong("Produced")==6 && furnace.getLong("Produced")==3 && delivered==3,
                "Furnace totals "+main+" "+furnace+" barrel="+delivered);
        });
    }

    private void livingRoom() {
        position(-26,-3,0,3);
        slot(2);
        server("closed",4,actor->require(!open(actor),"Entry already open"));
        hit(p(-27,2,0),Direction.NORTH,22);
        server("opened by card",6,actor->{
            LOG.info("SW_VISIT card={} relay={} door={}",data(actor,-27,2,0).getInt("Setpoint"),data(actor,-26,1,1).getInt("Setpoint"),open(actor));
            require(open(actor),"Visitor card did not open the door");
        });
        snap("30-door",58);
        server("relocked",4,actor->require(!open(actor),"Pulse did not stop"));
        position(-34,3,0,-13);
        snap("31-lounge",10);
        server("presence on",4,actor->{
            LOG.info("SW_VISIT presence={} lamp={}",data(actor,-34,4,6).getInt("Setpoint"),data(actor,-33,4,6).getInt("Setpoint"));
            require(actor.serverLevel().getBlockState(p(-33,4,6)).getValue(BlockStateProperties.LIT),"No local response");
        });
        position(-25,7,0,0);
        slot(0);
        server("presence off",4,actor->require(!actor.serverLevel().getBlockState(p(-33,4,6)).getValue(BlockStateProperties.LIT),"Lamp stuck"));
        use();
        press("devices",10);
        device("A05 生活联动");
        press("io_console",24);
        snap("32-logic",4);
        press("devices",6);
        device("D01 档案柜");
        press("rack_open",24);
        snap("33-files",6);
        close();
        position(-30,-16,180,5);
        slot(5);
        hit(p(-30,2,-17),Direction.SOUTH,15);
        server("portable script",4,actor->{
            var item=actor.getMainHandItem().get(DataComponents.CUSTOM_DATA);
            require(item!=null,"Drive is empty");
            var file=item.copyTag().getCompound("SignalworksFile");
            LOG.info("SW_VISIT drive={} bytes={}",file.getString("Name"),file.getString("Body").length());
            require(file.getString("Body").contains("R01 done"),"Archive contains wrong script");
        });
        position(0,-12,180,-25);
        slot(3);
        for(boolean split:new boolean[]{true,false}) {
            hit(p(0,3,-15),Direction.SOUTH,14);
            server("wall rejoin/split",4,actor->{
                int count=0;
                for(int i=-3;i<=3;i++)for(int j=3;j<=5;j++)
                    if(data(actor,i,j,-15).getCompound("Panel").getBoolean("Isolated")==split) count++;
                LOG.info("SW_VISIT wrench isolated={} count={}",split,count);
                require(count==21,"Wrench changed "+count+" tiles");
            });
            position(0,-8,180,-11);
            snap(split?"34-split":"35-merged",8);
            if(split) position(0,-12,180,-25);
        }
        slot(0);
        use();
        press("devices",11);
        if (MODE.equals("compact")) {
            device("M01 中庭拼屏");
            snap("35b-signage", 5);
        }
        device("P02 纪念票打印");
        doStep("print editor",5,game->editor(game).setValue("光网科技馆  /  SIGNALWORKS\nVisitor   001"));
        if (MODE.equals("compact")) snap("35c-print", 5);
        press("print_note",42);
        press("print_book",64);
        close();
        server("paper and book",4,actor->{
            var list=data(actor,2,2,11).getCompound("Stock").getList("Items",10);
            String inventory=list.toString();
            LOG.info("SW_VISIT printer stock={} note={} book={}",list.size(),inventory.contains("printed_note"),inventory.contains("written_book"));
            require(inventory.contains("printed_note") && inventory.contains("written_book"),"No souvenir "+list);
        });
    }

    private static boolean open(ServerPlayer player) {
        return player.serverLevel().getBlockState(p(-25,1,1)).getValue(BlockStateProperties.OPEN);
    }

    private final java.util.List<Double> launches=new java.util.ArrayList<>();

    void projectile(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof net.minecraft.world.entity.projectile.Snowball ball) {
            launches.add(ball.getDeltaMovement().length());
            LOG.info("SW_VISIT snowball={} speed={} position={}",launches.size(),launches.getLast(),ball.position());
        }
    }

    private void range() {
        position(25,-37,193,-12);
        slot(4);
        hit(p(26,3,-40),Direction.SOUTH,76);
        snap("40-readings",6);
        server("three phase",4,actor->{
            for(int x:new int[]{30,32,34}) {
                var world=actor.serverLevel();
                var pos=p(x,2,-40);
                require(world.getBlockState(pos).getLightEmission(world,pos)==15,"Load failed "+x);
            }
        });
        position(-27,-30,180,-4);
        slot(0);
        use();
        press("devices",10);
        device("T01 雪球炮台");
        if (MODE.equals("compact")) snap("40b-control", 5);
        press("turret_targets",10);
        doStep("filter",4,game->{
            require(editor(game).getValue().equals("minecraft:husk"),"Missing target");
            shot(game,"41-target");
        });
        press("save",16);
        press("watch",86);
        snap("42-turret",3);
        press("turret_fire",24);
        for(int i=0;i<3;i++) doStep("increase",9,game->click(game.screen,"+"));
        press("turret_fire",24);
        snap("43-power",4);
        press("stop_watch",14);
        press("turret_auto",51);
        snap("44-auto",4);
        press("turret_manual",14);
        close();
        server("shots",5,actor->{
            var t=data(actor,-27,2,-34);
            int ammo=t.getCompound("Ammunition").getList("Items",10).getCompound(0).getInt("count");
            LOG.info("SW_VISIT ammo={} launches={} power={} yaw={} pitch={}",ammo,launches.size(),t.getInt("LaunchPower"),t.getFloat("Yaw"),t.getFloat("Pitch"));
            require(launches.size()>2 && ammo==16-launches.size() && t.getInt("LaunchPower")==80
                    && Math.abs(launches.get(0)-1.69)<.03 && Math.abs(launches.get(1)-2.08)<.03,"Power or delivery "+launches);
            require(!t.getBoolean("Automatic") && t.getFloat("Yaw")!=0,"Lock or change mode");
        });
    }

    private void survey() {
        position(0,25,180,-14);
        doStep("open Ponder",14,game->{
            var screen=net.createmod.ponder.foundation.ui.PonderUI.of(game.player.getInventory().getItem(13));
            game.setScreen(screen);
            screen.setComfyReadingEnabled(false);
        });
        doStep("Ponder robot",15,game->{
            var screen=(net.createmod.ponder.foundation.ui.PonderUI)game.screen;
            var scene=screen.getActiveScene();
            LOG.info("SW_VISIT Ponder={} caption={} keys={}",scene.getId(),scene.getTitle(),scene.getKeyframeCount());
            require(scene.getId().getPath().equals("robot_work") && scene.getKeyframeCount()>=4,"Robot Ponder");
            screen.seekToTime(scene.getKeyframeTime(1)+12);
        });
        snap("50-ponder",6);
        doStep("return",40,game->game.setScreen(null));
        if(!net.neoforged.fml.ModList.get().isLoaded("journeymap")) return;
        doStep("open map",50,Tour::map);
        doStep("version notes",20,game->{
            if (game.screen!=null && game.screen.getClass().getSimpleName().equals("AboutScreen"))
                click(game.screen,Component.translatable("jm.common.close").getString());
        });
        doStep("show map",48,game->{if(game.screen==null) map(game);});
        doStep("map stations",6,game->{
            require(game.screen.getClass().getName().equals("journeymap.client.ui.fullscreen.Fullscreen"),"No map");
            shot(game,"51-map");
        });
        close();
    }

    private static void map(Minecraft game) {
            try {
                var managerType=Class.forName("journeymap.client.ui.UIManager");
                var manager=managerType.getField("INSTANCE").get(null);
                var map=managerType.getMethod("getOrOpenFullscreenMap").invoke(manager);
                var type=map.getClass();
                type.getMethod("centerOn",double.class,double.class).invoke(map,8.,1.);
                for (int i=0;i<2;i++) type.getMethod("zoomIn").invoke(map);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private void cost(String duty) {
        server("timings",2,actor->{
            long[] times=Arrays.stream(actor.server.getTickTimesNanos()).filter(n->n>0).sorted().toArray();
            LOG.info("SW_VISIT time={} samples={} medianMs={} p95Ms={} maxMs={}",duty,times.length,
                times[times.length/2]/1e6,times[(int)(.95*times.length)]/1e6,times[times.length-1]/1e6);
        });
    }

    private void plan() {
        arrival();
        if (MODE.equals("compact")) {
            doStep("layout", 2, game -> {
                var win = game.getWindow();
                LOG.info("SW_VISIT layout {}x{} at {}", win.getGuiScaledWidth(), win.getGuiScaledHeight(), win.getGuiScale());
                require(win.getGuiScaledWidth() == 320 && win.getGuiScaledHeight() == 240, "Check dimensions");
            });
            field();
            range();
            robotLab();
            furnaceLab();
            livingRoom();
        }
        if (MODE.equals("monitors")) {
            field();
            entry();
            snap("11-after-monitors", 15);
        }
        if (MODE.equals("field") || MODE.equals("all")) field();
        if (MODE.equals("map") || MODE.equals("all")) survey();
        if (MODE.equals("home") || MODE.equals("all")) livingRoom();
        if (MODE.equals("factory") || MODE.equals("all")) furnaceLab();
        if (MODE.equals("robot") || MODE.equals("all")) robotLab();
        if (MODE.equals("range") || MODE.equals("all")) range();
        if (MODE.equals("entry") || MODE.equals("all")) {
            position(0,43,180,-12);
            slot(0);
            entry();
        }
    }

    void tick(ClientTickEvent.Post event) {
        if (done || ++now<next) return;
        var game=Minecraft.getInstance();
        if(now>6700) throw new IllegalStateException("Visit timeout "+steps.peek()+" "+game.screen);
        if(!started) {
            if(!game.isGameLoadFinished() || game.getOverlay()!=null) return;
            started=true;
            game.options.pauseOnLostFocus=false;
            game.options.renderDistance().set(10);
            game.options.simulationDistance().set(7);
            game.options.fov().set(70);
            game.options.guiScale().set(3);
            game.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            LOG.info("SW_VISIT opening {} task={}",ROOM,MODE);
            game.createWorldOpenFlows().openWorld(ROOM,()->{throw new IllegalStateException("Could not open "+ROOM);});
            return;
        }
        if(!ready) {
            if(game.player==null || game.screen!=null || game.getOverlay()!=null) {
                if(now%100==0) LOG.info("SW_VISIT loading {}",game.screen);
                return;
            }
            ready=true;
            plan();
            doStep("settle",125,instance->{});
            cost("idle");
            next=now+120;
            return;
        }
        if(running!=null) {
            if (!running.isDone()) return;
            running.join();
            running=null;
        }
        if (steps.isEmpty()) {
            done=true;
            LOG.info("SW_VISIT complete {} at {}",MODE,now);
            game.stop();
            return;
        }
        var task=steps.remove();
        LOG.info("SW_VISIT step={} ticks={} screen={}",task.name,now,game.screen==null ? "world" : game.screen.getClass().getSimpleName());
        task.body.accept(game);
        next=now+task.ticks;
    }
}
