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
 * Noon is a long cool haze, the horizon goes warm at dusk,
 * night clears almost completely so stars show through the skybox.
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
        // thinner default than before — long soft haze, not a wall
        fog.setFogDistance(180f);
        fog.setFogDensity(0.32f);
        fpp.addFilter(fog);
        viewPort.addProcessor(fpp);

        fill.setColor(fillColor);
        root.addLight(fill);
        apply(90f);
    }

    /** @param angleDeg sun angle, 0 dawn, 90 noon, 180 dusk, then night */
    public void apply(float angleDeg) {
        float s = FastMath.sin(angleDeg * FastMath.DEG_TO_RAD);
        var nightC = new ColorRGBA(0.01f, 0.015f, 0.04f, 1f);
        var duskC = new ColorRGBA(0.72f, 0.38f, 0.20f, 1f);
        var dayC = new ColorRGBA(0.58f, 0.70f, 0.86f, 1f);
        var nightF = new ColorRGBA(0.02f, 0.025f, 0.05f, 1f);
        var duskF = new ColorRGBA(0.22f, 0.10f, 0.06f, 1f);
        var dayF = new ColorRGBA(0.30f, 0.28f, 0.26f, 1f);
        float dist;
        float dens;
        if (s < 0f) {
            // u = 1 at dusk edges (just after sunset / before dawn), 0 at midnight
            float u = s + 1f;
            // ease dens down faster than linear so residual haze dies quickly after sunset
            float haze = u * u;
            fogColor.interpolateLocal(nightC, duskC, haze);
            fillColor.interpolateLocal(nightF, duskF, haze);
            // almost no fog at night — stars / skybox readable
            dist = 200f + (140f - 200f) * haze;
            dens = 0.04f + (0.48f - 0.04f) * haze;
        } else {
            fogColor.interpolateLocal(duskC, dayC, s);
            fillColor.interpolateLocal(duskF, dayF, s);
            // thinner, longer spectacular day haze
            dist = 100f + (240f - 100f) * s;
            dens = 0.48f + (0.18f - 0.48f) * s;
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
