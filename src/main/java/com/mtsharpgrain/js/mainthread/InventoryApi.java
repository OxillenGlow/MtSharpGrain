package com.mtsharpgrain.js.mainthread;

import com.mtsharpgrain.gui.Inventory;
import org.graalvm.polyglot.HostAccess;

/**
 * JS inventory API. Counts live in a concurrent map so background mod threads
 * can read/write without {@link EngineAccess#call} / app.enqueue.
 * GUI draw still runs on the render thread.
 */
public final class InventoryApi {
    private final Inventory inventory;

    public InventoryApi(Inventory inventory, EngineAccess engine) {
        this.inventory = inventory;
        // engine kept in ctor signature for existing bootstrap call sites
    }

    @HostAccess.Export
    public boolean addItem(int blockId, int amount) {
        return inventory.addItem(blockId, amount);
    }

    @HostAccess.Export
    public boolean removeItem(int blockId, int amount) {
        return inventory.removeItem(blockId, amount);
    }

    @HostAccess.Export
    public int getAmount(int blockId) {
        return inventory.getAmount(blockId);
    }

    @HostAccess.Export
    public int[] getAll() {
        return inventory.getAll();
    }
}
