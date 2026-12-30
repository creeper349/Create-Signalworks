package com.mcdev.signalworks;

import com.george_vi.electroenergetics.content.railway_electrification.catenary.CatenaryConnection;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import java.util.List;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.createmod.catnip.data.Pair;
import net.minecraft.world.phys.Vec3;

@EventBusSubscriber(modid = Signalworks.ID, value = Dist.CLIENT)
public final class NativeMonitorContext {
    private static Vec3 eye;
    static MonitorWiring.Snapshot lines = MonitorWiring.Snapshot.EMPTY;
    public static List<Pair<InWorldNodeConnection, WireData>> electric() { return lines.electric(); }
    public static List<CatenaryConnection> catenary() { return lines.catenary(); }
    private static int distance;
    static float clearDistance = Float.MAX_VALUE;

    @SubscribeEvent public static void fog(ViewportEvent.RenderFog event) {
        if (!active() || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN || event.getType() != FogType.NONE
                || event.getFarPlaneDistance() <= clearDistance) return;
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), clearDistance * .68F));
        event.setFarPlaneDistance(clearDistance);
        event.setCanceled(true);
    }

    private NativeMonitorContext() { }

    public static boolean active() { return eye != null; }
    public static Vec3 eye() { return eye; }
    public static float fogLimit() { return clearDistance; }
    public static int distance() { return distance; }

    static void enter(Vec3 position, int radius) {
        eye = position;
        distance = radius;
    }

    static void exit() {
        eye = null;
        lines = MonitorWiring.Snapshot.EMPTY;
        clearDistance = Float.MAX_VALUE;
    }
}
