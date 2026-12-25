// Rocket Boost — one-shot upward launch + soft hover toggle.
globalThis.RocketBoost = {
    hover: false
};

function hoverLabel() {
    return "Hover: " + (RocketBoost.hover ? "ON" : "OFF");
}

Gui.guiWord("[ LAUNCH! ]", 0.72, 0.48, 0, 0.03, "rocket_launch");
Gui.guiWord(hoverLabel(), 0.72, 0.43, 0, 0.024, "rocket_hover");

Engine.onTick(function (tpf, tag) {
    var p = Player.getPosition();
    Player.setPosition(p[0], p[1] + 12, p[2]); // instant fun launch
}, "rocket_launch");

Engine.onTick(function (tpf, tag) {
    RocketBoost.hover = !RocketBoost.hover;
    Gui.guiWord(hoverLabel(), 0.72, 0.43, 0, 0.024, "rocket_hover");
}, "rocket_hover");

Engine.onTick(function (tpf, tag) {
    if (!RocketBoost.hover) return;
    var p = Player.getPosition();
    // gentle upward nudge each frame (feels floaty)
    Player.setPosition(p[0], p[1] + tpf * 3.5, p[2]);
}, "Update");
