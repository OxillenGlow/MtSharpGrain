// 03_death.js
// Listens for json broadcasts sent by ANY pack via Mod.send().
// Supported messageTypes:
//   "die"                → instant death + reason
//   "looseHeartPoints"   → legacy percentage damage
//   "loose life points"  → percentage damage (preferred)
//   "ranged attack"      → AOE damage if player is inside radius

var firstframe2 = true;
var DEATH_GUI_TAG = "deadlyInv_deathMsg";
var HEALTH_GUI_TAG = "deadlyInv_healthHud";
var DEATH_LIFT_HEIGHT = 8;
var DEATH_RESPAWN_DELAY = 10.0;
var RESPAWN_CENTER_X = 10000;
var RESPAWN_CENTER_Z = 0;
var RESPAWN_RADIUS = 60;
var RESPAWN_START_Y = 40;
var RESPAWN_MIN_Y = -100;

var deathActive = false;
var deathTimer = 0.0;
var deathMsgHandle = -1;
var healthHudHandle = -1;
var lastReason = "unknown";
var heartPoints = 100;

// HUD refresh
var hudAccum = 0;
var HUD_INTERVAL = 2.0; // seconds

function healthBarChar(pct) {
    // map 0–100 → ▁▂▃▄▅▆▇█
    var blocks = "▁▂▃▄▅▆▇█";
    var idx = Math.min(7, Math.max(0, Math.floor(pct / 12.5)));
    return blocks.charAt(idx);
}

function updateHealthHud() {
    var guiState = Gui.getGuiState();
    if (guiState !== "play") {
        if (healthHudHandle >= 0) {
            Gui.removeWord(healthHudHandle);
            healthHudHandle = -1;
        }
        return;
    }

    var pct = Math.max(0, Math.min(100, Math.round(heartPoints)));
    var bar = healthBarChar(pct);
    var text = "HEALTH: [" + bar + "] [" + pct + "%]";

    // left side, small
    healthHudHandle = Gui.guiWord(text, 0.02, 0.88, 0, 0.013, HEALTH_GUI_TAG);

    // mild color feedback
    if (pct > 60) {
        Gui.setColor(healthHudHandle, 0.3, 0.95, 0.4, 1);
    } else if (pct > 30) {
        Gui.setColor(healthHudHandle, 0.95, 0.85, 0.2, 1);
    } else {
        Gui.setColor(healthHudHandle, 0.95, 0.25, 0.2, 1);
    }
}

function applyDamage(amount, reason) {
    heartPoints -= (amount || 0);
    lastReason = reason || "unknown";
    if (heartPoints <= 0) {
        heartPoints = 0;
        triggerDeath(lastReason.split("_").join(" "));
    }
    // force a HUD refresh on damage
    updateHealthHud();
}

function onReceive(data, fromModName) {
    var msg;
    try {
        msg = JSON.parse(data);
    } catch (e) {
        return;
    }
    if (!msg || !msg.messageType) return;

    var type = msg.messageType;

    if (type === "die") {
        var reason = (msg.reason || "unknown").split("_").join(" ");
        triggerDeath(reason);
        return;
    }

    if (type === "looseHeartPoints" || type === "loose life points") {
        // both "percentage" (legacy) and "damage" are accepted
        var dmg = msg.damage != null ? msg.damage : (msg.percentage || 10);
        applyDamage(dmg, msg.reason || "unknown");
        return;
    }

    if (type === "ranged attack") {
        var px = Player.getPosition();
        var dx = (msg.x || 0) - px[0];
        var dy = (msg.y || 0) - px[1];
        var dz = (msg.z || 0) - px[2];
        var dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        var radius = msg.radius != null ? msg.radius : 5;

        if (dist <= radius) {
            applyDamage(msg.damage || 20, msg.reason || "explosion");
        }
        return;
    }
}

function triggerDeath(reason) {
    var p = Player.getPosition();
    Player.setPosition(p[0], p[1] + DEATH_LIFT_HEIGHT, p[2]);

    deathActive = true;
    deathTimer = DEATH_RESPAWN_DELAY;
    heartPoints = 0;

    if (deathMsgHandle >= 0) Gui.removeWord(deathMsgHandle);
    deathMsgHandle = Gui.guiWord("You Died because: " + reason, 0.5, 0.6, 0, 0.06, DEATH_GUI_TAG);

    // hide health while dead screen is up
    if (healthHudHandle >= 0) {
        Gui.removeWord(healthHudHandle);
        healthHudHandle = -1;
    }
}

function findGroundY(x, z) {
    var y = RESPAWN_START_Y;
    while (y > RESPAWN_MIN_Y) {
        var below = Scene.getBlockId(x, y - 2, z);
        if (below !== 0) return y;
        y -= 1;
    }
    return RESPAWN_MIN_Y;
}

function respawnPlayer() {
    var angle = Math.random() * Math.PI * 2;
    var radius = Math.random() * RESPAWN_RADIUS;
    var x = Math.round(RESPAWN_CENTER_X + Math.cos(angle) * radius);
    var z = Math.round(RESPAWN_CENTER_Z + Math.sin(angle) * radius);
    var y = findGroundY(x, z);

    Player.setPosition(x, y, z);
    heartPoints = 100;          // full heal on respawn
    lastReason = "unknown";
    updateHealthHud();
}

function loadHeartPoints() {
    // placeholder – can later use Data.get / Data.save
}

Engine.onTick(function (tpf, tag) {
    if (firstframe2) {
        firstframe2 = false;
        loadHeartPoints();
        updateHealthHud();
    }

    // death countdown
    if (deathActive) {
        deathTimer -= tpf;
        if (deathTimer <= 0) {
            deathActive = false;
            if (deathMsgHandle >= 0) {
                Gui.removeWord(deathMsgHandle);
                deathMsgHandle = -1;
            }
            respawnPlayer();
        }
        return;
    }

    // HUD refresh every 2 s
    hudAccum += tpf;
    if (hudAccum >= HUD_INTERVAL) {
        hudAccum = 0;
        updateHealthHud();
    }
}, "Update");
