package com.mcdev.signalworks;

import com.mojang.math.Transformation;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

class Hall {
    static final BlockPos BASE=new BlockPos(8,-58,8);
    static final Direction N=Direction.NORTH, E=Direction.EAST, S=Direction.SOUTH, W=Direction.WEST;
    static final Block IVORY=Blocks.SMOOTH_QUARTZ, STONE=Blocks.SMOOTH_STONE, NIGHT=Blocks.POLISHED_BLACKSTONE;
    static final Block FRAME=Blocks.DEEPSLATE_TILES, GRAPHITE=Blocks.GRAY_CONCRETE, BLACK=Blocks.BLACK_CONCRETE;
    static final Block WINDOW=Blocks.LIGHT_BLUE_STAINED_GLASS, CLEAR=Blocks.GLASS, TINT=Blocks.GRAY_STAINED_GLASS;
    static final Block WOOD=Blocks.STRIPPED_DARK_OAK_WOOD, OAK=Blocks.OAK_PLANKS, CEDAR=Blocks.STRIPPED_SPRUCE_WOOD;
    static final Block OXIDE=Blocks.WAXED_OXIDIZED_CUT_COPPER, TEAL=Blocks.CYAN_CONCRETE, EDGE=Blocks.DARK_PRISMARINE;
    static final Block COPPER=Blocks.WAXED_CUT_COPPER, BRASS=mod("create:brass_block");
    static final Block ICE=Blocks.SEA_LANTERN, WARM=Blocks.OCHRE_FROGLIGHT, LIME=Blocks.VERDANT_FROGLIGHT;
    static final int PAPER=0xF5FAFD, AQUA=0x74F4E5, GOLD=0xFFCE76, SILVER=0xBDD2E4;
    final ServerLevel level;
    final Random random=new Random(240918);

    Hall(ServerLevel world) { this.level=world; }

    static Block mod(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); }
    static BlockPos p(int x,int y,int z) { return BASE.offset(x,y,z); }
    static Vec3 v(double x,double y,double z) { return new Vec3(BASE.getX()+x+.5,BASE.getY()+y,BASE.getZ()+z+.5); }
    static Vec3 at(BlockPos pos) { return Vec3.atBottomCenterOf(pos); }

    BlockPos here(int x,int y,int z) { return p(x,y,z); }

    void state(int x,int y,int z,BlockState value) { level.setBlock(here(x,y,z),value,Block.UPDATE_CLIENTS); }
    void put(int x,int y,int z,Block b) { state(x,y,z,b.defaultBlockState()); }

    void fill(int x,int y,int z,int endX,int endY,int endZ,Block b) {
        var block=b.defaultBlockState();
        for (var point : BlockPos.betweenClosed(here(x,y,z),here(endX,endY,endZ)))
            level.setBlock(point,block,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    void slab(int x,int y,int z,Block type,boolean top) {
        state(x,y,z,type.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,top ? SlabType.TOP : SlabType.BOTTOM));
    }

    void face(int x,int y,int z,Block b,Direction dir) {
        var value=b.defaultBlockState();
        state(x,y,z,value.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ?
                value.setValue(BlockStateProperties.HORIZONTAL_FACING,dir) : value.setValue(BlockStateProperties.FACING,dir));
    }

    void fixture(int x,int y,int z,FixtureBlock.Style part,Direction dir) {
        face(x,y,z,Signalworks.fixture(part),dir);
    }

    void text(double x,double bottom,double z,Direction dir,int color,double scale,String content) {
        var label=EntityType.TEXT_DISPLAY.create(level);
        var point=at(here(0,0,0)).add(x,bottom,z).relative(dir,.515);
        label.moveTo(point,dir.toYRot(),0);
        label.setInvulnerable(true);
        label.addTag("signalworks_exhibit");
        var data=label.saveWithoutId(new CompoundTag());
        var light=new CompoundTag();
        light.putInt("block",15);
        light.putInt("sky",15);
        data.put("brightness",light);
        data.putInt("background",0);
        data.putInt("line_width",840);
        data.putFloat("view_range",scale>=2 ? 2f : scale>=1 ? 1f : .52f);
        data.putString("text",Component.Serializer.toJson(Component.literal(content).withColor(color),level.registryAccess()));
        var transform=new Transformation(null,null,new Vector3f((float)scale),null);
        data.put("transformation",Transformation.CODEC.encodeStart(NbtOps.INSTANCE,transform).getOrThrow());
        label.load(data);
        level.addFreshEntity(label);
    }

    void board(int x,int y,int z,Direction dir,int radius,int accent,String title,String lines) {
        int u=dir.getClockWise().getStepX(),w=dir.getClockWise().getStepZ();
        for(int i=-radius;i<=radius;i++) {
            fill(x+i*u,y,z+i*w,x+i*u,y+1,z+i*w,BLACK);
            slab(x+i*u,y+2,z+i*w,Blocks.POLISHED_BLACKSTONE_SLAB,false);
        }
        double s=(radius*2+.6)/(.23*Math.max(1,title.length()));
        text(x,y+1.23,z,dir,accent,Math.min(1.95,s),title);
        text(x,y+.22,z,dir,PAPER,.92,lines);
    }

    void leaves(int x,int y,int z,Block b) {
        state(x,y,z,b.defaultBlockState().setValue(BlockStateProperties.PERSISTENT,true));
    }

    void pot(int x,int y,int z,boolean tall) {
        put(x,y,z,Blocks.CALCITE);
        if (tall) {
            fill(x,y+1,z,x,y+2,z,Blocks.STRIPPED_MANGROVE_LOG);
            for (var dir:new Direction[]{E,W,N,S}) {
                int dx=x+dir.getStepX(), dz=z+dir.getStepZ();
                leaves(dx,y+3,dz,Blocks.AZALEA_LEAVES);
                if (dir.getAxis()==Direction.Axis.Z) leaves(dx,y+4,dz,Blocks.OAK_LEAVES);
            }
            leaves(x,y+3,z,Blocks.OAK_LEAVES);
            leaves(x,y+4,z,Blocks.FLOWERING_AZALEA_LEAVES);
            leaves(x,y+5,z,Blocks.OAK_LEAVES);
        } else {
            leaves(x,y+1,z,Blocks.AZALEA_LEAVES);
            leaves(x,y+2,z,Blocks.FLOWERING_AZALEA_LEAVES);
        }
    }

    void pendant(int x,int ceiling,int z,int length) {
        fill(x,ceiling-length+1,z,x,ceiling-1,z,Blocks.CHAIN);
        put(x,ceiling-length,z,BRASS);
        put(x,ceiling-length-1,z,WARM);
        slab(x,ceiling-length-2,z,Blocks.WAXED_CUT_COPPER_SLAB,true);
    }
}
