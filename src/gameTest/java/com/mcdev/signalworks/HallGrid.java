package com.mcdev.signalworks;

import static com.mcdev.signalworks.Hall.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

final class HallGrid {
    final ServerPlayer host;
    final RoomWiring lines;
    final MailStore mail;
    final Map<String,MachineEntity> inventory = new LinkedHashMap<>();
    final List<RobotEntity> team = new ArrayList<>();
    final Set<UUID> terminals = new LinkedHashSet<>();
    final Set<MachineEntity> local = new LinkedHashSet<>();
    final Set<MachineEntity> controls = new LinkedHashSet<>();
    final List<MachineEntity> acLoads = new ArrayList<>();
    final List<Runnable> setup = new ArrayList<>();
    Hub central, welcome, west, archive, workshop, factory, yard;
    ItemStack visitor, reserve, access;
    UUID visitorId, spareId;

    HallGrid(ServerPlayer host) {
        this.host=host;
        lines=new RoomWiring(host.serverLevel());
        mail=MailStore.of(host.server);
    }

    private static BlockPos[] path(BlockPos a,BlockPos b, int depth) {
        var down=a.atY(BASE.getY()-depth);
        var up=b.atY(down.getY());
        var bend=new BlockPos(down.getX(),down.getY(),up.getZ());
        if (down.getX()==up.getX() || down.getZ()==up.getZ()) return new BlockPos[]{down,up};
        return new BlockPos[]{down,bend,up};
    }

    MachineEntity unit(BlockPos pos,DeviceKind type,Direction facing,String title) {
        var unit=lines.unit(pos,type,facing,title);
        if (inventory.put(title,unit)!=null) throw new IllegalStateException("Duplicate label "+title);
        if (type==DeviceKind.COMPUTER) {
            mail.register(unit.identity(),unit.terminalName());
            terminals.add(unit.identity());
        }
        if (type.remote()) controls.add(unit);
        return unit;
    }

    final class Hub {
        final BlockPos panel, source;
        int port;
        Hub(BlockPos where,Direction face,String name,Hub parent,boolean core) {
            panel=where;
            source=panel.atY(BASE.getY()-1);
            OpticsLab.battery(lines.level,source);
            unit(panel,core ? DeviceKind.CORE_SWITCH : DeviceKind.SWITCH,face,name);
            lines.power(source,panel);
            if (parent!=null) {
                parent.patch(panel);
                port=1;
            }
        }

        void patch(BlockPos target) {
            var bends=path(panel,target,2);
            if (Math.abs(panel.getX()-target.getX())+Math.abs(panel.getZ()-target.getZ())
                    +Math.abs(panel.getY()-BASE.getY())+Math.abs(target.getY()-BASE.getY())>57)
                bends=new BlockPos[]{bends[0],bends[bends.length-1]};
            lines.data(panel,port++,target,bends);
        }

        void power(BlockPos target) {
            var bends=path(source,target,1);
            lines.power(source,target,java.util.Arrays.copyOfRange(bends,1,bends.length));
        }

        MachineEntity wired(BlockPos position,DeviceKind type,Direction front,String name) {
            var unit=powered(position,type,front,name);
            patch(position);
            return unit;
        }

        MachineEntity powered(BlockPos position,DeviceKind type,Direction front,String name) {
            var machine=unit(position,type,front,name);
            power(position);
            return machine;
        }

        MachineEntity radio(BlockPos position,DeviceKind type,Direction front,String name) {
            var unit=powered(position,type,front,name);
            unit.changeRadio(new ItemStack(Signalworks.RADIO_CARD.get()),host);
            if (!unit.radioInstalled()) throw new IllegalStateException("Card missing at "+name);
            return unit;
        }

        MachineEntity ptz(BlockPos pos,String name,double x,double y,double z,boolean radio) {
            if (lines.level.isEmptyBlock(pos.above())) lines.level.setBlockAndUpdate(pos.above(),Blocks.SMOOTH_QUARTZ.defaultBlockState());
            var target=v(x,y,z).subtract(pos.getCenter());
            var head=radio ? radio(pos,DeviceKind.PTZ_CAMERA,S,name) : wired(pos,DeviceKind.PTZ_CAMERA,S,name);
            head.rig().aim((float)Math.toDegrees(Math.atan2(-target.x,target.z)),
                    (float)-Math.toDegrees(Math.atan2(target.y,target.horizontalDistance())));
            head.syncPanel();
            return head;
        }
    }

    MachineEntity wall(Hub hub,int x,int top,int z,int width,int height,String label,String content) {
        return wall(hub,x,top,z,S,width,height,label,content);
    }

    MachineEntity wall(Hub hub,int x,int top,int z,Direction dir,int width,int height,String label,String content) {
        MachineEntity first=null;
        for(int i=0;i<width;i++) for(int j=0;j<height;j++) {
            var pos=p(x,top-j,z).relative(dir.getCounterClockWise(),i);
            var part=hub.wired(pos,DeviceKind.LCD,dir,first==null?label:label+" "+(i+1)+"·"+(j+1));
            if(first==null) first=part;
            else controls.remove(part);
        }
        DisplayWall.refresh(first);
        DisplayWall.text(first,content);
        var screen=first;
        setup.add(()->{
            var plan=DisplayWall.find(screen).layout();
            if(plan.width()!=width || plan.height()!=height || !plan.anchor().equals(screen.getBlockPos()))
                throw new IllegalStateException("Screen layout "+plan);
        });
        return first;
    }

    private ItemStack phone(String name) {
        var item=new ItemStack(Signalworks.HANDSET.get());
        HandsetItem.setCharge(item,HandsetItem.CAPACITY);
        item.set(DataComponents.CUSTOM_NAME,Component.literal(name));
        terminals.add(HandsetItem.identity(mail,item,name));
        return item;
    }

    void register() {
        visitor=phone("光网科技馆 · 导览机");
        reserve=phone("光网科技馆 · 访客机");
        visitorId=HandsetItem.existingIdentity(visitor);
        spareId=HandsetItem.existingIdentity(reserve);
        for (var address:terminals) {
            for (var item:controls) {
                var part=lines.network.index.at(item.getBlockPos().asLong());
                if (SignalNetwork.requiresPair(item.kind())) mail.pair(address,SignalNetwork.binding(lines.network,part),true);
            }
            for(var robot:team) mail.pair(address,FleetPacket.key(robot.getUUID()),true);
        }
        access=new ItemStack(Signalworks.ACCESS_CARD.get());
        access.set(DataComponents.CUSTOM_NAME,Component.literal("访客证  /  西馆门禁"));
    }

    void requirePower() {
        var net=lines.network;
        long backbone=net.graph().routeAt(central.panel.asLong());
        if (backbone==FiberGraph.DISCONNECTED) throw new IllegalStateException("No main route");
        double min=300,max=0;
        var problems=new ArrayList<String>();
        for(var entry:inventory.entrySet()) {
            var m=entry.getValue();
            var pos=m.getBlockPos();
            if (net.machine(pos.asLong())!=m || !m.powered()) problems.add(entry.getKey()+" power "+m.supply());
            else if (m.kind().wired() && !local.contains(m) && net.routeAt(pos.asLong())!=backbone)
                problems.add(entry.getKey()+" link "+net.routeAt(pos.asLong()));
            min=Math.min(min,m.supply().voltage());
            max=Math.max(max,m.supply().voltage());
        }
        for(var bot:team) if (!bot.linked() || bot.route()!=backbone || bot.owner()!=null) problems.add(bot.label());
        if (!problems.isEmpty()) throw new IllegalStateException("Exhibit offline "+problems);
        long tripped=net.index.hidden.all().stream().filter(w->w.tripped).count();
        if (tripped!=0) throw new IllegalStateException("Tripped circuits "+tripped);
        long mobile=inventory.values().stream().filter(MachineEntity::radioInstalled).count();
        Signalworks.LOGGER.info("SW_HALL live={} voltage={}..{} stations={} wireless={} fibres={} cables={} devices={} computers+phones={} robots={}",
            inventory.size(),min,max,net.graph().towers().size(),mobile,net.index.links().size(),net.index.hidden.all().size(),
            net.devices(host,backbone,visitorId).size(),terminals.size(),team.size());
    }

    void prime() {
        for(var m:inventory.values()) if (m.radioInstalled()) lines.network.signalAt(m.getBlockPos());
    }

    private float rotation;
    private float orbit() {
        var works=lines.level.getEntitiesOfClass(com.simibubi.create.content.contraptions.ControlledContraptionEntity.class,
                new net.minecraft.world.phys.AABB(p(0,3,-1)).inflate(7));
        if (works.size()!=1) throw new IllegalStateException("Missing sculpture "+works);
        var sculpture=works.getFirst();
        int nodes=sculpture.getContraption().getBlocks().size();
        if (nodes<35) throw new IllegalStateException("Sculpture "+nodes);
        return sculpture.getAngle(1);
    }

    void verify() {
        requirePower();
        float end=orbit();
        Signalworks.LOGGER.info("SW_HALL orbit={}..{} guest={} phone={} pos={}",rotation,end,host.getGameProfile().getName(),visitorId,host.position());
        if (end==rotation || !visitorId.equals(HandsetItem.existingIdentity(host.getInventory().getItem(0))))
            throw new IllegalStateException("Missing motion or visitor kit");
        if (!team.isEmpty() && inventory.get(HallIndustry.FACTORY).furnace().members()!=6)
            throw new IllegalStateException("Array incomplete");
    }

    void commission() {
        rotation=orbit();
        requirePower();
        for (var action:setup) action.run();
    }
}
