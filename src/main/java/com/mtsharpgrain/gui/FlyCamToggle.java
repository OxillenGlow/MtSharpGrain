package com.mtsharpgrain.gui;

import com.jme3.app.SimpleApplication;
import com.jme3.input.FlyByCamera;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;

public class FlyCamToggle implements ActionListener {

    private static final String TOGGLE_FLYCAM = "ToggleFlyCam";
    private static final String ESCAPE_QUIT = "EscapeQuit";
    private final FlyByCamera flyCam;
    private final InputManager inputManager;
    private static FlyCamToggle instance; // a static pointer for the object

    public FlyCamToggle(InputManager inputManager, FlyByCamera flyCam) {
        this.flyCam = flyCam;
        this.inputManager = inputManager;
        instance = this;   // save it to static

        // Remove SimpleApplication's default Escape → quit so we own Escape fully.
        if (inputManager.hasMapping(SimpleApplication.INPUT_MAPPING_EXIT)) {
            inputManager.deleteMapping(SimpleApplication.INPUT_MAPPING_EXIT);
        }

        inputManager.addMapping(TOGGLE_FLYCAM, new KeyTrigger(KeyInput.KEY_F));
        inputManager.addMapping(ESCAPE_QUIT, new KeyTrigger(KeyInput.KEY_ESCAPE));
        inputManager.addListener(this, TOGGLE_FLYCAM, ESCAPE_QUIT);

        // Same actions as the stock fly keys: Q rises, Z lowers.
        inputManager.addMapping(com.jme3.input.CameraInput.FLYCAM_RISE, new KeyTrigger(KeyInput.KEY_SPACE));
        inputManager.addMapping(com.jme3.input.CameraInput.FLYCAM_LOWER,
                new KeyTrigger(KeyInput.KEY_LSHIFT),
                new KeyTrigger(KeyInput.KEY_RSHIFT));

        System.out.println("FlyCamToggle initialized");
    }

    /** Called by the Play button (or anything else) to enter play mode. */
    public static void enterPlayMode() {
        if (instance == null) return;
        if (instance.flyCam.isEnabled()) return; // already playing

        instance.flyCam.setEnabled(true);
        GameState.setokPlace(true);
        GameState.enterPlay();
        instance.inputManager.setCursorVisible(false);

        System.out.println("FlyCam is now ON (entered play via button)");
    }

    @Override
    public void onAction(String name, boolean isPressed, float tpf) {
        if (isPressed) return; // only act on release

        if (TOGGLE_FLYCAM.equals(name) || ESCAPE_QUIT.equals(name)) {
            if (flyCam.isEnabled()) {
                // Exit play — same path for F and Escape
                flyCam.setEnabled(false);
                GameState.setokPlace(false);
                GameState.exitPlay();
                inputManager.setCursorVisible(true);
                System.out.println("FlyCam is now OFF (exited play via " + name + ")");
                return;
            }

            // Not in play: Escape quits; F is ignored (enter still only via Play button)
            if (ESCAPE_QUIT.equals(name) && com.mtsharpgrain.Main.INSTANCE != null) {
                com.mtsharpgrain.Main.INSTANCE.stop();
            }
        }
    }
}
