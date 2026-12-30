package com.mcdev.signalworks;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.client.display.Context;
import journeymap.api.v2.client.display.MarkerOverlay;
import journeymap.api.v2.client.model.MapImage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

@JourneyMapPlugin(apiVersion = "2.0.0")
public final class JourneyMapStations implements IClientPlugin {
    private static volatile IClientAPI api;
    private static final Map<Long, Marker> markers = new HashMap<>();
    private static ResourceLocation dimension;

    @Override public String getModId() { return Signalworks.ID; }
    @Override public void initialize(IClientAPI client) { api = client; }

    static void accept(StationPackets.Snapshot packet) {
        if (api == null) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !packet.dimension().equals(level.dimension().location())) return;
        if (!packet.dimension().equals(dimension)) clear();
        dimension = packet.dimension();
        var remaining = new HashSet<>(markers.keySet());
        for (var station : packet.stations()) {
            remaining.remove(station.pos());
            Marker old = markers.get(station.pos());
            if (old != null && old.station.equals(station) && api.exists(old.overlay)) continue;
            if (old != null) api.remove(old.overlay);
            String name = station.label().isBlank() ? Component.translatable(station.type().translationKey()).getString() : station.label();
            MapImage icon = new MapImage(Signalworks.id(station.uplink() ? "textures/map/station.png" : "textures/map/station_offline.png"), 24, 24)
                    .centerAnchors().setDisplayWidth(18).setDisplayHeight(18);
            var overlay = new MarkerOverlay(Signalworks.ID, BlockPos.of(station.pos()), icon);
            overlay.setDimension(ResourceKey.create(Registries.DIMENSION, dimension))
                    .setLabel(name).setTitle(name + " · " + station.type().range() + " m")
                    .setActiveUIs(Context.UI.Fullscreen, Context.UI.Minimap).setActiveMapTypes(Context.MapType.all());
            try {
                api.show(overlay);
                markers.put(station.pos(), new Marker(station, overlay));
            } catch (Exception error) {
                markers.remove(station.pos());
                Signalworks.LOGGER.debug("Could not display a JourneyMap base-station marker", error);
            }
        }
        remaining.forEach(pos -> api.remove(markers.remove(pos).overlay));
    }

    static void clear() {
        if (api != null) markers.values().forEach(marker -> api.remove(marker.overlay));
        markers.clear();
        dimension = null;
    }

    static int visibleCount() { return (int) markers.values().stream().filter(marker -> api.exists(marker.overlay)).count(); }

    private record Marker(StationPackets.Station station, MarkerOverlay overlay) { }
}
