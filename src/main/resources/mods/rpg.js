// rpg.js
// Military-green RPG block: place it → expanding debris + AOE damage + terrain clear

var RPG_NAME = "RPG";
var BLAST_RADIUS = 6;
var DAMAGE = 51;
var DEBRIS_COUNT = 42;
var DEBRIS_LIFE = 2.4;

var rpgId = Matrix.addNew(
    RPG_NAME, "Cube", "{}",
    0.33, 0.42, 0.18, 1.0,   // diffuse military green
    0.22, 0.28, 0.14, 1.0,   // specular
    10.0
);

var pending = [];           // [x,y,z] queued from onBlockChange
var debris = [];
var animId = null;
var gaveAmmo = false;

function detonate(bx, by, bz) {
    var cx = bx + 0.5, cy = by + 0.5, cz = bz + 0.5;
    var r = Math.ceil(BLAST_RADIUS);

    // 1. clear terrain (includes the RPG block itself)
    for (var dx = -r; dx <= r; dx++) {
        for (var dy = -r; dy <= r; dy++) {
            for (var dz = -r; dz <= r; dz++) {
                if (dx * dx + dy * dy + dz * dz <= BLAST_RADIUS * BLAST_RADIUS) {
                    Block.forceSet(bx + dx, by + dy, bz + dz, 0);
                }
            }
        }
    }

    // 2. visual debris burst
    for (var i = 0; i < DEBRIS_COUNT; i++) {
        var size = 0.18 + Math.random() * 0.28;
        var h = Scene.createCube("rpg_d_" + Date.now() + "_" + i, size);
        Scene.attachChild(0, h);
        Scene.setPosition(h, cx, cy, cz);
        var g = 0.18 + Math.random() * 0.35;
        Scene.setColor(h, g * 0.65, g, g * 0.35, 1);

        var ang = Math.random() * Math.PI * 2;
        var elev = (Math.random() - 0.25) * 1.1;
        var spd = 5 + Math.random() * 9;
        debris.push({
            handle: h,
            x: cx, y: cy, z: cz,
            vx: Math.cos(ang) * Math.cos(elev) * spd,
            vy: Math.sin(elev) * spd + 3,
            vz: Math.sin(ang) * Math.cos(elev) * spd,
            life: DEBRIS_LIFE * (0.7 + Math.random() * 0.5)
        });
    }

    if (animId === null) {
        var step = 1 / 50;
        animId = Engine.setInterval(function () {
            for (var i = debris.length - 1; i >= 0; i--) {
                var d = debris[i];
                d.vy -= 14 * step;
                d.x += d.vx * step;
                d.y += d.vy * step;
                d.z += d.vz * step;
                d.life -= step;
                if (d.life <= 0) {
                    Scene.destroy(d.handle);
                    debris.splice(i, 1);
                    continue;
                }
                Scene.setPosition(d.handle, d.x, d.y, d.z);
            }
            if (debris.length === 0) {
                Engine.clearInterval(animId);
                animId = null;
            }
        }, 20);
    }

    // 3. damage broadcast (death.js + NPCs listen for this exact shape)
    Mod.send(JSON.stringify({
        messageType: "ranged attack",
        x: cx,
        y: cy,
        z: cz,
        damage: DAMAGE,
        radius: BLAST_RADIUS,
        reason: "RPG"
    }));
}

// Queue on place; process next frame so the place commits first
Engine.onBlockChange(function (x, y, z, blockId) {
    if (blockId === rpgId) {
        pending.push([x, y, z]);
    }
    return true;
});

Engine.onTick(function (tpf, tag) {
    if (!gaveAmmo) {
        gaveAmmo = true;
        Inventory.add(rpgId, 8);
    }
    while (pending.length) {
        var p = pending.shift();
        detonate(p[0], p[1], p[2]);
    }
}, "Update");

// optional: grab more ammo
Gui.guiWord("[ Get RPG x4 ]", 0.78, 0.22, 0, 0.022, "rpg_ammo");
Engine.onTick(function (tpf, tag) {
    Inventory.add(rpgId, 4);
}, "rpg_ammo");
