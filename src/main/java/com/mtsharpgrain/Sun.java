package com.mtsharpgrain;

import com.jme3.app.Application;
import com.jme3.asset.AssetManager;
import com.jme3.light.DirectionalLight;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import java.nio.file.Files;
import java.util.function.Supplier;

/**
 * Orbiting day/night sun: a small unshaded cube + rotating DirectionalLight.
 * Angle advances on a background ticker (~2 Hz) and is applied on the
 * render thread via {@link Application#enqueue}.
 */
public class Sun {

    private float rotationPeriodSeconds;
    private static final ColorRGBA DAWN_COLOR  = new ColorRGBA(0.5f, 0.4f, 0.3f,   1f);
    private static final ColorRGBA NOON_COLOR  = new ColorRGBA(1.0f,  0.9f, 0.8f, 1f);
    private static final ColorRGBA NIGHT_COLOR = new ColorRGBA(0f,    0f,    0f,   1f);

    /** Fixed step interval for the discrete ticker (2 updates / second). */
    private static final long TICK_MS = 500L;
    private static final float TICK_SECONDS = TICK_MS / 1000f;

    private final Geometry cube;
    private final DirectionalLight light;

    private float angleDeg = 0f; // 0 = dawn, 90 = noon, 180 = dusk, 180-360 = night

    private volatile boolean running = false;
    private Thread ticker;

    /** Convenience constructor — same defaults as sun.js (170 orbit, ~1.04 cube, 400 falloff, 12 min period). */
    public Sun(AssetManager assetManager, Node rootNode) {
        this(assetManager, rootNode, 1.04f, 720f);
    }

    public Sun(AssetManager assetManager, Node rootNode, float size, float rotationPeriodSeconds) {
        this.rotationPeriodSeconds = rotationPeriodSeconds;
        loadTime(); // try to load saved time on startup

        //─── Visible cube ────────────────────────────────────────────────
        Box box = new Box(size, size, size);
        cube = new Geometry("SunCube", box);

        // Make the cube unshaded and visually bright so it looks like a sun
        Material mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setColor("Color", ColorRGBA.White); // updated every frame
        cube.setMaterial(mat);
        rootNode.attachChild(cube);
        cube.setShadowMode(com.jme3.renderer.queue.RenderQueue.ShadowMode.Off);// so it doesent cast a strange shaddow

        // Use a directional light to act as the sun (covers the whole scene).
        // DirectionalLight is attached to the scene (rootNode) so it affects all spatials.
        light = new DirectionalLight();
        // initial direction: from upper-left-ish; will be updated each frame in update()
        light.setDirection(new Vector3f(-0.3f, -1f, -0.1f).normalizeLocal());
        light.setColor(NOON_COLOR);
        rootNode.addLight(light);
    }

    /**
     * One discrete step (half a second of orbit). Must run on the render thread.
     */
    public void step(Vector3f playerTrueWorldPos) {
        float degPerSecond = 360f / rotationPeriodSeconds;
        angleDeg = (angleDeg + degPerSecond * TICK_SECONDS) % 360f;
        applyPose(playerTrueWorldPos);
    }

    /**
     * Reposition / recolor from current {@link #angleDeg} without advancing time.
     * Safe to call every frame if you still want continuous following of the player.
     */
    public void applyPose(Vector3f playerTrueWorldPos) {
        float rad = angleDeg * FastMath.DEG_TO_RAD;
        var orbitRadius = com.mtsharpgrain.Main.VIEW_DISTANCE * 16 + 36;
        float x = playerTrueWorldPos.x + FastMath.cos(rad) * orbitRadius;
        float y = playerTrueWorldPos.y + FastMath.sin(rad) * orbitRadius;
        float z = playerTrueWorldPos.z;

        cube.setLocalTranslation(x, y, z);

        // Direction FROM which the light shines (sun toward scene).
        Vector3f dir = new Vector3f(-FastMath.cos(rad), -FastMath.sin(rad), 0f).normalizeLocal();
        light.setDirection(dir);

        ColorRGBA c = colorForAngle(angleDeg);
        ColorRGBA bright = new ColorRGBA(
            Math.min(1f, c.r * 2f),
            Math.min(1f, c.g * 2f),
            Math.min(1f, c.b * 2f),
            1f
        );
        cube.getMaterial().setColor("Color", bright);
        light.setColor(c);
    }

    /**
     * Legacy continuous update (advance by tpf then pose). Prefer the ticker.
     */
    public void update(float tpf, Vector3f playerTrueWorldPos) {
        float degPerSecond = 360f / rotationPeriodSeconds;
        angleDeg = (angleDeg + degPerSecond * tpf) % 360f;
        applyPose(playerTrueWorldPos);
    }

    /**
     * Start a daemon ticker that advances the sun twice per second and enqueues
     * the pose update onto the main/render thread.
     * Camera / spatial reads happen only inside the enqueued task.
     */
    public void startTicker(Application app, Supplier<Vector3f> posSupplier) {
        stopTicker();
        running = true;
        ticker = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(TICK_MS);
                } catch (InterruptedException e) {
                    break;
                }
                if (!running) break;
                app.enqueue(() -> {
                    var pos = posSupplier.get();
                    if (pos != null) {
                        step(pos);
                    }
                    return null;
                });
            }
        }, "SunTicker");
        ticker.setDaemon(true);
        ticker.start();
    }

    public void stopTicker() {
        running = false;
        if (ticker != null) {
            ticker.interrupt();
            try {
                ticker.join(200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            ticker = null;
        }
    }

    private static ColorRGBA colorForAngle(float deg) {
        if (deg > 180f && deg < 360f) return NIGHT_COLOR;

        // deg in [0, 180] — triangle wave peaking at 90 (noon)
        float t = 1f - Math.abs(deg - 90f) / 90f; // 0 at dawn/dusk, 1 at noon
        return new ColorRGBA(
            DAWN_COLOR.r + (NOON_COLOR.r - DAWN_COLOR.r) * t,
            DAWN_COLOR.g + (NOON_COLOR.g - DAWN_COLOR.g) * t,
            DAWN_COLOR.b + (NOON_COLOR.b - DAWN_COLOR.b) * t,
            1f
        );
    }

    public void setRotationPeriodSeconds(float seconds) {
        this.rotationPeriodSeconds = seconds;
    }

    public float getRotationPeriodSeconds() {
        return rotationPeriodSeconds;
    }

    public float getAngleDeg() {
        return angleDeg;
    }

    /**
     * Allow setting the current angle (for loading saved time).
     */
    public void setAngleDeg(float deg) {
        // normalize to [0,360)
        deg = deg % 360f;
        if (deg < 0f) deg += 360f;
        this.angleDeg = deg;
    }

    /**
     * Expose the underlying DirectionalLight so other systems (shadows, etc.) can use it.
     * @return The jme directional light
     */
    public DirectionalLight getLight() {
        return light;
    }

    /**
     * Convenience: attach this sun's light to a DirectionalLightShadowRenderer so
     * the renderer uses the same light instance for shadow casting.
     * @param dlsr jmonkey engine shader
     */
    public void attachShadowRenderer(com.jme3.shadow.DirectionalLightShadowRenderer dlsr) {
        if (dlsr != null) dlsr.setLight(light);
    }

    public void loadTime() {
        if (Main.worldDir == null) return;
        var file = Main.worldDir.resolve("sun_time.txt");
        try (var in = Files.newBufferedReader(file)) {
            angleDeg = Float.parseFloat(in.readLine());
        } catch (Exception e) {
        }
    }

    public void saveTime() {
        if (Main.worldDir == null) return;
        var file = Main.worldDir.resolve("sun_time.txt");
        try {
            Files.createDirectories(file.getParent());
            try (var out = Files.newBufferedWriter(file)) {
                out.write(Float.toString(angleDeg));
                out.newLine();
            }
        } catch (Exception e) {
            System.err.println("Sun: could not save time: " + e.getMessage());
        }
    }
}
