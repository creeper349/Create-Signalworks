package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

final class HallVisitors extends HallGallery {
    static final String TITLE="光网科技馆 · 导览";
    static final int INK=0x203445, GREEN=0x006556, BRONZE=0x934115;
    private final List<Filterable<Component>> pages=new ArrayList<>();

    HallVisitors(HallGrid grid) { super(grid); }

    private void page(String title,String subject,String body) {
        var paper=Component.literal(title).withColor(GREEN).append(Component.literal("\n"+subject+"\n\n").withColor(BRONZE))
                .append(Component.literal(body).withColor(INK));
        pages.add(Filterable.passThrough(paper));
    }

    private ItemStack book() {
        page("光 网 科 技 馆","SIGNALWORKS  0.5",
                "从正门进入中庭。\n举起导览机，对空\n右击打开手机。\n\n朝向中庭大屏时，\n左手是西馆，右手\n是东馆。绕过大屏\n可到室外试验场。");
        page("中庭  /  访客服务","A   先看一眼中庭",
                "手机已配对。打开\n设备页，搜索 C01\n查看实时画面。\n\n按 F 切换全屏。\n拍照留念，试试\n调整云台与补光。\n\nC03 能看到机器人。");
        page("中庭  /  服务台","B   打印一张纸条",
                "在手机上给服务台\n发消息，再试试用\nP02 打印到纸上。\n\n接待台木桶备有\n纸、空书和访客机。\nP01 可播放提示音。\n用 L01 调门厅灯。");
        page("中庭  /  大屏","M01   拼接与投屏",
                "在设备页选 M01，\n投放文字或图片。\n\n用扳手右击屏幕，\n拆成独立面板。\n再次右击恢复拼接。\n\n屏幕后面有检修\n工具和杆塔构件。");
        page("西馆  /  01","智能生活",
                "拿访客证右击 A01，\n看门锁打开。出门\n踩地上的踏板。\n\n靠近沙发，感应器\n会点亮会客灯。\n\n在家庭终端里选\nA05 查看联动规则。");
        page("西馆  /  02","数据中心",
                "在设备页选 D01，\n查看机柜中的文件。\n\n用移动存储盘右击\n机柜，复制选中的\n程序。持盘右击\n机器人可写入草稿。\n\n旁边可以练习跳线。");
        page("东馆  /  03","作业机器人",
                "站在警示线外。\n手机选机器人，点\nR01，进 Python 3，\n按 F5 启动示例。\n\nR01 拆建三块圆石。\nR02 运送八枚铜锭。\n\n空手右击查看货舱。");
        page("东馆  /  04","柔性制造",
                "设备页搜索 F01，\n启动六炉阵列。\n每批六锭，最多\n同时加热三台。\n\n启动 F02 后，去\n传送带末端的木桶\n收取金锭。\nC04 可以远程看线。");
        page("后场  /  05","电力走廊",
                "拿诊断仪右击电刷\n或三相分接箱。\n\n三盏灯接各自的相\n和中性线，经架空\n四线送电。\n\n拿起仪表看暗线，\n收起仪表看明线。");
        page("后场  /  06","安防试验场",
                "选 T01 看炮台镜头。\n先手动发射雪球，\n调节功率看落点。\n\n自动模式锁定尸壳。\n备用雪球在木桶。\n\nC05 正看靶场，\nC06 从靶旁回望。");
        page("远程观察","C07   湖畔观测站",
                "在手机上搜索 C07，\n连接北面五百多格\n外的无线云台。\n\n找找水边的熊猫，\n拍下远处的亭子。\n\n关闭画面，观测站\n会释放区块。");
        page("自由实验","接线与思索",
                "在物品栏指向设备，\n按住 W 查看思索。\n\n用光纤卷轴跳线，\n用暗线卷盘穿墙。\n用线路放样仪架塔。\n\n想看夜景？输入\n/time set night");
        var book=item(Items.WRITTEN_BOOK,1);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough(TITLE),"信号工坊",0,pages,true));
        return book;
    }

    void arrive() {
        var visitor=grid.host.getInventory();
        var guide=book();
        visitor.setItem(0,grid.visitor);
        visitor.setItem(1,guide);
        visitor.setItem(2,grid.access);
        visitor.setItem(3,gear("create:wrench"));
        visitor.setItem(4,item(Signalworks.DIAGNOSTIC.get(),1));
        visitor.setItem(5,item(Signalworks.DATA_DRIVE.get(),1));
        visitor.setItem(6,item(Signalworks.FIBER_SPOOL.get(),1));
        visitor.setItem(7,item(Signalworks.INSTALLER.get(),1));
        visitor.setItem(9,item(Signalworks.LINE_BUILDER.get(),1));
        visitor.setItem(10,item(Signalworks.RADIO_CARD.get(),1));
        visitor.setItem(11,item(Signalworks.SCANNER.get(),1));
        visitor.setItem(12,item(Signalworks.BATTERY_PACK.get(),1));
        visitor.setItem(13,item(Signalworks.ROBOT_ITEM.get(),1));
        visitor.setItem(14,item(Signalworks.block(DeviceKind.FURNACE_ARRAY),1));
        visitor.setItem(15,item(Signalworks.block(DeviceKind.PTZ_CAMERA),1));
        visitor.setItem(16,item(Signalworks.block(DeviceKind.CORE_SWITCH),1));
        visitor.setItem(17,item(Signalworks.block(DeviceKind.LOGIC_UNIT),1));
        visitor.selected=0;
        visitor.setChanged();
        grid.host.inventoryMenu.broadcastChanges();
        var ticket=PrintedNoteItem.create("SIGNALWORKS  /  光网科技馆\n\n通票   SW–2026\n中庭   ·   六个展区\n\n欢迎再次光临！","访客中心");
        stock(p(-3,1,11),S,"备用导览套装",grid.reserve,guide.copy(),grid.access.copy(),ticket,gear("create:wrench"),
                item(Signalworks.DIAGNOSTIC.get(),1),item(Signalworks.DATA_DRIVE.get(),1));
        var desk=grid.inventory.get(HallLobby.DESK).identity();
        for (var address:List.of(grid.visitorId,grid.spareId))
            if(!grid.mail.send(desk,address,MailPackets.Kind.TEXT,HallLobby.WELCOME,new byte[0]))
                throw new IllegalStateException("Missing terminal "+address);
    }
}
