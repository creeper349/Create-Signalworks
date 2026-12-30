package com.mcdev.signalworks;

import java.util.ArrayDeque;

final class ControlQueue {
    record Entry(SignalPackets.Command command, int tick) { }
    private final ArrayDeque<Entry> requests = new ArrayDeque<>();
    private int sequence;

    void finish() {
        requests.removeIf(e -> switch (e.command.operation()) {
            case WATCH, STOP_WATCH, INSPECT, FLEET -> true;
            default -> false;
        });
    }

    boolean empty() { return requests.isEmpty(); }

    boolean offer(SignalPackets.Command command, int tick) {
        if (command.serial() <= sequence || requests.size() >= 24) return false;
        sequence = command.serial();
        var entry = new Entry(command, tick);
        if (command.operation() == SignalPackets.Operation.STOP_WATCH) {
            requests.removeIf(e -> e.command.operation() == SignalPackets.Operation.WATCH);
            requests.addFirst(entry);
        } else requests.addLast(entry);
        return true;
    }

    SignalPackets.Command poll(int now) {
        while (!requests.isEmpty() && now - requests.getFirst().tick > 40) requests.removeFirst();
        return requests.isEmpty() ? null : requests.removeFirst().command;
    }
}
