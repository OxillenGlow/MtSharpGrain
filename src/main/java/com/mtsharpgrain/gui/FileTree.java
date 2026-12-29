package com.mtsharpgrain.gui;

import com.jme.igui.IGui;
import com.jme3.input.InputManager;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListener;
import com.jme3.input.event.JoyAxisEvent;
import com.jme3.input.event.JoyButtonEvent;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.input.event.TouchEvent;
import com.jme3.math.ColorRGBA;
import com.mtsharpgrain.Main;
import com.mtsharpgrain.storage.WorldGit;
import com.tools.AiGeneratedTools;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * VS Code-style collapsible file tree for the launcher and world/mod menus.
 * Wheel, scrollbar, and dragging empty space scroll. Drag a row onto a folder to move.
 * Files dropped on the window are copied into the hovered folder (or the active root).
 */
public final class FileTree {
    private FileTree() {}

    private static final float ROW = 0.038f;
    private static final int BACKPACK_MAX = 14;

    private static Path root;
    private static final Set<String> expanded = new HashSet<>();
    private static final List<Path> backpack = new ArrayList<>();
    private static final List<Hit> hits = new ArrayList<>();

    private static float scroll;
    private static Path selected;
    private static Path hand;
    private static boolean handFromBackpack;
    private static Path hoverDir;
    private static Path clipboard;
    private static float treeLeft, treeSplit, treeTop, treeBottom;
    private static boolean active;
    private static boolean inputInstalled;
    private static boolean leftDown;
    private static boolean wasLeft;
    private static boolean scrollDrag;
    private static boolean emptyDrag;
    private static boolean fileDrag;
    private static boolean moved;
    private static float pressX, pressY, lastX, lastY;
    private static int wheel;
    private static String status = "Drop files on the window to copy them in";
    private static String banner = "";
    private static long bannerUntil;
    private static boolean confirmDelete;
    private static long cacheAt;
    private static final java.util.Map<Path, List<Path>> cache = new java.util.HashMap<>();

    private enum Kind { DIR, FILE, HINT }

    private static final class Hit {
        Kind kind;
        Path path;
        String hint;
        HintAction action;
        int depth;
        boolean open;
        float y;
        float openX;
        float bpX;
        float rowLeft;
        float rowRight;
    }

    private enum HintAction { NONE, MAKE_CHUNKGEN, MAKE_MOD_DIR, MAKE_PACK, MAKE_WORLD_NOTE }

    public static void installInput(InputManager input) {
        if (inputInstalled || input == null) return;
        input.addRawInputListener(new RawInputListener() {
            @Override public void beginInput() {}
            @Override public void endInput() {}
            @Override public void onJoyAxisEvent(JoyAxisEvent evt) {}
            @Override public void onJoyButtonEvent(JoyButtonEvent evt) {}
            @Override public void onMouseMotionEvent(MouseMotionEvent evt) {
                if (evt.getDeltaWheel() != 0) wheel += Integer.signum(evt.getDeltaWheel());
            }
            @Override public void onMouseButtonEvent(MouseButtonEvent evt) {
                if (evt.getButtonIndex() == MouseInput.BUTTON_LEFT) leftDown = evt.isPressed();
            }
            @Override public void onKeyEvent(KeyInputEvent evt) {}
            @Override public void onTouchEvent(TouchEvent evt) {}
        });
        inputInstalled = true;
    }

    /** Copies dropped OS paths. Uses the hovered folder when the tree is open. */
    public static void ingest(List<Path> dropped) {
        if (dropped == null || dropped.isEmpty()) return;
        var dest = dropDest();
        int n = 0;
        for (var src : dropped) {
            try {
                copyInto(dest, src);
                n++;
            } catch (IOException ex) {
                status = "Drop failed: " + ex.getMessage();
            }
        }
        if (n > 0) {
            invalidate();
            note("Copied " + n + " into " + dest.getFileName());
            var cur = dest;
            while (cur != null) {
                expanded.add(cur.toAbsolutePath().normalize().toString());
                if (root != null && cur.equals(root)) break;
                cur = cur.getParent();
            }
        }
    }

    public static String banner() {
        return System.currentTimeMillis() < bannerUntil ? banner : "";
    }

    public static void useRoot(Path next) {
        if (next == null) return;
        var norm = next.toAbsolutePath().normalize();
        if (root == null || !root.equals(norm)) {
            root = norm;
            expanded.clear();
            expanded.add(root.toString());
            backpack.removeIf(p -> p == null || !p.toAbsolutePath().normalize().startsWith(root));
            if (clipboard != null && !clipboard.toAbsolutePath().normalize().startsWith(root)) clipboard = null;
            scroll = 0;
            selected = null;
            confirmDelete = false;
            invalidate();
        }
        try { Files.createDirectories(root); } catch (IOException ignored) {}
    }

    public static void reveal(Path path) {
        if (path == null || root == null) return;
        var n = path.toAbsolutePath().normalize();
        if (!n.startsWith(root)) return;
        var cur = Files.isDirectory(n) ? n : n.getParent();
        while (cur != null) {
            expanded.add(cur.toString());
            if (cur.equals(root)) break;
            cur = cur.getParent();
        }
        selected = n;
    }

    public static void draw(IGui gui, float cx, float cy, float w, float h) {
        active = true;
        if (root == null) useRoot(WorldGit.worldsRoot().getParent());
        var cursor = cursor(gui);
        float mx = cursor[0];
        float my = cursor[1];

        float left = cx - w * 0.5f;
        float right = cx + w * 0.5f;
        float top = cy + h * 0.5f;
        float bot = cy - h * 0.5f;
        float split = left + (right - left) * 0.78f;
        treeLeft = left; treeSplit = split; treeTop = top; treeBottom = bot;
        float rowTop = top - 0.055f;
        float rowBot = bot + 0.050f;
        int visible = Math.max(1, (int) ((rowTop - rowBot) / ROW));

        var rows = flatten();
        float maxScroll = Math.max(0, rows.size() - visible);
        if (wheel != 0 && inside(mx, my, left, split, bot, top)) {
            scroll -= wheel * 2f;
            wheel = 0;
        } else {
            wheel = 0;
        }

        boolean pressed = leftDown && !wasLeft;
        boolean released = !leftDown && wasLeft;
        boolean inTree = inside(mx, my, left, split, bot, top);
        boolean onBar = mx >= split - 0.018f && mx <= split && my <= rowTop && my >= rowBot;

        if (pressed && onBar) {
            scrollDrag = true;
            fileDrag = false;
            emptyDrag = false;
        } else if (pressed && inTree) {
            var hit = hitAt(my);
            boolean onButton = hit != null && (near(mx, hit.openX) || near(mx, hit.bpX));
            if (hit == null || hit.kind == Kind.HINT) {
                emptyDrag = hit == null;
                fileDrag = false;
                pressX = mx;
                pressY = my;
                moved = false;
            } else if (!onButton) {
                fileDrag = false;
                emptyDrag = false;
                hand = hit.path;
                handFromBackpack = false;
                pressX = mx;
                pressY = my;
                moved = false;
                selected = hit.path;
            }
        } else if (pressed && inside(mx, my, split, right, bot, top)) {
            var slot = backpackAt(my, top);
            if (slot >= 0 && slot < backpack.size()) {
                hand = backpack.get(slot);
                handFromBackpack = true;
                fileDrag = false;
                moved = false;
                pressX = mx;
                pressY = my;
            }
        }

        if (leftDown && !scrollDrag) {
            float dx = mx - pressX;
            float dy = my - pressY;
            if (Math.abs(dx) + Math.abs(dy) > 0.012f) moved = true;
            if (emptyDrag) {
                scroll -= (my - lastY) / ROW;
            } else if (hand != null && moved) {
                fileDrag = true;
                if (my > rowTop - 0.028f) scroll -= 0.18f;
                if (my < rowBot + 0.028f) scroll += 0.18f;
            }
        }
        if (leftDown && scrollDrag) {
            float t = (rowTop - my) / Math.max(0.01f, rowTop - rowBot);
            scroll = clamp(t, 0f, 1f) * maxScroll;
        }

        scroll = clamp(scroll, 0f, maxScroll);
        hoverDir = null;

        if (released) {
            var hit = hitAt(my);
            if (scrollDrag || emptyDrag) {
                // drag-scroll only
            } else if (fileDrag && hand != null) {
                Path dest = hoverFrom(mx, my, hit, split, right, top);
                if (dest == null && inside(mx, my, split, right, bot, top)) {
                    if (backpack.size() < BACKPACK_MAX && !backpack.contains(hand)) backpack.add(hand);
                    status = "In backpack: " + name(hand);
                } else if (dest != null) {
                    moveInto(hand, dest);
                }
            } else if (!moved && inTree && hit != null) {
                if (hit.kind != Kind.HINT && near(mx, hit.openX) && hit.kind == Kind.FILE) {
                    AiGeneratedTools.openFile(hit.path);
                    status = "Opened " + name(hit.path);
                } else if (hit.kind != Kind.HINT && near(mx, hit.bpX)) {
                    if (backpack.size() < BACKPACK_MAX && !backpack.contains(hit.path)) backpack.add(hit.path);
                    status = "Backpack " + backpack.size() + "/" + BACKPACK_MAX;
                } else {
                    activate(hit);
                }
            } else if (!moved && inside(mx, my, split, right, bot, top)) {
                int slot = backpackAt(my, top);
                if (slot >= 0 && slot < backpack.size()) {
                    selected = backpack.get(slot);
                    status = selected.toString();
                }
            }
            fileDrag = false;
            emptyDrag = false;
            scrollDrag = false;
            hand = null;
            moved = false;
        }
        wasLeft = leftDown;
        lastX = mx;
        lastY = my;

        panel(gui, (left + split) * 0.5f, cy, split - left, h, new ColorRGBA(0.08f, 0.10f, 0.13f, 0.94f));
        panel(gui, (split + right) * 0.5f, cy, right - split - 0.008f, h, new ColorRGBA(0.07f, 0.09f, 0.12f, 0.94f));

        gui.textHAlign("left").textVAlign("center").textSize(0.022f).textColor(ColorRGBA.White);
        var crumbText = crumb();
        if (crumbText.length() > 42) crumbText = "…" + crumbText.substring(crumbText.length() - 41);
        gui.text(crumbText, left + 0.012f, top - 0.022f, false);
        gui.textHAlign("right").textSize(0.022f).textColor(ColorRGBA.Yellow);
        label(gui, "[+folder]", split - 0.012f, top - 0.022f, () -> createDir(currentDir(), "folder"));
        gui.textColor(ColorRGBA.Cyan);
        label(gui, "[+file]", split - 0.092f, top - 0.022f, () -> createFile(currentDir(), "untitled.js", "// new script\n"));
        gui.textColor(ColorRGBA.Gray);
        label(gui, "[OS]", split - 0.166f, top - 0.022f, () -> AiGeneratedTools.openFolder(currentDir()));
        gui.textColor(ColorRGBA.White);
        label(gui, "[Reveal]", split - 0.232f, top - 0.022f, () -> revealSelected());
        gui.textColor(ColorRGBA.Yellow);
        label(gui, "[Dup]", split - 0.315f, top - 0.022f, () -> duplicateSelected());
        gui.textColor(ColorRGBA.Cyan);
        label(gui, "[Copy]", split - 0.378f, top - 0.022f, () -> copySelected());
        gui.textColor(clipboard == null ? ColorRGBA.Gray : ColorRGBA.Green);
        label(gui, "[Paste]", split - 0.444f, top - 0.022f, () -> pasteClipboard());

        hits.clear();
        int from = (int) scroll;
        float y = rowTop - ROW * 0.5f;
        for (int i = from; i < rows.size() && y > rowBot; i++) {
            var hit = rows.get(i);
            hit.y = y;
            hit.rowLeft = left;
            hit.rowRight = split - 0.02f;
            boolean over = my >= y - ROW * 0.5f && my < y + ROW * 0.5f && mx >= left && mx <= split;
            boolean isHoverTarget = fileDrag && over && hit.kind == Kind.DIR;
            if (isHoverTarget) hoverDir = hit.path;
            if (over && fileDrag && hit.kind == Kind.FILE && hit.path.getParent() != null) hoverDir = hit.path.getParent();

            var bg = hit.path != null && hit.path.equals(selected)
                    ? new ColorRGBA(0.20f, 0.32f, 0.48f, 0.85f)
                    : isHoverTarget ? new ColorRGBA(0.18f, 0.38f, 0.22f, 0.80f)
                    : over ? new ColorRGBA(0.22f, 0.30f, 0.40f, 0.38f)
                    : (i % 2 == 0 ? new ColorRGBA(1f, 1f, 1f, 0.03f) : new ColorRGBA(0f, 0f, 0f, 0.0f));
            if (bg.a > 0f) panel(gui, (left + split) * 0.5f - 0.008f, y, (split - left) - 0.028f, ROW * 0.92f, bg);

            float x = left + 0.012f + hit.depth * 0.018f;
            gui.textHAlign("left").textVAlign("center").textSize(0.022f);
            if (hit.kind == Kind.HINT) {
                gui.textColor(ColorRGBA.Yellow);
                gui.text(hit.hint, x, y, false);
            } else {
                var arrow = hit.kind == Kind.DIR ? (hit.open ? "▾ " : "▸ ") : "  ";
                gui.textColor(hit.kind == Kind.DIR
                        ? new ColorRGBA(0.35f, 0.68f, 1f, 1f)
                        : new ColorRGBA(0.35f, 1f, 0.55f, 1f));
                var label = arrow + name(hit.path);
                if (fileDrag && hand != null && hand.equals(hit.path)) label = "▹ " + label;
                gui.text(label, x, y, false);
                if (hit.kind == Kind.FILE) {
                    hit.openX = split - 0.11f;
                    gui.textColor(ColorRGBA.Green);
                    gui.text("[Open]", hit.openX, y, false);
                }
                hit.bpX = split - 0.055f;
                gui.textColor(ColorRGBA.Yellow);
                gui.text("[BP]", hit.bpX, y, false);
            }
            hits.add(hit);
            y -= ROW;
        }

        // scrollbar
        if (rows.size() > visible) {
            float trackH = rowTop - rowBot;
            float thumbH = Math.max(0.04f, trackH * (visible / (float) rows.size()));
            float t = maxScroll <= 0 ? 0 : scroll / maxScroll;
            float thumbY = rowTop - thumbH * 0.5f - t * (trackH - thumbH);
            panel(gui, split - 0.008f, (rowTop + rowBot) * 0.5f, 0.008f, trackH, new ColorRGBA(1f, 1f, 1f, 0.06f));
            panel(gui, split - 0.008f, thumbY, 0.008f, thumbH, new ColorRGBA(0.75f, 0.82f, 0.90f, 0.55f));
        }

        gui.textHAlign("left").textSize(0.022f).textColor(ColorRGBA.Gray);
        var foot = status == null ? "" : status;
        if (foot.length() > 78) foot = foot.substring(0, 76) + "…";
        gui.text(foot, left + 0.012f, bot + 0.028f, false);
        gui.textColor(confirmDelete ? ColorRGBA.Red : ColorRGBA.Gray);
        label(gui, confirmDelete ? "[Really delete?]" : "[Delete]", left + 0.70f, bot + 0.028f, FileTree::deleteSelected);

        // backpack
        gui.textHAlign("center").textSize(0.022f).textColor(ColorRGBA.White);
        gui.text("Backpack", (split + right) * 0.5f, top - 0.022f, false);
        gui.textSize(0.022f).textColor(ColorRGBA.Gray);
        gui.text("drop here to hold", (split + right) * 0.5f, top - 0.042f, false);
        float by = top - 0.07f;
        for (int i = 0; i < backpack.size() && by > bot + 0.06f; i++) {
            var p = backpack.get(i);
            boolean on = fileDrag && hand != null && hand.equals(p);
            gui.textHAlign("left").textSize(0.022f).textColor(on ? ColorRGBA.Yellow : ColorRGBA.White);
            var n = name(p);
            if (n.length() > 18) n = n.substring(0, 16) + "…";
            gui.text(n, split + 0.012f, by, false);
            by -= 0.032f;
        }
        gui.textHAlign("center").textSize(0.022f).textColor(ColorRGBA.Gray);
        label(gui, "[Clear]", (split + right) * 0.5f, bot + 0.028f, backpack::clear);

        if (fileDrag && hand != null) {
            gui.textHAlign("left").textSize(0.022f).textColor(ColorRGBA.Yellow);
            gui.text(name(hand), mx + 0.012f, my + 0.012f, false);
        }

        gui.textHAlign("left").textSize(0.022f).textColor(new ColorRGBA(0.65f, 0.70f, 0.75f, 1f));
        gui.text("scroll: wheel, scrollbar, or drag empty space    move: drag a row onto a folder", left + 0.012f, bot + 0.010f, false);
    }

    public static void frame() {
        if (!active) wheel = 0;
        active = false;
    }

    private static void activate(Hit hit) {
        if (hit.kind == Kind.HINT) {
            runHint(hit);
            return;
        }
        selected = hit.path;
        confirmDelete = false;
        status = hit.path.toString();
        if (hit.kind == Kind.DIR) {
            var key = hit.path.toAbsolutePath().normalize().toString();
            if (!expanded.add(key)) expanded.remove(key);
        }
    }

    private static void runHint(Hit hit) {
        try {
            switch (hit.action) {
                case MAKE_CHUNKGEN -> {
                    var file = hit.path.resolve("chunkgen.js");
                    if (!Files.exists(file)) Files.writeString(file, CHUNKGEN);
                    expanded.add(hit.path.toString());
                    selected = file;
                    note("Wrote chunkgen.js — it must define chunkBuild(x, y, z, seed)");
                }
                case MAKE_MOD_DIR -> {
                    var mod = hit.path.resolve("mod");
                    Files.createDirectories(mod);
                    expanded.add(hit.path.toString());
                    expanded.add(mod.toString());
                    note("Created mod/");
                }
                case MAKE_PACK -> {
                    var pack = unique(hit.path, "NewPack", "");
                    Files.createDirectories(pack);
                    Files.writeString(pack.resolve("main.js"), "// loaded with every other .js in this pack\n");
                    expanded.add(hit.path.toString());
                    expanded.add(pack.toString());
                    selected = pack;
                    note("Created " + pack.getFileName());
                }
                default -> status = hit.hint;
            }
            invalidate();
        } catch (IOException ex) {
            status = ex.getMessage();
        }
    }

    private static List<Hit> flatten() {
        var out = new ArrayList<Hit>();
        if (root == null || !Files.isDirectory(root)) return out;
        walk(root, 0, out);
        return out;
    }

    private static void walk(Path dir, int depth, List<Hit> out) {
        boolean open = expanded.contains(dir.toAbsolutePath().normalize().toString());
        if (depth > 0) {
            var self = new Hit();
            self.kind = Kind.DIR;
            self.path = dir;
            self.depth = depth - 1;
            self.open = open;
            out.add(self);
        }
        if (depth > 0 && !open) return;
        for (var hint : hints(dir, depth)) out.add(hint);
        for (var child : children(dir)) {
            if (Files.isDirectory(child)) walk(child, depth + 1, out);
            else {
                var file = new Hit();
                file.kind = Kind.FILE;
                file.path = child;
                file.depth = depth;
                out.add(file);
            }
        }
    }

    private static List<Hit> hints(Path dir, int depth) {
        var list = new ArrayList<Hit>();
        var worlds = WorldGit.worldsRoot().toAbsolutePath().normalize();
        var norm = dir.toAbsolutePath().normalize();
        if (norm.equals(worlds) && children(dir).isEmpty()) {
            list.add(hint(dir, 0, "[Drop a world folder here, or create one from the launcher.]", HintAction.MAKE_WORLD_NOTE));
        }
        if (norm.getParent() != null && norm.getParent().equals(worlds)) {
            if (!Files.exists(norm.resolve("chunkgen.js"))) {
                list.add(hint(dir, 0, "[There should be a js file named chunkgen.js here for chunk generation!]", HintAction.MAKE_CHUNKGEN));
            }
            if (!Files.isDirectory(norm.resolve("mod"))) {
                list.add(hint(dir, 0, "[There should be a mod/ folder here. Each subfolder is one mod pack.]", HintAction.MAKE_MOD_DIR));
            }
        }
        if (norm.getFileName() != null && "mod".equals(norm.getFileName().toString())
                && norm.getParent() != null && norm.getParent().getParent() != null
                && norm.getParent().getParent().equals(worlds)) {
            boolean anyPack = children(dir).stream().anyMatch(Files::isDirectory);
            list.add(hint(dir, 0, "[Loose .js files in mod/ are ignored — only subfolders are packs.]", HintAction.NONE));
            if (!anyPack) {
                list.add(hint(dir, 0, "[Click to create a pack folder. Drop one to copy it in.]", HintAction.MAKE_PACK));
            }
        }
        if (norm.getParent() != null && norm.getParent().getFileName() != null
                && "mod".equals(norm.getParent().getFileName().toString())) {
            var packName = norm.getFileName().toString();
            if (packName.endsWith("MAIN")) {
                list.add(hint(dir, 0, "[MAIN pack: scripts run on the render thread, Update only.]", HintAction.NONE));
            }
            if (!hasJs(norm)) {
                list.add(hint(dir, 0, "[There should be a .js file in this pack. Every .js file here is loaded.]", HintAction.NONE));
            }
        }
        for (var h : list) h.depth = depth;
        return list;
    }

    private static Hit hint(Path dir, int depth, String text, HintAction action) {
        var h = new Hit();
        h.kind = Kind.HINT;
        h.path = dir;
        h.depth = depth;
        h.hint = text;
        h.action = action;
        return h;
    }

    private static boolean hasJs(Path dir) {
        try (var walk = Files.walk(dir, 6)) {
            return walk.anyMatch(p -> p.getFileName() != null && p.getFileName().toString().endsWith(".js"));
        } catch (IOException e) {
            return true;
        }
    }

    private static List<Path> children(Path dir) {
        long now = System.currentTimeMillis();
        if (now - cacheAt > 400) {
            cache.clear();
            cacheAt = now;
        }
        return cache.computeIfAbsent(dir, FileTree::list);
    }

    private static List<Path> list(Path dir) {
        var out = new ArrayList<Path>();
        if (!Files.isDirectory(dir)) return out;
        try (var stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName() != null && !p.getFileName().toString().startsWith("."))
                    .sorted(Comparator.comparing((Path p) -> !Files.isDirectory(p))
                            .thenComparing(p -> p.getFileName().toString().toLowerCase()))
                    .forEach(out::add);
        } catch (IOException ignored) {}
        return out;
    }

    private static void invalidate() { cacheAt = 0; }

    private static Path dropDest() {
        // GLFW drops are ingested outside draw(); resolve the previous frame's cursor against visible rows.
        if (active && root != null && inside(lastX, lastY, treeLeft, treeSplit, treeBottom, treeTop)) {
            var hit = hitAt(lastY);
            if (hit != null && hit.path != null) {
                Path target = hit.kind == Kind.FILE ? hit.path.getParent() : hit.path;
                if (target != null && target.toAbsolutePath().normalize().startsWith(root)) return target;
            }
            if (hoverDir != null && hoverDir.startsWith(root)) return hoverDir;
        }
        if (active && hoverDir != null && root != null && hoverDir.startsWith(root)) return hoverDir;
        if (active && selected != null && root != null && selected.startsWith(root)) {
            return Files.isDirectory(selected) ? selected : selected.getParent();
        }
        if (root != null) return root;
        var state = GameState.guiState == null ? "" : GameState.guiState;
        if (state.startsWith("home") && Main.worldDir != null) return Main.worldDir;
        return WorldGit.worldsRoot();
    }

    private static Path hoverFrom(float mx, float my, Hit hit, float split, float right, float top) {
        if (hit != null && mx <= split) {
            if (hit.kind == Kind.DIR) return hit.path;
            if (hit.kind == Kind.FILE && hit.path.getParent() != null) return hit.path.getParent();
            if (hit.kind == Kind.HINT) return hit.path;
        }
        return hoverDir;
    }

    private static void moveInto(Path src, Path destDir) {
        try {
            if (src == null || destDir == null) return;
            var from = src.toAbsolutePath().normalize();
            var destParent = destDir.toAbsolutePath().normalize();
            if (root != null && !destParent.startsWith(root)) {
                status = "Blocked: outside this tree";
                return;
            }
            if (!from.startsWith(root) || !Files.exists(from)) {
                status = "Blocked: source is outside this tree or missing";
                return;
            }
            if (Files.isDirectory(from) && destParent.startsWith(from)) {
                status = "Can't move a folder into itself or a child folder";
                return;
            }
            if (from.getParent() != null && from.getParent().equals(destParent)) {
                status = "Already in that folder";
                return;
            }
            var dest = unique(destParent, stem(from), ext(from));
            Files.createDirectories(destParent);
            Files.move(from, dest);
            remap(from, dest);
            selected = dest;
            invalidate();
            note("Moved → " + dest.getFileName());
        } catch (IOException ex) {
            status = "Move failed: " + ex.getMessage();
        }
    }

    private static void copyInto(Path destDir, Path src) throws IOException {
        var from = src.toAbsolutePath().normalize();
        var targetDir = destDir.toAbsolutePath().normalize();
        if (!Files.exists(from)) throw new IOException("missing " + from);
        if (Files.isDirectory(from) && targetDir.startsWith(from))
            throw new IOException("cannot copy a folder into itself or a child folder");
        Files.createDirectories(targetDir);
        var dest = unique(targetDir, stem(from), ext(from));
        if (Files.isDirectory(from)) copyTree(from, dest);
        else {
            Files.createDirectories(dest.getParent());
            Files.copy(from, dest);
        }
    }

    private static void copyTree(Path src, Path dest) throws IOException {
        Files.walkFileTree(src, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(dest.resolve(src.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                var to = dest.resolve(src.relativize(file).toString());
                Files.createDirectories(to.getParent());
                Files.copy(file, to);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static Path unique(Path dir, String stem, String ext) {
        var candidate = dir.resolve(stem + ext);
        int n = 2;
        while (Files.exists(candidate)) {
            candidate = dir.resolve(stem + "-" + n + ext);
            n++;
        }
        return candidate;
    }

    private static void createDir(Path parent, String stem) {
        try {
            var dir = unique(parent, stem, "");
            Files.createDirectories(dir);
            expanded.add(parent.toAbsolutePath().normalize().toString());
            expanded.add(dir.toString());
            selected = dir;
            invalidate();
            note("Created " + dir.getFileName());
        } catch (IOException ex) {
            status = ex.getMessage();
        }
    }

    private static void createFile(Path parent, String filename, String body) {
        try {
            int dot = filename.lastIndexOf('.');
            var stem = dot < 0 ? filename : filename.substring(0, dot);
            var ext = dot < 0 ? "" : filename.substring(dot);
            var file = unique(parent, stem, ext);
            Files.writeString(file, body);
            expanded.add(parent.toAbsolutePath().normalize().toString());
            selected = file;
            invalidate();
            note("Created " + file.getFileName());
        } catch (IOException ex) {
            status = ex.getMessage();
        }
    }

    private static void deleteSelected() {
        if (selected == null || root == null || selected.equals(root)
                || !selected.toAbsolutePath().normalize().startsWith(root)) {
            status = "Select a file or folder first";
            return;
        }
        if (!confirmDelete) {
            confirmDelete = true;
            status = "Click delete again to remove " + name(selected);
            return;
        }
        confirmDelete = false;
        try {
            var deleting = selected.toAbsolutePath().normalize();
            deleteTree(deleting);
            backpack.removeIf(p -> p.toAbsolutePath().normalize().startsWith(deleting));
            expanded.removeIf(p -> Path.of(p).toAbsolutePath().normalize().startsWith(deleting));
            if (clipboard != null && clipboard.toAbsolutePath().normalize().startsWith(deleting)) clipboard = null;
            note("Deleted " + name(deleting));
            selected = null;
            invalidate();
        } catch (IOException ex) {
            status = "Delete failed: " + ex.getMessage();
        }
    }

    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (var walk = Files.walk(path)) {
            for (var p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }

    private static void duplicateSelected() {
        if (selected == null || root == null || !selected.toAbsolutePath().normalize().startsWith(root) || !Files.exists(selected)) {
            status = "Select a file or folder first"; return;
        }
        var source = selected.toAbsolutePath().normalize();
        var parent = source.getParent();
        if (parent == null) return;
        try {
            String base = stem(source) + " copy", extension = ext(source);
            Path target = parent.resolve(base + extension);
            int index = 2;
            while (Files.exists(target)) target = parent.resolve(base + " " + index++ + extension);
            if (Files.isDirectory(source)) copyTree(source, target); else Files.copy(source, target);
            selected = target; confirmDelete = false; reveal(target); invalidate();
            note("Duplicated → " + target.getFileName());
        } catch (IOException ex) { status = "Duplicate failed: " + ex.getMessage(); }
    }

    private static void copySelected() {
        if (selected == null || root == null || !selected.toAbsolutePath().normalize().startsWith(root) || !Files.exists(selected)) {
            status = "Select a file or folder first"; return;
        }
        clipboard = selected.toAbsolutePath().normalize(); confirmDelete = false;
        note("Copied to file-tree clipboard: " + name(clipboard));
    }

    private static void pasteClipboard() {
        if (clipboard == null || !Files.exists(clipboard)) { clipboard = null; status = "Copy a file or folder first"; return; }
        var dest = currentDir();
        if (dest == null || root == null || !dest.toAbsolutePath().normalize().startsWith(root)) {
            status = "Choose a destination folder inside this tree"; return;
        }
        try {
            var source = clipboard.toAbsolutePath().normalize();
            copyInto(dest, source); confirmDelete = false; invalidate();
            note("Pasted " + name(source) + " into " + name(dest));
            expanded.add(dest.toAbsolutePath().normalize().toString());
        } catch (IOException ex) { status = "Paste failed: " + ex.getMessage(); }
    }

    private static void revealSelected() {
        var target = selected != null && Files.exists(selected) ? selected : currentDir();
        if (target == null) return;
        AiGeneratedTools.revealInFolder(target); note("Opened in system file browser");
    }

    private static Path currentDir() {
        if (selected != null && Files.isDirectory(selected)) return selected;
        if (selected != null && selected.getParent() != null) return selected.getParent();
        return root;
    }

    private static void remap(Path from, Path to) {
        for (int i = 0; i < backpack.size(); i++) {
            var p = backpack.get(i).toAbsolutePath().normalize();
            if (p.equals(from) || p.startsWith(from)) backpack.set(i, to.resolve(from.relativize(p)));
        }
        var remapped = new HashSet<String>();
        for (var key : expanded) {
            var p = Path.of(key).toAbsolutePath().normalize();
            remapped.add((p.equals(from) || p.startsWith(from) ? to.resolve(from.relativize(p)) : p).toString());
        }
        expanded.clear(); expanded.addAll(remapped);
        if (clipboard != null) {
            var p = clipboard.toAbsolutePath().normalize();
            if (p.equals(from) || p.startsWith(from)) clipboard = to.resolve(from.relativize(p));
        }
    }

    private static String crumb() {
        if (root == null) return "";
        var rel = selected != null && selected.startsWith(root) ? root.relativize(selected).toString() : "";
        var head = root.getFileName() == null ? root.toString() : root.getFileName().toString();
        return rel.isBlank() ? head : head + " / " + rel;
    }

    private static String name(Path p) {
        if (p == null) return "";
        var n = p.getFileName();
        return n == null ? p.toString() : n.toString();
    }

    private static String stem(Path p) {
        var n = name(p);
        int dot = n.lastIndexOf('.');
        if (dot <= 0 || Files.isDirectory(p)) return n;
        return n.substring(0, dot);
    }

    private static String ext(Path p) {
        if (Files.isDirectory(p)) return "";
        var n = name(p);
        int dot = n.lastIndexOf('.');
        return dot <= 0 ? "" : n.substring(dot);
    }

    private static Hit hitAt(float my) {
        for (var hit : hits) {
            if (my >= hit.y - ROW * 0.5f && my < hit.y + ROW * 0.5f) return hit;
        }
        return null;
    }

    private static int backpackAt(float my, float top) {
        float by = top - 0.07f;
        for (int i = 0; i < backpack.size(); i++) {
            if (Math.abs(my - by) <= 0.016f) return i;
            by -= 0.032f;
        }
        return -1;
    }

    private static boolean near(float mx, float x) {
        // The Open and BP centers are 0.055 apart, so keep their hitboxes narrower than that.
        return x != 0f && Math.abs(mx - x) < 0.023f;
    }

    private static boolean inside(float x, float y, float l, float r, float b, float t) {
        return x >= l && x <= r && y >= b && y <= t;
    }

    private static float[] cursor(IGui gui) {
        if (Main.INSTANCE == null || Main.INSTANCE.getInputManager() == null) return new float[]{0, 0};
        var c = Main.INSTANCE.getInputManager().getCursorPosition();
        float h = gui instanceof SquareIGui square ? square.getRealHeight() : Main.INSTANCE.getCamera().getHeight();
        if (h < 1f) h = 1f;
        return new float[]{c.x / h, c.y / h};
    }

    private static void note(String msg) {
        status = msg;
        banner = msg;
        bannerUntil = System.currentTimeMillis() + 4000;
    }

    private static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    private static void panel(IGui gui, float x, float y, float w, float h, ColorRGBA tint) {
        gui.imageSize(w, h).imageAlpha(true).imageHAlign("center").imageVAlign("center").imageColor(tint);
        gui.image("/cc0/white_pixel.png", x, y, false);
        gui.imageColor(ColorRGBA.White);
    }

    private static void label(IGui gui, String text, float x, float y, Runnable action) {
        gui.text(text, x, y, (event, arg) -> {
            if (event == com.jme.igui.IGuiMouseEvent.MOUSE_PRESSED_LEFT) action.run();
            return true;
        });
    }

    private static final String CHUNKGEN = """
            // chunkBuild(x, y, z, seed) fills one 16³ chunk.
            // Chunk.set(localX, localY, localZ, blockId)
            function chunkBuild(x, y, z, seed) {
                for (var ix = 0; ix < 16; ix++) {
                    for (var iz = 0; iz < 16; iz++) {
                        Chunk.set(ix, 0, iz, 3);
                    }
                }
            }
            """;
}
