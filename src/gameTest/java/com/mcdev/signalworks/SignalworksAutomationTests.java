package com.mcdev.signalworks;

import static com.mcdev.signalworks.SignalworksUpgradeTests.*;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class SignalworksAutomationTests {
    static ServerPlayer user(ServerLevel level) {
        return new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Automation"), ClientInformation.createDefault()) {
            @Override public void displayClientMessage(Component text, boolean overlay) { }
        };
    }

    @GameTest(template = "empty_lab", timeoutTicks = 230)
    public static void accessRuleAndSensor(GameTestHelper test) {
        var level = test.getLevel();
        var operator = user(level);
        var guest = user(level);
        var world = SignalNetwork.level(level);
        var mail = MailStore.of(level.getServer());
        UUID address = UUID.randomUUID();
        mail.register(address, "Control");
        var origin = test.absolutePos(new BlockPos(2, 1, 2));
        var battery = power(level, origin);
        var hub = origin.east(3);
        place(level, hub, DeviceKind.CORE_SWITCH);
        connectPower(level, origin, hub);
        var kinds = new DeviceKind[]{DeviceKind.CARD_READER, DeviceKind.LOGIC_UNIT, DeviceKind.SMART_LIGHT, DeviceKind.SENSOR};
        var nodes = new MachineEntity[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            var p = origin.south(3).east(i);
            place(level, p, kinds[i]);
            connectPower(level, origin, p);
            nodes[i] = (MachineEntity) level.getBlockEntity(p);
            nodes[i].setIdentity(operator.getUUID(), "I" + i);
            SignalworksLab.wire(level, hub, i, p, 0);
            mail.pair(address, SignalNetwork.binding(world, world.index.at(p.asLong())), true);
        }
        for (String id : java.util.List.of("access_card", "sensor", "smart_light", "card_reader", "logic_unit", "robot", "robot_dock",
                "electric_furnace", "furnace_array")) test.assertTrue(level.getRecipeManager().byKey(Signalworks.id(id)).isPresent(), "Missing recipe " + id);
        var card = new ItemStack(Signalworks.ACCESS_CARD.get());
        var reader = nodes[0].automation();
        var plc = nodes[1].automation();
        var lamp = nodes[2];
        var sensor = nodes[3];
        test.runAfterDelay(5, () -> battery.voltage = 220);
        test.runAfterDelay(45, () -> {
            String config = nodes[0].getBlockPos().asLong() + "," + lamp.getBlockPos().asLong() + ",1,0";
            test.assertTrue(plc.configure(operator, address, 0, config) && !plc.configure(guest, address, 1, config), "PLC pairing/owner error");
            sensor.automation().configure(operator, address, AutomationState.INPUT, "");
            level.setBlockAndUpdate(sensor.getBlockPos().south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            reader.card(guest, card);
            test.assertTrue(nodes[0].output() == 0, "Blank card opened door");
            operator.setShiftKeyDown(true);
            reader.card(operator, card);
            operator.setShiftKeyDown(false);
            reader.card(guest, card);
        });
        test.runAfterDelay(68, () -> {
            test.assertTrue(nodes[0].output() == 15 && lamp.getBlockState().getValue(MachineBlock.LIT) && lamp.output() == 15
                    && lamp.getBlockState().getLightEmission(level, lamp.getBlockPos()) == 15, "Card to lamp failed");
            test.assertTrue(sensor.output() == 15, "Signal sensor missed rear input");
            test.assertTrue(MachineReadout.measure(nodes[1]).getCompound("Channel0").getBoolean("High"), "Rule readout missing");
        });
        test.runAfterDelay(123, () -> {
            test.assertTrue(nodes[0].output() == 0 && lamp.output() == 0, "Door timer did not reset");
            reader.configure(operator, address, 0, "");
            reader.card(guest, card);
            test.assertTrue(nodes[0].output() == 0, "Revoked card accepted");
            world.disconnect(new FiberLink.Socket(hub, 2));
        });
        test.runAfterDelay(152, () -> {
            reader.configure(operator, address, 1, "");
            test.assertTrue(!MachineReadout.measure(nodes[1]).getCompound("Channel0").getBoolean("Online"), "Disconnected channel still online");
        });
        test.runAfterDelay(172, () -> {
            test.assertTrue(lamp.output() == 0 && nodes[0].output() > 0, "Signal crossed a broken cable");
            test.succeed();
        });
    }
}
