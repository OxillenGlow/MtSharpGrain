package com.mtsharpgrain;

import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.mtsharpgrain.gui.GameState;
import com.mtsharpgrain.node.BlockRegistry;
import com.mtsharpgrain.storage.WorldData;

/**
 * Optional ground mode and a saved home point.
 * Flight stays the default. G toggles walking, H saves home, R returns.
 */
public final class PlayFeel implements ActionListener {

    private static final String TOGGLE = "FeelWalk";
    private static final String HOME = "FeelHome";
    private static final String BACK = "FeelReturn";
    private static final String JUMP = "FeelJump";
    private static final float EYE = 1.62f;

    private boolean walk;
    private boolean jumpHeld;
    private boolean jumpQueued;
    private boolean grounded;
    private float vy;
    private float prevY = Float.NaN;
    private float prevX = Float.NaN;
    private float prevZ = Float.NaN;
    private WorldAccess world;

    public void attach(InputManager input) {
        map(input, TOGGLE, KeyInput.KEY_G);
        map(input, HOME, KeyInput.KEY_H);
        map(input, BACK, KeyInput.KEY_R);
        map(input, JUMP, KeyInput.KEY_SPACE);
        input.addListener(this, TOGGLE, HOME, BACK, JUMP);
    }

    private static void map(InputManager input, String name, int key) {
        if (!input.hasMapping(name)) {
            input.addMapping(name, new KeyTrigger(key));
        }
    }

    public void setWorld(WorldAccess world) {
        this.world = world;
        this.vy = 0f;
        this.prevY = Float.NaN;
        this.prevX = Float.NaN;
        this.prevZ = Float.NaN;
        this.grounded = false;
    }

    public boolean isWalking() {
        return walk;
    }

    @Override
    public void onAction(String name, boolean pressed, float tpf) {
        if (!GameState.isOkPlace()) return;
        switch (name) {
            case TOGGLE -> {
                if (!pressed) walk = !walk;
            }
            case JUMP -> {
                if (pressed && !jumpHeld) jumpQueued = true;
                jumpHeld = pressed;
            }
            case HOME -> {
                if (!pressed) saveHome = true;
            }
            case BACK -> {
                if (!pressed) goHome = true;
            }
            default -> { }
        }
    }

    private boolean saveHome;
    private boolean goHome;

    public void update(Camera cam, Node root, float tpf) {
        if (world == null || cam == null) return;
        var loc = cam.getLocation().clone();
        var shift = root.getLocalTranslation();

        if (saveHome) {
            saveHome = false;
            var t = loc.subtract(shift);
            WorldData.set("home", t.x + "," + t.y + "," + t.z);
            System.out.println("Home set " + t);
        }
        if (goHome) {
            goHome = false;
            var raw = WorldData.get("home");
            if (raw != null) {
                var p = raw.split(",");
                if (p.length == 3) {
                    try {
                        var t = new Vector3f(Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2]));
                        loc.set(t.add(shift));
                        vy = 0f;
                        prevY = loc.y;
                        cam.setLocation(loc);
                        prevX = loc.x;
                        prevY = loc.y;
                        prevZ = loc.z;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        if (!walk || !GameState.isOkPlace()) {
            prevX = loc.x;
            prevY = loc.y;
            prevZ = loc.z;
            vy = 0f;
            jumpQueued = false;
            return;
        }

        if (Float.isNaN(prevY)) {
            prevX = loc.x;
            prevY = loc.y;
            prevZ = loc.z;
        }
        loc.y = prevY;

        float step = Math.min(0.05f, Math.max(0.001f, tpf));
        if (jumpQueued && grounded) {
            vy = 8.2f;
            grounded = false;
        }
        jumpQueued = false;
        vy -= 28f * step;

        float trueY = prevY - shift.y;
        int feetY = (int) Math.floor(trueY - EYE);
        int headY = (int) Math.floor(trueY - 0.15f);
        float x = resolveAxis(loc.x, prevX, prevZ, feetY, headY, shift, true);
        float z = resolveAxis(loc.z, prevZ, x, feetY, headY, shift, false);
        loc.x = x;
        loc.z = z;

        float nextY = prevY + vy * step;
        float nextTrueY = nextY - shift.y;
        int landY = (int) Math.floor(nextTrueY - EYE);
        int ix = (int) Math.floor(x - shift.x);
        int iz = (int) Math.floor(z - shift.z);
        if (vy > 0f && solid(ix, headY + 1, iz)) {
            vy = 0f;
            nextY = prevY;
            grounded = false;
        } else if (vy <= 0f && solid(ix, landY, iz)) {
            loc.y = (landY + 1) + EYE + shift.y + 0.01f;
            vy = 0f;
            grounded = true;
        } else if (!world.isChunkLoaded(ix, landY, iz)) {
            loc.y = prevY;
            vy = 0f;
            grounded = false;
        } else {
            loc.y = nextY;
            grounded = false;
        }
        cam.setLocation(loc);
        prevX = loc.x;
        prevY = loc.y;
        prevZ = loc.z;
    }

    /** Unloaded terrain counts as solid so the camera cannot fall through it. */
    private boolean solid(int x, int y, int z) {
        if (world == null || !world.isChunkLoaded(x, y, z)) return true;
        return BlockRegistry.isFull(world.getBlockAtIfLoaded(x, y, z));
    }

    private float resolveAxis(float proposed, float kept, float other,
                              int feetY, int headY, Vector3f shift, boolean alongX) {
        int ox = (int) Math.floor((alongX ? kept : other) - shift.x);
        int oz = (int) Math.floor((alongX ? other : kept) - shift.z);
        int nx = (int) Math.floor((alongX ? proposed : other) - shift.x);
        int nz = (int) Math.floor((alongX ? other : proposed) - shift.z);
        if (nx == ox && nz == oz) return proposed;
        if (solid(nx, feetY, nz) || solid(nx, headY, nz)) return kept;
        return proposed;
    }
}
