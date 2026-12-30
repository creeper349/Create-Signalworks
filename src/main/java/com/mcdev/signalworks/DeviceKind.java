package com.mcdev.signalworks;

public enum DeviceKind {
    FIBER("fiber", 0),
    BASE_STATION("base_station", 18),
    COMPUTER("computer", 16),
    CAMERA("camera", 9),
    WIRELESS_CAMERA("wireless_camera", 12),
    REDSTONE_CONTROLLER("redstone_controller", 4),
    WIRELESS_CONTROLLER("wireless_controller", 6),
    PRINTER("printer", 30),
    WIRELESS_PRINTER("wireless_printer", 33),
    CHARGER("charger", 48),
    FIBER_JACK("fiber_jack", 0),
    SWITCH("fiber_switch", 22),
    TOWER("lattice_tower", 0),
    BASE_STATION_MEDIUM("base_station_medium", 55),
    BASE_STATION_LONG("base_station_long", 140),
    LCD("lcd", 24),
    WIRELESS_LCD("wireless_lcd", 27),
    PTZ_CAMERA("ptz_camera", 16),
    TURRET("turret", 64),
    SPEAKER("speaker", 14),
    CORE_SWITCH("core_switch", 52),
    ELECTRIC_FURNACE("electric_furnace", 800),
    FURNACE_ARRAY("furnace_array", 32),
    ROBOT_DOCK("robot_dock", 500),
    SENSOR("sensor", 5),
    LOGIC_UNIT("logic_unit", 14),
    CARD_READER("card_reader", 6),
    SMART_LIGHT("smart_light", 18),
    DATA_RACK("data_rack", 85);

    public final String id;
    public final int watts;

    DeviceKind(String id, int watts) {
        this.id = id;
        this.watts = watts;
    }

    public boolean wireless() {
        return this == WIRELESS_CAMERA || this == WIRELESS_CONTROLLER || this == WIRELESS_PRINTER || this == WIRELESS_LCD;
    }

    public boolean wired() {
        return poweredDevice() && this != CHARGER;
    }

    public boolean poweredDevice() { return watts > 0; }
    public boolean switchUnit() { return this == SWITCH || this == CORE_SWITCH; }
    public int ports() { return this == CORE_SWITCH ? 24 : this == SWITCH || this == FIBER_JACK ? 8 : wired() ? 1 : 0; }
    public boolean infrastructure() { return switchUnit() || range() > 0; }
    public boolean radioSlot() { return wired() && !infrastructure(); }
    public boolean turret() { return this == TURRET; }
    public boolean speaker() { return this == SPEAKER; }
    public boolean motorized() { return this == PTZ_CAMERA || turret(); }

    public boolean display() { return this == LCD || this == WIRELESS_LCD; }

    public int range() {
        return switch (this) {
            case BASE_STATION -> 512;
            case BASE_STATION_MEDIUM -> 1024;
            case BASE_STATION_LONG -> 2048;
            default -> 0;
        };
    }

    public double radioPower() {
        return switch (this) {
            case BASE_STATION -> .31;
            case BASE_STATION_MEDIUM -> .68;
            case BASE_STATION_LONG -> 1.28;
            default -> 0;
        };
    }

    public boolean camera() {
        return this == CAMERA || this == WIRELESS_CAMERA || this == PTZ_CAMERA;
    }

    public boolean controller() {
        return this == REDSTONE_CONTROLLER || this == WIRELESS_CONTROLLER;
    }

    public boolean printer() {
        return this == PRINTER || this == WIRELESS_PRINTER;
    }

    public boolean automation() { return this == SENSOR || this == LOGIC_UNIT || this == SMART_LIGHT || this == CARD_READER; }
    public boolean signalOutput() { return controller() || this == CARD_READER || this == SENSOR || this == LOGIC_UNIT; }
    public boolean furnace() { return this == ELECTRIC_FURNACE || this == FURNACE_ARRAY; }
    public boolean remote() {
        return this == DATA_RACK || automation() || furnace() || camera() || controller() || printer() || display() || turret() || speaker();
    }

    public String translationKey() {
        return "block.signalworks." + id;
    }

    public static DeviceKind byId(String id) {
        for (DeviceKind kind : values()) {
            if (kind.id.equals(id)) return kind;
        }
        return null;
    }
}
