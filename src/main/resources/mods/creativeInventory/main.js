// Creative Inventory — quick access to built-in blocks (IDs 2–29) and any block ID.
// Click a block to add the selected stack size to the player's inventory.
globalThis.CreativeInventory = {
    open: true,
    amount: 64,
    selectedId: 30,
    status: "Click a block or choose a block ID",
    blocks: [
        [2, "Stone", "Stone"],
        [3, "Dirt", "Dirt"],
        [4, "Grass", "Grass"],
        [5, "Crystal Ore", "Crystal"],
        [6, "Ice Sludge", "Ice"],
        [7, "Silicon", "Silicon"],
        [8, "Sulfur", "Sulfur"],
        [9, "Metal Block", "Metal"],
        [10, "Glass", "Glass"],
        [11, "Plant", "Plant"],
        [12, "Alien Plant", "Alien"],
        [13, "Wood Stool", "W.Stool"],
        [14, "Metal Stool", "M.Stool"],
        [15, "Wood Flat", "W.Flat"],
        [16, "Wood Tall", "W.Tall"],
        [17, "Metal Flat", "M.Flat"],
        [18, "Metal Tall", "M.Tall"],
        [19, "Plastic Cube", "P.Cube"],
        [20, "Plastic Tiny", "P.Tiny"],
        [21, "Plastic Tall", "P.Tall"],
        [22, "Plastic Sheet", "P.Sheet"],
        [23, "Plastic Stool", "P.Stool"],
        [24, "Plastic Plant", "P.Plant"],
        [25, "Plastic Py", "P.Py"],
        [26, "Wood Tiny", "W.Tiny"],
        [27, "Metal Tiny", "M.Tiny"],
        [28, "Cushion Flat", "Cushion"],
        [29, "Crystal Tall", "Crystal T."]
    ]
};

function creativeInventoryBlockName(id) {
    if (id < 0) {
        try {
            var info = Matrix.getBlockNameMod(id);
            if (info && info.length > 0 && info[0]) {
                return info[0] + (info[1] ? " [" + info[1] + "]" : "");
            }
        } catch (e) {
            // Registry may not be ready; use the numeric fallback below.
        }
    }
    return "Block " + id;
}

function creativeInventoryDraw() {
    var ci = CreativeInventory;
    Gui.guiWord(ci.open ? "[ Creative Inventory: CLOSE ]" : "[ Creative Inventory: OPEN ]",
        0.84, 0.94, 0, 0.018, "ci_toggle");
    if (!ci.open) {
        Gui.guiWord("", 0.84, 0.90, 0, 0.014, "ci_title");
        Gui.guiWord("", 0.84, 0.87, 0, 0.014, "ci_qty_1");
        Gui.guiWord("", 0.84, 0.87, 0, 0.014, "ci_qty_16");
        Gui.guiWord("", 0.84, 0.87, 0, 0.014, "ci_qty_64");
        Gui.guiWord("", 0.70, 0.865, 0, 0.013, "ci_amount_label");
        Gui.guiWord("", 0.84, 0.36, 0, 0.014, "ci_id_label");
        Gui.guiWord("", 0.84, 0.32, 0, 0.014, "ci_id_minus");
        Gui.guiWord("", 0.84, 0.32, 0, 0.014, "ci_id_plus");
        Gui.guiWord("", 0.84, 0.28, 0, 0.014, "ci_id_add");
        for (var i = 0; i < ci.blocks.length; i++) {
            Gui.guiWord("", 0.84, 0.80 - Math.floor(i / 4) * 0.068, 0, 0.013, "ci_block_" + ci.blocks[i][0]);
        }
        Gui.guiWord("", 0.84, 0.24, 0, 0.013, "ci_status");
        return;
    }

    Gui.guiWord("ADD BLOCKS 2–29", 0.80, 0.90, 0, 0.016, "ci_title");
    Gui.guiWord("Amount:", 0.70, 0.865, 0, 0.013, "ci_amount_label");
    [1, 16, 64].forEach(function(n) {
        Gui.guiWord((ci.amount === n ? "[ " : "") + n + (ci.amount === n ? " ]" : ""),
            0.80 + (n === 1 ? 0 : n === 16 ? 0.07 : 0.15), 0.865, 0, 0.014, "ci_qty_" + n);
    });

    for (var i = 0; i < ci.blocks.length; i++) {
        var item = ci.blocks[i];
        var col = i % 4;
        var row = Math.floor(i / 4);
        var x = 0.63 + col * 0.09;
        var y = 0.815 - row * 0.068;
        var held = Inventory.get(item[0]);
        Gui.guiWord("[" + item[0] + "] " + item[2] + " (" + held + ")",
            x, y, 0, 0.0125, "ci_block_" + item[0]);
    }

    Gui.guiWord("Any block ID: " + ci.selectedId + " — " + creativeInventoryBlockName(ci.selectedId),
        0.80, 0.345, 0, 0.0125, "ci_id_label");
    Gui.guiWord("[ - ]", 0.72, 0.305, 0, 0.015, "ci_id_minus");
    Gui.guiWord("[ + ]", 0.80, 0.305, 0, 0.015, "ci_id_plus");
    Gui.guiWord("[ ADD SELECTED ID ]", 0.91, 0.305, 0, 0.015, "ci_id_add");
    Gui.guiWord(ci.status, 0.80, 0.24, 0, 0.012, "ci_status");
}

function creativeInventoryAdd(id, name) {
    var ok = Inventory.add(id, CreativeInventory.amount);
    CreativeInventory.status = ok
        ? "Added " + CreativeInventory.amount + " x " + name + " (" + id + ")"
        : "Could not add block " + id + " (inventory full or invalid amount)";
    creativeInventoryDraw();
}

Gui.guiWord("[ Creative Inventory: CLOSE ]", 0.84, 0.94, 0, 0.018, "ci_toggle");
creativeInventoryDraw();

Engine.onTick(function() {
    CreativeInventory.open = !CreativeInventory.open;
    creativeInventoryDraw();
}, "ci_toggle");

[1, 16, 64].forEach(function(amount) {
    Engine.onTick(function() {
        CreativeInventory.amount = amount;
        CreativeInventory.status = "Stack size: " + amount;
        creativeInventoryDraw();
    }, "ci_qty_" + amount);
});

CreativeInventory.blocks.forEach(function(item) {
    Engine.onTick(function() {
        creativeInventoryAdd(item[0], item[1]);
    }, "ci_block_" + item[0]);
});

Engine.onTick(function() {
    if (CreativeInventory.selectedId > -2147483648) CreativeInventory.selectedId--;
    CreativeInventory.status = "Selected block ID " + CreativeInventory.selectedId;
    creativeInventoryDraw();
}, "ci_id_minus");

Engine.onTick(function() {
    if (CreativeInventory.selectedId < 2147483647) CreativeInventory.selectedId++;
    CreativeInventory.status = "Selected block ID " + CreativeInventory.selectedId;
    creativeInventoryDraw();
}, "ci_id_plus");

Engine.onTick(function() {
    var id = CreativeInventory.selectedId;
    creativeInventoryAdd(id, creativeInventoryBlockName(id));
}, "ci_id_add");
