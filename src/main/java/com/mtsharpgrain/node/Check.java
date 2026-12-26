package com.mtsharpgrain.node;

import com.jme3.collision.CollisionResult;
import com.jme3.input.controls.ActionListener;
import com.mtsharpgrain.BlockSelection;
import com.mtsharpgrain.BlockSelector;
import com.mtsharpgrain.BlockOutline;
import com.mtsharpgrain.gui.Inventory;
import com.mtsharpgrain.WorldAccess;
import com.mtsharpgrain.js.mainthread.ModPackManager;
import static com.mtsharpgrain.gui.Master.blockType;
import static java.lang.System.out;

public class Check implements ActionListener {

    public static final String MOUSE_LEFT  = "MouseLeft";
    public static final String MOUSE_RIGHT = "MouseRight";

    private final WorldAccess worldAccess;
    private final BlockSelector blockSelector;
    private final Inventory inventory;
    private BlockOutline blockOutline;

    /**
     * Injected after construction (mods load after Check is registered with
     * the input manager). Null-safe: spatial-click events are simply dropped
     * until this is set.
     */
    private ModPackManager modPackManager;

    public Check(WorldAccess worldAccess, BlockSelector blockSelector, Inventory inventory) {
        this.worldAccess   = worldAccess;
        this.blockSelector = blockSelector;
        this.inventory = inventory;
    }

    /** Supplies the 3D target frame used to signal rejected placement attempts. */
    public void setBlockOutline(BlockOutline blockOutline) {
        this.blockOutline = blockOutline;
    }

    /** Call this after mod packs have been loaded to enable spatial-click events. */
    public void setModPackManager(ModPackManager modPackManager) {
        this.modPackManager = modPackManager;
    }

    @Override
    public void onAction(String name, boolean isPressed, float tpf) {
        if (!isPressed) return;
        if (!com.mtsharpgrain.gui.GameState.isOkPlace()) return;

        boolean leftPressed = MOUSE_LEFT.equals(name);
        CollisionResult hit = blockSelector.raycast();

        boolean hasHit = false;
        int hx = 0, hy = 0, hz = 0;
        if (hit != null && BlockSelector.isChunkHit(hit)) {
            System.out.println(System.currentTimeMillis()+ "block interaction");

            // Left removes the cell under the cursor. Right places the held id.
            boolean isPlace = !leftPressed;
            BlockSelection selection = blockSelector.selectionFrom(hit, isPlace);
            hasHit = true;
            hx = selection.x;
            hy = selection.y;
            hz = selection.z;
            if (isPlace) {
                // IDs 0 and 1 are air/reserved, not selectable placeable blocks.
                // Keep the inventory transaction in WorldAccess as the final
                // race-safe gate; this check avoids queuing obviously invalid clicks.
                if (blockType == 0 || blockType == 1
                        || inventory == null || inventory.getAmount(blockType) <= 0) {
                    if (blockOutline != null) blockOutline.rejectFlash();
                } else {
                    System.out.println(System.currentTimeMillis()+"Placing block at " + selection + " of type:" + blockType);
                    worldAccess.setBlockAt(selection.x, selection.y, selection.z, blockType);
                    System.out.println(System.currentTimeMillis()+"Finished: " + selection + " of type:" + blockType);
                }
            } else {
                System.out.println(System.currentTimeMillis()+"Removing block at " + selection);
                worldAccess.removeBlockAt(selection.x, selection.y, selection.z);
                System.out.println(System.currentTimeMillis()+"Finished: " + selection + " of type:" + blockType);
            }
        } else if (hit != null) {
            // Hit a non-chunk spatial — fire spatial-click events to mods
            String hitName = BlockSelector.resolveHitName(hit);
            if (hitName != null && modPackManager != null) {
                if (leftPressed) {
                    modPackManager.notifySpatialLeftClick(hitName);
                } else {
                    modPackManager.notifySpatialRightClick(hitName);
                }
            }
        }

        // Held-block clicks. Coordinates are the targeted cell when a chunk was hit.
        if (modPackManager != null) {
            if (leftPressed) modPackManager.notifyHandLeft(blockType, hasHit, hx, hy, hz);
            else modPackManager.notifyHandRight(blockType, hasHit, hx, hy, hz);
        }
    }
}
