package com.mcdev.signalworks;

import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

final class DataRack {
    static final int CAPACITY = 8;
    private static final String FILE = "SignalworksFile";
    private final MachineEntity machine;
    private final CompoundTag[] files = new CompoundTag[CAPACITY];
    private int selected;

    DataRack(MachineEntity machine) { this.machine = machine; }

    private static CompoundTag entry(String name, String kind) {
        var tag = new CompoundTag();
        tag.putString("Name", name);
        tag.putString("Kind", kind);
        return tag;
    }

    private static void writeDrive(ItemStack drive, CompoundTag file) {
        CustomData.update(DataComponents.CUSTOM_DATA, drive, data -> data.put(FILE, file.copy()));
        drive.set(DataComponents.CUSTOM_NAME, Component.translatable("signalworks.drive_name", file.getString("Name")));
    }

    private static CompoundTag drive(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(FILE);
    }

    static void robot(ServerPlayer player, RobotEntity bot, ItemStack drive) {
        if (player.isShiftKeyDown()) {
            if (bot.program.source().isBlank()) { MachineEntity.tell(player, "rack_empty"); return; }
            var file = entry(MachineEntity.limit(bot.label(), 24) + ".py", "py");
            file.putString("Body", bot.program.source());
            writeDrive(drive, file);
            MachineEntity.tell(player, "drive_saved");
        } else {
            var file = drive(drive);
            if (!file.getString("Kind").equals("py")) { MachineEntity.tell(player, "drive_script"); return; }
            var error = bot.program.launch(file.getString("Body"), null, false);
            if (error.isEmpty()) bot.claim(player);
            MachineEntity.tell(player, error.isEmpty() ? "py_saved" : "py_problem");
        }
    }

    void transfer(ServerPlayer player, ItemStack held) {
        if (!machine.powered() || !machine.mayUse(player)) { MachineEntity.tell(player, "denied"); return; }
        if (held.is(Signalworks.BLUEPRINT.get())) {
            var pieces = SurveyScanner.read(player.serverLevel(), held);
            if (pieces.isEmpty()) { MachineEntity.tell(player, "rack_empty"); return; }
            var file = entry(pieces.size() + " blocks", "plan");
            file.put("Plan", held.get(DataComponents.CUSTOM_DATA).copyTag());
            importFile(player, file);
        } else if (player.isShiftKeyDown()) {
            importFile(player, drive(held));
        } else if (files[selected] != null) {
            writeDrive(held, files[selected]);
            MachineEntity.tell(player, "drive_saved");
        } else MachineEntity.tell(player, "rack_empty");
    }

    private void importFile(ServerPlayer player, CompoundTag file) {
        if (file.isEmpty()) { MachineEntity.tell(player, "rack_empty"); return; }
        for (int i = 0; i < CAPACITY; i++) {
            if (files[i] != null) continue;
            files[i] = file;
            selected = i;
            machine.setChanged();
            MachineEntity.tell(player, "rack_imported", i + 1);
            return;
        }
        MachineEntity.tell(player, "rack_full");
    }

    String access(ServerPlayer player, UUID terminal, ArchivePacket request) {
        int i = request.slot();
        if (i < 0 || i >= CAPACITY) return "denied";
        var file = files[i];
        switch (request.action()) {
            case SELECT -> selected = i;
            case DELETE -> {
                if (!machine.ownerAccess(player)) return "denied";
                files[i] = null;
            }
            case GET -> {
                if (file == null) return "rack_empty";
                switch (file.getString("Kind")) {
                    case "text", "py" -> {
                        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                                new ArchivePacket(request.session(), request.position(), i, ArchivePacket.Action.GET,
                                        file.getString("Name"), file.getString("Body"), new byte[0]));
                        return "";
                    }
                    case "plan" -> {
                        var plan = new ItemStack(Signalworks.BLUEPRINT.get());
                        plan.set(DataComponents.CUSTOM_DATA, CustomData.of(file.getCompound("Plan")));
                        plan.set(DataComponents.CUSTOM_NAME, Component.translatable("signalworks.plan_named", SurveyScanner.read(player.serverLevel(), plan).size()));
                        player.getInventory().placeItemBackInInventory(plan);
                        return "scan_done";
                    }
                    case "image", "voice" -> {
                        var kind = file.getString("Kind").equals("image") ? MailPackets.Kind.IMAGE : MailPackets.Kind.VOICE;
                        return MailStore.of(player.server).send(terminal, terminal, kind, file.getString("Name"), file.getByteArray("Data")) ? "rack_mail" : "denied";
                    }
                }
            }
            case WRITE, PICTURE, RECORDING -> {
                if (file != null && !machine.ownerAccess(player)) return "denied";
                String name = request.title().strip();
                if (name.isBlank()) name = "File " + (i + 1);
                if (request.action() == ArchivePacket.Action.WRITE) {
                    if (request.body().isBlank()) return "rack_empty";
                    file = entry(name, name.endsWith(".py") ? "py" : "text");
                    file.putString("Body", request.body());
                } else {
                    boolean image = request.action() == ArchivePacket.Action.PICTURE;
                    if (!(image ? MediaValidation.jpeg(request.bytes()) : SpeakerState.validVoice(request.bytes()))) return "mail_bad_media";
                    file = entry(name, image ? "image" : "voice");
                    file.putByteArray("Data", request.bytes());
                }
                files[i] = file;
                selected = i;
            }
        }
        machine.setChanged();
        return request.action() == ArchivePacket.Action.SELECT ? "" : "rack_saved";
    }

    void measure(CompoundTag tag) {
        tag.putInt("Selected", selected);
        for (int i = 0; i < files.length; i++) {
            if (files[i] == null) continue;
            tag.putString("Name" + i, files[i].getString("Name"));
            tag.putString("Kind" + i, files[i].getString("Kind"));
        }
    }

    void save(CompoundTag tag) {
        var rack = new CompoundTag();
        rack.putInt("Selection", selected);
        for (int i = 0; i < files.length; i++) if (files[i] != null) rack.put("File" + i, files[i]);
        tag.put("Rack", rack);
    }

    void load(CompoundTag tag) {
        var rack = tag.getCompound("Rack");
        selected = rack.getInt("Selection");
        for (int i = 0; i < files.length; i++) if (rack.contains("File" + i)) files[i] = rack.getCompound("File" + i);
    }
}
