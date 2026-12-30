package com.mcdev.signalworks;

import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;

final class HallLobby extends HallGallery {
    static final String WALL="M01 中庭拼屏", DESK="服务台", CAM="C01 中庭云台", RELAY="L01 门厅灯";
    static final String LOGO="信 号 工 坊\nS I G N A L W O R K S\n光网科技馆  /  访客中心";
    static final String WELCOME="欢迎来到光网科技馆。打开设备页，搜索 C01 查看中庭，按 F 进入全屏。搜索 C07 远眺湖畔。西馆体验门禁与存储，东馆可派遣机器人、启动电炉，穿过大屏后的门通往室外试验场。";
    HallLobby(HallGrid grid) { super(grid); }

    void backbone() {
        for(int s:new int[]{-1,1}) {
            fill(7*s,1,-16,10*s,1,-15,NIGHT);
            fill(7*s,2,-16,10*s,4,-16,GRAPHITE);
            fill(7*s,5,-16,10*s,5,-15,IVORY);
            fill(7*s,3,-15,10*s,3,-15,BLACK);
            fill(7*s,4,-15,10*s,4,-15,WOOD);
            text(s*8.5,3.32,-15,S,s<0?AQUA:GOLD,1.3,s<0?"光纤主干  /  24 口":"大屏专网  /  21 路");
            fixture(s*10,2,-15,FixtureBlock.Style.SERVER_BAY,S);
            fixture(s*7,2,-15,FixtureBlock.Style.COOLING_UNIT,S);
            pot(12*s,1,-16,true);
        }
        grid.central=grid.new Hub(p(-8,2,-15),S,"N00 光网核心",null,true);
        var panels=grid.new Hub(p(8,2,-15),S,"N01 显示交换",grid.central,true);
        grid.central.wired(p(-9,2,-15),DeviceKind.COMPUTER,S,"主干终端");
        panels.wired(p(9,2,-15),DeviceKind.COMPUTER,S,"导播终端");
        fill(-5,1,-16,5,7,-16,BLACK);
        for(int s:new int[]{-1,1}) {
            fill(s*5,1,-15,s*5,7,-15,WOOD);
            fill(s*4,2,-15,s*4,6,-15,OXIDE);
            for (int h:new int[]{2,6}) put(s*4,h,-15,WARM);
            pot(s*5,1,-14,false);
        }
        fill(-4,1,-15,4,1,-15,NIGHT);
        fill(-3,2,-15,3,2,-15,BLACK);
        fill(-3,6,-15,3,6,-15,BLACK);
        fill(-4,7,-15,4,7,-15,BRASS);
        grid.wall(panels,-3,5,-15,7,3,WALL,LOGO);
        text(0,6.27,-15,S,AQUA,1.65,"M01   /   7 × 3   原生拼接屏");
        text(0,2.38,-15,S,PAPER,1.2,"手机投屏    ·    扳手拆分    ·    再次点击拼合");
        text(0,4.55,-16,N,GOLD,2.45,"后场  /  FIELD LAB");
        text(0,3.39,-16,N,PAPER,1.65,"转身出门   西侧靶场  /  东侧三相实验");
        text(0,2.6,-16,N,AQUA,1.3,"下方木桶备有检修工具和杆塔构件");
        displayBox(-2,-17,N,"检修工具",item(Signalworks.DIAGNOSTIC.get(),1),item(Signalworks.FIBER_SPOOL.get(),1),
                item(Signalworks.INSTALLER.get(),1),gear("create:wrench"),item(Signalworks.LINE_BUILDER.get(),1));
        displayBox(2,-17,N,"杆塔构件",java.util.Arrays.stream(FixtureBlock.Style.values()).filter(s->s.ordinal()>=13)
                .map(s->item(Signalworks.fixture(s),8)).toArray(ItemStack[]::new));
    }

    void lobby() {
        for(int i=-4;i<=4;i++) {
            put(i,1,11,BLACK);
            put(i,1,10,i%2==0?BRASS:CEDAR);
        }
        for(int side:new int[]{-1,1}) {
            fill(5*side,1,9,5*side,1,11,WOOD);
            put(5*side,2,11,Blocks.POTTED_AZALEA);
            put(5*side,1,11,OXIDE);
            put(side*4,2,11,WARM);
            pot(side*7,1,11,true);
            pot(side*13,1,11,false);
            pot(side*13,1,-10,true);
        }
        grid.welcome=grid.new Hub(p(5,2,10),S,"N02 服务台交换",grid.central,false);
        var g=grid.welcome;
        g.wired(p(0,2,11),DeviceKind.COMPUTER,S,DESK);
        g.powered(p(-2,2,11),DeviceKind.CHARGER,S,"访客充电座");
        g.wired(p(-5,2,10),DeviceKind.SPEAKER,S,"P01 服务台广播");
        var printer=g.wired(p(2,2,11),DeviceKind.PRINTER,S,"P02 纪念票打印");
        var tray=level.getCapability(Capabilities.ItemHandler.BLOCK,printer.getBlockPos(),Direction.UP);
        tray.insertItem(0,new ItemStack(Items.PAPER,48),false);
        tray.insertItem(1,new ItemStack(Items.BOOK,16),false);
        text(0,1.34,11,S,AQUA,1.25,"接 待 台    /    W E L C O M E");
        text(-3,1.36,11,S,PAPER,.92,"访客机");
        text(3,1.36,11,S,PAPER,.92,"纸与书");
        stock(p(3,1,11),S,"打印耗材",new ItemStack(Items.PAPER,64),new ItemStack(Items.BOOK,32));
        fixture(1,2,11,FixtureBlock.Style.KEYBOARD,S);

        fill(-13,1,8,-9,1,8,NIGHT);
        fill(-13,2,7,-9,5,7,WOOD);
        board(-11,3,8,S,2,AQUA,"A    访客服务","手机已配对全馆设备\n搜索 C01 观看中庭\n搜索 C07 远眺湖畔");
        g.wired(p(-12,2,8),DeviceKind.REDSTONE_CONTROLLER,E,RELAY);
        put(-11,2,8,Blocks.REDSTONE_LAMP);
        text(-11,1.32,8,S,GOLD,1.05,"L01   /   试调红石输出");
        fixture(-9,2,8,FixtureBlock.Style.SERVER_BAY,S);
        fill(9,1,8,13,1,8,NIGHT);
        fill(9,2,7,13,5,7,WOOD);
        board(11,3,8,S,2,GOLD,"B    网络实验","拿起诊断仪查看暗线\n潜行点起点，再点终点\n测量光程与交换次数");
        g.wired(p(10,2,8),DeviceKind.COMPUTER,S,"接入终端");
        g.radio(p(12,2,8),DeviceKind.SPEAKER,S,"P03 无线提示音");
        text(11,1.33,8,S,AQUA,1.12,"有线电脑      /      无线播放器");
        put(0,7,16,NIGHT);
        put(0,7,17,WOOD);
        g.ptz(p(0,6,16),CAM,-.6,3,-3,false);
    }

    void orbit() {
        for(int i=-3;i<=3;i++) for(int j=-3;j<=3;j++) {
            int r=i*i+j*j;
            if (r<=10) put(i,1,j-1,r>=8?NIGHT:r>=5?BRASS:EDGE);
            if (r<=6) put(i,2,j-1,r<=2?GRAPHITE:OXIDE);
            if (r==9) put(i,1,j-1,BLACK);
        }
        for (var dir:new Direction[]{E,S,W,N}) {
            var plaque=p(0,1,-1).relative(dir,3);
            int x=plaque.getX()-BASE.getX(),z=plaque.getZ()-BASE.getZ();
            for(int i=-1;i<=1;i++) put(x+i*dir.getStepZ(),1,z+i*dir.getStepX(),BLACK);
            text(x,1.32,z,dir,GOLD,1.28,"回 路    /    O R B I T");
        }
        motor(p(0,1,-1),Direction.UP,3);
        face(0,2,-1,mod("create:mechanical_bearing"),Direction.UP);
        put(0,3,-1,BRASS);
        // Two interleaved rising filaments joined to the central spindle.
        int[][] curve={{1,0},{2,0},{2,1},{1,1},{1,2},{0,2},{-1,2},{-1,1},{-2,1},{-2,0},{-2,-1},{-1,-1},{-1,-2},{0,-2}};
        for(int s:new int[]{-1,1}) {
            for(int i=0;i<curve.length;i++) {
                int y=3+i/2,x=s*curve[i][0],z=s*curve[i][1]-1;
                put(x,y,z,i%4==0 ? (s<0?ICE:WARM) : (s<0?TEAL:BRASS));
                if(i%2==1 && i<curve.length-1) put(x,y+1,z,s<0?OXIDE:COPPER);
            }
            put(0,9,s-1,s<0?ICE:WARM);
        }
        put(0,9,-1,BRASS);
        level.addFreshEntity(new SuperGlueEntity(level,SuperGlueEntity.span(p(-2,3,-3),p(2,9,1))));
    }
}
