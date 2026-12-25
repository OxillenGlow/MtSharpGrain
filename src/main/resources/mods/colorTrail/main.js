// Color Trail — toggleable rainbow particle trail behind the player.
globalThis.ColorTrail = {
    enabled: false,
    particles: [],
    emitAccum: 0,
    maxP: 40
};

function trailLabel() {
    return "Color Trail: " + (ColorTrail.enabled ? "ON" : "OFF");
}

Gui.guiWord(trailLabel(), 0.72, 0.32, 0, 0.024, "trail_toggle");

Engine.onTick(function (tpf, tag) {
    ColorTrail.enabled = !ColorTrail.enabled;
    Gui.guiWord(trailLabel(), 0.72, 0.32, 0, 0.024, "trail_toggle");
    if (!ColorTrail.enabled) {
        for (var i = 0; i < ColorTrail.particles.length; i++) {
            Scene.destroy(ColorTrail.particles[i].handle);
        }
        ColorTrail.particles = [];
    }
}, "trail_toggle");

Engine.onTick(function (tpf, tag) {
    if (!ColorTrail.enabled) return;
    ColorTrail.emitAccum += tpf;
    if (ColorTrail.emitAccum > 0.07) {
        ColorTrail.emitAccum = 0;
        var p = Player.getPosition();
        var h = Scene.createCube("trail_" + Date.now(), 0.22);
        Scene.attachChild(0, h);
        var hue = (Date.now() % 3000) / 3000;
        // cheap rainbow-ish
        Scene.setColor(
            h,
            0.5 + 0.5 * Math.sin(hue * 6.28),
            0.5 + 0.5 * Math.sin(hue * 6.28 + 2),
            0.5 + 0.5 * Math.sin(hue * 6.28 + 4),
            1
        );
        Scene.setPosition(h, p[0], p[1] + 0.3, p[2]);
        ColorTrail.particles.push({
            handle: h,
            life: 1.4,
            x: p[0],
            y: p[1] + 0.3,
            z: p[2],
            vy: 0.4 + Math.random() * 0.6
        });
        while (ColorTrail.particles.length > ColorTrail.maxP) {
            var old = ColorTrail.particles.shift();
            Scene.destroy(old.handle);
        }
    }
    for (var i = ColorTrail.particles.length - 1; i >= 0; i--) {
        var c = ColorTrail.particles[i];
        c.life -= tpf;
        c.y += c.vy * tpf;
        Scene.setPosition(c.handle, c.x, c.y, c.z);
        if (c.life <= 0) {
            Scene.destroy(c.handle);
            ColorTrail.particles.splice(i, 1);
        }
    }
}, "Update");
