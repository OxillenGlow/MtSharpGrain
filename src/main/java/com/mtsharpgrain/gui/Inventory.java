package com.mtsharpgrain.gui;

import com.mtsharpgrain.gui.SquareIGui;
import com.jme.igui.IGuiMouseEvent;
import com.jme3.math.ColorRGBA;
import com.mtsharpgrain.node.BlockRegistry;
import com.mtsharpgrain.node.DynamicBlockRegistry;
import org.graalvm.polyglot.HostAccess;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Java-side player inventory. Tracks how many of each block type the player
 * is carrying (max {@link #MAX_TYPES} distinct types - space is limited by
 * TYPE count, not total amount held).
 *
 * Gates {@link com.mtsharpgrain.WorldAccess#setBlockAt} (NOT forceSetBlockAt -
 * that's intentionally left alone, same convention as the JS BlockChangeRegistry):
 *   - breaking a block (something solid -> air/reserved) picks it up, but only
 *     if we already carry that type or there's room for a new one.
 *   - placing a block (air/reserved -> something solid) spends one, but only
 *     if we have at least one.
 *
 * Same in-memory-buffer-then-flush-on-close pattern as DataApi: mutations
 * only touch the in-memory map, onClose() is the only thing that writes to
 * disk (worlds/<world>/inventory.xml).
 *
 * Counts use ConcurrentHashMap + AtomicInteger so background mod threads can
 * call get/add/remove without app.enqueue. GUI draw still runs on the render
 * thread and snapshots entries before iterating.
 */
public class Inventory {

    public static final int MAX_TYPES = 20;

    
    private static final String[] NAMES = com.mtsharpgrain.node.BlockRegistry.NAMES;

    // Icon paths for each block id (0..10). These point into the assets root/cc0 folder.
    // Filenames provided by the user; prefixed with /cc0/ to reference the cc0 asset pack.
    private static final String[] ICONS = {
        "/cc0/clouds.png",                // 0 Air
        "/cc0/clouds.png",                // 1 Reserved
        "/cc0/dirtCaveRockLarge.png",     // 2 Stone
        "/cc0/dirt.png",                  // 3 Dirt
        "/cc0/weat_stage1.png",           // 4 Grass
        "/cc0/ore_diamond.png",           // 5 Crystal Ore
        "/cc0/dirtCaveBottom.png",        // 6 Ice Sludge
        "/cc0/platformPack_tile054.png",  // 7 Silicon
        "/cc0/ore_sulpher.png",           // 8 Sulfur
        "/cc0/metalBlock.png",            // 9 Metal Block
        "/cc0/glass.png"                  // 10 Glass
    };

    private final ConcurrentHashMap<Integer, AtomicInteger> counts = new ConcurrentHashMap<>();
    private final Path saveFile;

    public Inventory(String worldFolder) {
        this.saveFile = Paths.get(worldFolder, "inventory.xml");
        load();
    }

    private void load() {
        if (!Files.exists(saveFile)) return;
        Properties props = new Properties();
        try (InputStream is = Files.newInputStream(saveFile)) {
            props.loadFromXML(is);
        } catch (IOException e) {
            System.err.println("[Inventory] failed to load " + saveFile + ": " + e.getMessage());
            return;
        }
        for (String key : props.stringPropertyNames()) {
            try {
                int id = Integer.parseInt(key);
                int amount = Integer.parseInt(props.getProperty(key));
                if (amount > 0) counts.put(id, new AtomicInteger(amount));
            } catch (NumberFormatException ignore) {
                // corrupted/foreign key - skip it rather than crash the whole load
            }
        }
    }

    /** Flushes the in-memory buffer to disk. Java-only - call once at app shutdown. */
    public void onClose() {
        Properties props = new Properties();
        for (var e : counts.entrySet()) {
            int amount = e.getValue().get();
            if (amount > 0) {
                props.setProperty(String.valueOf(e.getKey()), String.valueOf(amount));
            }
        }
        Path temp = saveFile.resolveSibling(saveFile.getFileName() + ".tmp");
        try {
            Files.createDirectories(saveFile.getParent());
            try (OutputStream os = Files.newOutputStream(temp)) {
                props.storeToXML(os, "MtSharpGrain player inventory");
            }
            Files.move(temp, saveFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("[Inventory] failed to save " + saveFile + ": " + e.getMessage());
        }
    }

    // ── Block-change interception (called from WorldAccess.setBlockAt) ─────

    /**
     * @param existingBlockId what's currently at the target cell
     * @param newBlockId      what the caller is trying to set it to
     * @return false to reject the whole change (WorldAccess.setBlockAt should
     *         no-op if this returns false)
     */
    public boolean handleBlockChange(int existingBlockId, int newBlockId) {
        boolean isBreak = existingBlockId != 0 && existingBlockId != 1
                && (newBlockId == 0 || newBlockId == 1);
        boolean isPlace = (existingBlockId == 0 || existingBlockId == 1)
                && newBlockId != 0 && newBlockId != 1;

        if (isBreak) return pickup(existingBlockId);
        if (isPlace) return spend(newBlockId);
        return false; // not a pickup/spend transaction (e.g. overwriting one solid block with another) - illegal, illogical, dont let it through
    }

    private boolean pickup(int blockId) {
        return addItem(blockId, 1);
    }

    private boolean spend(int blockId) {
        return removeItem(blockId, 1);
    }

    // ── JS-facing API (bound as the "Inventory" global, same wiring as Block.*) ──

    @HostAccess.Export
    public boolean addItem(int blockId, int amount) {
        if (amount <= 0) return false;
        if (!counts.containsKey(blockId) && counts.size() >= MAX_TYPES) {
            return false;
        }
        counts.compute(blockId, (id, cur) -> {
            if (cur == null) {
                // re-check capacity inside compute (best-effort under races)
                if (counts.size() >= MAX_TYPES && !counts.containsKey(id)) {
                    return null;
                }
                return new AtomicInteger(amount);
            }
            cur.addAndGet(amount);
            return cur;
        });
        return counts.containsKey(blockId);
    }

    @HostAccess.Export
    public boolean removeItem(int blockId, int amount) {
        if (amount <= 0) return false;
        var a = counts.get(blockId);
        if (a == null) return false;
        while (true) {
            int have = a.get();
            if (have < amount) return false;
            if (have == amount) {
                if (counts.remove(blockId, a)) return true;
                a = counts.get(blockId);
                if (a == null) return false;
                continue;
            }
            if (a.compareAndSet(have, have - amount)) return true;
        }
    }

    @HostAccess.Export
    public int getAmount(int blockId) {
        var a = counts.get(blockId);
        return a == null ? 0 : a.get();
    }

    // ── Selection ────────────────────────────────────────────────────────

    public void select(int blockId) {
        Master.blockType = blockId;
    }

    /** -1 if nothing is selected. */
    public int getSelectedItem() {
        return Master.blockType;
    }

    // ── GUI ────────────────────────────────────────────────────────────

    private List<Map.Entry<Integer, Integer>> sortedEntries() {
        List<Map.Entry<Integer, Integer>> list = new ArrayList<>();
        for (var e : counts.entrySet()) {
            list.add(Map.entry(e.getKey(), e.getValue().get()));
        }
        list.sort((a, b) -> b.getValue() - a.getValue()); // most-held first
        return list;
    }

    private static String blockName(int id) {
        if (id >= 0 && id < NAMES.length) return NAMES[id];
        DynamicBlockRegistry registry = DynamicBlockRegistry.getInstance();
        if (registry != null) {
            return registry.getById(id)
                    .map(DynamicBlockRegistry.Registration::name)
                    .filter(name -> name != null && !name.isBlank())
                    .orElse("Block " + id);
        }
        return "Block " + id;
    }

    /** Resolves the registered diffuse colour for built-in and mod-defined blocks. */
    private static ColorRGBA blockColor(int id) {
        BlockRegistry.BlockDef def = BlockRegistry.get(id);
        if (def != null) return def.diffuse();

        DynamicBlockRegistry registry = DynamicBlockRegistry.getInstance();
        if (registry != null) {
            var registration = registry.getById(id);
            if (registration.isPresent()) {
                var block = registration.get();
                return new ColorRGBA(block.dr(), block.dg(), block.db(), block.da());
            }
        }
        return ColorRGBA.White;
    }

    /**
     * Draws the fallback clouds icon for blocks without dedicated artwork,
     * tinted with the block's diffuse colour and labelled with its initial.
     */
    private static void drawModBlockIcon(SquareIGui gui, int blockId, float x, float y,
                                         float size, boolean mini) {
        ColorRGBA tint = blockColor(blockId);
        if (mini) {
            gui.imageSize(size, size).imageAlpha(true)
                    .imageHAlign("center").imageVAlign("bottom")
                    .imageColor(tint);
        } else {
            gui.imageSize(size, size).imageAlpha(true)
                    .imageHAlign("left").imageVAlign("top")
                    .imageColor(tint);
        }
        try {
            gui.image("/cc0/clouds.png", x, y, false);
        } finally {
            gui.imageColor(ColorRGBA.White);
        }

        gui.textColor(ColorRGBA.White);
        gui.textSize(mini ? 0.03f : 0.014f);
        gui.textHAlign("center");
        gui.textVAlign("center");
        gui.text(blockName(blockId).substring(0, 1).toUpperCase(), x + (mini ? 0f : size / 2f),
                mini ? y + size / 2f : y - size / 2f, false);
        gui.textHAlign(mini ? "center" : "left");
        gui.textVAlign("top");
        gui.textSize(mini ? 0.027f : 0.02f);
    }

    /** Draws the list on the left side of the home screen. Click a row to select it. */
    public void draw(SquareIGui gui) {
        gui.textHAlign("left");
        gui.textVAlign("top");

        gui.textColor(ColorRGBA.White);
        gui.textSize(0.03f);
        gui.text("[INVENTORY]:", 0.05f, 0.95f, null);

        gui.textSize(0.02f);
        float y = 0.85f;
        float rowSpacing = 0.035f;

        List<Map.Entry<Integer, Integer>> entries = sortedEntries();
        if (entries.isEmpty()) {
            gui.textColor(ColorRGBA.Gray);
            gui.text("[EMPTY] - go break some blocks!", 0.05f, y, null);
        } else {
            // prepare small icon drawing parameters: left-aligned, center vertical
            gui.imageSize(0.02f, 0.02f).imageAlpha(true)
               .imageHAlign("left").imageVAlign("top");

            for (Map.Entry<Integer, Integer> entry : entries) {
                final int blockId = entry.getKey();
                final int amount = entry.getValue();
                boolean isSelected = blockId == Master.blockType;

                ColorRGBA blockColor = blockColor(blockId);
                ColorRGBA nameColor = isSelected ? ColorRGBA.Green : blockColor;

                // Blocks with dedicated artwork keep it; other blocks use
                // the clouds icon tinted with their diffuse colour.
                if (blockId < 0 || blockId >= ICONS.length) {
                    try {
                        drawModBlockIcon(gui, blockId, 0.02f, y, 0.02f, false);
                    } catch (Exception e) {
                        // silently ignore missing assets; fall back to text only
                    }
                } else {
                    String iconPath = ICONS[blockId];
                    if (iconPath != null && !iconPath.isEmpty()) {
                        try {
                            gui.image(iconPath, 0.02f, y, false);
                        } catch (Exception e) {
                            // silently ignore missing assets; fall back to text only
                        }
                    }
                }
                var pointer = isSelected ? " <<":"";
                gui.textColor(nameColor);
                gui.text(blockName(blockId)+pointer, 0.055f, y, (event, arg) -> {
                    if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                        select(blockId);
                        System.out.println("Selected "+blockId);
                    }
                    return true;
                });

                // "subscript" amount, slightly right and below the thumbnail
                gui.textColor(ColorRGBA.Gray);
                gui.textSize(0.023f);
                gui.text("x" + amount, 0.03f, y - 0.014f, null);

                y -= rowSpacing;
            }
        }
    }

    /** Draws a compact inventory while the player is in the world. */
    public void drawMini(SquareIGui gui) {
        // Subtle pixel-art panel behind the held-block icon and its count.
        gui.imageSize(0.31f, 0.13f).imageAlpha(true)
                .imageHAlign("center").imageVAlign("center")
                .imageColor(new ColorRGBA(1f, 1f, 1f, 0.78f));
        gui.image("/cc0/white_pixel.png", 0.5f, 0.12f, false);
        gui.imageSize(0.30f, 0.12f).imageAlpha(true)
                .imageHAlign("center").imageVAlign("center")
                .imageColor(new ColorRGBA(0.035f, 0.045f, 0.06f, 0.78f));
        gui.image("/cc0/white_pixel.png", 0.5f, 0.12f, false);
        gui.imageColor(ColorRGBA.White);

        gui.textHAlign("center");
        gui.textVAlign("top");
        gui.textSize(0.025f);
        gui.textColor(ColorRGBA.Gray);

        int selected = Master.blockType;
        if (Master.blockType != 0) {
            ColorRGBA nameColor = blockColor(selected);
            gui.textColor(nameColor);
            gui.textSize(0.027f);
            gui.text(blockName(selected) + " x" + getAmount(selected), 0.5f, 0.1f, null);
            if (selected < 0 || selected >= ICONS.length) {
                try {
                    drawModBlockIcon(gui, selected, 0.5f, 0.11f, 0.05f, true);
                } catch (Exception e) {}
            } else {
                String iconPath = ICONS[selected];
                if (iconPath != null && !iconPath.isEmpty()) {
                    try {
                        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
                                .imageHAlign("center").imageVAlign("bottom");
                        gui.image(iconPath, 0.5f, 0.11f, false);
                    } catch (Exception e) {}
                }
            }
        } else {
            gui.textScreen("**No block selected**- press [F] and select from [BACKPACK]", 0.5f, 0.1f, null);
        }
    }

    public int[] getAll() {
        int[] result = new int[MAX_TYPES];

        int index = 0;
        int selected = Master.blockType;

        if (counts.containsKey(selected)) {
             result[index++] = selected;
        }
 
        for (int blockId : counts.keySet()) {
            if (blockId == selected) continue;

            if (index >= result.length) break;

             result[index++] = blockId;
        }
        return result;
    }
}
