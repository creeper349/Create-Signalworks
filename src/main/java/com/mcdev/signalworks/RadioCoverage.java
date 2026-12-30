package com.mcdev.signalworks;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

record RadioCoverage(long route, long tower, int strength) {
    private static final double WAVELENGTH = .125;
    static final RadioCoverage NONE = new RadioCoverage(FiberGraph.DISCONNECTED, FiberGraph.DISCONNECTED, 0);

    static RadioCoverage sample(List<FiberGraph.Tower> towers, BlockPos receiver, RadioTerrain terrain) {
        return sample(towers, receiver, terrain, NONE);
    }

    static RadioCoverage sample(List<FiberGraph.Tower> towers, BlockPos receiver, RadioTerrain terrain, RadioCoverage previous) {
        Map<Long, Contribution> networks = new HashMap<>();
        double serving = 0;
        double all = 0;
        for (FiberGraph.Tower tower : towers) {
            double distance = Math.sqrt(tower.block().distSqr(receiver));
            int range = tower.model().range();
            if (distance > range) continue;
            double transmission = terrain == null ? 1 : terrainTransmission(tower.block(), receiver, distance, terrain);
            double relativeDistance = distance / (range * .61);
            double nearby = 1 + 1.5 / (1 + distance * distance / (24 * 24));
            double strength = tower.model().radioPower() * transmission * nearby / (1 + relativeDistance * relativeDistance);
            all += strength;
            if (tower.route() == previous.route && tower.block().asLong() == previous.tower) serving = strength;
            Contribution prior = networks.getOrDefault(tower.route(), new Contribution(0, 0, FiberGraph.DISCONNECTED));
            networks.put(tower.route(), new Contribution(prior.sum + strength, Math.max(strength, prior.strongest),
                    strength > prior.strongest ? tower.block().asLong() : prior.tower));
        }
        long route = FiberGraph.DISCONNECTED;
        Contribution best = new Contribution(.006, 0, FiberGraph.DISCONNECTED);
        for (var entry : networks.entrySet()) {
            if (entry.getValue().sum > best.sum || entry.getValue().sum == best.sum && entry.getKey() < route) {
                route = entry.getKey();
                best = entry.getValue();
            }
        }
        if (route == FiberGraph.DISCONNECTED) return NONE;
        var current = networks.get(previous.route);
        if (current != null && current.sum > .006 && current.sum * 1.15 >= best.sum) {
            route = previous.route;
            best = current;
        }
        long tower = route == previous.route && serving * 1.15 >= best.strongest ? previous.tower : best.tower;
        double useful = best.sum / (1 + .6 * Math.max(0, all - best.sum));
        return new RadioCoverage(route, tower, Mth.clamp((int) Math.round(100 * -Math.expm1(-useful * 2.6)), 1, 100));
    }

    private static double terrainTransmission(BlockPos tower, BlockPos receiver, double distance, RadioTerrain terrain) {
        int x = tower.getX(), z = tower.getZ();
        int dx = receiver.getX() - x, dz = receiver.getZ() - z;
        int stepX = Integer.signum(dx), stepZ = Integer.signum(dz);
        double spanX = dx == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double spanZ = dz == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);
        double nextX = spanX / 2, nextZ = spanZ / 2;
        double from = 0, blocked = 0, ridge = Double.NEGATIVE_INFINITY;
        double startY = tower.getY() + .92, endY = receiver.getY() + .75;
        var trace = terrain.new Trace();
        while (from < 1) {
            double to = Math.min(1, Math.min(nextX, nextZ));
            if ((x != tower.getX() || z != tower.getZ()) && (x != receiver.getX() || z != receiver.getZ())) {
                double surface = trace.height(x, z) + .15;
                double y1 = Mth.lerp(from, startY, endY), y2 = Mth.lerp(to, startY, endY);
                double low = Math.min(y1, y2), high = Math.max(y1, y2);
                double t = (from + to) / 2;
                double radius = Math.sqrt(WAVELENGTH * distance * t * (1 - t));
                double clearance = surface - (y1 + y2) / 2;
                if (radius > 0) ridge = Math.max(ridge, Math.sqrt(2) * clearance / radius);
                if (surface >= high) blocked += to - from;
                else if (surface > low) blocked += (to - from) * (surface - low) / (high - low);
            }
            if (nextX == to) { nextX += spanX; x += stepX; }
            if (nextZ == to) { nextZ += spanZ; z += stepZ; }
            from = to;
        }
        double diffraction = ridge <= -.78 ? 0 : 6.9 + 20 * Math.log10(Math.hypot(ridge - .1, 1) + ridge - .1);
        double localPaths = .38 + .62 * Math.pow(10, -Math.min(17, diffraction) / 10);
        double solidLoss = Math.min(26, blocked * distance * .19);
        return localPaths * Math.pow(10, -solidLoss / 10);
    }

    private record Contribution(double sum, double strongest, long tower) { }
}
