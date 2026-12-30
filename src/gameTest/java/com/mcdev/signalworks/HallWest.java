package com.mcdev.signalworks;

import static com.mcdev.signalworks.FixtureBlock.Style.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

final class HallWest extends HallGallery {
    static final String ENTRY="A01 门禁", DOOR="A02 门锁", OCC="A03 客厅感应", LAMP="A04 会客灯",
            PLC="A05 生活联动", FILES="D01 档案柜", MON="M02 家庭影院";
    HallWest(HallGrid grid) { super(grid); }

    void living() {
        for(int x=-43;x<=-20;x++) {
            fill(x,1,1,x,4,1, x==-43 || x==-20 || x==-30 || x==-39?WOOD:TINT);
            put(x,5,1,CEDAR);
            slab(x,6,1,Blocks.DARK_OAK_SLAB,false);
        }
        fill(-42,1,1,-40,4,1,Blocks.AIR);
        for(int x:new int[]{-43,-39,-28,-23,-20}) {
            fill(x,1,1,x,4,1,WOOD);
            put(x,4,1,WARM);
            put(x,1,1,BRASS);
        }
        fill(-27,1,1,-24,4,1,IVORY);
        fill(-27,3,1,-24,4,1,BLACK);
        text(-25.5,4.14,1,N,AQUA,1.88,"01   智能生活");
        text(-25.5,3.37,1,N,PAPER,1.15,"手持访客证  ·  右击读卡器");
        text(-27,1.38,0,N,AQUA,.99,"A01");
        var gate=Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING,S);
        state(-25,1,1,gate.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER));
        state(-25,2,1,gate.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        put(-25,1,2,Blocks.STONE_PRESSURE_PLATE);

        fill(-29,1,13,-38,5,13,WOOD);
        fill(-30,1,12,-37,1,12,IVORY);
        fill(-30,2,12,-37,2,12,NIGHT);
        for(int x:new int[]{-30,-37}) {
            fill(x,2,12,x,5,12,BRASS);
            fill(x,3,12,x,4,12,WARM);
        }
        fill(-31,5,12,-36,5,12,BLACK);
        text(-33.5,5.27,12,N,GOLD,1.4,"M02  /  THE LOUNGE");
        text(-33.5,2.4,12,N,PAPER,.92,"感应会客灯  ·  走近沙发开启");
        grid.west=grid.new Hub(p(-22,2,11),N,"N03 家庭交换",grid.central,true);
        var g=grid.west;
        grid.wall(g,-32,4,12,N,4,2,MON,"晴  /  24 °C\n欢迎回家");
        for(int x:new int[]{-31,-36}) g.wired(p(x,3,12),DeviceKind.SPEAKER,N,x==-31?"P04 客厅左":"P05 客厅右");
        fill(-37,1,4,-30,1,10,Blocks.WHITE_CARPET);
        for(int x=-36;x<=-31;x++) face(x,1,5,Blocks.DARK_OAK_STAIRS,N);
        for(int x:new int[]{-37,-30}) {
            for(int z=5;z<=7;z++) face(x,1,z,Blocks.DARK_OAK_STAIRS,x==-37?W:E);
            put(x,2,5,Blocks.POTTED_BAMBOO);
        }
        for(int x=-35;x<=-32;x++) slab(x,1,8,Blocks.SMOOTH_QUARTZ_SLAB,true);
        put(-35,2,8,Blocks.POTTED_LILY_OF_THE_VALLEY);
        put(-32,2,8,Blocks.BROWN_CARPET);
        for(int x:new int[]{-34,-33}) {
            fill(x,6,6,x,9,6,Blocks.CHAIN);
            put(x,5,6,BRASS);
        }
        fill(-35,5,6,-32,5,6,WOOD);
        for(int x:new int[]{-32,-35}) put(x,5,6,BRASS);
        for(int x:new int[]{-39,-28}) pot(x,1,11,true);
        pot(-42,1,3,false);
        fill(-44,1,6,-44,4,11,WOOD);
        for(int z=6;z<=11;z++) {
            put(-44,1,z,CEDAR);
            for (int h=2;h<=4;h++) if ((z+h)%3!=0) put(-44,h,z,Blocks.BOOKSHELF);
        }
        for(int z=7;z<=10;z++) face(-41,1,z,Blocks.BIRCH_STAIRS,W);
        put(-40,1,8,Blocks.SCAFFOLDING);
        put(-40,2,8,Blocks.POTTED_AZALEA);

        for(int x=-26;x<=-21;x++) {
            fixture(x,1,11,OPERATOR_DESK,N);
            fill(x,1,12,x,4,12,CEDAR);
        }
        fill(-26,3,11,-21,4,11,BLACK);
        text(-23.5,4.13,11,N,AQUA,1.6,"A05  家庭联动");
        text(-23.5,3.24,11,N,PAPER,.99,"读卡器 → 门锁    /    人体感应 → 会客灯\n在终端设备页选择 A05 查看两条规则");
        var pc=g.wired(p(-25,2,11),DeviceKind.COMPUTER,N,"家庭终端");
        fixture(-26,2,11,DUAL_MONITOR,N);
        fixture(-24,2,11,KEYBOARD,N);
        fixture(-24,1,9,OFFICE_CHAIR,S);
        var plc=g.wired(p(-23,2,11),DeviceKind.LOGIC_UNIT,N,PLC);
        g.powered(p(-21,2,11),DeviceKind.CHARGER,N,"家庭充电座");
        var reader=g.wired(p(-27,2,0),DeviceKind.CARD_READER,N,ENTRY);
        var relay=g.wired(p(-26,1,1),DeviceKind.REDSTONE_CONTROLLER,E,DOOR);
        var sensor=g.radio(p(-34,4,6),DeviceKind.SENSOR,N,OCC);
        var lamp=g.wired(p(-33,4,6),DeviceKind.SMART_LIGHT,N,LAMP);
        grid.setup.add(()->{
            sensor.automation().configure(grid.host,pc.identity(),-5,"");
            rule(plc,pc,0,reader,relay);
            rule(plc,pc,1,sensor,lamp);
            grid.host.setShiftKeyDown(true);
            reader.automation().card(grid.host,grid.access);
            grid.host.setShiftKeyDown(false);
        });
        pot(-20,1,3,true);
        displayBox(-21,5,W,"家庭组件",item(Signalworks.ACCESS_CARD.get(),1),item(Signalworks.RADIO_CARD.get(),8),
                item(Signalworks.block(DeviceKind.SENSOR),2),item(Signalworks.block(DeviceKind.LOGIC_UNIT),2),
                item(Signalworks.block(DeviceKind.SMART_LIGHT),2),item(Signalworks.block(DeviceKind.CARD_READER),2));
        fill(-34,2,1,-31,3,1,BLACK);
        text(-32.5,3.15,1,N,GOLD,1.4,"客 厅   /   HOME");
        text(-32.5,2.28,1,N,PAPER,.96,"刷卡入户   ·   右侧设有开放入口");
        put(-27,1,0,NIGHT);
        put(-26,1,0,IVORY);
        text(-26,1.39,0,N,0x184044,.88,"门锁");
        for(int x:new int[]{-40,-42}) fixture(x,1,0,SECURITY_POST,N);
    }

    private void rule(MachineEntity plc, MachineEntity pc, int i, MachineEntity from, MachineEntity to) {
        String body=from.getBlockPos().asLong()+","+to.getBlockPos().asLong()+",1,0";
        if (!plc.automation().configure(grid.host,pc.identity(),i,body))
            throw new IllegalStateException("Home rule "+i);
    }

    void archive() {
        for(int x=-44;x<=-18;x++) for (int z=-19;z<=-7;z++)
            fixture(x,0,z,x%3==-2 && x<=-34?VENTED_FLOOR:FLOOR_PANEL,N);
        for(int x:new int[]{-43,-40,-37}) {
            for(int z=-17;z<=-10;z++) {
                fixture(x,5,z,CABLE_TRAY,N);
                if (z%4==-1) continue;
                for(int h=1;h<=3;h++) fixture(x,h,z,z==-14?COOLING_UNIT:SERVER_BAY,E);
                slab(x,4,z,Blocks.POLISHED_BLACKSTONE_SLAB,false);
            }
            for(int h=1;h<=3;h++) fixture(x,h,-9,h==2?COOLING_UNIT:SERVER_BAY,S);
            for (int z:new int[]{-16,-11}) fill(x,6,z,x,9,z,Blocks.CHAIN);
        }
        for(int z=-18;z<=-9;z++) {
            for(int y=1;y<=4;y++) fixture(-35,y,z,GLASS_SCREEN,E);
            fixture(-35,5,z,CEILING_BAFFLE,E);
        }
        for(int x=-43;x<=-36;x++) {
            fixture(x,5,-9,CABLE_TRAY,E);
            fill(x,4,-9,x,4,-9,BLACK);
            for(int y=1;y<=3;y++) fixture(x,y,-8,GLASS_SCREEN,S);
        }
        text(-39.5,4.23,-9,S,AQUA,1.7,"机 柜 区   /   RACKS     01    02    03");
        for (int x=-33;x<=-27;x++) {
            fixture(x,1,-15,OPERATOR_DESK,S);
            if(x%3==-1) fixture(x,1,-13,OFFICE_CHAIR,N);
            if(x%2==0) fixture(x,2,-15,DUAL_MONITOR,S);
            else fixture(x,2,-15,KEYBOARD,S);
        }
        fill(-34,1,-18,-26,5,-18,GRAPHITE);
        fill(-34,1,-17,-26,1,-17,NIGHT);
        fill(-34,3,-17,-26,5,-17,BLACK);
        for(int x:new int[]{-34,-26}){
            fill(x,2,-17,x,5,-17,OXIDE);
            put(x,5,-17,LIME);
        }
        text(-30,4.79,-17,S,AQUA,1.95,"02    数 据 中 心");
        text(-30,4.13,-17,S,PAPER,1.29,"D01  档案柜    /    数据盘可带走脚本");
        text(-30,3.32,-17,S,SILVER,1.08,"选中文件  →  空白盘右击导出  →  右击机器人导入");
        fixture(-33,2,-17,COOLING_UNIT,S);
        fixture(-27,2,-17,SERVER_BAY,S);
        for(int x:new int[]{-32,-28}) fixture(x,2,-17,SERVER_BAY,S);
        grid.archive=grid.new Hub(p(-22,2,-17),S,"N04 机房交换",grid.central,true);
        var g=grid.archive;
        var rack=g.wired(p(-30,2,-17),DeviceKind.DATA_RACK,S,FILES);
        var pc=g.wired(p(-29,2,-15),DeviceKind.COMPUTER,S,"档案终端");
        fixture(-31,2,-17,COOLING_UNIT,S);
        fixture(-29,2,-17,COOLING_UNIT,S);
        for(int x:new int[]{-33,-27}) fixture(x,1,-8,SECURITY_POST,S);
        displayBox(-33,-10,E,"数据盘",item(Signalworks.DATA_DRIVE.get(),1),item(Signalworks.DATA_DRIVE.get(),1),
                item(Signalworks.DATA_DRIVE.get(),1),item(Signalworks.DATA_DRIVE.get(),1));
        displayBox(-27,-10,W,"机房装饰",java.util.Arrays.stream(FixtureBlock.Style.values()).limit(13)
                .map(s->item(Signalworks.fixture(s),8)).toArray(ItemStack[]::new));
        for(int x=-33;x<=-27;x+=6) {
            fill(x,6,-14,x,9,-14,Blocks.CHAIN);
            put(x,5,-14,OXIDE);
        }
        fill(-32,5,-14,-28,5,-14,ICE);
        fill(-33,6,-14,-27,6,-14,GRAPHITE);
        fill(-33,6,-8,-27,6,-8,BLACK);
        fill(-33,7,-8,-27,7,-8,OXIDE);
        for(int x:new int[]{-33,-27}) fill(x,8,-8,x,9,-8,Blocks.CHAIN);
        text(-30,6.21,-8,S,AQUA,1.99,"02   数据中心    /    DATA");
        fill(-24,1,-18,-18,5,-18,GRAPHITE);
        fill(-24,1,-17,-18,1,-17,NIGHT);
        fill(-24,4,-17,-18,5,-17,BLACK);
        text(-21,5.19,-17,S,AQUA,1.83,"光纤配线架");
        text(-21,4.31,-17,S,PAPER,1.14,"八路独立续接    /    交换机分流");
        for(int x:new int[]{-24,-18}) fill(x,2,-17,x,4,-17,OXIDE);
        for(int x:new int[]{-23,-19}) fixture(x,3,-17,WALL_CONDUIT,S);
        fixture(-23,2,-17,COOLING_UNIT,S);
        var jack=p(-21,3,-17);
        level.setBlockAndUpdate(jack,Signalworks.block(DeviceKind.FIBER_JACK).defaultBlockState().setValue(HORIZONTAL_FACING,S));
        var direct=g.powered(p(-20,2,-17),DeviceKind.COMPUTER,S,"跳线终端");
        SignalworksLab.wire(level,g.panel,g.port++,jack,3);
        SignalworksLab.wire(level,jack,3,direct.getBlockPos(),0);
        var box=p(-19,2,-17);
        level.setBlockAndUpdate(box,Signalworks.utility(UtilityBlock.Style.SERVICE_BOX).defaultBlockState().setValue(HORIZONTAL_FACING,S));
        g.power(box);
        var status=grid.unit(p(-21,2,-17),DeviceKind.SMART_LIGHT,S,"D02 配线灯");
        grid.lines.power(box,status.getBlockPos(),box.below());
        SignalworksLab.wire(level,g.panel,g.port++,jack,6);
        SignalworksLab.wire(level,jack,6,status.getBlockPos(),0);
        status.setOutput(15);
        displayBox(-20,-10,S,"配线工具",item(Signalworks.FIBER_SPOOL.get(),1),item(Signalworks.block(DeviceKind.FIBER_JACK),16),
                item(Signalworks.INSTALLER.get(),1),item(Signalworks.utility(UtilityBlock.Style.SERVICE_BOX),8),
                item(Signalworks.block(DeviceKind.SWITCH),4),item(Signalworks.CIRCUIT_BOARD.get(),8));
        pot(-18,1,-8,true);
        fill(-34,7,-10,-34,9,-10,GRAPHITE);
        g.ptz(p(-34,6,-10),"C02 机房巡检",-26,2,-16,false);
        grid.setup.add(()->{
            save(rack,pc,0,"光网科技馆.txt",HallLobby.WELCOME);
            save(rack,pc,1,"welcome.py","from signalworks import robot\nprint('欢迎来到光网科技馆')\nprint(robot.energy())\n");
        });
        fill(-45,1,-6,-45,6,0,WOOD);
        fill(-44,2,-5,-44,5,-1,BLACK);
        fill(-44,1,-5,-44,1,-1,OXIDE);
        text(-44,4.95,-3,E,AQUA,1.98,"西 馆    W");
        text(-44,4.01,-3,E,PAPER,1.3,"←   智能生活  01");
        text(-44,3.31,-3,E,PAPER,1.3,"02  数据中心    →");
        text(-44,2.43,-3,E,GOLD,1.05,"转身直行   /   中庭 · 东馆");
    }

    private void save(MachineEntity rack,MachineEntity pc,int slot,String name,String text) {
        var request=new ArchivePacket(0,rack.getBlockPos().asLong(),slot,ArchivePacket.Action.WRITE,name,text,new byte[0]);
        if (!"rack_saved".equals(rack.rack().access(grid.host,pc.identity(),request)))
            throw new IllegalStateException("File "+name);
    }
}
