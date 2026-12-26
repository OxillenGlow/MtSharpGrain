// Lights-MAIN — placeable light blocks (CubeTiny / CubeTall / CubeFlat).
// Each placed block gets SIX point lights, one slightly outside each face,
// so the solid mesh is lit from outside (blocks are not self-illuminating).
// mesh: keep existing lights only if this cell is still the same blockId (rebuild-safe).
//       if the type changed without a prior cull, destroy and recreate.
// cull: destroy all face lights for the cell.

globalThis.LightBlocks = {
    byKey: Object.create(null),
    // six outward face offsets from cell center
    faces: [
        [ 1,  0,  0],
        [-1,  0,  0],
        [ 0,  1,  0],
        [ 0, -1,  0],
        [ 0,  0,  1],
        [ 0,  0, -1]
    ],
    defs: [
        {
            name: "CubeTiny",
            builder: "CubeTiny",
            // warm lamp
            dr: 1.0, dg: 0.85, db: 0.45, da: 1.0,
            sr: 1.0, sg: 0.95, sb: 0.7, sa: 1.0,
            shininess: 64,
            lightR: 1.0, lightG: 0.82, lightB: 0.4,
            radius: 5.5,
            faceDist: 0.28
        },
        {
            name: "CubeTall",
            builder: "CubeTall",
            // cool cyan lantern
            dr: 0.45, dg: 0.85, db: 1.0, da: 1.0,
            sr: 0.7, sg: 0.95, sb: 1.0, sa: 1.0,
            shininess: 80,
            lightR: 0.45, lightG: 0.85, lightB: 1.0,
            radius: 8.0,
            faceDist: 0.52
        },
        {
            name: "CubeFlat",
            builder: "CubeFlat",
            // soft magenta panel
            dr: 1.0, dg: 0.45, db: 0.75, da: 1.0,
            sr: 1.0, sg: 0.7, sb: 0.9, sa: 1.0,
            shininess: 48,
            lightR: 1.0, lightG: 0.4, lightB: 0.7,
            radius: 6.0,
            faceDist: 0.36
        }
    ]
};

function cellKey(x, y, z) {
    return x + "," + y + "," + z;
}

function destroyHandles(handles) {
    if (!handles) return;
    for (var i = 0; i < handles.length; i++) {
        Scene.destroy(handles[i]);
    }
}

function spawnFaceLights(x, y, z, def, blockId) {
    var k = cellKey(x, y, z);
    var existing = LightBlocks.byKey[k];
    if (existing) {
        // Same type still here (typical chunk rebuild) — keep lights, no flicker.
        if (existing.blockId === blockId) return;
        // Type changed without a prior cull — drop stale face lights first.
        destroyHandles(existing.handles);
        delete LightBlocks.byKey[k];
    }
    var cx = x + 0.5;
    var cy = y + 0.5;
    var cz = z + 0.5;
    var handles = [];
    for (var i = 0; i < LightBlocks.faces.length; i++) {
        var f = LightBlocks.faces[i];
        var d = def.faceDist;
        var handle = Scene.createLight(
            "face_light_" + k + "_" + i,
            def.lightR, def.lightG, def.lightB,
            def.radius
        );
        Scene.setPosition(handle, cx + f[0] * d, cy + f[1] * d, cz + f[2] * d);
        handles.push(handle);
    }
    LightBlocks.byKey[k] = { handles: handles, blockId: blockId };
}

function clearFaceLights(x, y, z) {
    var k = cellKey(x, y, z);
    var existing = LightBlocks.byKey[k];
    if (!existing) return;
    destroyHandles(existing.handles);
    delete LightBlocks.byKey[k];
}

function registerLightBlock(def) {
    var id = Matrix.addNew(
        def.name, def.builder, "{}",
        def.dr, def.dg, def.db, def.da,
        def.sr, def.sg, def.sb, def.sa,
        def.shininess
    );
    Matrix.setListener(id, "mesh", function (x, y, z, blockId) {
        spawnFaceLights(x, y, z, def, blockId);
    });
    Matrix.setListener(id, "cull", function (x, y, z, blockId) {
        clearFaceLights(x, y, z);
    });
    return id;
}

LightBlocks.ids = {};
for (var i = 0; i < LightBlocks.defs.length; i++) {
    var def = LightBlocks.defs[i];
    LightBlocks.ids[def.name] = registerLightBlock(def);
}
