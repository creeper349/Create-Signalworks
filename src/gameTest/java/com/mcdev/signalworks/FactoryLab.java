package com.mcdev.signalworks;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

final class FactoryLab {
    private final ServerLevel level;
    private final RoomWiring rack;
    private final List<MachineEntity> eyes = new ArrayList<>();
    private final List<RobotEntity> bots = new ArrayList<>();
    private final List<NativeCameraFeed.Viewer> clients = new ArrayList<>();
    private final TestClock idle = new TestClock(), busy = new TestClock();
    private final List<Long> videoTimes = new ArrayList<>();
    private final RegistryFriendlyByteBuf buffer;
    private BlockPos source;
    private FurnaceState group;
    private int peak, actors, items;
    private long initialBytes, bytes, fullBytes, hotFrames;

    FactoryLab(ServerLevel level) {
        this.level = level;
        rack = new RoomWiring(level);
        buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),level.registryAccess());
    }

    private MachineEntity load(BlockPos pos, DeviceKind type) {
        var device = rack.unit(pos,type,Direction.NORTH,type.id);
        rack.power(source,pos);
        return device;
    }

    private void plant(BlockPos at) {
        source = at.offset(1,1,1);
        OpticsLab.battery(level,source);
        var hub = load(source.east(2),DeviceKind.CORE_SWITCH);
        var tower = load(source.east(4),DeviceKind.BASE_STATION_MEDIUM);
        rack.data(hub.getBlockPos(),0,tower.getBlockPos());
        group = load(at.offset(1,2,2),DeviceKind.FURNACE_ARRAY).furnace();
        rack.data(hub.getBlockPos(),1,at.offset(1,2,2));
        for (int i=0;i<64;i++) {
            var oven = load(at.offset(i%8+2,2,i/8+2),DeviceKind.ELECTRIC_FURNACE);
            oven.furnace().automation(Direction.UP).insertItem(0,new ItemStack(Items.RAW_IRON,32),false);
        }
        for (int i=0;i<4;i++) {
            var eye = load(at.offset(1 + i*2,5,1),DeviceKind.PTZ_CAMERA);
            level.setBlockAndUpdate(eye.getBlockPos().above(),Blocks.STONE.defaultBlockState());
            rack.data(hub.getBlockPos(),2+i,eye.getBlockPos());
            eyes.add(eye);
        }
        for (int i=0;i<32;i++) {
            var p = at.offset(i%8+2,3,i/8+2);
            var bot = RobotRegistration.ROBOT.get().create(level);
            bot.moveTo(p.getCenter().add(0,-.5,0));
            bot.initialize(UUID.randomUUID(),p);
            bot.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
            level.addFreshEntity(bot);
            bot.program.launch("""
                    from signalworks import robot
                    while robot.battery() > 5:
                        above = robot.inspect("up")
                        signal = robot.signal()
                        robot.wait(0.5)
                    """,UUID.randomUUID(),true);
            bots.add(bot);
        }
        for (int i=0;i<96;i++) {
            var actor = EntityType.ARMOR_STAND.create(level);
            actor.moveTo(at.offset(i%12,7,1+i/12).getCenter());
            actor.setNoGravity(true);
            actor.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));
            level.addFreshEntity(actor);
        }
    }

    private void stream(GameTestHelper test) {
        for (int i=0;i<16;i++) {
            test.assertTrue(rack.network.retainCamera(eyes.get(i%4).getBlockPos().asLong()),"Failed to share feed " + i);
            clients.add(new NativeCameraFeed.Viewer());
        }
        test.assertTrue(!rack.network.retainCamera(eyes.getFirst().getBlockPos().asLong()),"Viewer cap not enforced");
    }

    private void sample(int tick) {
        if (tick%12==0) {
            var stock = group.automation(Direction.DOWN);
            for (int i=0;i<3;i++) items+=stock.extractItem(i,64,false).getCount();
        }
        peak = Math.max(peak,group.engaged());
        if (tick>=170 && tick<480) idle.collect();
        if (tick<500) return;
        var start = System.nanoTime();
        long length = 0;
        for (int i=0;i<clients.size();i++) {
            var machine = eyes.get(i%4);
            var feed = rack.network.video(machine.getBlockPos().asLong());
            var scene = feed.scene(level,machine,i+1,100,clients.get(i));
            buffer.clear();
            MonitorPackets.Scene.CODEC.encode(buffer,scene);
            length += buffer.writerIndex();
            actors = Math.max(actors,scene.actors().size());
        }
        if (tick == 500) initialBytes = length;
        if (tick >= 750) {
            videoTimes.add(System.nanoTime()-start);
            busy.collect();
            hotFrames++;
            bytes+=length;
            if (tick%50==1) {
                var lens = eyes.getFirst();
                var feed = rack.network.video(lens.getBlockPos().asLong());
                buffer.clear();
                MonitorPackets.Scene.CODEC.encode(buffer,feed.scene(level,lens,1,100));
                fullBytes += buffer.writerIndex();
            }
        }
    }

    void run(GameTestHelper test) {
        plant(test.absolutePos(BlockPos.ZERO));
        test.runAfterDelay(8,() -> OpticsLab.power(level,source));
        test.runAfterDelay(494,() -> stream(test));
        for (int i=1;i<1550;i++) {
            int tick = i;
            test.runAfterDelay(i,() -> sample(tick));
        }
        test.runAfterDelay(1555,() -> {
            Signalworks.LOGGER.info("SW_PLANT workers={} ovens={} active={} smelted={} extracted={} actors={} viewerKeys={} noStream={} stream={} video_us={} cold={} avg={} full={}",
                    bots.stream().filter(b -> b.linked() && b.program.running()).count(),group.members(),peak,group.produced(),items,actors,clients.size(),
                    idle.report(),busy.report(),TestClock.quantiles(videoTimes),initialBytes,bytes/(hotFrames*16.),fullBytes/16.);
            test.assertTrue(group.members()==64 && peak==64 && items>=768,"Factory load too low");
            test.assertTrue(bots.stream().allMatch(b -> b.linked() && b.program.running()),"Lost worker");
            test.assertTrue(actors>=128 && bytes/hotFrames < initialBytes/5,"No actor delta savings");
            for (int i=0;i<16;i++) rack.network.releaseCamera(eyes.get(i%4).getBlockPos().asLong());
            bots.forEach(RobotEntity::discard);
            buffer.release();
            test.succeed();
        });
    }
}
