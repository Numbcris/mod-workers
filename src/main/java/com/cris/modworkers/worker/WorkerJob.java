package com.cris.modworkers.worker;

public enum WorkerJob {
    NONE("none"),
    LOGGER("logger"),
    FORESTER("forester"),
    FARMER("farmer"),
    MINER("miner"),
    FISHER("fisher"),
    BREEDER("breeder");

    private final String id;

    WorkerJob(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public boolean usesArea() {
        return this == LOGGER || this == FORESTER || this == MINER || this == FARMER || this == BREEDER;
    }

    public static WorkerJob fromOrdinal(int ordinal) {
        WorkerJob[] values = values();
        if (ordinal >= 0 && ordinal < values.length) {
            return values[ordinal];
        }
        return NONE;
    }
}
