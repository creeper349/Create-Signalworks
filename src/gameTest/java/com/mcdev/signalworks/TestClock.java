package com.mcdev.signalworks;

import com.george_vi.electroenergetics.simulation.simulator.SimulationTicker;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import com.george_vi.electroenergetics.events.FinishElectricSimulationEvent;

@EventBusSubscriber(modid = Signalworks.ID)
public final class TestClock {
    private static long solveNanos, elapsed;
    private static boolean active;
    private final List<Long> server = new ArrayList<>(), solver = new ArrayList<>();

    TestClock() { active = true; }

    @SubscribeEvent public static void complete(FinishElectricSimulationEvent event) {
        if (!active || event.level != event.level.getServer().overworld()) return;
        var server = event.level.getServer();
        solveNanos = SimulationTicker.profiler.getSolverNanos();
        elapsed = server.getTickTimesNanos()[(server.getTickCount()+99)%100];
    }

    void collect() {
        server.add(elapsed);
        solver.add(solveNanos);
    }
    String report() {
        return "solver_us=" + quantiles(solver) + " tick_us=" + quantiles(server);
    }

    static String quantiles(List<Long> values) {
        values.sort(Long::compare);
        return "[" + values.get(values.size()/2)/1000. + "," + values.get(values.size()*95/100)/1000. + "]";
    }
}
