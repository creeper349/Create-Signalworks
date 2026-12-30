package com.mcdev.signalworks;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

final class FiberJackItem extends BlockItem {
    FiberJackItem(Block block, Properties properties) { super(block, properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof FiberJackBlock)) return super.useOn(context);
        if (context.getPlayer() instanceof ServerPlayer player) {
            int port = FiberJackBlock.nearest(state, pos, context.getClickLocation(), false);
            if (port < 0) {
                MachineEntity.tell(player, "jack_full");
            } else if (world.setBlockAndUpdate(pos, state.setValue(FiberJackBlock.PORTS[port], true))) {
                if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
                MachineEntity.tell(player, "jack_added", port + 1);
            }
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
}
