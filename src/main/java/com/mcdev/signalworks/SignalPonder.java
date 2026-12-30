package com.mcdev.signalworks;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class SignalPonder implements PonderPlugin {
    private static final ResourceLocation TOPIC = Signalworks.id("networks");
    private static final BlockPos HUB = new BlockPos(3,1,4), PC = new BlockPos(1,1,1), CELL = new BlockPos(5,1,5);
    record Guide(String id,String items, Consumer<PonderStage> sequence) {
        List<ResourceLocation> components() { return Arrays.stream(items.split(" ")).map(Signalworks::id).toList(); }
    }

    static final List<Guide> GUIDES = List.of(
            new Guide("first_link","fiber_switch core_switch fiber_jack fiber_spool computer diagnostic_tool",SignalPonder::firstLink),
            new Guide("coverage","base_station base_station_medium base_station_long radio_card handset",SignalPonder::coverage),
            new Guide("terminals","charger handset computer",SignalPonder::terminals),
            new Guide("watch","ptz_camera camera radio_card",SignalPonder::watch),
            new Guide("sentry","turret camera_module",SignalPonder::sentry),
            new Guide("display","lcd",SignalPonder::display),
            new Guide("automation","logic_unit sensor smart_light redstone_controller",SignalPonder::automation),
            new Guide("access","card_reader access_card",SignalPonder::access),
            new Guide("printing","printer speaker printed_note",SignalPonder::printing),
            new Guide("storage","data_rack data_drive server_bay",SignalPonder::storage),
            new Guide("smelting","furnace_array electric_furnace",SignalPonder::smelting),
            new Guide("robot_work","robot robot_dock scanner blueprint",SignalPonder::robot),
            new Guide("robot_code","battery_pack robot robot_dock data_drive",SignalPonder::code),
            new Guide("cabling","conduit_reel service_box diagnostic_tool wall_conduit cable_tray",SignalPonder::cabling),
            new Guide("distribution","line_builder concrete_shaft pole_foot band_clamp fiber_crossarm three_phase_arm four_wire_arm service_bracket",SignalPonder::distribution),
            new Guide("pylon","lattice_tower tower_foot angle_column cross_brace diagonal_brace steel_truss suspension_string tension_string pin_insulator cantilever line_builder",SignalPonder::pylon),
            new Guide("alternator","distribution_box diagnostic_tool four_wire_arm",SignalPonder::alternator));

    @SubscribeEvent public static void register(FMLClientSetupEvent event) {
        ModList.get().getModContainerById(Signalworks.ID).orElseThrow()
                .registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        event.enqueueWork(() -> PonderIndex.addPlugin(new SignalPonder()));
    }

    @Override public String getModId() { return Signalworks.ID; }
    @Override public void registerTags(PonderTagRegistrationHelper<ResourceLocation> tags) {
        tags.registerTag(TOPIC).title("Signalworks").description("Power and connect modern homes and factories.")
                .item(Signalworks.HANDSET.get()).addToIndex().register();
        GUIDES.stream().flatMap(g -> g.components().stream()).distinct().forEach(item -> tags.addTagToComponent(item,TOPIC));
    }
    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> scenes) {
        for (var guide : GUIDES) scenes.forComponents(guide.components()).addStoryBoard(guide.id,(builder,util) -> {
            var stage = new PonderStage(guide.id,builder,util);
            guide.sequence.accept(stage);
            builder.markAsFinished();
        },TOPIC);
    }

    private static void firstLink(PonderStage p) {
        var jack = new BlockPos(2,1,2);
        p.reveal(p.util.select().fromTo(3,1,4,5,1,5));
        p.supply(CELL,HUB);
        p.step(3,1,4,"electroenergetics:wire_spool");
        p.reveal(p.one(2,1,2));
        p.fibre(HUB,DeviceKind.SWITCH,4,jack,DeviceKind.FIBER_JACK,4);
        p.step(2,1,2,"fiber_spool");
        p.reveal(p.one(1,1,1));
        p.supply(CELL,PC);
        p.fibre(jack,DeviceKind.FIBER_JACK,4,PC,DeviceKind.COMPUTER,0);
        p.step(1,1,1,"fiber_spool");
        p.reveal(p.util.select().fromTo(5,1,0,5,1,1));
        p.supply(CELL,new BlockPos(5,1,1));
        p.fibre(HUB,DeviceKind.SWITCH,7,new BlockPos(5,1,1),DeviceKind.REDSTONE_CONTROLLER,0);
        p.step(3,1,4,"fiber_spool");
        p.light(5,1,0);
        p.step(1,1,1,"+diagnostic_tool");
        p.step(5,1,1,"diagnostic_tool");
    }

    private static void coverage(PonderStage p) {
        p.all();
        var top = new BlockPos(1,4,5);
        p.fibre(HUB,DeviceKind.SWITCH,0,top,DeviceKind.BASE_STATION,0);
        p.step(1,4,5,"fiber_spool");
        p.path(PonderPalette.BLUE,96,top.getCenter(),new Vec3(5.5,1.5,1.5));
        p.path(PonderPalette.RED,96,top.getCenter(),PC.getCenter());
        p.step(3,2,2,"");
        p.light(5,1,1);
        p.step(5,1,1,"radio_card");
        p.step(1,4,5,"handset");
    }

    private static void terminals(PonderStage p) {
        p.all();
        p.light(4,1,1);
        p.step(4,1,1,"handset");
        p.fibre(HUB,DeviceKind.SWITCH,1,new BlockPos(2,1,1),DeviceKind.COMPUTER,0);
        p.step(2,1,1,"hand");
        p.step(1,3,5,"handset");
        p.light(1,1,1);
        p.step(1,1,1,"minecraft:name_tag");
    }

    private static void watch(PonderStage p) {
        p.all();
        p.step(4,3,4,"ptz_camera");
        p.fibre(HUB,DeviceKind.SWITCH,0,new BlockPos(4,3,4),DeviceKind.PTZ_CAMERA,0);
        p.step(3,1,4,"fiber_spool");
        var lens = new Vec3(4.5,3.55,4.2);
        p.path(PonderPalette.GREEN,120,lens,new Vec3(1,1,1),new Vec3(5,1,1),lens);
        p.scene.rotateCameraY(35);
        p.step(1,1,1,"hand");
        p.scene.world().modifyBlock(new BlockPos(4,3,4),s -> s.setValue(MachineBlock.AUXILIARY,true),false);
        p.scene.effects().indicateSuccess(new BlockPos(2,1,2));
        p.step(4,3,4,"handset");
    }

    private static void sentry(PonderStage p) {
        p.all();
        var turret = new BlockPos(5,1,3);
        p.supply(CELL,turret);
        p.fibre(HUB,DeviceKind.SWITCH,2,turret,DeviceKind.TURRET,0);
        p.step(5,1,3,"camera_module");
        p.step(5,1,3,"minecraft:snowball");
        var target = new BlockPos(5,1,0);
        p.path(PonderPalette.GREEN,80,turret.getCenter(),target.getCenter());
        p.scene.effects().indicateSuccess(target);
        p.step(1,1,1,"hand");
        p.step(5,1,3,"handset");
    }

    private static void display(PonderStage p) {
        p.reveal(p.util.select().fromTo(1,1,5,5,3,5));
        p.reveal(p.util.select().layer(1));
        var left = p.scene.world().showIndependentSection(p.util.select().fromTo(2,2,4,2,3,4),Direction.DOWN);
        p.reveal(p.util.select().fromTo(3,2,4,4,3,4));
        p.step(2,2,4,"lcd");
        p.scene.world().modifyBlocks(p.util.select().fromTo(2,2,4,4,3,4),s -> s.setValue(MachineBlock.LIT,true),false);
        panels(p,true);
        p.step(3,1,4,"conduit_reel");
        panels(p,false);
        p.scene.world().moveSection(left,new Vec3(-.6,0,-.45),12);
        p.step(2,2,4,"create:wrench");
        p.scene.world().moveSection(left,new Vec3(.6,0,.45),12);
        p.scene.idle(14);
        panels(p,true);
        p.scene.overlay().showOutline(PonderPalette.BLUE,"large",p.util.select().fromTo(2,2,4,4,3,4),87);
        p.step(3,2,4,"create:wrench");
    }

    private static void panels(PonderStage p,boolean joined) {
        for (int x=2; x<=4; x++) for (int y=2; y<=3; y++) {
            var pos = new BlockPos(x,y,4);
            p.scene.world().modifyBlockEntity(pos,MachineEntity.class,tile -> {
                var tag = tile.panel().save(true);
                tag.putLong("Anchor", (joined ? new BlockPos(4,3,4) : pos).asLong());
                tag.putInt("Width", joined ? 3 : 1);
                tag.putInt("Height", joined ? 2 : 1);
                tag.putString("Text", joined ? "SIGNALWORKS    /    LCD  3 × 2" : "");
                tile.panel().read(tag);
            });
        }
    }

    private static void automation(PonderStage p) {
        p.all();
        var detector = new BlockPos(5,1,4);
        var logic = new BlockPos(3,1,3);
        p.step(1,1,1,"hand");
        p.path(PonderPalette.INPUT,122,detector.getCenter(),logic.getCenter());
        p.step(5,1,4,"handset");
        p.path(PonderPalette.OUTPUT,158,logic.getCenter(),new Vec3(3.5,1.5,1.5));
        p.step(3,1,3,"handset");
        p.light(3,1,0);
        p.light(1,1,5);
        p.scene.effects().indicateRedstone(new BlockPos(3,1,1));
        p.step(3,1,1,"");
    }

    private static void access(PonderStage p) {
        p.all();
        p.step(4,1,2,"fiber_spool");
        p.step(4,1,2,"+access_card");
        p.light(4,2,3);
        for (int y=1;y<=2;y++) p.scene.world().cycleBlockProperty(new BlockPos(3,y,3),BlockStateProperties.OPEN);
        p.step(4,1,2,"access_card");
        for (int y=1;y<=2;y++) p.scene.world().cycleBlockProperty(new BlockPos(3,y,3),BlockStateProperties.OPEN);
        p.step(1,1,1,"hand");
    }

    private static void printing(PonderStage p) {
        p.all();
        p.step(3,2,2,"minecraft:paper");
        p.fibre(HUB,DeviceKind.SWITCH,2,new BlockPos(3,1,2),DeviceKind.PRINTER,0);
        p.step(1,1,1,"hand");
        p.scene.world().createItemEntity(new Vec3(3.5,1.7,1.8),new Vec3(0,.1,-.05),PonderStage.item("printed_note"));
        p.step(3,1,2,"hand");
        p.light(5,1,2);
        p.step(5,1,2,"handset");
    }

    private static void storage(PonderStage p) {
        p.all();
        p.fibre(new BlockPos(1,1,4),DeviceKind.CORE_SWITCH,6,new BlockPos(4,1,4),DeviceKind.DATA_RACK,0);
        p.step(4,1,4,"fiber_spool");
        p.step(1,1,1,"hand");
        p.step(4,1,4,"data_drive");
        p.light(4,1,4);
        p.step(1,1,1,"handset");
    }

    private static void smelting(PonderStage p) {
        p.all();
        p.supply(CELL,new BlockPos(4,1,3));
        p.step(4,1,3,"electroenergetics:wire_spool");
        p.scene.overlay().showOutline(PonderPalette.BLUE,"bank",p.util.select().fromTo(3,1,3,4,2,3),90);
        p.step(2,1,3,"furnace_array");
        p.scene.world().createItemEntity(new Vec3(2.5,3.8,3.5),Vec3.ZERO,PonderStage.item("minecraft:raw_iron"));
        p.step(2,2,3,"minecraft:raw_iron");
        for (int x = 3; x <= 4; x++) for (int y = 1; y <= 2; y++) p.light(x,y,3);
        p.scene.world().createItemEntity(new Vec3(2.5,1.8,2.7),Vec3.ZERO,PonderStage.item("minecraft:iron_ingot"));
        p.step(1,1,1,"hand");
    }

    private static void robot(PonderStage p) {
        p.all();
        p.light(2,1,4);
        p.path(PonderPalette.BLUE,100,new Vec3(1.5,3.5,5.5),new Vec3(3.5,2,2.5));
        p.step(2,1,4,"electroenergetics:wire_spool");
        p.robot(new BlockPos(3,1,2));
        p.step(3,1,2,"robot");
        p.scene.overlay().showOutline(PonderPalette.BLUE,"mine",p.util.select().fromTo(5,1,2,5,2,2),84);
        p.step(5,2,2,"scanner");
        p.mine(5,2,2);
        p.mine(5,1,2);
        p.step(3,1,2,"minecraft:iron_ingot");
    }

    private static void code(PonderStage p) {
        p.all();
        p.robot(new BlockPos(4,1,2));
        p.step(1,1,1,"hand");
        p.step(5,1,2,"");
        p.mine(5,1,2);
        p.scene.effects().indicateSuccess(new BlockPos(4,1,2));
        p.step(4,1,2,"");
        p.path(PonderPalette.INPUT,96,new Vec3(4.5,1.5,2.5),new Vec3(2.5,1.5,4.5));
        p.step(2,1,4,"data_drive");
    }

    private static void cabling(PonderStage p) {
        p.all();
        p.step(5,2,3,"conduit_reel");
        var a = new Vec3(5.5,2.5,3.85);
        var b = new Vec3(1.5,2.5,4);
        var c = new Vec3(3.5,1.5,3);
        p.path(PonderPalette.FAST,96,a,new Vec3(5.5,2.5,4.5),new Vec3(1.5,2.5,4.5),b);
        p.step(3,2,4,"conduit_reel");
        p.path(PonderPalette.GREEN,76,c,new Vec3(1.5,1.5,3),b);
        p.step(1,2,3,"conduit_reel");
        p.scene.rotateCameraY(60);
        p.path(PonderPalette.FAST,100,a,b);
        p.path(PonderPalette.GREEN,100,c,b);
        p.step(5,2,3,"diagnostic_tool");
    }

    private static void distribution(PonderStage p) {
        p.reveal(p.util.select().layer(1));
        p.step(3,1,3,"+line_builder");
        for(int y=2;y<=5;y++) p.reveal(p.util.select().layer(y));
        p.step(3,5,3,"line_builder");
        p.scene.rotateCameraY(75);
        p.step(3,4,3,"electroenergetics:wire_spool");
        p.scene.world().modifyBlock(new BlockPos(3,3,3),s -> s.setValue(MachineBlock.FACING,Direction.WEST),false);
        p.step(3,3,3,"create:wrench");
    }

    private static void pylon(PonderStage p) {
        for(int y=1;y<=3;y++) p.reveal(p.util.select().layer(y));
        p.step(3,2,3,"lattice_tower");
        p.reveal(p.util.select().layersFrom(4));
        p.step(1,4,3,"suspension_string");
        p.cables.createConnection(new InWorldNode(0,new BlockPos(5,4,3)),new InWorldNode(0,new BlockPos(5,4,0)));
        p.step(5,4,3,"electroenergetics:wire_spool");
        p.scene.rotateCameraY(85);
        p.step(3,5,3,"line_builder");
    }

    private static void alternator(PonderStage p) {
        var brush = new BlockPos(4,2,5);
        var box = new BlockPos(4,1,2);
        p.reveal(p.util.select().fromTo(1,1,5,4,3,6));
        p.step(4,2,5,"electroenergetics:three_phase_alternator_brushes");
        p.reveal(p.util.select().fromTo(1,1,1,5,1,2));
        for (int i=0;i<4;i++) {
            p.cables.createConnection(new InWorldNode(i,brush),new InWorldNode(i,box));
            p.scene.idle(5);
        }
        p.step(4,1,2,"diagnostic_tool");
        for (int i=1;i<=3;i++) {
            var load = new BlockPos(2*i-1,1,1);
            p.cables.createConnection(new InWorldNode(i,box),new InWorldNode(0,load));
            p.cables.createConnection(new InWorldNode(0,box),new InWorldNode(1,load));
            p.light(load.getX(),1,1);
        }
        p.step(1,1,1,"electroenergetics:wire_spool");
        p.step(4,1,2,"diagnostic_tool");
        p.step(4,2,5,"diagnostic_tool");
    }
}
