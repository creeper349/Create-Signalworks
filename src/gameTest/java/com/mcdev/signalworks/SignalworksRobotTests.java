package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalworksUpgradeTests.*;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class SignalworksRobotTests {
    static RobotEntity robot(ServerLevel world, BlockPos at) {
        for (var p : BlockPos.betweenClosed(at.offset(-3, -1, -3), at.offset(3, -1, 3))) world.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        var battery = at.offset(-3, 0, -3);
        OpticsLab.battery(world, battery);
        place(world, battery.east(2), DeviceKind.SWITCH);
        place(world, battery.east(5), DeviceKind.BASE_STATION);
        connectPower(world, battery, battery.east(2));
        connectPower(world, battery, battery.east(5));
        SignalworksLab.wire(world, battery.east(2), 0, battery.east(5), 0);
        var bot = RobotRegistration.ROBOT.get().create(world);
        bot.initialize(UUID.randomUUID(), at);
        bot.moveTo(at.getX()+.5, at.getY(), at.getZ()+.5, 0, 0);
        world.addFreshEntity(bot);
        return bot;
    }

    @GameTest(template = "empty_lab", timeoutTicks = 80)
    public static void commissionUnit(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = robot(world, at);
        bot.initialize(null, at);
        var a = LineTests.engineer(world);
        var b = LineTests.engineer(world);
        var terminal = UUID.randomUUID();
        var net = SignalNetwork.level(world);
        var store = MailStore.of(world.getServer());
        store.register(terminal,"Lab");
        store.pair(terminal,FleetPacket.key(bot.getUUID()),true);
        test.runAfterDelay(45, () -> {
            test.assertTrue(bot.linked() && bot.mayUse(a) && bot.mayUse(b),"Unowned robot inaccessible");
            FleetPacket.collect(1,net,a,terminal,bot.route());
            test.assertTrue(bot.owner()==null,"Listing claimed a robot");
            var operate = new SignalPackets.Command(1, 1, SignalPackets.Operation.ROBOT, at.asLong(),
                    RobotJob.Mode.FOLLOW.ordinal(), bot.getUUID()+"\n"+at.asLong()+"\n");
            test.assertTrue(FleetPacket.apply(net,a,terminal,bot.route(),operate).equals("bot_sent"),"First order failed");
            test.assertTrue(a.getUUID().equals(bot.owner()) && !bot.mayUse(b),"Unit not assigned");
            test.assertTrue(FleetPacket.apply(net,b,terminal,bot.route(),operate).equals("bot_unreachable"),"Second operator bypass");
            var snapshot = new CompoundTag();
            bot.addAdditionalSaveData(snapshot);
            var copy = RobotRegistration.ROBOT.get().create(world);
            copy.readAdditionalSaveData(snapshot);
            test.assertTrue(copy.mayUse(a) && !copy.mayUse(b),"Ownership lost on reload");
            bot.discard();
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 260)
    public static void transportHandset(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = robot(world,at);
        var mail = MailStore.of(world.getServer());
        var sender = UUID.randomUUID();
        mail.register(sender,"Sender");
        var phone = new ItemStack(Signalworks.HANDSET.get());
        var id = HandsetItem.identity(mail,phone,"Parcel");
        mail.send(sender,id,MailPackets.Kind.TEXT,"Tracking",new byte[0]);
        var drop = new net.minecraft.world.entity.item.ItemEntity(world,at.getX()+.5,at.getY(),at.getZ()+.5,phone);
        world.addFreshEntity(drop);
        test.runAfterDelay(3, () -> {
            bot.cargo.insertItem(2,drop.getItem().copy(),false);
            drop.discard();
        });
        test.runAfterDelay(34, () -> {
            test.assertTrue(mail.inbox(1,id).messages().size()==1,"Drop to cargo deleted phone data");
            test.assertTrue(bot.actions.equip(EquipmentSlot.OFFHAND,Signalworks.HANDSET.get()),"Phone equip failed");
        });
        test.runAfterDelay(101, () -> {
            test.assertTrue(mail.inbox(1,id).messages().size()==1,"Equipped phone data missing");
            var bin = at.east(2);
            world.setBlockAndUpdate(bin,Blocks.BARREL.defaultBlockState());
            var chest = (net.minecraft.world.Container)world.getBlockEntity(bin);
            chest.setItem(2,bot.getOffhandItem());
            bot.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        });
        test.runAfterDelay(168, () -> {
            test.assertTrue(mail.inbox(1,id).messages().size()==1,"Offhand to barrel erased phone data");
            ((net.minecraft.world.Container)world.getBlockEntity(at.east(2))).clearContent();
        });
        test.runAfterDelay(240, () -> {
            test.assertTrue(mail.inbox(1,id).messages().isEmpty() && !mail.send(sender,id,MailPackets.Kind.TEXT,"Gone",new byte[0]),
                    "Destroyed phone did not release its address");
            mail.remove(sender);
            bot.discard();
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 215)
    public static void robotMineAndBuild(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = robot(world, at);
        var ore = at.east(2);
        world.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
        var tool = new ItemStack(Items.IRON_PICKAXE);
        bot.setItemSlot(EquipmentSlot.MAINHAND, tool);
        bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        int energy = bot.energy();
        bot.job.start(RobotJob.Mode.MINE, ore, ore, "");
        test.runAfterDelay(110, () -> {
            test.assertTrue(bot.linked() && bot.signal() > 0, "Robot never connected: " + bot.status());
            test.assertTrue(world.getBlockState(ore).isAir() && bot.actions.slotFor(Items.RAW_IRON) >= 0,
                    "No mined material: " + bot.status() + " / " + bot.job.missed());
            test.assertTrue(tool.getDamageValue() > 0 && bot.energy() < energy, "Tool or battery was not used");
            BlockPos copy = at.west(2);
            var expected = Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
            world.setBlockAndUpdate(copy, expected);
            world.setBlockAndUpdate(copy.above(), Blocks.CHEST.defaultBlockState());
            var plan = SurveyScanner.capture(world, copy, copy.above());
            test.assertTrue(SurveyScanner.read(world, plan).size() == 1, "Blueprint copied container or missed log");
            bot.cargo.setStackInSlot(5, plan);
            bot.cargo.setStackInSlot(6, new ItemStack(Items.OAK_LOG, 3));
            bot.job.start(RobotJob.Mode.BUILD, ore, ore, "");
        });
        test.runAfterDelay(145, () -> {
            var state = world.getBlockState(ore);
            test.assertTrue(state.is(Blocks.OAK_LOG) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.X
                    && bot.cargo.getStackInSlot(6).getCount() == 2, "Wrong axis/material count: " + state + " / " + bot.status());
            var snapshot = bot.saveWithoutId(new CompoundTag());
            var clone = RobotRegistration.ROBOT.get().create(world);
            clone.load(snapshot);
            test.assertTrue(clone.owner().equals(bot.owner()) && clone.energy() == bot.energy() && clone.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                    && clone.cargo.getStackInSlot(5).is(Signalworks.BLUEPRINT.get()), "Robot did not persist");
            bot.discard();
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 520)
    public static void mineAndFillFromEast(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(5,2,4));
        var bot = robot(world,at);
        bot.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.DIAMOND_PICKAXE));
        var a = at.west(3).north();
        var b = at.west().south().above();
        for (var pos : BlockPos.betweenClosed(a,b)) world.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        bot.job.start(RobotJob.Mode.MINE,a,b,"stone");
        test.runAfterDelay(315, () -> {
            test.assertTrue(!bot.job.busy() && bot.job.missed()==0 && bot.job.progress()==18,
                    "Unmined interior: "+bot.job.progress()+" failed "+bot.job.missed()+" / "+bot.status());
            for (var p : BlockPos.betweenClosed(a,b)) test.assertTrue(world.getBlockState(p).isAir(),"Skipped stone " + p);
            bot.job.start(RobotJob.Mode.BUILD,a,b,"cobblestone");
        });
        test.runAfterDelay(470, () -> {
            test.assertTrue(!bot.job.busy() && bot.job.missed()==0 && bot.job.progress()==18, "Build not complete: "+bot.status()+" / "+bot.job.missed());
            for (var p : BlockPos.betweenClosed(a,b)) test.assertTrue(world.getBlockState(p).is(Blocks.COBBLESTONE),"Missing cobble " + p);
            test.assertTrue(bot.actions.slotFor(Items.COBBLESTONE)<0, "Materials duplicated");
            bot.discard();
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 275)
    public static void shipmentAndReplant(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = robot(world, at);
        bot.cargo.setStackInSlot(0, new ItemStack(Items.IRON_SHOVEL));
        bot.cargo.setStackInSlot(1, new ItemStack(Items.WHEAT_SEEDS, 8));
        bot.cargo.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 3));
        var a = at.west(2);
        var b = at.east(2);
        world.setBlockAndUpdate(a, Blocks.BARREL.defaultBlockState());
        world.setBlockAndUpdate(b, Blocks.BARREL.defaultBlockState());
        var source = (net.minecraft.world.Container)world.getBlockEntity(a);
        var target = (net.minecraft.world.Container)world.getBlockEntity(b);
        source.setItem(0, new ItemStack(Items.IRON_INGOT, 36));
        for (int i=0; i<target.getContainerSize(); i++) target.setItem(i,new ItemStack(Items.STONE,64));
        target.setItem(2,new ItemStack(Items.IRON_INGOT,60));
        bot.job.start(RobotJob.Mode.HAUL,a,b,"");
        test.runAfterDelay(85, () -> {
            test.assertTrue(source.isEmpty() && target.getItem(2).getCount()==64 && bot.job.progress()==4, "Partial shipment not counted");
            test.assertTrue(bot.cargo.getStackInSlot(2).getCount()==35 && bot.status().equals("full"), "Shipment lost on full destination");
            var snapshot = new CompoundTag();
            bot.job.save(snapshot);
            bot.job.start(RobotJob.Mode.IDLE,at,at,"");
            bot.job.load(snapshot);
            target.setItem(3,ItemStack.EMPTY);
        });
        var field = at.south(2);
        test.runAfterDelay(138, () -> {
            test.assertTrue(bot.job.progress()==36 && target.getItem(3).is(Items.IRON_INGOT) && target.getItem(3).getCount()==32, "Partial shipment not resumed");
            test.assertTrue(bot.cargo.getStackInSlot(0).is(Items.IRON_SHOVEL) && bot.cargo.getStackInSlot(1).getCount()==8 &&
                    bot.cargo.getStackInSlot(2).getCount()==3, "Hauling unloaded personal stocks");
            world.setBlockAndUpdate(field.below(),Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE,7));
            world.setBlockAndUpdate(field,Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7,7));
            bot.job.start(RobotJob.Mode.FARM,field,field,"");
        });
        test.runAfterDelay(225, () -> {
            var young = world.getBlockState(field);
            test.assertTrue(young.is(Blocks.WHEAT) && young.getValue(BlockStateProperties.AGE_7) < 7 &&
                    bot.actions.slotFor(Items.WHEAT) >= 0, "Harvest or replant failed: "+young+" / "+bot.status());
            bot.discard();
            test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 220)
    public static void dockAndGuard(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(new BlockPos(4, 2, 4));
        var bot = robot(world, at);
        var dock = at.west();
        place(world, dock, DeviceKind.ROBOT_DOCK);
        connectPower(world, at.offset(-3, 0, -3), dock);
        int energy = bot.energy();
        var battery = at.offset(-3, 0, -3);
        OpticsLab.power(world, battery, 300);
        test.runAfterDelay(20, () -> {
            test.assertTrue(bot.energy() <= energy && !((MachineEntity)world.getBlockEntity(dock)).powered(), "Overvoltage bypassed dock");
            OpticsLab.power(world, battery, 220);
        });
        test.runAfterDelay(75, () -> {
            var station = (MachineEntity) world.getBlockEntity(dock);
            test.assertTrue(bot.energy() > energy + 350 && dock.equals(bot.dock())
                    && Math.abs(station.supply().watts() - 500) < 1, "500 W charger: " + station.supply() + " / " + bot.energy());
            var target = EntityType.HUSK.create(world);
            target.setNoAi(true);
            target.setSilent(true);
            target.moveTo(bot.getX() + 1.4, at.getY(), bot.getZ());
            world.addFreshEntity(target);
            bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            test.assertTrue(!bot.job.start(RobotJob.Mode.GUARD, at, at, "minecraft:player"), "Player allowed as guard target");
            bot.job.start(RobotJob.Mode.GUARD, at, at, "minecraft:husk");
            test.runAfterDelay(70, () -> {
                test.assertTrue(!target.isAlive() || target.getHealth() < target.getMaxHealth(), "Guard did not engage: " + bot.status());
                bot.energy(0);
                bot.job.stop("idle");
                test.runAfterDelay(30, () -> {
                    test.assertTrue(bot.energy() > 0 && bot.isAlive(), "Empty battery did not recover");
                    bot.discard();
                    target.discard();
                    test.succeed();
                });
            });
        });
    }
}
