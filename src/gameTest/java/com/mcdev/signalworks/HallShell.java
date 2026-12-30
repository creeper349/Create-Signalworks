package com.mcdev.signalworks;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

final class HallShell extends Hall {
    private static final Block FRAME_GLASS = mod("create:framed_glass");
    private static final Block SOFFIT = Blocks.STRIPPED_BAMBOO_BLOCK;
    private static final Block GRILLE = Blocks.WAXED_OXIDIZED_COPPER_GRATE;

    HallShell(ServerLevel level) { super(level); }

    void floors() {
        fill(-15,0,-22,15,0,18,IVORY);
        for(int z=-22;z<=18;z++) for (int side : new int[]{-1,1}) {
            put(15*side,0,z,FRAME);
            put(14*side,0,z,z%4==0 ? ICE : EDGE);
            if (z<-9 || z>7) {
                put(6*side,0,z,WOOD);
                put(7*side,0,z,z%4==0 ? WARM : BRASS);
                for (int x=8;x<=13;x++) put(x*side,0,z,z%4==0 ? CEDAR:OAK);
            }
        }
        for (int x=-11;x<=11;x++) for (int z=-11;z<=11;z++) {
            double r=Math.hypot(x,z);
            var material=r<3.6 ? FRAME : r<4.2 ? WARM : r<5?BRASS : r<7.5?IVORY : r<8.24?EDGE :
                    r<9 ? OXIDE : r<9.5?BRASS:null;
            if (material!=null) put(x,0,z-1,material);
        }
        for (int s : new int[]{-1,1}) {
            fill(16*s,0,-20,46*s,0,14,s<0?OAK:STONE);
            for (int z=-19;z<=13;z++) for (int x=17;x<46;x++) {
                if (Math.abs(z+3)<3 || x<=19 || x>=43) {
                    put(s*x,0,z,IVORY);
                    if (Math.abs(z+3)==2 || x==19 || x==43)
                        put(s*x,0,z,x%6==0&&z<=-1?WARM:s<0?EDGE:NIGHT);
                }
            }
            for(int x=9;x<=16;x++) for(int z:new int[]{-4,-3,-2}) put(s*x,0,z,IVORY);
            for(int x=11;x<=46;x+=6) put(s*x,0,-3,s<0?OXIDE:COPPER);
            wing(s);
        }
    }

    private void wing(int s) {
        for(int x=16;x<=46;x++) {
            for(int z : new int[]{14,-20}) {
                int out=z==14 ? 1:-1;
                fill(x*s,1,z,x*s,8,z,x%3==1?GRAPHITE:WINDOW);
                put(x*s,1,z,FRAME);
                put(x*s,6,z,TINT);
                if (x%6==1) {
                    fill(x*s,1,z+out,x*s,9,z+out,IVORY);
                    fill(x*s,2,z+2*out,x*s,8,z+2*out,CEDAR);
                    put(x*s,1,z+2*out,BRASS);
                }
                if (x%6==4) {
                    fill(x*s,2,z+out,x*s,7,z+out,COPPER);
                    put(x*s,8,z+out,WARM);
                }
                for(int k=0;k<=3;k++) {
                    put(x*s,9,z+out*k,k==3 ? NIGHT : k==2 ? WARM : CEDAR);
                    put(x*s,10,z+out*k,IVORY);
                    put(x*s,11,z+out*k,k==3 ? BRASS : FRAME);
                }
            }
            for (int z=-19;z<=13;z++) {
                int dx=Math.abs(x-31);
                int dz=Math.min(Math.abs(z+12),Math.abs(z-6));
                boolean sky=dx<=8 && dz<=3;
                put(x*s,10,z,sky?FRAME_GLASS:IVORY);
                if (!sky) {
                    put(x*s,11,z,dz==4&&dx<=10 ? OXIDE:FRAME);
                    if (dz==4 && dx<=9 || dx==9 && dz<=3) put(x*s,9,z,WARM);
                    else if (x%6==1 && z>-19 && z<13) put(x*s,9,z,WOOD);
                } else if (dx==0 || dx==8 || dz==3) {
                    put(x*s,11,z,OXIDE);
                }
            }
        }
        for (int z=-21;z<=15;z++) {
            fill(46*s,1,z,46*s,8,z,(z+20)%6==0?FRAME:TINT);
            put(46*s,1,z,NIGHT);
            put(46*s,2,z,IVORY);
            if ((z+20)%6==0) fill(47*s,1,z,47*s,8,z,SOFFIT);
            if ((z+20)%6==3 && z<14) fill(47*s,1,z,47*s,8,z,GRILLE);
            fill(46*s,9,z,48*s,9,z,WOOD);
            fill(46*s,10,z,48*s,10,z,IVORY);
            put(48*s,11,z,BRASS);
            put(47*s,11,z,FRAME);
        }
        for(int x:new int[]{20,26,36,42}) for(int z:new int[]{-17,-7,1,11}) pendant(x*s,10,z,2);
        for(int z:new int[]{-19,-7,1,13}) {
            fill(16*s,1,z,16*s,15,z,FRAME);
            fill(15*s,1,z,15*s,12,z,IVORY);
            put(15*s,2,z,BRASS);
            fill(16*s,1,z+1,16*s,9,z+1,CEDAR);
        }
        for(int z=-22;z<=18;z++) {
            if (z>=-20 && z<=14) {
                put(s*16,9,z,BRASS);
                fill(s*16,10,z,s*16,11,z,GRAPHITE);
                fill(s*16,12,z,s*16,14,z,(z+22)%4==0 ? FRAME : WINDOW);
            } else fill(s*16,1,z,s*16,14,z,IVORY);
            if (z>=-6 && z<=0) fill(s*15,7,z,s*16,8,z,BLACK);
            else put(s*15,9,z,z%4==0?WARM:CEDAR);
            fill(s*15,15,z,s*17,15,z,IVORY);
        }
        text(s*15,7.77,-3,s<0?E:W,s<0?AQUA:GOLD,2.25,s<0?"西 馆    01 — 02":"东 馆    03 — 04");
        text(s*15,7.17,-3,s<0?E:W,PAPER,1.65,s<0?"智能生活   /   数据中心":"作业机器人   /   柔性制造");
    }

    void front() {
        for(int x=-16;x<=16;x++) {
            int u=Math.abs(x);
            int arch=15+(int)Math.round(3*Math.cos(x*Math.PI/32));
            int out=20+(int)Math.round(1.6*Math.cos(x*Math.PI/32));
            for(int y=1;y<=arch;y++) {
                if (u<=5 && y<=6) continue;
                put(x,y,18, u%4==0 || y==7 || y==14 ? GRAPHITE : y<=2 ? FRAME : WINDOW);
            }
            for(int z=15;z<=out;z++) {
                put(x,arch-1,z,z==out?BRASS:z==out-1 ? WARM:WOOD);
                put(x,arch,z,IVORY);
                put(x,arch+1,z,IVORY);
            }
            for(int z=12;z<=17;z++) for(int y=15;y<arch;y++) put(x,y,z,z==17?WINDOW:FRAME);
            if(u<=8) {
                fill(x,8,19,x,13,19,BLACK);
                put(x,14,19,BRASS);
                put(x,7,19,IVORY);
            }
            if(u==6 || u==9 || u==15) {
                fill(x,1,18,x,arch-2,19,IVORY);
                fill(x,1,20,x,arch-3,20,WOOD);
                fill(x,2,21,x,arch-4,21,u==9 ? BRASS : OXIDE);
                put(x,1,21,NIGHT);
            } else if(u==12 || u==13) {
                fill(x,2,19,x,11,19,GRILLE);
                fill(x,12,19,x,13,19,WARM);
            }
            if(u<=9) {
                fill(x,7,17,x,7,23,u==9 ? IVORY:WOOD);
                fill(x,6,20,x,6,22,u%3==0 ? WARM : CEDAR);
                put(x,7,23,IVORY);
                put(x,8,23,BRASS);
                put(x,8,22,EDGE);
            }
            if (u==5) {
                fill(x,1,18,x,6,18,TEAL);
                fill(x,1,17,x,6,17,WARM);
            }
        }
        fill(-5,9,20,5,14,21,BLACK);
        fill(-5,14,21,5,14,21,BRASS);
        for(int s:new int[]{-1,1}) {
            fill(s*7,9,20,s*8,13,20,EDGE);
            fill(s*7,10,21,s*7,12,21,ICE);
            put(s*8,11,21,WARM);
        }
        text(0,12.05,21,S,PAPER,6.45,"信 号 工 坊");
        text(0,10.98,21,S,AQUA,3.25,"S I G N A L W O R K S");
        text(0,10.03,21,S,GOLD,2.45,"光 网 科 技 馆    /    2 0 2 6");
        for (int s:new int[]{-1,1}) {
            for(int x:new int[]{10,14}) pot(s*x,1,21,true);
            int mid=31*s;
            fill(mid-6,7,17,mid+6,10,17,NIGHT);
            fill(mid-6,10,17,mid+6,10,17,IVORY);
            fill(mid-6,7,17,mid+6,7,17,s<0?TEAL:COPPER);
            text(mid,8.86,17,S,PAPER,3.45,s<0?"智 能 生 活":"智 能 制 造");
            text(mid,8.17,17,S,s<0?AQUA:GOLD,2.1,s<0?"WEST   /   LIVING    +    DATA":"EAST   /   ROBOTICS    +    POWER");
        }
    }

    void rear() {
        for(int x=-16;x<=16;x++) {
            int u=Math.abs(x);
            int start=u<5?7:1;
            fill(x,start,-22,x,14,-22,u%4==0 ? GRAPHITE:WINDOW);
            if (u>=5) {
                put(x,1,-22,FRAME);
                put(x,2,-22,IVORY);
            }
            if (u==5 || u==11 || u==16) {
                fill(x,1,-23,x,14,-23,IVORY);
                fill(x,2,-24,x,12,-24,CEDAR);
            }
            if (u<=6) {
                fill(x,7,-24,x,7,-21,NIGHT);
                fill(x,8,-22,x,9,-22,BLACK);
                put(x,6,-23,WARM);
            }
            fill(x,15,-24,x,15,-21,IVORY);
            put(x,14,-23,BRASS);
        }
        text(0,8.5,-22,N,PAPER,3.3,"光 网 科 技 馆");
        text(0,8.12,-22,S,GOLD,2.75,"05   电力走廊    /    06   安防试验场");
    }

    private int dome(int x,int z) {
        double d=Math.hypot(x,z+1);
        return d>14 ? 15:15+(int)Math.round(7.5*Math.sqrt(1-d*d/210));
    }

    void dome() {
        for(int x=-16;x<=16;x++) for(int z=-21;z<=15;z++) {
            double distance=Math.hypot(x,z+1);
            if (distance>14) {
                put(x,15,z,distance<15.2?WOOD:IVORY);
                if (distance<15.2) put(x,16,z,OXIDE);
                if (distance>=15.2 && distance<16) put(x,14,z,WARM);
                continue;
            }
            int top=dome(x,z);
            int from=Math.min(Math.min(dome(x+1,z),dome(x-1,z)),Math.min(dome(x,z+1),dome(x,z-1)));
            double sector=Math.atan2(z+1,x)*8/Math.PI;
            boolean rib=Math.abs(sector-Math.rint(sector))*distance<1.38;
            var roof= distance<2.8 ? BRASS : rib ? IVORY : distance<13.45 ? FRAME_GLASS : OXIDE;
            fill(x,from,z,x,top,z,roof);
            if (rib && distance>4) put(x,top+1,z,WOOD);
            if (distance<1.5) put(x,top-1,z,WARM);
        }
        for (int side:new int[]{-1,1}) for(int z:new int[]{-14,12}) {
            for(int i=0;i<4;i++) {
                int x=(14-i)*side;
                fill(x,11+i,z,x,14,z,i==0?NIGHT:CEDAR);
                if (i==2) put(x,12,z,WARM);
            }
        }
        chandelier();
    }

    private void chandelier() {
        for(int x=-9;x<=9;x++) for(int j=-9;j<=9;j++) {
            double d=Math.hypot(x,j);
            int z=j-1;
            int y=d>7.72&&d<=8.66 ? 13 : d>5.3&&d<6.2 ? 11 : d>2.66&&d<=3.35 ? 14 : 0;
            if(y==0) continue;
            put(x,y,z,Math.abs(x)==Math.abs(j) ? BRASS : y==11 ? ICE : WARM);
            slab(x,y+1,z,Blocks.WAXED_CUT_COPPER_SLAB,false);
            if(x==0 || j==0 || Math.abs(x)==Math.abs(j)) {
                fill(x,y+1,z,x,dome(x,z)-1,z,Blocks.CHAIN);
                if (y==13) {
                    fill(x,y-2,z,x,y-1,z,Blocks.END_ROD);
                    put(x,y-3,z,BRASS);
                }
            }
        }
        fill(0,16,-1,0,21,-1,Blocks.CHAIN);
        put(0,15,-1,BRASS);
        put(0,14,-1,WARM);
        put(0,13,-1,Blocks.END_ROD);
    }
}
