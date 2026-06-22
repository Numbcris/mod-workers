package com.cris.modworkers.menu;

import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public class ToggleableSlot extends SlotItemHandler {
    private boolean slotActive = true;

    public ToggleableSlot(IItemHandler handler, int index, int x, int y) {
        super(handler, index, x, y);
    }

    public void setSlotActive(boolean active) {
        this.slotActive = active;
    }

    @Override
    public boolean isActive() {
        return slotActive;
    }
}
