package com.mcdev.signalworks.mixin;

import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SynchedEntityData.class)
public interface MonitorEntityData {
    @Accessor("itemsById") SynchedEntityData.DataItem<?>[] signalworks$items();
}
