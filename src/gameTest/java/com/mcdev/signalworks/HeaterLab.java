package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class HeaterLab {
    private static final int[] SPEEDS = {14,18,19,21,24,30,36,39,43,40,41};
    private final AcFixture ac;
    private final MachineEntity control, router;
    private final List<MachineEntity> loads = new ArrayList<>();
    private final GameTestHelper test;
    private static final int SAMPLES = 128;

    HeaterLab(GameTestHelper test, BlockPos brush) {
        this.test = test;
        ac = new AcFixture(test.getLevel(),brush);
        control = ac.attach(brush.south(4).west(3),DeviceKind.FURNACE_ARRAY,1,0);
        router = ac.attach(brush.south(2),DeviceKind.SWITCH,2,0);
        SignalworksLab.wire(test.getLevel(),router.getBlockPos(),0,control.getBlockPos(),0);
        for (int i=0;i<6;i++) {
            var device = ac.attach(brush.south(4).east(i-2),DeviceKind.ELECTRIC_FURNACE,1+i%3,0);
            device.furnace().automation(Direction.UP).insertItem(0,new ItemStack(Items.RAW_IRON,32),false);
            loads.add(device);
        }
    }

    private final class Sample {
        double min = Double.MAX_VALUE, max, sum, watts, loadVolts;
        int on, work;
        void sample() {
            if (router.powered()) on++;
            min = Math.min(min,router.supply().voltage());
            max = Math.max(max,router.supply().voltage());
            var results = ac.grid.ticker.lastResults;
            var hub = router.getBlockPos();
            double v = results.getVoltageAt(hub,0,1);
            sum += v*v;
            for (var unit : loads) {
                var pos = unit.getBlockPos();
                double u = results.getVoltageAt(pos,0,1);
                loadVolts += u*u;
                if (unit.furnace().running()) work++;
                double power = Math.abs(u * results.getCurrentThrough(pos,0,1));
                watts += power;
            }
        }
        void report(int rpm) {
            double rms = Math.sqrt(sum/SAMPLES);
            Signalworks.LOGGER.info(String.format(Locale.ROOT,
                    "SW_HEAT u=%d rpm=%d switchVrms=%.3f envelope=[%.3f,%.3f] online=%d/128 loadsVrms=%.3f activity=%d/768 avgVI=%.1f items=%d",
                    ac.grid.ticker.microTicks, rpm, rms, min, max, on, Math.sqrt(loadVolts/(6*SAMPLES)),work,
                    watts/(6*SAMPLES), control.furnace().produced()));
            if (rpm >= 19 && rpm <= 41) {
                test.assertTrue(control.furnace().members()==6 && work == 6*SAMPLES && on==SAMPLES, "Unstable heater array");
                test.assertTrue(Math.abs(watts/(6*SAMPLES)-800)<24, "Incorrect measured power " + watts/(6*SAMPLES));
            }
            if (rpm==14 || rpm==18 || rpm==43) test.assertTrue(on==0 && work==0, "Voltage cutoff failed " + rpm);
        }
    }

    void run() {
        for (int i=0; i<SPEEDS.length; i++) {
            int speed=SPEEDS[i], start=20+i*207;
            var data = new Sample();
            test.runAfterDelay(start,() -> ac.speed(speed));
            for (int j=0;j<SAMPLES;j++) test.runAfterDelay(start+72+j,data::sample);
            test.runAfterDelay(start+202,() -> data.report(speed));
        }
        var released = new Sample();
        test.runAfterDelay(2294, () -> {
            test.assertTrue(router.powered() && control.furnace().engaged() == 6, "Expected six loads at 41 rpm");
            control.furnace().configure(0,0,"");
        });
        for (int j=0;j<64;j++) test.runAfterDelay(2400+j,released::sample);
        test.runAfterDelay(2470, () -> {
            Signalworks.LOGGER.info("SW_RELEASE rpm=41 envelope=[{},{}] online={}/64 activity={}",
                    released.min,released.max,released.on,released.work);
            test.assertTrue(released.min > 250 && released.on == 0 && released.work == 0, "Voltage rose above 250 V after unloading");
            test.assertTrue(control.furnace().produced() >= 48, "Power did not reach all heaters");
            test.succeed();
        });
    }
}
