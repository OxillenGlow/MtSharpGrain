// Creative Inventory — quick access to every built-in block (IDs 2–29).
// Click a block to add the selected stack size to the player's inventory.
// The game's inventory currently supports up to 20 distinct block types.
globalThis.CreativeInventory = {
    open: true,
    amount: 64,
    status: "Click a block to add it",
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
        for (var i = 0; i < ci.blocks.length; i++) {
            Gui.guiWord("", 0.84, 0.80 - Math.floor(i / 4) * 0.068, 0, 0.013, "ci_block_" + ci.blocks[i][0]);
        }
        Gui.guiWord("", 0.84, 0.29, 0, 0.013, "ci_status");
        return;
    }

    Gui.guiWord("ADD BLOCKS 2–29", 0.84, 0.90, 0, 0.016, "ci_title");
    Gui.guiWord("Amount:", 0.70, 0.865, 0, 0.013, "ci_amount_label");
    [1, 16, 64].forEach(function(n) {
        Gui.guiWord((ci.amount === n ? "[ " : "") + n + (ci.amount === n ? " ]" : ""),
            0.80 + (n === 1 ? 0 : n === 16 ? 0.07 : 0.15), 0.865, 0, 0.014, "ci_qty_" + n);
    });

    for (var i = 0; i < ci.blocks.length; i++) {
        var item = ci.blocks[i];
        var col = i % 4;
        var row = Math.floor(i / 4);
        var x = 0.665 + col * 0.087;
        var y = 0.815 - row * 0.068;
        var held = Inventory.get(item[0]);
        Gui.guiWord("[" + item[0] + "] " + item[2] + " (" + held + ")",
            x, y, 0, 0.0125, "ci_block_" + item[0]);
    }
    Gui.guiWord(ci.status, 0.84, 0.29, 0, 0.012, "ci_status");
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
        var ok = Inventory.add(item[0], CreativeInventory.amount);
        CreativeInventory.status = ok
            ? "Added " + CreativeInventory.amount + " x " + item[1]
            : "Inventory full (20 types) or invalid amount";
        creativeInventoryDraw();
    }, "ci_block_" + item[0]);
});
