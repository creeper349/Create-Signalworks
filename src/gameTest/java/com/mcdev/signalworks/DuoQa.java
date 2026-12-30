package com.mcdev.signalworks;

import static com.mcdev.signalworks.PlayLab.*;
import static com.mcdev.signalworks.SignalworksVisualQa.*;
import static com.mcdev.signalworks.SignalworksLab.wire;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=Signalworks.ID, value=Dist.CLIENT)
public final class DuoQa {
    private static final int PORT = Integer.getInteger("signalworks.labPort",0);
    private static final Path coordination = Path.of(System.getProperty("signalworks.barrier","."));
    private static final BlockPos SITE = new BlockPos(248,-56,248);
    private static final BlockPos CAMERA = SITE.above(3), RELAY = SITE.offset(-4,1,7), REMOTE = SITE.east(336);
    private static int stage, now, next;
    private static volatile boolean online, other, shared, verified, finished;
    private static volatile ServerPlayer visitor;

    private static void publish(String key) {
        try {
            Files.writeString(coordination.resolve(key),"ok");
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    private static void build(ServerPlayer player) {
        var world = player.serverLevel();
        var sys = new RoomWiring(world);
        var net = sys.network;
        world.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,player.server);
        world.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,player.server);
        world.setDayTime(2500L);
        for (int x=-10;x<=10;x++) for (int z=-3;z<=13;z++) {
            var tile = SITE.offset(x,-1,z);
            var border = Math.abs(x)==10 || z==13;
            world.setBlockAndUpdate(tile,(border ? Blocks.POLISHED_BLACKSTONE : Math.abs(x)==5 ? Blocks.STRIPPED_BIRCH_WOOD :
                    Math.abs(x)>5 ? Blocks.DARK_OAK_PLANKS : z%3==0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE).defaultBlockState());
            if (border) world.setBlockAndUpdate(tile.above(),Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        for (int side : new int[]{-1,1}) for (int i=0;i<5;i++) {
            world.setBlockAndUpdate(SITE.offset(side*6,i,10), (i==4 ? Blocks.SEA_LANTERN : Blocks.STRIPPED_SPRUCE_LOG).defaultBlockState());
            world.setBlockAndUpdate(SITE.offset(side*4,i,8),(i==2 ? Blocks.CYAN_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState());
        }
        for(int x=-4;x<=4;x++) world.setBlockAndUpdate(SITE.offset(x,5,8),Blocks.WAXED_OXIDIZED_CUT_COPPER.defaultBlockState());
        OpticsLab.mob(world,SITE,EntityType.PIG,3,7,156);
        OpticsLab.mob(world,SITE,EntityType.SHEEP,-3,6,190);
        var battery=SITE.north(3);
        var hub=battery.above();
        var tower=battery.above(7);
        var last=REMOTE.north(3);
        OpticsLab.battery(world,battery);
        sys.unit(hub,DeviceKind.SWITCH,Direction.NORTH,"A");
        sys.unit(tower,DeviceKind.BASE_STATION,Direction.SOUTH,"北站");
        world.setBlockAndUpdate(CAMERA.above(),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        var cam=sys.unit(CAMERA,DeviceKind.PTZ_CAMERA,Direction.SOUTH,"协作机位");
        cam.rig().aim(0,19);
        sys.unit(RELAY,DeviceKind.REDSTONE_CONTROLLER,Direction.NORTH,"测试灯");
        world.setBlockAndUpdate(RELAY.north(),Blocks.REDSTONE_LAMP.defaultBlockState());
        for(var endpoint:new BlockPos[]{hub,tower,CAMERA,RELAY}) sys.power(battery,endpoint);
        sys.data(hub,0,tower);
        sys.data(hub,1,CAMERA);
        sys.data(hub,2,RELAY);
        var from=hub;
        for(int i=1;i<=3;i++) {
            var source=battery.east(i*112);
            var node=source.above();
            world.setBlockAndUpdate(source.below(),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            OpticsLab.battery(world,source);
            sys.unit(node,DeviceKind.SWITCH,Direction.NORTH,"B"+i);
            sys.power(source,node);
            wire(world,from,3,node,0);
            from=node;
        }
        var south=last.above(7);
        sys.unit(south,DeviceKind.BASE_STATION,Direction.SOUTH,"南站");
        sys.power(last,south);
        sys.data(from,1,south);
        for (int x=-5;x<=5;x++) for (int z=-2;z<=5;z++)
            world.setBlockAndUpdate(REMOTE.offset(x,-1,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
        equip(player,net);
        move(player,Vec3.atBottomCenterOf(SITE.south(5)),180,-7);
        player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.GOLDEN_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.SPYGLASS));
        try {
            var server = player.server;
            server.setUsesAuthentication(false);
            server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"),PORT);
        } catch (IOException e) { throw new IllegalStateException(e); }
        publish("ready");
        online=true;
    }

    private static void equip(ServerPlayer player, WorldNetwork net) {
        var phone=new ItemStack(Signalworks.HANDSET.get());
        HandsetItem.setCharge(phone,600);
        var mail=MailStore.of(player.server);
        var id=HandsetItem.identity(mail,phone,player.getGameProfile().getName());
        for(var at:new BlockPos[]{CAMERA,RELAY})
            mail.pair(id,SignalNetwork.binding(net,net.index.at(at.asLong())),true);
        player.setItemInHand(InteractionHand.MAIN_HAND,phone);
    }

    private static void step(int pause) {stage++;next=now+pause;}

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (PORT<=0 || !Boolean.getBoolean("signalworks.duoQa") || stage<0 || ++now<next) return;
        var game=Minecraft.getInstance();
        if (now>3250) throw new IllegalStateException("Host timeout "+stage);
        if (now%100==0) Signalworks.LOGGER.info("SW_PAIR host stage={} other={}",stage,other);
        switch (stage) {
            case 0 -> { if(create(game,"Duo")) step(2); }
            case 1 -> {
                if (!ready(game)) return;
                run(game,DuoQa::build);
                step(30);
            }
            case 2 -> {
                if (!online) return;
                if (!other) {
                    run(game,host -> {
                        if (other) return;
                        var guest=host.server.getPlayerList().getPlayerByName("Visitor");
                        if (guest==null) return;
                        var net=SignalNetwork.level(host.serverLevel());
                        move(guest,Vec3.atBottomCenterOf(REMOTE),0,0);
                        equip(guest,net);
                        visitor=guest;
                        other=true;
                        Signalworks.LOGGER.info("SW_PAIR accepted {} from {} m",guest.getUUID(),guest.distanceTo(host));
                    });
                    next=now+5;
                    return;
                }
                step(60);
            }
            case 3 -> {
                game.gameMode.useItem(game.player,InteractionHand.MAIN_HAND);
                step(10);
            }
            case 4 -> {
                if (!(game.screen instanceof TerminalScreen screen) || !screen.connected()) return;
                ((EditBox)field(TerminalScreen.class,screen,"messageBox")).setValue("北站已就绪 · 0719");
                press(screen,SignalClient.tr("send"));
                step(12);
            }
            case 5 -> {
                var screen=(TerminalScreen)game.screen;
                var view=(SignalPackets.View)field(TerminalScreen.class,screen,"view");
                if (view.messages().stream().noneMatch(m -> m.text().contains("签收"))) return;
                shot(game,"01-handshake");
                press(screen,SignalClient.tr("devices"));
                selectDevice(screen,"协作机位");
                press(screen,SignalClient.tr("watch"));
                step(18);
            }
            case 6 -> {
                if (shared) { step(16); return; }
                run(game,host -> {
                    var world=host.serverLevel();
                    var net=SignalNetwork.level(world);
                    if ((int)field(WorldNetwork.class,net,"viewers")!=2) return;
                    if (net.machine(RELAY.asLong()).output()!=15 || !world.getBlockState(RELAY.north()).getValue(RedstoneLampBlock.LIT))
                        throw new IllegalStateException("Redstone control failed");
                    if (visitor.distanceTo(host)<300) throw new IllegalStateException("Players too close");
                    if (!shared) Signalworks.LOGGER.info("SW_PAIR LAN reply OK, concurrent viewers=2, redstone=15, radio handsets active");
                    shared=true;
                });
                next=now+4;
            }
            case 7 -> {
                if (!Files.exists(coordination.resolve("seen"))) return;
                shot(game,"02-shared");
                run(game,host -> {
                    host.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));
                    host.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.AMETHYST_SHARD));
                    move(host,Vec3.atBottomCenterOf(SITE.east(2).south(6)),145,0);
                });
                step(27);
            }
            case 8 -> {
                var screen=(TerminalScreen)game.screen;
                var cam=(CameraRenderer)field(TerminalScreen.class,screen,"camera");
                var player=cam.remoteLevel().getPlayerByUUID(game.player.getUUID());
                if (player==null || !player.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET) || !player.getOffhandItem().is(Items.AMETHYST_SHARD)) return;
                shot(game,"03-updated");
                screen.onClose();
                step(16);
            }
            case 9 -> {
                if (!verified) {
                    run(game,host -> {
                        var net=SignalNetwork.level(host.serverLevel());
                        if ((int)field(WorldNetwork.class,net,"viewers")!=1) return;
                        if (!verified) publish("changed");
                        verified=true;
                    });
                    next=now+3;
                    return;
                }
                step(10);
            }
            case 10 -> {
                if (!finished) {
                    run(game,host -> {
                        var net=SignalNetwork.level(host.serverLevel());
                        finished=(int)field(WorldNetwork.class,net,"viewers")==0 && host.server.getPlayerCount()==1;
                    });
                    next=now+5;
                    return;
                }
                Signalworks.LOGGER.info("SW_PAIR verified 2 -> 1 -> 0 viewers and post-disconnect cleanup");
                stage=-1;
                game.stop();
            }
        }
    }
}
