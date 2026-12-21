// rpg.js
// Military-green RPG block: place it → green rocket streams from player → expanding debris + AOE damage + terrain clear
// Player gets 1/4 of broken blocks (excluding the RPG itself and air)

var RPG_NAME = "RPG";
var BLAST_RADIUS = 6;
var DAMAGE = 51;
var DEBRIS_COUNT = 42;
var DEBRIS_LIFE = 2.4;

var ROCKET_SPEED = 50;          // m/s
var ROCKET_FPS = 6;
var ROCKET_STEP_MS = Math.round(1000 / ROCKET_FPS); // ~167 ms
var ROCKET_LENGTH = 1.8;
var ROCKET_THICK = 0.22;

var rpgId = Matrix.addNew(
    RPG_NAME, "Cube", "{}",
    0.33, 0.42, 0.18, 1.0,   // diffuse military green
    0.22, 0.28, 0.14, 1.0,   // specular
    10.0
);

var pending = [];
var debris = [];
var rockets = [];
var animId = null;
var rocketAnimId = null;
var gaveAmmo = false;

function detonate(bx, by, bz) {
    console.log("[RPG DEBUG] ROCKET DETONATING");
    var cx = bx + 0.5, cy = by + 0.5, cz = bz + 0.5;
    var r = Math.ceil(BLAST_RADIUS); 
    
    var loot = {}; // blockId -> count
    for (var dx = -r; dx <= r; dx++) {
        for (var dy = -r; dy <= r; dy++) {
            for (var dz = -r; dz <= r; dz++) {
                if (dx * dx + dy * dy + dz * dz > BLAST_RADIUS * BLAST_RADIUS) continue;
                var wx = bx + dx, wy = by + dy, wz = bz + dz;
                var id = Block.get(wx, wy, wz);
                if (id === 0 || id === rpgId) continue;
                loot[id] = (loot[id] || 0) + 1;
            }
        }
    }

    // give 1/4 of each type
    for (var idStr in loot) {
        var give = Math.floor(loot[idStr] / 4);
        if (give > 0) Inventory.add(+idStr, give);
    }
    
    console.log("[RPG DEBUG] BLOCK REMOVAL START");
    // 1. clear terrain (includes the RPG block itself)
    for (var dx = -r; dx <= r; dx++) {
        for (var dy = -r; dy <= r; dy++) {
            for (var dz = -r; dz <= r; dz++) {
                if (dx * dx + dy * dy + dz * dz <= BLAST_RADIUS * BLAST_RADIUS) {
                    console.log("[RPG DEBUG] BLOCK REMOVAL"+ (bx + dx) + "," + (by + dy) + "," + (bz + dz));
                    Block.forceSet(bx + dx, by + dy, bz + dz, 0);
                }
            }
        }
    }

    // 2. visual debris burst
    for (var i = 0; i < DEBRIS_COUNT; i++) {
        console.log("[RPG DEBUG] DEBRIS SPAWN "+ i);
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
            console.log("[RPG DEBUG] Debris animation tick");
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

    // 3. damage broadcast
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

function orientRocket(handle, dx, dy, dz) {
    var len = Math.sqrt(dx * dx + dy * dy + dz * dz);
    if (len < 1e-6) return;
    var nx = dx / len, ny = dy / len, nz = dz / len;
    var yaw = Math.atan2(nx, nz);
    var pitch = -Math.asin(Math.max(-1, Math.min(1, ny)));
    Scene.setRotation(handle, pitch, yaw, 0);
}

function launchRocket(bx, by, bz) {
    var p = Player.getPosition();
    var tx = bx + 0.5, ty = by + 0.5, tz = bz + 0.5;

    var sx = p[0];
    var sy = p[1] + 1.2;
    var sz = p[2];

    var dx = tx - sx, dy = ty - sy, dz = tz - sz;
    var dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
    if (dist < 0.5) {
        detonate(bx, by, bz);
        return;
    }

    var handle = Scene.createRectangle(
        "rpg_rocket_" + Date.now() + "_" + rockets.length,
        ROCKET_THICK, ROCKET_THICK, ROCKET_LENGTH
    );
    Scene.attachChild(0, handle);
    Scene.setColor(handle, 0.25, 0.85, 0.28, 1.0);
    Scene.setPosition(handle, sx, sy, sz);
    orientRocket(handle, dx, dy, dz);

    rockets.push({
        handle: handle,
        x: sx, y: sy, z: sz,
        tx: tx, ty: ty, tz: tz,
        bx: bx, by: by, bz: bz,
        distLeft: dist
    });

    if (rocketAnimId === null) {
        var dt = ROCKET_STEP_MS / 1000;
        rocketAnimId = Engine.setInterval(function () {
            console.log("[RPG DEBUG] Rocket animation tick");
            for (var i = rockets.length - 1; i >= 0; i--) {
                var r = rockets[i];
                var rdx = r.tx - r.x, rdy = r.ty - r.y, rdz = r.tz - r.z;
                var rem = Math.sqrt(rdx * rdx + rdy * rdy + rdz * rdz);
                var step = ROCKET_SPEED * dt;

                if (rem <= step || rem < 0.35) {
                    Scene.destroy(r.handle);
                    rockets.splice(i, 1);
                    detonate(r.bx, r.by, r.bz);
                    continue;
                }

                var inv = 1 / rem;
                r.x += rdx * inv * step;
                r.y += rdy * inv * step;
                r.z += rdz * inv * step;
                r.distLeft = rem - step;
                Scene.setPosition(r.handle, r.x, r.y, r.z);
                orientRocket(r.handle, rdx, rdy, rdz);
            }

            if (rockets.length === 0) {

                console.log("[RPG DEBUG] Rocket animation closing");
                Engine.clearInterval(rocketAnimId);
                console.log("[RPG DEBUG] Rocket animation closed");
                rocketAnimId = null;
            }
        }, ROCKET_STEP_MS);
    }
}

Matrix.setListener(rpgId, "place", function (x, y, z, blockId) {
    console.log("[RPG DEBUG] PLACE EVENT FIRED!");
    console.log("[RPG DEBUG] ID: " + blockId);
    console.log("[RPG DEBUG] Position: " + x + ", " + y + ", " + z);

    try {
        console.log("[RPG DEBUG] Calling launchRocket");

        launchRocket(x, y, z);

        console.log("[RPG DEBUG] launchRocket returned");
    } catch (e) {
        console.error("[RPG DEBUG] launchRocket ERROR: " + e);
    }
});

console.log("[RPG DEBUG] Listener registered");

Engine.onTick(function (tpf, tag) {
    if (!gaveAmmo) {
        gaveAmmo = true;
        Inventory.add(rpgId, 8);
    }
    while (pending.length) {
        var p = pending.shift();
        launchRocket(p[0], p[1], p[2]);
    }
}, "Update");

Gui.guiWord("[ Get RPG x4 ]", 0.78, 0.22, 0, 0.022, "rpg_ammo");
Engine.onTick(function (tpf, tag) {
    Inventory.add(rpgId, 4);
}, "rpg_ammo");
