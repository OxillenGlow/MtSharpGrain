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
    private boolean wantJump;
    private boolean grounded;
    private float vy;
    private float prevY = Float.NaN;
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
            case JUMP -> wantJump = pressed;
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
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        if (!walk || !GameState.isOkPlace()) {
            prevY = loc.y;
            vy = 0f;
            return;
        }

        if (Float.isNaN(prevY)) prevY = loc.y;
        float flyDy = loc.y - prevY;
        loc.y -= flyDy;

        float step = Math.min(0.05f, Math.max(0.001f, tpf));
        if (wantJump && grounded) {
            vy = 8.2f;
            grounded = false;
        }
        vy -= 28f * step;
        float nextY = loc.y + vy * step;

        var trueFeet = new Vector3f(loc.x, nextY, loc.z).subtract(shift);
        int x = (int) Math.floor(trueFeet.x);
        int z = (int) Math.floor(trueFeet.z);
        int by = (int) Math.floor(trueFeet.y - EYE);
        int under = world.getBlockAtIfLoaded(x, by, z);
        if (vy <= 0f && BlockRegistry.isFull(under)) {
            float top = (by + 1) + EYE + shift.y;
            loc.y = top + 0.01f;
            vy = 0f;
            grounded = true;
        } else {
            loc.y = nextY;
            grounded = false;
        }
        cam.setLocation(loc);
        prevY = loc.y;
    }
}
