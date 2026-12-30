package com.mcdev.signalworks;

import static com.mcdev.signalworks.FixtureBlock.Style.*;
import net.minecraft.core.BlockPos;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

final class HallIndustry extends HallGallery {
    static final String PICK="R01 鉴石", COURIER="R02 飞梭", FACTORY="F01 六炉阵列", SINGLE="F02 独立电炉", LIVE="R03 作业灯";
    static final BlockPos PLUG=p(29,2,11), START=p(33,1,6), END=p(41,1,6);
    static final String MINING="""
            from signalworks import robot, network
            print("R01", robot.battery(), "%%")
            network.redstone(%s, 15)
            for z in range(%d, %d):
                if robot.mine(%d, %d, z):
                    robot.wait(0.65)
                    print(z, robot.place("cobblestone", %d, %d, z))
                    robot.wait(0.45)
            network.redstone(%s, 0)
            robot.return_home()
            print("R01 done")
            """.formatted(xyz(PLUG),p(27,1,6).getZ(),p(27,1,9).getZ(),p(27,1,6).getX(),p(27,1,6).getY(),
                    p(27,1,6).getX(),p(27,1,6).getY(),xyz(PLUG));
    static final String LOGISTICS="""
            from signalworks import robot
            print("R02", robot.signal(), "%%")
            for stop in range(2):
                moved = robot.take(%s, "copper_ingot", 4)
                print("Load", moved)
                if moved > 0:
                    robot.wait(0.4)
                    print("Arrive", robot.deposit(%s, "copper_ingot", moved))
                robot.wait(0.4)
            robot.return_home()
            print("R02 done")
            """.formatted(xyz(START),xyz(END));

    private static String xyz(BlockPos p) { return p.getX()+", "+p.getY()+", "+p.getZ(); }
    HallIndustry(HallGrid grid) { super(grid); }

    private void zone(int mid) {
        for(int x=mid-5;x<=mid+5;x++) for(int z=2;z<=10;z++) {
            boolean edge=Math.abs(x-mid)==5 || z==2 || z==10;
            if (edge) put(x,0,z, (x+z)%2==0?NIGHT:Blocks.YELLOW_CONCRETE);
            else put(x,0,z,(x==mid && z%2==0)?IVORY:STONE);
        }
        for(int s:new int[]{-1,1}) {
            int x=mid+s*5;
            for(int z=2;z<=10;z++) {
                fixture(x,1,z,GLASS_SCREEN,E);
                if(z==2 || z==10) fixture(x,1,z,SECURITY_POST,N);
            }
            for(int j=2;j<=4;j++) fixture(mid+s*j,1,2,GLASS_SCREEN,N);
            fill(mid+4*s,1,12,mid+4*s,5,12,GRAPHITE);
            put(mid+4*s,4,12,WARM);
            put(mid+4*s,1,12,BRASS);
        }
        fill(mid-3,1,12,mid+3,4,12,BLACK);
        fill(mid-3,5,12,mid+3,5,12,COPPER);
        fill(mid-3,1,11,mid+3,1,11,FRAME);
        for(int x=mid-3;x<=mid+3;x++) fixture(x,6,12,CEILING_BAFFLE,S);
        for(int x:new int[]{mid-3,mid+3}) fill(x,7,12,x,9,12,Blocks.CHAIN);
    }

    private RobotEntity robot(int x,String name,boolean builder,MachineEntity desk,String code) {
        var g=grid.workshop;
        var pos=p(x,1,7);
        var station=pos.south();
        g.wired(station,DeviceKind.ROBOT_DOCK,N,"充电座 "+name);
        var bot=RobotRegistration.ROBOT.get().create(level);
        bot.moveTo(at(pos),180,0);
        bot.initialize(null,pos);
        bot.setYHeadRot(180);
        bot.setYBodyRot(180);
        bot.energy(builder?415_000:465_000);
        bot.bindDock(station);
        bot.setCustomName(Component.literal(name));
        bot.setCustomNameVisible(true);
        bot.setItemSlot(EquipmentSlot.FEET,item(builder?Items.DIAMOND_BOOTS:Items.IRON_BOOTS,1));
        bot.setItemSlot(EquipmentSlot.MAINHAND,item(builder?Items.DIAMOND_PICKAXE:Items.IRON_SWORD,1));
        if(!builder) bot.setItemSlot(EquipmentSlot.CHEST,item(Items.GOLDEN_CHESTPLATE,1));
        bot.cargo.setStackInSlot(0,item(Items.IRON_INGOT,8));
        bot.cargo.setStackInSlot(1,item(Items.BREAD,4));
        bot.cargo.setStackInSlot(2,item(Items.IRON_HELMET,1));
        bot.cargo.setStackInSlot(3,item(Items.IRON_AXE,1));
        if(builder) {
            bot.cargo.setStackInSlot(4,item(Items.COBBLESTONE,16));
            bot.cargo.setStackInSlot(5,item(Items.SMOOTH_QUARTZ,24));
            bot.cargo.setStackInSlot(6,item(Items.CYAN_CONCRETE,16));
            bot.cargo.setStackInSlot(7,item(Items.SEA_LANTERN,8));
        }
        var result=bot.program.launch(code,desk.identity(),false);
        if (!result.isEmpty()) throw new IllegalStateException(name+" script "+result);
        level.addFreshEntity(bot);
        grid.team.add(bot);
        return bot;
    }

    void lab() {
        zone(25);
        zone(37);
        for(int x=20;x<=42;x+=11) {
            fill(x,6,1,x,9,1,Blocks.CHAIN);
            put(x,5,1,BRASS);
        }
        fill(26,6,1,36,7,1,BLACK);
        fill(26,8,1,36,8,1,WOOD);
        text(31,7.23,1,N,GOLD,2.24,"03    作 业 机 器 人");
        text(31,6.21,1,N,PAPER,1.56,"手机  →  机器人  →  选择机体  →  Python 3  →  F5");
        text(25,4.11,12,N,GOLD,1.78,"R01  鉴石    /    REBUILD");
        text(25,3.16,12,N,PAPER,1.12,"开作业灯  ·  逐块采掘  ·  用掉落物复原\n空手右击检查工具、护甲与材料");
        text(37,4.11,12,N,GOLD,1.78,"R02  飞梭    /    CARGO");
        text(37,3.16,12,N,PAPER,1.15,"每次运行在两个木桶之间搬运八枚铜锭\n从出库端取回铜锭可再次补料");
        grid.workshop=grid.new Hub(p(31,2,11),N,"N05 机器人交换",grid.central,true);
        put(31,1,11,BRASS);
        fill(31,1,12,31,5,12,WOOD);
        var g=grid.workshop;
        var desk=g.wired(p(23,2,11),DeviceKind.COMPUTER,N,"调度终端");
        fixture(22,2,11,DUAL_MONITOR,N);
        fixture(24,2,11,KEYBOARD,N);
        g.wired(PLUG,DeviceKind.REDSTONE_CONTROLLER,W,LIVE);
        put(29,1,11,NIGHT);
        put(28,2,11,Blocks.REDSTONE_LAMP);
        text(28.5,1.37,11,N,GOLD,.86,"R03  作业灯");
        put(31,6,4,GRAPHITE);
        fill(31,7,4,31,9,4,Blocks.CHAIN);
        g.ptz(p(31,5,4),"C03 机器人云台",25.75,1.65,7,true);
        g.wired(p(39,2,11),DeviceKind.COMPUTER,N,"物流终端");
        fixture(40,2,11,DUAL_MONITOR,N);
        fixture(38,2,11,KEYBOARD,N);
        for(int z=6;z<=8;z++) put(27,1,z,Blocks.COBBLESTONE);
        stock(START,N,"R02 来料",item(Items.COPPER_INGOT,64));
        stock(END,N,"R02 出库");
        text(33,1.36,6,N,AQUA,.87,"来料");
        text(41,1.36,6,N,GOLD,.87,"出库");
        displayBox(31,5,N,"备件",item(Signalworks.BATTERY_PACK.get(),4),item(Signalworks.ROBOT_ITEM.get(),1),
                item(Items.IRON_INGOT,16),item(Items.IRON_SWORD,1),item(Items.IRON_HELMET,1),item(Items.IRON_PICKAXE,1));
        var one=robot(25,PICK,true,desk,MINING);
        robot(37,COURIER,false,desk,LOGISTICS);
        fill(18,1,8,18,3,8,IVORY);
        fill(18,1,10,18,3,10,IVORY);
        fill(18,3,8,18,3,10,Blocks.CYAN_CONCRETE);
        put(18,3,9,ICE);
        var plan=SurveyScanner.capture(level,p(18,1,8),p(18,3,10));
        if(plan.isEmpty()) throw new IllegalStateException("Plan empty");
        one.cargo.setStackInSlot(8,plan.copy());
        displayBox(18,5,N,"蓝图",item(Signalworks.SCANNER.get(),1),plan.copy(),item(IVORY,32),item(ICE,8),item(Blocks.CYAN_CONCRETE,16));
        fill(18,4,8,18,4,10,BLACK);
        text(18,4.29,9,E,AQUA,1.21,"蓝图样本  /  灯门");
        grid.setup.add(()->{
            var rack=grid.inventory.get(HallWest.FILES);
            for (int i=0;i<2;i++) {
                var bot=grid.team.get(i);
                rack.rack().access(grid.host,desk.identity(),new ArchivePacket(0,rack.getBlockPos().asLong(),2+i,
                        ArchivePacket.Action.WRITE,bot.label()+".py",bot.program.source(),new byte[0]));
            }
            rack.rack().transfer(grid.host,plan);
            rack.rack().access(grid.host,desk.identity(),new ArchivePacket(0,rack.getBlockPos().asLong(),2,
                        ArchivePacket.Action.SELECT,"","",new byte[0]));
        });
        fill(45,1,-6,45,6,0,WOOD);
        fill(44,2,-5,44,5,-1,BLACK);
        fill(44,1,-5,44,1,-1,COPPER);
        text(44,4.95,-3,W,GOLD,1.98,"东 馆    E");
        text(44,4.01,-3,W,PAPER,1.3,"03  作业机器人   →");
        text(44,3.31,-3,W,PAPER,1.3,"←   柔性制造  04");
        text(44,2.43,-3,W,AQUA,1.05,"转身直行   /   中庭 · 西馆");
    }

    void foundry() {
        for(int x=19;x<=43;x++) for (int z=-18;z<=-7;z++)
            put(x,0,z,z==-8 && x%2==0?COPPER:STONE);
        for(int x:new int[]{21,30,32,43}) {
            fill(x,1,-17,x,6,-17,FRAME);
            fill(x,1,-16,x,5,-16,GRAPHITE);
            put(x,5,-16,WARM);
            put(x,2,-16,BRASS);
            for(int z=-16;z<=-11;z++) fixture(x,6,z,CABLE_TRAY,N);
            fill(x,7,-12,x,9,-12,Blocks.CHAIN);
        }
        fill(22,1,-17,29,6,-17,BLACK);
        fill(22,1,-16,29,1,-16,NIGHT);
        fill(22,4,-16,29,5,-16,BLACK);
        fill(22,6,-16,29,6,-16,COPPER);
        text(25.5,5.17,-16,S,GOLD,1.88,"F01  /  六炉阵列");
        text(25.5,4.24,-16,S,PAPER,1.14,"24 份粗铁已就位   ·   并发 3 台   ·   每批 6 锭");
        text(25.5,1.31,-16,S,AQUA,1.14,"左侧控制器收发物料   /   每台电炉独立接电");
        grid.factory=grid.new Hub(p(22,2,-16),S,"N06 制造交换",grid.central,true);
        var g=grid.factory;
        fixture(22,3,-16,COOLING_UNIT,S);
        fixture(23,2,-16,SERVER_BAY,S);
        fixture(23,3,-16,SERVER_BAY,S);
        var master=g.wired(p(24,2,-16),DeviceKind.FURNACE_ARRAY,S,FACTORY);
        fixture(24,3,-16,COOLING_UNIT,S);
        for(int i=0;i<6;i++) {
            var oven=g.powered(p(25+i%3,2+i/3,-16),DeviceKind.ELECTRIC_FURNACE,S,"炉位 "+(i+1));
            grid.local.add(oven);
            grid.controls.remove(oven);
        }
        for(int x:new int[]{28,29}) for (int y:new int[]{2,3}) fixture(x,y,-16,x==28?COOLING_UNIT:SERVER_BAY,S);
        var control=master.furnace();
        control.configure(0,0,"");
        control.configure(1,FurnaceState.LIMIT,"");
        control.configure(2,3,"");
        control.configure(3,6,"");
        control.stock.setStackInSlot(0,item(Items.RAW_IRON,24));
        for(int x=22;x<=29;x++) {
            fixture(x,1,-9,OPERATOR_DESK,S);
            if(x==23 || x==27) fixture(x,2,-9,DUAL_MONITOR,S);
            if(x==24 || x==28) fixture(x,2,-9,KEYBOARD,S);
        }
        g.wired(p(25,2,-9),DeviceKind.COMPUTER,S,"制造终端");
        g.wired(p(26,2,-9),DeviceKind.COMPUTER,S,"质控终端");
        fixture(24,1,-7,OFFICE_CHAIR,N);
        fixture(28,1,-7,OFFICE_CHAIR,N);
        displayBox(20,-12,E,"备料",item(Items.RAW_IRON,64),item(Items.RAW_GOLD,64),item(Items.SAND,64),item(Items.POTATO,32));
        displayBox(31,-12,S,"产线",item(Signalworks.block(DeviceKind.FURNACE_ARRAY),1),
                item(Signalworks.block(DeviceKind.ELECTRIC_FURNACE),6),gear("create:belt_connector"),gear("create:chute"),gear("create:andesite_funnel"));
        for(int x:new int[]{26,36}) fill(x,7,-7,x,9,-7,GRAPHITE);
        fill(26,6,-7,36,7,-7,BLACK);
        fill(26,8,-7,36,8,-7,COPPER);
        text(31,7.23,-7,S,GOLD,2.25,"04    柔 性 制 造");
        text(31,6.21,-7,S,PAPER,1.4,"终端  →  设备  →  搜索 F01 或 F02  →  启动");
        fill(33,4,-17,42,6,-17,BLACK);
        fill(33,1,-17,42,3,-17,WOOD);
        text(37.5,5.4,-17,S,GOLD,1.84,"F02   独立电炉   +   Create");
        text(37.5,4.35,-17,S,PAPER,1.35,"粗金  →  熔炼  →  溜槽  →  传送带  →  成品桶");
        for (int x=33;x<=42;x++) {
            put(x,1,-17,GRAPHITE);
            put(x,0,-12,(x%2==0)?NIGHT:Blocks.YELLOW_CONCRETE);
            put(x,0,-14,EDGE);
            if(x>35) fixture(x,1,-16,SERVER_BAY,S);
        }
        stock(p(42,2,-13),S,"F02  成品桶");
        put(42,1,-13,NIGHT);
        text(42,1.35,-13,S,AQUA,.92,"成品");
        fill(33,2,-14,35,3,-14,FRAME);
        put(35,1,-14,GRAPHITE);
        put(35,3,-14,BRASS);
        var single=g.wired(p(34,3,-13),DeviceKind.ELECTRIC_FURNACE,S,SINGLE);
        single.furnace().configure(0,0,"");
        single.furnace().stock.setStackInSlot(0,item(Items.RAW_GOLD,12));
        single.furnace().configure(3,3,"");
        for (int x:new int[]{33,41}) level.setBlockAndUpdate(p(x,1,-13),mod("create:shaft").defaultBlockState().setValue(AXIS,S.getAxis()));
        BeltConnectorItem.createBelts(level,p(33,1,-13),p(41,1,-13));
        motor(p(33,1,-14),S,-32);
        level.setBlockAndUpdate(p(34,2,-13),mod("create:chute").defaultBlockState());
        var out=p(41,2,-13);
        var funnel=mod("create:andesite_belt_funnel").defaultBlockState().setValue(HORIZONTAL_FACING,W);
        level.setBlockAndUpdate(out,funnel.setValue(BeltFunnelBlock.SHAPE,BeltFunnelBlock.getShapeForPosition(level,out,W,false)));
        for(int x=34;x<=42;x+=2) fixture(x,1,-10,SECURITY_POST,S);
        pot(19,1,-8,true);
        pot(43,1,-8,true);
        fill(39,7,-9,39,9,-9,GRAPHITE);
        g.ptz(p(39,6,-9),"C04 产线云台",34.5,2,-13,false);
        grid.setup.add(()->{
            var belt=(BeltBlockEntity)level.getBlockEntity(p(33,1,-13));
            Signalworks.LOGGER.info("SW_HALL conveyor rpm={} travel={} outlet={}",belt.getSpeed(),belt.getMovementFacing(),level.getBlockState(out));
            if (belt.getMovementFacing()!=E || belt.getSpeed()==0) throw new IllegalStateException("Belt speed "+belt.getSpeed());
        });
    }
}
