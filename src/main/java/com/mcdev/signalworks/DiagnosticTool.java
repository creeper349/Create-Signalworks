package com.mcdev.signalworks;

import java.util.Locale;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

final class DiagnosticTool extends Item {
    DiagnosticTool() { super(new Properties().stacksTo(1)); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        lines.add(tag.contains("Trace") ? Component.translatable("signalworks.trace_set", BlockPos.of(tag.getLong("Trace")).toShortString())
                : Component.translatable("signalworks.trace_help").withColor(0x84E7DA));
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return useOn(context);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        var pos = context.getClickedPos();
        var world = SignalNetwork.level(player.serverLevel());
        boolean found = false, reset = false;
        for (var wire : world.index.hidden.all()) {
            if (!wire.mayEdit(player) || !wire.a.sourcePos().equals(pos) && !wire.b.sourcePos().equals(pos)) continue;
            found = true;
            if (wire.tripped && player.isShiftKeyDown()) {
                reset = true;
                wire.tripped = false;
                wire.heat = 0;
                world.index.hidden.changed();
                MachineEntity.tell(player,"conduit_reset");
            }
            var other = wire.a.sourcePos().equals(pos) ? wire.b : wire.a;
            player.sendSystemMessage(Component.translatable("signalworks.conduit_check",other.sourcePos().toShortString(),other.id()+1,
                String.format(Locale.ROOT,"%.1f m · %.3f Ω · %.2f A",wire.length,wire.resistor == null ? 0 : wire.resistor.resistance(),Math.sqrt(wire.heat)),
                Component.translatable("signalworks.conduit_" + (wire.tripped ? "tripped" : wire.bypassed ? "bypassed" : "normal"))).withColor(wire.tripped ? 0xFF645A : 0xFFB968));
        }
        if (player.serverLevel().getBlockState(pos).getBlock() instanceof com.george_vi.electroenergetics.content.rotor.ThreePhaseAlternatorBrushesBlock
                || player.serverLevel().getBlockState(pos).is(Signalworks.utility(UtilityBlock.Style.DISTRIBUTION_BOX))) {
            world.meters.put(player.getUUID(), new ThreePhaseMeter(pos));
            player.displayClientMessage(Component.translatable("signalworks.meter_sampling"), true);
            return InteractionResult.CONSUME;
        }
        var part = world.index.at(pos.asLong());
        if (part == null || !part.visibleTo(player)) return found ? InteractionResult.CONSUME : InteractionResult.PASS;
        long route = world.routeAt(pos.asLong());
        var kind = part.kind();
        var power = world.machine(pos.asLong());
        String routeName = route == FiberGraph.DISCONNECTED ? "—" : Long.toUnsignedString(route, 36).toUpperCase(Locale.ROOT);
        String voltage = power == null ? "—" : String.format(Locale.ROOT, "%.1f V · %.3f A · %.1f W", power.supply().voltage(),
                power.supply().current(), power.supply().watts());
        var links = world.index.atPosition(pos.asLong());
        var ports = links.stream().map(link -> link.a().position() == pos.asLong() ? link.a().port() : link.b().port())
                .distinct().sorted().map(port -> String.valueOf(port + 1)).toList();
        player.sendSystemMessage(Component.translatable("signalworks.diagnostics", Component.translatable(kind.translationKey()),
                routeName, voltage, ports.size(), kind.ports(), String.join(" ", ports), world.capacity(pos.asLong()),
                world.traffic.streams(pos.asLong()), world.graph().endpoints(route).size()).withColor(0x84E7DA));
        if (part.radio() && world.graph().routeAt(pos.asLong()) == FiberGraph.DISCONNECTED) {
            var radio = world.signalAt(pos);
            player.sendSystemMessage(Component.translatable("signalworks.station_signal", radio.strength(),
                    radio == RadioCoverage.NONE ? "—" : net.minecraft.core.BlockPos.of(radio.tower()).toShortString()));
        }
        if (kind.wired() && !reset) trace(player, context.getItemInHand(), world, pos);
        return InteractionResult.CONSUME;
    }

    private static long entry(WorldNetwork world, long pos, ServerPlayer player) {
        var part = world.index.at(pos);
        if (part == null || !part.visibleTo(player)) return FiberGraph.DISCONNECTED;
        if (world.graph().routeAt(pos) != FiberGraph.DISCONNECTED) return pos;
        return part.radio() ? world.signalAt(BlockPos.of(pos)).tower() : FiberGraph.DISCONNECTED;
    }

    private static void trace(ServerPlayer player, ItemStack stack, WorldNetwork world, BlockPos pos) {
        var dim = player.level().dimension().location().toString();
        if (player.isShiftKeyDown()) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.putLong("Trace",pos.asLong());
                tag.putString("Dimension",dim);
            });
            player.sendSystemMessage(Component.translatable("signalworks.trace_set",pos.toShortString()).withColor(0x84E7DA));
            return;
        }
        var start = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!start.contains("Trace")) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.remove("Trace");
            tag.remove("Dimension");
        });
        long from = start.getLong("Trace");
        var path = dim.equals(start.getString("Dimension")) ?
                world.graph().path(entry(world,from,player), entry(world,pos.asLong(),player)) : null;
        if (path == null) {
            player.sendSystemMessage(Component.translatable("signalworks.trace_offline").withColor(0xFFB968));
            return;
        }
        int switches = 0, capacity = Integer.MAX_VALUE;
        for (long id : path.nodes()) {
            var part = world.index.at(id);
            if (part != null && part.kind().switchUnit()) switches++;
            capacity = Math.min(capacity,world.capacity(id));
        }
        player.sendSystemMessage(Component.translatable("signalworks.trace_result",BlockPos.of(from).toShortString(),pos.toShortString(),
                String.format(Locale.ROOT,"%.1f",path.metres()), switches, capacity).withColor(0x84E7DA));
    }
}
