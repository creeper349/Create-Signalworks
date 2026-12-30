package com.mcdev.signalworks;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class RobotRegistration {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Signalworks.ID);
    static final DeferredHolder<EntityType<?>, EntityType<RobotEntity>> ROBOT = TYPES.register("robot", () ->
            EntityType.Builder.<RobotEntity>of(RobotEntity::new, MobCategory.MISC).sized(.65F, 1.75F).eyeHeight(1.55F)
                    .clientTrackingRange(10).updateInterval(2).build("signalworks:robot"));
    static final DeferredHolder<MenuType<?>, MenuType<RobotMenu>> MENU =
            Signalworks.MENUS.register("robot", () -> IMenuTypeExtension.create(RobotMenu::new));

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(RobotRegistration::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(ROBOT.get(), net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40).add(Attributes.ARMOR, 3).add(Attributes.MOVEMENT_SPEED, .26)
                .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1).build());
    }
}
