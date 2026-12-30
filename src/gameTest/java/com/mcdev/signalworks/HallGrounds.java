package com.mcdev.signalworks;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class HallGrounds extends Hall {
    HallGrounds(ServerLevel level) { super(level); }

    void base() {
        fill(-64,-2,-73,64,-2,64,Blocks.STONE);
        fill(-64,-1,-73,64,-1,64,Blocks.DIRT);
        fill(-64,0,-73,64,0,64,Blocks.GRASS_BLOCK);
        for (int i=0;i<3;i++) {
            for (int x=-64+i;x<=64-i;x++) for (int z:new int[]{-73+i,64-i}) {
                fill(x,-2,z,x,-2+i,z,i==1 ? GRAPHITE : Blocks.STONE_BRICKS);
                if (i<2) fill(x,-1+i,z,x,0,z,Blocks.AIR);
            }
            for (int z=-72+i;z<=63-i;z++) for (int x:new int[]{-64+i,64-i}) {
                fill(x,-2,z,x,-2+i,z,i==1 ? GRAPHITE : Blocks.STONE_BRICKS);
                if (i<2) fill(x,-1+i,z,x,0,z,Blocks.AIR);
            }
        }
        // Broad promenade, terrace plinth and two recessed paths around the exhibition.
        fill(-48,-1,-23,48,0,17,STONE);
        fill(-47,0,18,47,0,22,Blocks.POLISHED_ANDESITE);
        fill(-8,0,-66,8,0,59,STONE);
        for (int s:new int[]{-1,1}) {
            fill(48*s,0,-57,51*s,0,50,Blocks.POLISHED_ANDESITE);
            fill(6*s,0,-61,6*s,0,55,GRAPHITE);
            fill(7*s,0,-61,7*s,0,55,IVORY);
        }
        for (int z:new int[]{-59,-28,46}) fill(-51,0,z-2,51,0,z+2,STONE);
        for (int z=-64;z<=57;z+=4) {
            fill(-5,0,z,5,0,z,Blocks.POLISHED_ANDESITE);
            for (int side : new int[]{-1,1}) put(6*side,0,z,WARM);
        }
        for (int side : new int[]{-1,1}) {
            for (int z=-61;z<60;z+=10) tree(58*side,z,7+random.nextInt(4),false);
            for (int x=4;x<=54;x+=9) {
                tree(side*x,-67,7+random.nextInt(3),x%2==0);
                if (x>8) tree(side*x,56,8+random.nextInt(3),false);
            }
            for (int z=-47;z<44;z+=10) beacon(52*side,z,3);
            hedge(side*54,-58,side*54,49);
            hedge(side*13,51,side*52,51);
        }
    }

    private void hedge(int x1,int z1,int x2,int z2) {
        for(int x=Math.min(x1,x2);x<=Math.max(x1,x2);x++)
            for (int z=z1;z<=z2;z++) {
                put(x,0,z,Blocks.MOSS_BLOCK);
                leaves(x,1,z,(x+z)%8==0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
            }
    }

    private void tree(int x,int z,int height,boolean bloom) {
        Block trunk=bloom ? Blocks.CHERRY_LOG : Blocks.OAK_LOG;
        Block crown=bloom ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES;
        int y=height-1;
        fill(x,1,z,x,y,z,trunk);
        for (var dir:new Direction[]{E,N,S,W}) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            state(x+dx,y-2,z+dz,trunk.defaultBlockState().setValue(BlockStateProperties.AXIS,dir.getAxis()));
            put(x+dx*2,y-1,z+dz*2,trunk);
        }
        for(int i=-4;i<=4;i++) for(int j=-4;j<=4;j++) for(int h=-2;h<=3;h++) {
            double d=(i*i+j*j)*.72+(h-.25)*(h-.25);
            if(d+random.nextDouble()*4>12 || i==0 && j==0 && h<=0) continue;
            if(level.isEmptyBlock(p(x+i,y+h,z+j)))
                leaves(x+i,y+h,z+j,!bloom && random.nextDouble()<.2 ? Blocks.AZALEA_LEAVES : crown);
        }
    }

    void beacon(int x,int z,int h) {
        put(x,1,z,NIGHT);
        for(int y=2;y<=h;y++) put(x,y,z,Blocks.POLISHED_BLACKSTONE_WALL);
        put(x,h+1,z,WARM);
        slab(x,h+2,z,Blocks.POLISHED_BLACKSTONE_SLAB,false);
    }

    void arrival() {
        for(int s:new int[]{-1,1}) {
            pool(s);
            for(int z:new int[]{25,32,39,44}) beacon(8*s,z,z==25||z==44?3:1);
            for (int z:new int[]{28,40}) {
                tree(s*37,z,8,true);
                for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
                    int d=dx*dx+dz*dz;
                    if (d>=8 && d<=12) leaves(s*37+dx,1,z+dz,Blocks.AZALEA_LEAVES);
                    if (d<8 && d>0 && random.nextBoolean()) put(s*37+dx,1,z+dz,Blocks.WHITE_TULIP);
                }
                for(int x=31;x<=43;x++)
                    if (x==31 || x==43) for(int j=-2;j<=2;j++) {
                        face(s*x,1,z+j,Blocks.SPRUCE_STAIRS,(x==31)==(s==1)? E:W);
                        if(Math.abs(j)==2) put(s*x,1,z+j,NIGHT);
                    }
            }
            for(int x:new int[]{29,45}) fill(s*x,0,22,s*(x+1),0,44,STONE);
            fill(s*30,0,33,s*45,0,35,STONE);
            hedge(s*27,24,s*27,43);
            for (int i=0;i<2;i++) {
                int start=i==0 ? 24:36;
                for(int x:new int[]{28,46}) for(int z=start;z<start+8;z++)
                    put(x*s,1,z,z%3==0 ? Blocks.ORANGE_TULIP : Blocks.AZURE_BLUET);
            }
            for(int z:new int[]{21,46}) {
                for (int x=8;x<49;x++) put(s*x,0,z,x%5==1?ICE:NIGHT);
            }
        }
        // Entry plaza emblem inlaid in the pavement.
        for(int x=-5;x<=5;x++) for(int z=-5;z<=5;z++) {
            int d=x*x+z*z;
            if (d<=26) put(x,0,z+29,d>=19?EDGE:d>=15?BRASS:IVORY);
        }
        int[] wave={1,3,7,3,1};
        for(int x=-2;x<=2;x++) for(int z=-wave[x+2]/2;z<=wave[x+2]/2;z++)
            put(x,0,z+29,z==0?ICE:TEAL);
    }

    private void pool(int side) {
        for(int x=9;x<=26;x++) for(int z=24;z<=43;z++) {
            int r=Math.min(Math.min(x-9,26-x),Math.min(z-24,43-z));
            if (r==0) {
                put(side*x,0,z,NIGHT);
                slab(side*x,1,z,Blocks.SMOOTH_QUARTZ_SLAB,false);
            } else {
                put(side*x,-1,z,r==1 ? EDGE : (x+z)%6==0 ? OXIDE : Blocks.PRISMARINE_BRICKS);
                put(side*x,0,z,Blocks.WATER);
            }
        }
        for(int x:new int[]{13,21}) for(int z:new int[]{28,38}) {
            for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) {
                int d=i*i+j*j;
                if (d<=5) put(side*x+i,-1,z+j,d==4?ICE:TEAL);
            }
            int top=x==13?2:4;
            fill(side*x,0,z,side*x,top-2,z,EDGE);
            put(side*x,top-1,z,ICE);
            put(side*x,top,z,Blocks.WATER);
        }
        for(int z:new int[]{25,42}) for(int x=10;x<=25;x++) put(side*x,-1,z,x%3==0?ICE:OXIDE);
    }

    void north() {
        for(int side:new int[]{-1,1}) {
            for(int x:new int[]{11,25,43}) {
                beacon(side*x,-25,3);
                beacon(side*x,-31,2);
                beacon(side*x,-55,3);
            }
            for(int x=12;x<=44;x+=8) tree(side*x,-63,7,false);
            for(int z:new int[]{-22,-10,2,14}) tree(side*55,z,6,true);
            for(int z=-56;z<=-26;z+=2) {
                put(side*47,0,z,Blocks.MOSS_BLOCK);
                put(side*47,1,z,z%4==0 ? Blocks.TORCHFLOWER : Blocks.CORNFLOWER);
            }
            fill(side*10,0,-50,side*44,0,-32,Blocks.POLISHED_ANDESITE);
            fill(side*11,0,-49,side*43,0,-33,STONE);
            for(int i=14;i<43;i+=5) {
                put(side*i,0,-50,ICE);
                put(side*i,0,-32,ICE);
            }
        }
    }
}
