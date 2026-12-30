package com.mcdev.signalworks;

import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class ConduitTool extends Item {
    enum Mode {
        TWIN, SINGLE, FIBRE;
        Component nameTag() { return Component.translatable("signalworks.conduit_" + name().toLowerCase(Locale.ROOT)); }
    }

    ConduitTool() { super(new Properties().durability(512)); }
    static CompoundTag data(ItemStack stack) { return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag(); }
    static Mode mode(CompoundTag data) { return Mode.values()[Math.floorMod(data.getInt("Mode"),Mode.values().length)]; }
    static boolean held(Player player) { return player.isHolding(Signalworks.INSTALLER.get()) || player.isHolding(Signalworks.DIAGNOSTIC.get()); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(mode(data(stack)).nameTag().copy().withColor(0x66e4ba));
        tooltip.add(Component.translatable("signalworks.conduit_help"));
        tooltip.add(Component.translatable("signalworks.conduit_undo"));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            var tag = data(stack);
            if (tag.contains("Anchor")) {
                clear(stack);
                player.displayClientMessage(Component.translatable("signalworks.conduit_cancel"),true);
            } else {
                var next = Mode.values()[(mode(tag).ordinal()+1)%Mode.values().length];
                CustomData.update(DataComponents.CUSTOM_DATA,stack,t -> t.putInt("Mode",next.ordinal()));
                player.displayClientMessage(next.nameTag(),true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    private static void clear(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t -> {
            t.remove("Anchor"); t.remove("Dimension"); t.remove("Bends"); t.remove("X"); t.remove("Y"); t.remove("Z");
        });
    }

    static int pin(ServerLevel level, BlockPos pos, Vec3 hit, Mode mode) {
        var state = level.getBlockState(pos);
        if (mode == Mode.FIBRE) return FiberSpoolItem.portCount(state) == 0 ? -1 : FiberSpoolItem.nearest(state,pos,hit);
        if (!(state.getBlock() instanceof ElectricalDeviceBlock<?> terminal)) return -1;
        var pins = terminal.getNodePositions(level,pos,state);
        if (mode == Mode.TWIN) return pins.isEmpty() ? -1 : pins.size() == 2 && pins.containsKey(0) && pins.containsKey(1) ? 0 : -2;
        double best = Double.POSITIVE_INFINITY;
        int choice = -1;
        for (var entry : pins.entrySet()) {
            if (!terminal.isNodeAccessible(level,pos,state,entry.getKey())) continue;
            double distance = entry.getValue().add(Vec3.atLowerCornerOf(pos)).distanceToSqr(hit);
            if (distance < best) { best = distance; choice = entry.getKey(); }
        }
        return choice;
    }

    static boolean editable(ServerPlayer player, BlockPos pos) {
        var world = player.serverLevel();
        return player.getAbilities().mayBuild && world.hasChunkAt(pos) && world.mayInteract(player,pos)
                && (!(world.getBlockEntity(pos) instanceof MachineEntity machine) || machine.mayUse(player));
    }

    private static Vec3 contact(ServerLevel level, BlockPos pos, int pin, Mode mode) {
        if (mode == Mode.FIBRE) return FiberSpoolItem.point(level.getBlockState(pos),pos,pin);
        var grid = InfrastructureSavedData.load(level);
        var node = new InWorldNode(pin,pos);
        return grid.hasNode(node) ? grid.getNodePosition(node) : null;
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return useOn(context);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        var level = player.serverLevel();
        var stack = context.getItemInHand();
        var pos = context.getClickedPos();
        var tag = data(stack);
        var mode = mode(tag);
        var dim = level.dimension().location().toString();
        if (tag.contains("Anchor") && !tag.getString("Dimension").equals(dim)) {
            clear(stack);
            return info(player,"conduit_cancel");
        }
        var bends = new ArrayList<>(CablePath.bends(tag));
        if (player.isShiftKeyDown() && tag.contains("Anchor")) {
            if (bends.isEmpty()) { clear(stack); return info(player,"conduit_cancel"); }
            bends.removeLast();
            CustomData.update(DataComponents.CUSTOM_DATA,stack,t -> CablePath.save(t,bends));
            return info(player,"conduit_bends",bends.size(),CablePath.MAX_BENDS);
        }
        if (!editable(player,pos)) return info(player,"conduit_denied");
        int pin = pin(level,pos,context.getClickLocation(),mode);
        if (pin == -2) return info(player,"conduit_single_hint");
        if (pin < 0) {
            if (!tag.contains("Anchor") || player.isShiftKeyDown()) return info(player,"conduit_bad");
            if (bends.size() == CablePath.MAX_BENDS) return info(player,"conduit_long");
            bends.add(pos.immutable());
            CustomData.update(DataComponents.CUSTOM_DATA,stack,t -> CablePath.save(t,bends));
            return info(player,"conduit_bends",bends.size(),CablePath.MAX_BENDS);
        }

        var network = SignalNetwork.level(level);
        var socket = new FiberLink.Socket(pos,pin);
        if (player.isShiftKeyDown()) {
            boolean removed = mode == Mode.FIBRE ? network.cutConcealed(socket,player)
                    : network.index.hidden.remove(new InWorldNode(pin,pos),player,mode == Mode.TWIN);
            return info(player,removed ? "conduit_removed" : "conduit_none");
        }

        var point = contact(level,pos,pin,mode);
        if (point == null) return info(player,"conduit_bad");
        if (!tag.contains("Anchor")) {
            CustomData.update(DataComponents.CUSTOM_DATA,stack,t -> {
                t.put("Anchor",socket.save()); t.putString("Dimension",dim);
                t.putDouble("X",point.x); t.putDouble("Y",point.y); t.putDouble("Z",point.z);
            });
            return info(player,"conduit_start",mode.nameTag(),pos.toShortString(),pin+1);
        }

        var first = FiberLink.Socket.load(tag.getCompound("Anchor"));
        var start = BlockPos.of(first.position());
        if (!editable(player,start) || pos.equals(start)) return info(player,"conduit_bad");
        var corners = List.copyOf(bends);
        String result;
        int cost;
        if (mode == Mode.FIBRE) {
            if (!FiberSpoolItem.hasPort(level.getBlockState(start),first.port())) return info(player,"conduit_bad");
            var link = new FiberLink(first,socket,contact(level,start,first.port(),mode),point,corners);
            cost = (int)Math.ceil(link.path().length());
            if (cost > CablePath.MAX_LENGTH || shortReel(stack,player,cost)) return info(player,"conduit_long");
            result = network.connect(link);
        } else {
            var grid = InfrastructureSavedData.load(level);
            var pair = new ArrayList<HiddenPower.Wire>();
            cost = 0;
            for (int i = 0; i < (mode == Mode.TWIN ? 2 : 1); i++) {
                var a = new InWorldNode(first.port()+i,start);
                var b = new InWorldNode(pin+i,pos);
                if (!grid.hasNode(a) || !grid.hasNode(b)) return info(player,"conduit_bad");
                double length = new CablePath(grid.getNodePosition(a),grid.getNodePosition(b),corners).length();
                pair.add(new HiddenPower.Wire(a,b,corners,length,player.getUUID()));
                cost += (int)Math.ceil(length);
            }
            if (shortReel(stack,player,cost)) return info(player,"conduit_long");
            result = network.index.hidden.install(grid,pair);
        }
        if (!result.equals("fiber_connected") && !result.equals("conduit_ok")) return info(player,result);
        clear(stack);
        if (!player.isCreative()) stack.hurtAndBreak(cost,player,context.getHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        return info(player,"conduit_ok",mode.nameTag(),cost);
    }

    private static boolean shortReel(ItemStack stack,Player player,int length) {
        return !player.isCreative() && length > stack.getMaxDamage()-stack.getDamageValue();
    }

    private static InteractionResult info(ServerPlayer player, String key, Object... args) {
        MachineEntity.tell(player,key,args);
        return InteractionResult.CONSUME;
    }
}
