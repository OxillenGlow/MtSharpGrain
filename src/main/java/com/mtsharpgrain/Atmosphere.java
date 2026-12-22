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
    private FilterPostProcessor fpp;

    public void attach(com.jme3.app.SimpleApplication app, Node root) {
        if (fpp != null) return;
        this.viewPort = app.getViewPort();
        fpp = new FilterPostProcessor(app.getAssetManager());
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
        var nightC = new ColorRGBA(0.012f, 0.02f, 0.055f, 1f);
        var duskC = new ColorRGBA(0.75f, 0.40f, 0.22f, 1f);
        var dayC = new ColorRGBA(0.55f, 0.68f, 0.84f, 1f);
        var nightF = new ColorRGBA(0.03f, 0.035f, 0.07f, 1f);
        var duskF = new ColorRGBA(0.26f, 0.12f, 0.07f, 1f);
        var dayF = new ColorRGBA(0.34f, 0.32f, 0.30f, 1f);
        float dist;
        float dens;
        if (s < 0f) {
            float u = s + 1f;
            fogColor.interpolateLocal(nightC, duskC, u);
            fillColor.interpolateLocal(nightF, duskF, u);
            dist = 32f + (58f - 32f) * u;
            dens = 1.45f + (0.95f - 1.45f) * u;
        } else {
            fogColor.interpolateLocal(duskC, dayC, s);
            fillColor.interpolateLocal(duskF, dayF, s);
            dist = 58f + (150f - 58f) * s;
            dens = 0.95f + (0.42f - 0.95f) * s;
        }
        fog.setFogColor(fogColor);
        fog.setFogDistance(dist);
        fog.setFogDensity(dens);
        fill.setColor(fillColor);
        if (viewPort != null) {
            viewPort.setBackgroundColor(fogColor);
        }
    }
}
