package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalworksUpgradeTests.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class TurretRangeTests {
    private static Husk dummy(ServerLevel level,BlockPos at) {
        var target = EntityType.HUSK.create(level);
        target.moveTo(at.getBottomCenter());
        target.setNoAi(true);
        target.setNoGravity(true);
        target.setPersistenceRequired();
        level.addFreshEntity(target);
        return target;
    }

    private static MachineEntity station(GameTestHelper test,BlockPos pos) {
        var level = test.getLevel();
        var source = pos.west(2);
        var hub = pos.north(2);
        var battery = power(level,source);
        place(level,pos,DeviceKind.TURRET);
        place(level,hub,DeviceKind.SWITCH);
        connectPower(level,source,pos);
        connectPower(level,source,hub);
        SignalworksLab.wire(level,hub,0,pos,0);
        var head = (MachineEntity)level.getBlockEntity(pos);
        head.rig().targets(TurretTargets.parse("minecraft:husk"));
        test.runAfterDelay(5,()->battery.voltage=220);
        return head;
    }

    @GameTest(template="field_lab",batch="range",timeoutTicks=175)
    public static void rangeAndHeight(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(4,2,6));
        var head = station(test,pos);
        var above = dummy(level,pos.east().above(5));
        var far = dummy(level,pos.east(24));
        var outside = dummy(level,pos.east(25));
        var hidden = dummy(level,pos.east(7).south(4));
        for (int h=-1;h<=3;h++) for (int i=1;i<=4;i++) level.setBlockAndUpdate(pos.offset(4,h,i),Blocks.STONE.defaultBlockState());
        test.runAfterDelay(55,()->{
            test.assertTrue(head.powered(),"No power");
            head.rig().automatic(true);
            head.ammunition().insertItem(0,new ItemStack(Items.ARROW),false);
        });
        test.runAfterDelay(84,()->{
            Signalworks.LOGGER.info("SW_RANGE distance=24 pitch={} high={} hidden={} far={} left={}",head.rig().pitch(),
                    above.getHealth(),hidden.getHealth(),far.getHealth(),head.ammunition().getStackInSlot(0).getCount());
            test.assertTrue(far.getHealth()<far.getMaxHealth() && above.getHealth()==above.getMaxHealth()
                    && hidden.getHealth()==hidden.getMaxHealth(),"An inaccessible nearer mob masked the clear target or a long shot missed");
            far.discard();
            above.discard();
            head.ammunition().insertItem(0,new ItemStack(Items.ARROW),false);
        });
        test.runAfterDelay(110,()->{
            test.assertTrue(head.ammunition().getStackInSlot(0).getCount()==1 && outside.getHealth()==outside.getMaxHealth(),
                    "Shot at a hidden mob or a mob beyond 24 blocks");
            test.succeed();
        });
    }

    @GameTest(template="field_lab",batch="low_power",timeoutTicks=165)
    public static void lowPower(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(4,2,6));
        var head = station(test,pos);
        var near = dummy(level,pos.east(8));
        head.rig().launchPower(25);
        test.runAfterDelay(48,()->{
            head.rig().automatic(true);
            head.ammunition().insertItem(0,new ItemStack(Items.ARROW),false);
        });
        test.runAfterDelay(85,()->{
            Signalworks.LOGGER.info("SW_RANGE distance=8 power=25 pitch={} health={} left={}",head.rig().pitch(),
                    near.getHealth(),head.ammunition().getStackInSlot(0).getCount());
            test.assertTrue(near.getHealth()<near.getMaxHealth(),"Low-power arrow missed the close husk");
            test.succeed();
        });
    }
}
