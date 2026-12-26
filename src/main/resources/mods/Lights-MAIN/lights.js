// Lights-MAIN — point lights for CubeTiny / CubeTall / CubeFlat mesh blocks.
// mesh: create light only if this cell does not already have one (rebuild-safe).
// cull: destroy light when the block leaves the rendered set.
// MAIN pack so Scene light create/destroy runs on the render thread.

globalThis.BlockLights = {
    byKey: Object.create(null),
    // blockId -> { r, g, b, radius }
    palette: {
        // CubeTiny
        5:  { r: 0.35, g: 0.55, b: 1.00, radius: 6.0 },  // Crystal Ore — electric blue
        20: { r: 1.00, g: 0.95, b: 0.85, radius: 4.5 },  // Plastic Tiny — soft white
        26: { r: 1.00, g: 0.65, b: 0.25, radius: 4.0 },  // Wooden Tiny — warm amber
        27: { r: 0.75, g: 0.85, b: 1.00, radius: 5.0 },  // Metal Tiny — cool steel
        // CubeTall
        16: { r: 0.90, g: 0.55, b: 0.20, radius: 7.0 },  // Wooden Tall — torch-like
        18: { r: 0.70, g: 0.80, b: 1.00, radius: 8.0 },  // Metal Tall — bright cool
        21: { r: 1.00, g: 1.00, b: 0.95, radius: 6.5 },  // Plastic Tall — daylight
        29: { r: 0.45, g: 0.75, b: 1.00, radius: 9.0 },  // Crystal Tall — strong cyan
        // CubeFlat
        15: { r: 1.00, g: 0.75, b: 0.35, radius: 5.5 },  // Wooden Flat — warm floor glow
        17: { r: 0.85, g: 0.90, b: 1.00, radius: 6.0 },  // Metal Flat — pale metal
        22: { r: 1.00, g: 0.90, b: 0.95, radius: 5.0 },  // Plastic Sheet — soft pink-white
        28: { r: 1.00, g: 0.45, b: 0.65, radius: 5.5 }   // Cushion Flat — rose
    }
};

function cellKey(x, y, z) {
    return x + "," + y + "," + z;
}

function lightAt(x, y, z, blockId) {
    var k = cellKey(x, y, z);
    var existing = BlockLights.byKey[k];
    if (existing) {
        // Chunk rebuild fired mesh again — keep the same light, do not recreate.
        // Optionally refresh color if the block id at this cell changed mid-life.
        var cfg = BlockLights.palette[blockId];
        if (cfg && existing.id !== blockId) {
            Scene.setLightColor(existing.handle, cfg.r, cfg.g, cfg.b);
            Scene.setLightRadius(existing.handle, cfg.radius);
            existing.id = blockId;
        }
        return;
    }
    var c = BlockLights.palette[blockId];
    if (!c) return;
    var handle = Scene.createLight("blk_light_" + k, c.r, c.g, c.b, c.radius);
    // Center of the voxel cell in world coords
    Scene.setPosition(handle, x + 0.5, y + 0.5, z + 0.5);
    BlockLights.byKey[k] = { handle: handle, id: blockId };
}

function unlightAt(x, y, z) {
    var k = cellKey(x, y, z);
    var existing = BlockLights.byKey[k];
    if (!existing) return;
    Scene.destroy(existing.handle);
    delete BlockLights.byKey[k];
}

function bindListeners(blockId) {
    Matrix.setListener(blockId, "mesh", function (x, y, z, id) {
        lightAt(x, y, z, id);
    });
    Matrix.setListener(blockId, "cull", function (x, y, z, id) {
        unlightAt(x, y, z);
    });
}

var ids = Object.keys(BlockLights.palette);
for (var i = 0; i < ids.length; i++) {
    bindListeners(Number(ids[i]));
}
