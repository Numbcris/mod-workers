package com.cris.modworkers.worker;

public enum WorkerJob {
    NONE("none"),
    LOGGER("logger"),
    FORESTER("forester"),
    FARMER("farmer"),
    MINER("miner"),
    FISHER("fisher"),
    BREEDER("breeder"),
    WARRIOR("warrior"),
    ARCHER("archer"),
    PRIEST("priest");

    private final String id;

    WorkerJob(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public boolean usesArea() {
        return this == LOGGER || this == FORESTER || this == MINER || this == FARMER || this == BREEDER
                || this == WARRIOR || this == ARCHER || this == PRIEST;
    }

    public boolean isGuard() {
        return this == WARRIOR || this == ARCHER || this == PRIEST;
    }

    public static WorkerJob fromOrdinal(int ordinal) {
        WorkerJob[] values = values();
        if (ordinal >= 0 && ordinal < values.length) {
            return values[ordinal];
        }
        return NONE;
    }
}
