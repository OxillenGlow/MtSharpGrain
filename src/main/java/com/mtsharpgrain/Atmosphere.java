package com.mtsharpgrain;

import com.jme3.light.AmbientLight;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.post.FilterPostProcessor;
import com.jme3.post.filters.FogFilter;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Node;

/**
 * Distance fog and a fill light that follow the sun angle.
 * Noon is a long cool haze, the horizon goes warm, night pulls in tight and blue.
 */
public final class Atmosphere {

    private final FogFilter fog = new FogFilter();
    private final AmbientLight fill = new AmbientLight();
    private final ColorRGBA fogColor = new ColorRGBA(0.55f, 0.68f, 0.82f, 1f);
    private final ColorRGBA fillColor = new ColorRGBA(0.25f, 0.25f, 0.28f, 1f);
    private ViewPort viewPort;

    public void attach(com.jme3.app.SimpleApplication app, Node root) {
        this.viewPort = app.getViewPort();
        var fpp = new FilterPostProcessor(app.getAssetManager());
        int samples = app.getContext().getSettings().getSamples();
        if (samples > 1) {
            fpp.setNumSamples(samples);
        }
        fog.setFogColor(fogColor);
        fog.setFogDistance(110f);
        fog.setFogDensity(0.65f);
        fpp.addFilter(fog);
        viewPort.addProcessor(fpp);

        fill.setColor(fillColor);
        root.addLight(fill);
        apply(90f);
    }

    /** @param angleDeg sun angle, 0 dawn, 90 noon, 180 dusk, then night */
    public void apply(float angleDeg) {
        float s = FastMath.sin(angleDeg * FastMath.DEG_TO_RAD);
        if (s > 0.25f) {
            fogColor.set(0.55f, 0.68f, 0.84f, 1f);
            fog.setFogDistance(96f + 50f * s);
            fog.setFogDensity(0.5f);
            fillColor.set(0.16f + 0.22f * s, 0.16f + 0.18f * s, 0.2f + 0.12f * s, 1f);
        } else if (s > -0.08f) {
            float u = (s + 0.08f) / 0.33f;
            fogColor.set(
                    0.75f + (0.55f - 0.75f) * u,
                    0.38f + (0.68f - 0.38f) * u,
                    0.22f + (0.84f - 0.22f) * u,
                    1f);
            fog.setFogDistance(48f + 40f * Math.max(0f, u));
            fog.setFogDensity(1.05f - 0.35f * Math.max(0f, u));
            fillColor.set(0.28f, 0.14f, 0.08f, 1f);
        } else {
            float n = Math.min(1f, (-s) / 0.6f);
            fogColor.set(0.03f * (1f - n) + 0.012f * n, 0.035f, 0.07f + 0.02f * n, 1f);
            fog.setFogDistance(42f - 10f * n);
            fog.setFogDensity(1.15f + 0.35f * n);
            fillColor.set(0.035f, 0.04f, 0.08f, 1f);
        }
        fog.setFogColor(fogColor);
        fill.setColor(fillColor);
        if (viewPort != null) {
            viewPort.setBackgroundColor(fogColor);
        }
    }
}
