// Pet Cube — spawn a friendly cube that follows the player and bobs.
globalThis.PetCube = {
    handle: 0,
    bob: 0
};

Gui.guiWord("[ Spawn / Reset Pet ]", 0.72, 0.55, 0, 0.026, "pet_spawn");

Engine.onTick(function (tpf, tag) {
    if (PetCube.handle) {
        Scene.destroy(PetCube.handle);
        PetCube.handle = 0;
    }
    var p = Player.getPosition();
    var h = Scene.createCube("pet_cube", 0.55);
    Scene.attachChild(0, h);
    Scene.setColor(h, 1.0, 0.55, 0.2, 1.0);
    Scene.setPosition(h, p[0] - 2, p[1] + 1.2, p[2]);
    PetCube.handle = h;
    PetCube.bob = 0;
}, "pet_spawn");

Engine.onTick(function (tpf, tag) {
    if (!PetCube.handle) return;
    var p = Player.getPosition();
    PetCube.bob += tpf * 2.2;
    var targetX = p[0] - 1.8;
    var targetY = p[1] + 1.1 + Math.sin(PetCube.bob) * 0.35;
    var targetZ = p[2] - 0.4;
    var cur = Scene.getPosition(PetCube.handle);
    // simple lerp toward player
    var nx = cur[0] + (targetX - cur[0]) * Math.min(1, tpf * 4);
    var ny = cur[1] + (targetY - cur[1]) * Math.min(1, tpf * 4);
    var nz = cur[2] + (targetZ - cur[2]) * Math.min(1, tpf * 4);
    Scene.setPosition(PetCube.handle, nx, ny, nz);
    Scene.setRotation(PetCube.handle, 0, PetCube.bob * 0.6, 0);
}, "Update");
