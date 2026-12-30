package com.mcdev.signalworks;

import net.neoforged.neoforge.common.ModConfigSpec;

final class SignalConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    static final ModConfigSpec.IntValue CAMERA_RADIUS = BUILDER.comment("Visible chunk radius, e.g. 2 / 4 / 6 / 8 for 5x5 through 17x17.")
            .defineInRange("cameraRadius", 4, 2, 8);
    static final ModConfigSpec.IntValue SIMULATION = BUILDER.comment("Radius for remote entity simulation, capped at the visible radius.")
            .defineInRange("cameraSimulationRadius", 2, 0, 8);
    static final ModConfigSpec.IntValue CAMERAS = BUILDER.defineInRange("activeCamerasPerDimension", 4, 1, 24);
    static final ModConfigSpec.IntValue VIEWERS = BUILDER.defineInRange("viewersPerDimension", 16, 1, 128);
    static final ModConfigSpec.IntValue WORKERS = BUILDER.comment("Maximum simultaneously active mobile chunk tickets per dimension.")
            .defineInRange("activeRobotTickets", 32, 0, 256);
    static final ModConfigSpec.BooleanValue ADAPTIVE = BUILDER
            .comment("Raise CEE microticks at high three-phase alternator speeds when Signalworks loads are present.",
                    "Affects all circuits in that dimension. Never lowers the user setting or edits CEE files.")
            .define("adaptiveThreePhaseSampling", false);
    static final ModConfigSpec SPEC = BUILDER.build();

    private SignalConfig() { }
}
