package com.mcdev.signalworks;

import static com.mcdev.signalworks.FixtureBlock.Style.*;
import static com.mcdev.signalworks.UtilityBlock.Style.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

final class HallYard extends HallGallery {
    static final String TURRET="T01 雪球炮台", BRUSH="G01 A 相", SCOPE="C05 靶场全景";
    static final BlockPos ROTOR=p(22,3,-40), METER=p(26,3,-40);
    static final BlockPos STAND=p(-27,2,-34);
    HallYard(HallGrid grid) { super(grid); }

    void outdoors() {
        for(int s:new int[]{-1,1}) {
            fill(s*9,0,-29,s*10,0,-52,STONE);
            fill(s*3,1,-34,s*6,1,-34,NIGHT);
            fill(s*3,1,-35,s*6,4,-35,WOOD);
            fill(s*3,3,-34,s*6,4,-34,BLACK);
            fill(s*3,5,-34,s*6,5,-35,IVORY);
            for(int x:new int[]{3,6}) {
                put(s*x,2,-34,WARM);
                put(s*x,1,-34,BRASS);
                put(s*x,5,-34,COPPER);
            }
            text(s*4.5,4.23,-34,S,s<0?AQUA:GOLD,1.43,s<0?"←   06    安防靶场":"05    电力走廊   →");
            text(s*4.5,3.37,-34,S,PAPER,.93,s<0?"调整功率  ·  观察落点":"三相机组  ·  户外线路");
            var tower=p(s*9,1,-42);
            fill(8*s,0,-43,10*s,0,-41,NIGHT);
            for(int off:new int[]{-1,1}) put(9*s+off,0,-42,ICE);
            new LinePlan(2,tower,S).parts.forEach(level::setBlockAndUpdate);
            put(s*9,1,-40,BLACK);
            text(s*9,1.31,-40,S,s<0?AQUA:GOLD,.82,s<0?"B02":"B03");
        }
        grid.yard=grid.new Hub(p(4,2,-34),S,"N07 室外交换",grid.central,true);
        var g=grid.yard;
        g.wired(p(5,2,-34),DeviceKind.COMPUTER,S,"电力终端");
        g.wired(p(-4,2,-34),DeviceKind.COMPUTER,S,"靶场终端");
        g.wired(p(-5,2,-34),DeviceKind.SPEAKER,S,"P06 后场广播");
        g.wired(p(-9,12,-42),DeviceKind.BASE_STATION_MEDIUM,S,"B02 西场中继");
        g.wired(p(9,12,-42),DeviceKind.BASE_STATION_LONG,S,"B03 东场宏站");
        LineQa.pair(level,p(-19,1,-54),38,1,E);
        LineQa.pair(level,p(15,1,-47),24,0,E);
        for(int x:new int[]{-19,19}) {
            fill(x-2,0,-56,x+2,0,-52,NIGHT);
            for(int i:new int[]{-2,2}) for(int j:new int[]{-2,2}) put(x+i,0,-54+j,ICE);
        }
        stand(0,-54,S,3,"鼓形双回路铁塔","双侧三层横担   /   悬垂绝缘子串\n手持线路放样仪可预览整塔",GOLD);
        displayBox(0,-53,S,"杆塔工具",item(Signalworks.LINE_BUILDER.get(),1),gear("create:wrench"),
                item(Signalworks.FIBER_SPOOL.get(),1),item(Signalworks.block(DeviceKind.TOWER),32));
        stand(0,-64,S,4,"湖畔观测   /   C07","下方终端   →   设备   →   搜索 C07   →   查看\n北行 480 格可抵达湖畔观测站",AQUA);
        fill(-1,1,-63,1,1,-63,NIGHT);
        put(-1,1,-63,ICE);
        put(1,1,-63,ICE);
        g.wired(p(0,2,-63),DeviceKind.COMPUTER,S,"湖畔观测终端");
        for(int s:new int[]{-1,1}) {
            board(6*s,1,-45,S,1,s<0?AQUA:GOLD,s<0?"B02  中型":"B03  远程",s<0?"55 W   /   1,024 m":"140 W   /   2,048 m");
            pot(s*6,1,-48,false);
        }
    }

    private void connectAC(BlockPos a,int pin,BlockPos b,int pin2) {
        var down=a.atY(BASE.getY()-1);
        var up=b.atY(down.getY());
        grid.lines.powerPin(a,pin,b,pin2,down,new BlockPos(down.getX(),down.getY(),up.getZ()),up);
    }

    void generator() {
        fill(17,1,-41,27,1,-39,NIGHT);
        fill(17,2,-41,27,5,-41,GRAPHITE);
        fill(17,5,-40,27,5,-40,BLACK);
        fill(18,6,-40,26,6,-40,COPPER);
        for(int x:new int[]{17,27}) {
            fill(x,2,-40,x,4,-40,WOOD);
            put(x,5,-40,WARM);
            put(x,1,-39,BRASS);
        }
        put(19,2,-40,FRAME);
        put(22,2,-40,FRAME);
        put(26,2,-40,IVORY);
        text(22,5.23,-40,S,GOLD,1.77,"05   /   CEE 三相交流实验");
        text(22,1.29,-39,S,AQUA,1.22,"36 rpm     ·     2 转子     ·     6 定子     ·     右击电刷或分接箱测量");
        var fixture=new AcFixture(level,ROTOR);
        level.setBlockAndUpdate(METER,Signalworks.utility(DISTRIBUTION_BOX).defaultBlockState().setValue(HORIZONTAL_FACING,S));
        var from=p(15,8,-47);
        var to=p(39,8,-47);
        for(int pin=0;pin<4;pin++) {
            fixture.wire(pin,METER,pin);
            connectAC(METER,pin,from,pin);
        }
        fill(29,1,-41,36,1,-40,NIGHT);
        fill(29,2,-41,36,4,-41,GRAPHITE);
        fill(29,4,-40,36,4,-40,BLACK);
        for(int x:new int[]{29,36}) {
            fill(x,2,-40,x,4,-40,COPPER);
            put(x,3,-40,WARM);
        }
        text(32.5,4.29,-40,S,GOLD,1.36,"经架空四线    /    三相负载");
        text(32.5,1.35,-40,S,PAPER,1.17,"每盏接一相与 N    ·    约 220 V / 18 W");
        var g=grid.yard;
        var colors=new net.minecraft.world.level.block.Block[]{Blocks.YELLOW_CONCRETE,Blocks.GREEN_CONCRETE,Blocks.RED_CONCRETE};
        for(int i=1;i<=3;i++) {
            int x=28+2*i;
            char phase=(char)(64+i);
            var target=p(x,2,-40);
            put(x,3,-40,colors[i-1]);
            put(x+1,3,-40,BLACK);
            text(x+1,3.35,-40,S,PAPER,1.38,""+phase);
            var light=grid.unit(target,DeviceKind.SMART_LIGHT,S,"G0"+i+" "+phase+" 相");
            grid.acLoads.add(light);
            connectAC(to,i,target,0);
            connectAC(to,0,target,1);
            if(i<=2) {
                grid.lines.fibre(g.panel,g.port++,from.below(2),i-1,g.panel.below(3),p(15,-1,-34),p(15,-1,-47));
                grid.lines.fibre(to.below(2),i-1,target,0,to.atY(BASE.getY()-1),p(x,-1,-47),p(x,-1,-40));
            } else g.patch(target);
            light.setOutput(15);
        }
        displayBox(15,-36,S,"仪表",item(Signalworks.DIAGNOSTIC.get(),1),gear("create:wrench"),item(Signalworks.INSTALLER.get(),1));
        displayBox(41,-36,S,"供电配件",java.util.Arrays.stream(UtilityBlock.Style.values())
                .map(s->item(Signalworks.utility(s),4)).toArray(ItemStack[]::new));
        fill(38,1,-42,42,1,-41,NIGHT);
        fill(38,2,-42,42,4,-42,IVORY);
        fill(38,4,-41,42,4,-41,BLACK);
        text(40,4.35,-41,S,AQUA,1.15,"入户支架  /  耐张串");
        fixture(38,3,-41,LINE_SIGN,S);
        level.setBlockAndUpdate(p(39,3,-41),Signalworks.utility(SERVICE_BRACKET).defaultBlockState().setValue(HORIZONTAL_FACING,S));
        level.setBlockAndUpdate(p(41,3,-41),Signalworks.utility(TENSION_STRING).defaultBlockState().setValue(HORIZONTAL_FACING,S));
        level.setBlockAndUpdate(p(39,2,-41),Signalworks.utility(SERVICE_BOX).defaultBlockState().setValue(HORIZONTAL_FACING,S));
        LineQa.link(level,p(39,3,-41),p(39,2,-41),2);
        fixture(42,3,-41,CANTILEVER,S);
        for(int x:new int[]{14,22,32,42}) fixture(x,1,-34,SECURITY_POST,S);
        grid.setup.add(()->{
            for(var load:grid.acLoads) {
                var electrical=load.supply();
                if (Math.abs(electrical.voltage()-220)>5 || Math.abs(electrical.watts()-18)>1)
                    throw new IllegalStateException("Three-phase circuit "+load.getBlockPos()+" "+electrical);
                Signalworks.LOGGER.info("SW_HALL AC phase={} volts={} watts={}",load.getBlockPos(),electrical.voltage(),electrical.watts());
            }
        });
    }

    void range() {
        for(int z=-49;z<=-34;z++) {
            for(int x:new int[]{-33,-21}) {
                fill(x,1,z,x,4,z,z%5==0?FRAME:TINT);
                slab(x,5,z,Blocks.POLISHED_BLACKSTONE_SLAB,false);
                if (z%5==0) put(x,4,z,WARM);
            }
            for(int x=-32;x<=-22;x++) {
                put(x,0,z,z%4==0?IVORY:x==-27?COPPER:EDGE);
                if(x==-32 || x==-22) put(x,0,z,z%2==0?Blocks.YELLOW_CONCRETE:NIGHT);
            }
        }
        fill(-33,1,-49,-21,6,-49,NIGHT);
        fill(-32,5,-48,-22,5,-48,BLACK);
        for(int x=-33;x<=-21;x++) put(x,6,-48,x%3==0?WARM:COPPER);
        text(-27,5.22,-48,S,GOLD,1.99,"06    靶  场     /     RANGE");
        for (int x:new int[]{-31,-27,-23}) {
            fill(x-1,2,-48,x+1,4,-48,IVORY);
            put(x,3,-48,Blocks.TARGET);
            put(x,2,-48,Blocks.REDSTONE_LAMP);
            for (int sign:new int[]{-1,1}) {
                put(x+sign,2,-48,Blocks.RED_CONCRETE);
                put(x+sign,4,-48,Blocks.RED_CONCRETE);
            }
        }
        for(int i=0;i<2;i++) {
            var dummy=EntityType.HUSK.create(level);
            dummy.moveTo(v(i==0?-24:-30,1,i==0?-43:-45),0,0);
            dummy.setYHeadRot(0);
            dummy.setYBodyRot(0);
            dummy.setNoAi(true);
            dummy.setSilent(true);
            dummy.setPersistenceRequired();
            dummy.setCustomName(Component.literal("靶标 0"+(i+1)));
            dummy.addTag("signalworks_target");
            level.addFreshEntity(dummy);
        }
        for(int x=-32;x<=-22;x++) {
            put(x,1,-34,GRAPHITE);
            put(x,0,-33,x%2==0?NIGHT:Blocks.YELLOW_CONCRETE);
            if(Math.abs(x+27)>2) fixture(x,2,-34,GLASS_SCREEN,S);
        }
        put(-27,1,-34,BLACK);
        text(-27,1.31,-34,S,AQUA,1.16,"T01");
        var g=grid.yard;
        var turret=g.wired(STAND,DeviceKind.TURRET,N,TURRET);
        turret.changeCameraModule(item(Signalworks.CAMERA_MODULE.get(),1),grid.host);
        turret.ammunition().insertItem(0,item(Items.SNOWBALL,16),false);
        turret.rig().targets(TurretTargets.parse("minecraft:husk"));
        turret.rig().launchPower(65);
        turret.rig().automatic(false);
        turret.rig().aim(0,-8);
        turret.syncPanel();
        g.wired(p(-29,2,-34),DeviceKind.COMPUTER,S,"靶场控制");
        displayBox(-25,-33,S,"雪球",item(Items.SNOWBALL,16),item(Items.SNOWBALL,16),item(Items.SNOWBALL,16),item(Signalworks.CAMERA_MODULE.get(),1));
        stand(-17,-36,S,3,"T01   /   雪球炮台","手机选择 T01，打开炮台镜头\n调整功率，观察雪球落点\n自动模式锁定两侧尸壳",AQUA);
        stand(-38,-36,S,3,"C05   /   固定机位","门架上的固定镜头可看靶场全景\n按 F 全屏    ·    试试补光与拍照",GOLD);
        fill(-33,1,-32,-33,6,-32,GRAPHITE);
        fill(-21,1,-32,-21,6,-32,GRAPHITE);
        fill(-33,6,-32,-21,6,-32,WOOD);
        for(int x:new int[]{-33,-21}) {
            put(x,5,-32,WARM);
            put(x,1,-32,BRASS);
        }
        fixture(-32,5,-32,DIAGONAL_BRACE,N);
        fixture(-22,5,-32,DIAGONAL_BRACE,S);
        fill(-31,5,-32,-23,5,-32,BLACK);
        text(-27,5.22,-32,S,GOLD,1.81,"06   安防试验场    /    T01");
        put(-27,4,-32,FRAME);
        put(-27,3,-32,FRAME);
        g.wired(p(-27,3,-33),DeviceKind.CAMERA,N,SCOPE);
        fill(-36,1,-46,-36,3,-46,NIGHT);
        fill(-36,4,-46,-36,7,-46,WOOD);
        fill(-36,7,-46,-32,7,-46,GRAPHITE);
        fixture(-35,6,-46,DIAGONAL_BRACE,N);
        g.ptz(p(-32,6,-46),"C06 靶场回看",-27,2,-33,true);
        pot(-42,1,-39,true);
        pot(-12,1,-39,true);
    }
}
