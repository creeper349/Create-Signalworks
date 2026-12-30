package com.mcdev.signalworks;

import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("signalworks_grid")
@PrefixGameTestTemplate(false)
public final class GridLab {
    private static final class Run {
        final AcFixture fixture;
        final List<MachineEntity> loads = new ArrayList<>();
        final double[] sum = new double[6], cross = new double[3], energy = new double[4];
        final int[] on = new int[4];
        final double[] measured = new double[4];
        final TestClock clock = new TestClock();
        int count, ticks;

        Run(AcFixture fixture) { this.fixture = fixture; }
        void sample() {
            var solverResult = fixture.grid.ticker.lastResults;
            var raw = new double[4][];
            for (int i = 0; i < 4; i++) raw[i] = solverResult.getVoltages(new InWorldNode(i, fixture.brush));
            for (int i = 0; i < raw[0].length; i++) {
                for (int p = 0; p < 3; p++) {
                    double a = raw[p+1][i] - raw[0][i], b = raw[(p+1)%3+1][i] - raw[0][i];
                    sum[p] += a*a;
                    sum[p+3] += (a-b)*(a-b);
                    cross[p] += a*b;
                }
                count++;
            }
            for (int i = 0; i < 4; i++) {
                var m = loads.get(i);
                if (m.powered()) on[i]++;
                energy[i] += m.supply().watts();
                var pos = m.getBlockPos();
                measured[i] += Math.abs(solverResult.getVoltageAt(pos, 0, 1) * solverResult.getCurrentThrough(pos, 0, 1));
            }
            ticks++;
            clock.collect();
        }

        double volts(int i) { return Math.sqrt(sum[i] / count); }

        void report(String label) {
            var gen = fixture.generator();
            var ticker = fixture.grid.ticker;
            double[] angle = new double[3], rms = new double[6], watts = new double[4];
            for (int i = 0; i < 6; i++) rms[i] = rounded(volts(i));
            for (int i = 0; i < 3; i++) angle[i] = rounded(Math.toDegrees(Math.acos(cross[i] / Math.sqrt(sum[i] * sum[(i+1)%3]))));
            for (int i = 0; i < 4; i++) watts[i] = rounded(energy[i] / ticks);
            double[] actual = Arrays.stream(measured).map(e -> rounded(e / ticks)).toArray();
            Signalworks.LOGGER.info("SW_GRID {} u={} rpm={} target={} Wmech={} samples={} RMS={} angles={} online={}/{} watts={} VI={} nodes={} {}",
                    label, ticker.microTicks, gen.rpmSpeed, gen.voltage, gen.stress, count, Arrays.toString(rms), Arrays.toString(angle),
                    Arrays.toString(on), ticks, Arrays.toString(watts), Arrays.toString(actual), ticker.lastStats.totalNodes, clock.report());
        }
        private double rounded(double value) { return Math.round(value * 100.) / 100.; }
    }

    private static void check(GameTestHelper test, Run run, String event, boolean... online) {
        Signalworks.LOGGER.info("SW_PHASE {} rpm={} V={} powered={}", event, run.fixture.generator().rpmSpeed,
                run.loads.stream().map(m -> run.rounded(m.supply().voltage())).toList(), run.loads.stream().map(MachineEntity::powered).toList());
        for (int i = 0; i < online.length; i++) test.assertTrue(run.loads.get(i).powered() == online[i], "Unexpected " + event + " behaviour on " + i);
    }

    private static void scale(GameTestHelper test, AcFixture f, int from, int count, boolean last, int start) {
        var clock = new TestClock();
        var loads = new ArrayList<MachineEntity>();
        test.runAfterDelay(start, () -> {
            f.speed(36);
            for (int i = from; i < count; i++) {
                var point = f.brush.offset(i%10-5, 0, 7+i/10);
                loads.add(f.attach(point, DeviceKind.REDSTONE_CONTROLLER, i%3+1, 0));
            }
        });
        for (int i = 0; i < 400; i++) test.runAfterDelay(start+180+i, clock::collect);
        test.runAfterDelay(start+581, () -> {
            Signalworks.LOGGER.info("SW_BENCH rotor u={} devices={} nodes={} {}", f.grid.ticker.microTicks, count, f.grid.ticker.lastStats.totalNodes, clock.report());
            test.assertTrue(loads.stream().allMatch(MachineEntity::powered), "Bench loads are not online");
            if (last) test.succeed();
        });
    }

    @GameTest(template = "empty_lab", timeoutTicks = 2500)
    public static void acMotorAndNetwork(GameTestHelper test) {
        var world = test.getLevel();
        if (Boolean.getBoolean("signalworks.terrain")) { TerrainLab.run(test); return; }
        if (Boolean.getBoolean("signalworks.factory")) { new FactoryLab(world).run(test); return; }
        String cabling = System.getProperty("signalworks.cables","");
        if (!cabling.isEmpty()) { new CableLab(world,cabling).run(test); return; }
        var brush = test.absolutePos(new BlockPos(4, 3, 2));
        if (Boolean.getBoolean("signalworks.heaters")) { new HeaterLab(test,brush).run(); return; }
        boolean sweep = Boolean.getBoolean("signalworks.sweep");
        var fixture = new AcFixture(world, brush, sweep ? 1 : 2);
        var run = new Run(fixture);
        run.loads.add(fixture.attach(brush.south(3).west(2), DeviceKind.SWITCH, 1, 0));
        run.loads.add(fixture.attach(brush.south(3), DeviceKind.COMPUTER, 2, 0));
        run.loads.add(fixture.attach(brush.south(3).east(2), DeviceKind.CAMERA, 3, 0));
        run.loads.add(fixture.attach(brush.south(5), DeviceKind.REDSTONE_CONTROLLER, 1, 2));
        if (sweep) {
            int delay = 16;
            for (int rpm : new int[]{36,48,54,60,62,64,66,68,72,80,84}) {
                int start = delay;
                var state = new Run(fixture);
                state.loads.addAll(run.loads);
                test.runAfterDelay(start, () -> fixture.speed(rpm));
                for (int i=0; i<128; i++) test.runAfterDelay(start+78+i, state::sample);
                test.runAfterDelay(start+207, () -> {
                    state.report("one-rotor");
                    if (SignalConfig.ADAPTIVE.get()) {
                        int expected = AcSampling.recommended(rpm);
                        test.assertTrue(fixture.grid.ticker.microTicks >= expected, "Insufficient microticks at " + rpm);
                        for (int p = 0; p < 4; p++) {
                            boolean inRange = p == 3 ? rpm == 36 : rpm >= 48 && rpm <= 80;
                            test.assertTrue(state.on[p] == (inRange ? 128 : 0), "Unstable sampled supply " + rpm + " rpm / " + p);
                            double watts = inRange ? state.loads.get(p).kind().watts : 0;
                            test.assertTrue(Math.abs(state.measured[p]/128 - watts) < 1, "Wattage " + rpm + " rpm / " + p);
                        }
                    }
                });
                delay += 215;
            }
            test.runAfterDelay(delay, test::succeed);
            return;
        }
        var meter = new ThreePhaseMeter(brush);
        var reverse = new ThreePhaseMeter(brush);
        for (int i = 0; i < 64; i++) {
            test.runAfterDelay(140+i, () -> meter.sample(fixture.grid.ticker.lastResults));
            test.runAfterDelay(636+i, () -> reverse.sample(fixture.grid.ticker.lastResults));
        }
        test.runAfterDelay(12, () -> fixture.speed(36));
        for (int i = 0; i < 256; i++) test.runAfterDelay(90 + i, run::sample);
        test.runAfterDelay(348, () -> {
            run.report("real-rotor");
            for (int p = 0; p < 3; p++) {
                double phase = Math.toDegrees(Math.acos(run.cross[p] / Math.sqrt(run.sum[p] * run.sum[(p+1)%3])));
                test.assertTrue(Math.abs(run.volts(p)-220)<3 && Math.abs(run.volts(3+p)-381)<4 && Math.abs(phase-120)<2, "Unbalanced source " + p);
                test.assertTrue(run.on[p] == 256 && Math.abs(run.measured[p]/256 - run.loads.get(p).kind().watts) < 1, "Unstable power on phase " + p);
            }
            test.assertTrue(run.on[3] == 0 && run.measured[3]/256 < .01, "381 V line-line was accepted");
            fixture.grid.removeConnectionNoDrops(new InWorldNodeConnection(new InWorldNode(2, brush), new InWorldNode(0, brush.south(3))));
        });
        test.runAfterDelay(363, () -> {
            check(test, run, "missing-B", true, false, true);
            fixture.wire(2, brush.south(3), 0);
        });
        test.runAfterDelay(421, () -> {
            check(test, run, "restored-B", true, true, true);
            fixture.speed(14);
        });
        test.runAfterDelay(500, () -> {
            check(test, run, "under-voltage", false, false, false, true);
            fixture.speed(48);
        });
        test.runAfterDelay(590, () -> {
            check(test, run, "over-voltage", false, false, false, false);
            fixture.speed(0);
        });
        test.runAfterDelay(620, () -> {
            check(test, run, "stopped", false, false, false, false);
            fixture.speed(-36);
        });
        test.runAfterDelay(703, () -> {
            check(test, run, "reverse", true, true, true);
            test.assertTrue(Math.abs(meter.volts(0)-220)<3 && Math.abs(meter.angle(1)-120)<2 &&
                    !meter.sequence().equals(reverse.sequence()), "Three-phase probe failed");
            Signalworks.LOGGER.info("SW_PHASE sequence {} reversed {}", meter.sequence(), reverse.sequence());
            if (!Boolean.getBoolean("signalworks.profile")) test.succeed();
        });
        if (Boolean.getBoolean("signalworks.profile")) {
            scale(test, fixture, 4, 28, false, 710);
            scale(test, fixture, 28, 94, true, 1300);
        }
    }
}
