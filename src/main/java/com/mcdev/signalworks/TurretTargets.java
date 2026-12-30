package com.mcdev.signalworks;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

record TurretTargets(Set<ResourceLocation> types, String text) {
    static final TurretTargets HOSTILES = new TurretTargets(Set.of(), "");
    static final int MAX_TEXT = 1024;

    static TurretTargets parse(String input) {
        if (input.isBlank()) return HOSTILES;
        var ids = new LinkedHashSet<ResourceLocation>();
        for (String token : input.split("[,\\s，]+")) {
            if (token.isEmpty()) continue;
            var id = ResourceLocation.tryParse(token);
            if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)
                    || BuiltInRegistries.ENTITY_TYPE.get(id) == EntityType.PLAYER) return null;
            ids.add(id);
            if (ids.size() > 16) return null;
        }
        if (ids.isEmpty()) return HOSTILES;
        String canonical = ids.stream().map(ResourceLocation::toString).collect(Collectors.joining(", "));
        return canonical.length() <= MAX_TEXT ? new TurretTargets(Set.copyOf(ids), canonical) : null;
    }

    boolean matches(LivingEntity entity) {
        return !(entity instanceof Player) && (types.isEmpty() ? entity instanceof Enemy : types.contains(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())));
    }
}
