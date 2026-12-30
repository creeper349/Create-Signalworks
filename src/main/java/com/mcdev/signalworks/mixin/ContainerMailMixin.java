package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.PhoneLifetime;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RandomizableContainerBlockEntity.class)
abstract class ContainerMailMixin {
    @Inject(method = "setItem", at = @At("RETURN"), require = 0)
    private void signalworks$handsetStored(int slot, ItemStack item, CallbackInfo ci) {
        PhoneLifetime.stored((BlockEntity) (Object) this, item);
    }
}
