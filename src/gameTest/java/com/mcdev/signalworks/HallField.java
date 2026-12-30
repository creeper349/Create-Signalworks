package com.mcdev.signalworks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BambooLeaves;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class HallField extends HallGallery {
    static final String NAME="C07 湖畔观测";
    static final int NORTH=544;

    HallField(HallGrid grid) { super(grid); }

    @Override BlockPos here(int x,int y,int z) { return p(x,y,z-NORTH); }

    void chunks(boolean hold) {
        var site=here(0,0,0);
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++)
            level.setChunkForced((site.getX()>>4)+x,(site.getZ()>>4)+z,hold);
        Signalworks.LOGGER.info("SW_HALL observation={} hold={} forced={} signal={}",site,hold,level.getForcedChunks().size(),
                hold ? 0 : grid.lines.network.signalAt(site.above(6)).strength());
    }

    private double summit(int x,int z,int cx,int cz,int high,double slope) {
        return high-slope*Math.hypot(x-cx,z-cz);
    }

    private int altitude(int x,int z) {
        double top=Math.max(summit(x,z,-17,32,19,1.22),summit(x,z,11,34,25,1.48));
        top=Math.max(top,Math.max(summit(x,z,26,23,17,1.17),summit(x,z,-28,14,14,1.18)));
        top=Math.max(top,Math.max(summit(x,z,3,33,13,.83),summit(x,z,31,9,10,1.09)));
        double rough=Math.sin(x*1.27+z*.48)+Math.cos(z*1.25-x*.42)*.65+Math.cos(1.43*(x+z))*.42;
        int height=(int)Math.round(top+rough);
        int edge=Math.min(35-Math.abs(x),Math.min(36-z,z+14));
        return Math.min(Math.max(height,0),edge*2);
    }

    void valley() {
        for(int x=-36;x<=36;x++) for(int z=-15;z<=37;z++) {
            int y=altitude(x,z);
            if(y<-2) continue;
            if(y>-2) fill(x,-2,z,x,y-1,z,y>2 ? Blocks.STONE : Blocks.DIRT);
            var surface=y>15+Math.sin(x*1.33)*2 ? Blocks.SNOW_BLOCK :
                    y>5 && random.nextFloat()>.2 ? random.nextInt(3)==0 ? Blocks.ANDESITE : Blocks.STONE : Blocks.GRASS_BLOCK;
            put(x,y,z,surface);
            if(surface==Blocks.GRASS_BLOCK && random.nextDouble()<.19) put(x,y+1,z,Blocks.SHORT_GRASS);
        }
        for(int i=0;i<320;i++) {
            int x=random.nextInt(-32,33),z=random.nextInt(-10,34);
            int y=altitude(x,z);
            if (y<0 || y>14 || (Math.abs(x)<18 && z<26 && z>-5) || (x>-4 && x<7 && z>21)) continue;
            if (!level.getBlockState(here(x,y+2,z)).isAir()) continue;
            if(random.nextInt(12)==0) cherry(x,y,z);
            else fir(x,y,z,random.nextInt(4,9));
        }
    }

    private void fir(int x,int y,int z,int h) {
        for(int j=2;j<h;j++) {
            int w=Math.min((h+1-j)/2,1+(j%2));
            for(int i=-w;i<=w;i++) for(int k=-w;k<=w;k++)
                if(Math.abs(i)+Math.abs(k)<=w+1) leaves(x+i,y+j,z+k,Blocks.SPRUCE_LEAVES);
        }
        fill(x,y+1,z,x,y+h-1,z,Blocks.SPRUCE_LOG);
        leaves(x,y+h,z,Blocks.SPRUCE_LEAVES);
        leaves(x,y+h+1,z,Blocks.SPRUCE_LEAVES);
    }

    private void cherry(int x,int y,int z) {
        int h=random.nextInt(4,7);
        fill(x,y+1,z,x,y+h,z,Blocks.CHERRY_LOG);
        for(int d=-1;d<=1;d++) {
            int cx=x+d*2,cy=y+h+(d==0?2:0),cz=z+random.nextInt(-1,2);
            fill(x,y+h-1,z,cx,y+h-1,z,Blocks.CHERRY_LOG);
            for(int i=-2;i<=2;i++) for(int j=-1;j<=1;j++) for(int k=-2;k<=2;k++)
                if (i*i+j*j*2+k*k<=5+random.nextInt(3)) leaves(cx+i,cy+j,cz+k,Blocks.CHERRY_LEAVES);
        }
    }

    private void bamboo(int x,int z) {
        int h=random.nextInt(3,8);
        put(x,0,z,Blocks.GRASS_BLOCK);
        for(int i=1;i<=h;i++) {
            var leaves=i==h ? BambooLeaves.LARGE : i>=h-2 ? BambooLeaves.SMALL : BambooLeaves.NONE;
            state(x,i,z,Blocks.BAMBOO.defaultBlockState().setValue(BlockStateProperties.BAMBOO_LEAVES,leaves)
                    .setValue(BlockStateProperties.STAGE,i==h ? 1 : 0));
        }
    }

    private void pavilion(int x,int z) {
        fill(x,0,z,x+6,1,z+6,Blocks.POLISHED_ANDESITE);
        fill(x+1,1,z+1,x+5,1,z+5,Blocks.SPRUCE_PLANKS);
        for(int dx:new int[]{0,6})for(int dz:new int[]{0,6}) {
            put(x+dx,2,z+dz,NIGHT);
            fill(x+dx,3,z+dz,x+dx,5,z+dz,Blocks.STRIPPED_MANGROVE_WOOD);
            put(x+dx,6,z+dz,BRASS);
        }
        for(int i=1;i<6;i++) {
            slab(x+i,1,z-1,Blocks.POLISHED_ANDESITE_SLAB,false);
            put(x,2,z+i,Blocks.MANGROVE_FENCE);
            put(x+6,2,z+i,Blocks.MANGROVE_FENCE);
        }
        fill(x+1,6,z,x+5,6,z+6,Blocks.RED_TERRACOTTA);
        fill(x,6,z+1,x+6,6,z+5,Blocks.STRIPPED_MANGROVE_WOOD);
        for(int layer=0;layer<=4;layer++) {
            int r=5-layer;
            var eave=layer==0 ? Blocks.DEEPSLATE_TILE_SLAB : Blocks.DARK_PRISMARINE_SLAB;
            for(int i=-r;i<=r;i++) for(int j=-r;j<=r;j++) {
                int a=x+3+i,b=z+3+j,y=7+layer;
                boolean corner=Math.abs(i)==Math.abs(j);
                if (Math.max(Math.abs(i),Math.abs(j))==r) slab(a,y,b,eave,corner);
                else put(a,y,b,corner?NIGHT:EDGE);
            }
        }
        put(x+3,12,z+3,BRASS);
        put(x+3,13,z+3,Blocks.LIGHTNING_ROD);
        put(x+3,5,z+3,WARM);
        for(int dx:new int[]{-1,7})for(int dz:new int[]{-1,7}) {
            put(x+dx,6,z+dz,WOOD);
            state(x+dx,5,z+dz,Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true));
        }
    }

    private void bridge() {
        for(int i=-10;i<=10;i++) {
            int h=Math.abs(i)<=3?3:Math.abs(i)<=6?2:Math.abs(i)<=8?1:0;
            fill(i,h,14,i,h,16,Blocks.CHERRY_PLANKS);
            for(int z:new int[]{14,16}) {
                put(i,h,z,Blocks.MANGROVE_PLANKS);
                if(i%3==0) {
                    fill(i,-1,z,i,h+1,z,Blocks.STRIPPED_MANGROVE_WOOD);
                    put(i,h+2,z,Blocks.LANTERN);
                } else {
                    state(i,h+1,z,Blocks.MANGROVE_FENCE.defaultBlockState().setValue(BlockStateProperties.WEST,true).setValue(BlockStateProperties.EAST,true));
                    if (Math.abs(i)==4 || Math.abs(i)==7) put(i,h-1,z,WOOD);
                }
            }
        }
    }

    void lake() {
        for(int x=-15;x<=15;x++) for(int z=5;z<=26;z++) {
            double outline=Math.hypot(x/1.26,z-15)+Math.sin(z*1.1+x*.4)*.68+Math.sin(x*1.32)*.36;
            if(outline>8.5) continue;
            fill(x,1,z,x,3,z,Blocks.AIR);
            if(outline>7.72) {
                put(x,0,z,random.nextInt(3)==0 ? Blocks.GRAVEL : Blocks.MOSS_BLOCK);
                if(random.nextBoolean()) put(x,1,z,Blocks.FERN);
                continue;
            }
            put(x,-2,z,random.nextBoolean() ? Blocks.CLAY : Blocks.SAND);
            put(x,-1,z,outline>6.6 ? Blocks.SAND : Blocks.WATER);
            put(x,0,z,Blocks.WATER);
            if (z!=14 && z!=15 && z!=16 && random.nextInt(13)==0) put(x,1,z,Blocks.LILY_PAD);
        }
        for(int s:new int[]{-1,1}) {
            for(int i=0;i<=12;i++) {
                int cx=s*(3+i*8/12);
                for(int dx=-1;dx<=1;dx++) {
                    int x=cx+dx,z=i+3;
                    put(x,0,z,random.nextBoolean() ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT);
                    put(x,1,z,Blocks.AIR);
                }
            }
            for(int i:new int[]{5,9,13}) {
                int x=(4+(i-3)*8/12)*s+s;
                put(x,1,i,Blocks.MOSSY_STONE_BRICK_WALL);
                put(x,2,i,Blocks.LANTERN);
            }
        }
        pavilion(-13,19);
        bridge();
        for(int[] tree:new int[][]{{12,20},{-17,16},{17,9},{-12,9},{9,23},{-18,24},{-6,-3},{6,-4}})
            cherry(tree[0],0,tree[1]);
        for(int i=0;i<22;i++) {
            int x=random.nextInt(9,15)* (i%2==0?1:-1), z=random.nextInt(4,11);
            if(x!=-12 || z!=9) bamboo(x,z);
        }
        for(int i=0;i<44;i++) {
            int x=random.nextInt(-9,10),z=random.nextInt(3,11);
            if(level.getBlockState(here(x,0,z)).is(Blocks.GRASS_BLOCK)) put(x,1,z,random.nextBoolean()?Blocks.AZURE_BLUET:Blocks.POPPY);
        }
        for(int dx:new int[]{-1,0,1}) {
            int x=3+dx;
            for(int z=22;z<=28;z++) {
                int y=z<24 ? 0 : z-23;
                fill(x,y+1,z,x,12,z,Blocks.AIR);
                fill(x,0,z,x,y,z,Blocks.WATER);
                for(int side:new int[]{-2,2})
                    fill(3+side,0,z,3+side,y+1,z,side>0 ? Blocks.MOSSY_COBBLESTONE : Blocks.ANDESITE);
            }
        }
        for(int x=0;x<=6;x++) {
            int steps=x%2+1;
            fill(x,4,29,x,13+steps,30,Blocks.STONE);
            if(x<2 || x>4) {
                int y=(x==1 || x==5) ? 11 : 9;
                fill(x,0,27,x,y,28,Blocks.MOSSY_COBBLESTONE);
                leaves(x,y+1,28,Blocks.SPRUCE_LEAVES);
                leaves(x,y,26,Blocks.AZALEA_LEAVES);
                continue;
            }
            int top=x==3 ? 13 : 11;
            put(x,top,29,Blocks.WATER);
            put(x,top,28,Blocks.WATER);
            var flow=Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,8);
            for(int y=6;y<top;y++) state(x,y,28,flow);
        }
        for(int x:new int[]{-4,4}) {
            int z=x<0 ? 8 : 7;
            fill(x-1,0,z-1,x+1,0,z,Blocks.GRASS_BLOCK);
            fill(x-1,1,z-1,x+1,2,z,Blocks.AIR);
        }
        OpticsLab.mob(level,here(0,1,0),EntityType.PANDA,-4,8,-144);
        OpticsLab.mob(level,here(0,1,0),EntityType.PANDA,4,7,154);
        OpticsLab.mob(level,here(0,4,0),EntityType.FOX,1,15,170);
        for(int i=0;i<8;i++) {
            var fish=EntityType.SALMON.create(level);
            fish.moveTo(at(here(i-4,0,i%2==0?11:19)),i*45,0);
            fish.setPersistenceRequired();
            level.addFreshEntity(fish);
        }
    }

    void station() {
        for(int s:new int[]{-1,1}) {
            fill(s*2,1,-1,s*2,7,-1,WOOD);
            fill(s*2,1,-1,s*2,2,-1,NIGHT);
            put(s*2,7,0,BRASS);
            put(s*2,6,0,WARM);
        }
        fill(-2,7,-1,2,7,0,WOOD);
        fill(-3,8,-2,3,8,1,EDGE);
        fill(-3,0,-2,3,0,2,Blocks.POLISHED_ANDESITE);
        text(0,7.36,-1,N,GOLD,1.24,"C07   /   湖畔观测站");
        var pos=here(0,6,0);
        var source=here(-2,-1,-1);
        OpticsLab.battery(level,source);
        var camera=grid.unit(pos,DeviceKind.PTZ_CAMERA,S,NAME);
        grid.lines.power(source,pos,here(-2,7,-1),pos.above());
        camera.changeRadio(new ItemStack(Signalworks.RADIO_CARD.get()),grid.host);
        camera.rig().aim(0,12);
        camera.syncPanel();
    }
}
