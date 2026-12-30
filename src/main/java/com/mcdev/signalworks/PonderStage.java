package com.mcdev.signalworks;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.ponder.WireConnectionInstructions;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class PonderStage {
    final SceneBuilder scene;
    final SceneBuildingUtil util;
    final WireConnectionInstructions cables;
    private final String language;
    private int number;

    PonderStage(String id, SceneBuilder scene, SceneBuildingUtil util) {
        this.scene = scene;
        this.util = util;
        this.cables = new WireConnectionInstructions(scene);
        language = "signalworks.ponder." + id + ".";
        scene.title(id, I18n.get(language+"header"));
        scene.configureBasePlate(0,0,7);
        boolean tall = id.equals("pylon") || id.equals("distribution");
        scene.scaleSceneView(tall ? .68f : .84f);
        if (tall) scene.setSceneOffsetY(-.7f);
        scene.showBasePlate();
        scene.idle(8);
    }

    Selection one(int x,int y,int z) { return util.select().position(x,y,z); }

    void reveal(Selection section) {
        scene.world().showSection(section,Direction.DOWN);
        scene.idle(14);
    }

    void all() { reveal(util.select().layersFrom(1)); }

    static ItemStack item(String name) {
        var key = name.contains(":") ? ResourceLocation.parse(name) : Signalworks.id(name);
        return new ItemStack(BuiltInRegistries.ITEM.get(key));
    }

    void step(int x, int y, int z, String tool) {
        var pos = new BlockPos(x,y,z);
        var target = pos.getCenter().add(0,.35,0);
        if (!tool.isEmpty()) {
            boolean sneak = tool.startsWith("+");
            var input = scene.overlay().showControls(target.add(0, tool.equals("robot") ? 1.65 : .85,0), Pointing.DOWN,27).rightClick();
            if (sneak) input.whileSneaking();
            var name = sneak ? tool.substring(1) : tool;
            if (!name.equals("hand")) input.withItem(item(name));
            scene.idle(23);
        }
        scene.overlay().showOutline(PonderPalette.GREEN,"focus",one(x,y,z),64);
        scene.overlay().showText(78).text(I18n.get(language+"text_"+(++number))).pointAt(target)
                .attachKeyFrame().placeNearTarget();
        scene.idle(86);
    }

    void light(int x,int y,int z) {
        var pos = new BlockPos(x,y,z);
        scene.world().modifyBlock(pos,s -> s.hasProperty(BlockStateProperties.LIT) ? s.setValue(BlockStateProperties.LIT,true) : s,false);
        scene.effects().indicateSuccess(pos);
        scene.idle(6);
    }

    void supply(BlockPos a,BlockPos b) {
        for (int i=0;i<2;i++) {
            cables.createConnection(new InWorldNode(i,a),new InWorldNode(i,b));
            scene.idle(8);
        }
        light(b.getX(),b.getY(),b.getZ());
    }

    void path(PonderPalette color, int duration, Vec3... points) {
        for (int i=1;i<points.length;i++) scene.overlay().showLine(color,points[i-1],points[i],duration);
    }

    void fibre(BlockPos a, DeviceKind type, int port, BlockPos b, DeviceKind other, int end) {
        var start = HardwarePorts.optical(type,type==DeviceKind.FIBER_JACK ? Direction.WEST : Direction.NORTH,a,port);
        var finish = HardwarePorts.optical(other,other==DeviceKind.FIBER_JACK ? Direction.WEST : Direction.NORTH,b,end);
        var mid = start.lerp(finish,.5).add(0,-.17,0);
        path(PonderPalette.GREEN,560,start,mid,finish);
    }

    void robot(BlockPos pos) {
        scene.world().createEntity(level -> {
            var bot = RobotRegistration.ROBOT.get().create(level);
            bot.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,-90,0);
            bot.setNoAi(true);
            bot.setNoGravity(true);
            bot.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,item("minecraft:iron_pickaxe"));
            return bot;
        });
    }

    void mine(int x,int y,int z) {
        var pos = new BlockPos(x,y,z);
        for (int i=0;i<10;i++) {
            scene.world().incrementBlockBreakingProgress(pos);
            scene.idle(2);
        }
    }
}
