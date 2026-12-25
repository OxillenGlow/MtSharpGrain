// Star Hunt — spawn collectible stars; left-click to claim; score HUD.
globalThis.StarHunt = {
    stars: [],
    score: 0,
    spawnTimer: 0,
    maxStars: 8
};

Gui.guiWord("Stars: 0", 0.5, 0.94, 0, 0.022, "star_score");
Gui.guiWord("[ Clear Stars ]", 0.72, 0.38, 0, 0.022, "star_clear");

function spawnStar() {
    if (StarHunt.stars.length >= StarHunt.maxStars) return;
    var p = Player.getPosition();
    var ox = (Math.random() - 0.5) * 14;
    var oy = 2 + Math.random() * 4;
    var oz = (Math.random() - 0.5) * 14;
    var name = "star_" + Date.now() + "_" + Math.floor(Math.random() * 9999);
    var h = Scene.createCube(name, 0.4);
    Scene.attachChild(0, h);
    Scene.setColor(h, 1.0, 0.95, 0.3, 1.0);
    Scene.setPosition(h, p[0] + ox, p[1] + oy, p[2] + oz);
    StarHunt.stars.push({
        handle: h,
        name: name,
        life: 28,
        phase: Math.random() * 6.28,
        x: p[0] + ox,
        y: p[1] + oy,
        z: p[2] + oz
    });
}

Engine.onTick(function (tpf, tag) {
    for (var i = 0; i < StarHunt.stars.length; i++) {
        Scene.destroy(StarHunt.stars[i].handle);
    }
    StarHunt.stars = [];
}, "star_clear");

Engine.onSpatialLeftClick(function (name) {
    for (var i = StarHunt.stars.length - 1; i >= 0; i--) {
        if (StarHunt.stars[i].name === name) {
            Scene.destroy(StarHunt.stars[i].handle);
            StarHunt.stars.splice(i, 1);
            StarHunt.score += 1;
            Gui.guiWord("Stars: " + StarHunt.score, 0.5, 0.94, 0, 0.022, "star_score");
            break;
        }
    }
});

Engine.onTick(function (tpf, tag) {
    StarHunt.spawnTimer -= tpf;
    if (StarHunt.spawnTimer <= 0) {
        spawnStar();
        StarHunt.spawnTimer = 3.5 + Math.random() * 2.5;
    }
    for (var i = StarHunt.stars.length - 1; i >= 0; i--) {
        var s = StarHunt.stars[i];
        s.life -= tpf;
        s.phase += tpf * 2;
        Scene.setPosition(s.handle, s.x, s.y + Math.sin(s.phase) * 0.3, s.z);
        Scene.setRotation(s.handle, 0, s.phase, 0.4);
        if (s.life <= 0) {
            Scene.destroy(s.handle);
            StarHunt.stars.splice(i, 1);
        }
    }
}, "Update");
