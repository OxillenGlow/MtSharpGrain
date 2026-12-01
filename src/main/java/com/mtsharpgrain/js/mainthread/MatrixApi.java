package com.mtsharpgrain.js.mainthread;

import com.mtsharpgrain.node.DynamicBlockRegistry;
import com.mtsharpgrain.storage.BlockValuesStore;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Set;

/**
 * Exposed to JS as `Matrix`. Synchronous API (no EngineAccess enqueue).
 *
 * Methods:
 *   addNew(name, builderType, properties) -> int id
 *   setValue(x,y,z,key,value)
 *   getValue(x,y,z,key) -> string|null
 *   getBlockNameMod(id) -> [name, modPack] or null
 *   getProperties(name, modPack)
 *   setListener(blockId, event, fn)
 *
 * Mod pack name is inferred from the packName provided on construction.
 */
public final class MatrixApi {

    private final String packName;
    /** blockId -> event -> callbacks. Events: place, break, mesh, cull, left, right. */
    private final Map<Integer, Map<String, List<Value>>> listeners = new ConcurrentHashMap<>();
    private final Set<Integer> trackedBlockIds = ConcurrentHashMap.newKeySet();

    public MatrixApi(String packName) {
        this.packName = packName;
    }

    /**
     * New exported overload that accepts diffuse RGBA, specular RGBA and shininess.
     * JS callers can now call Matrix.addNew(name, builderType, propertiesJson,
     *   dr, dg, db, da, sr, sg, sb, sa, shininess)
     */
    @HostAccess.Export
    public int addNew(String name, String builderType, String propertiesJson,
                      double dr, double dg, double db, double da,
                      double sr, double sg, double sb, double sa,
                      double shininess) {
        DynamicBlockRegistry registry = DynamicBlockRegistry.getInstance();
        if (registry == null) throw new IllegalStateException("DynamicBlockRegistry not initialized");
        String b = builderType == null ? "Py" : builderType;
        String props = propertiesJson == null ? "" : propertiesJson;
        // HostAccess maps Double -> Float via JsApiBootstrap HostAccess rules; cast to float for storage.
        return registry.addIfAbsent(name, packName, b, props,
                (float) dr, (float) dg, (float) db, (float) da,
                (float) sr, (float) sg, (float) sb, (float) sa,
                (float) shininess);
    }

    @HostAccess.Export
    public void setValue(int x, int y, int z, String key, String value) {
        BlockValuesStore store = BlockValuesStore.getInstance();
        if (store == null) {
            System.err.println("[MatrixApi] BlockValuesStore not initialized");
            return;
        }
        try {
            store.setValue(x, y, z, key, value == null ? "" : value);
        } catch (Exception e) {
            System.err.println("[MatrixApi] failed to setValue: " + e.getMessage());
        }
    }

    @HostAccess.Export
    public String getValue(int x, int y, int z, String key) {
        BlockValuesStore store = BlockValuesStore.getInstance();
        if (store == null) return null;
        Optional<String> v = store.getValue(x, y, z, key);
        return v.orElse(null);
    }

    @HostAccess.Export
    public String[] getBlockNameMod(int id) {
        DynamicBlockRegistry registry = DynamicBlockRegistry.getInstance();
        if (registry == null) return null;
        var opt = registry.getById(id);
        if (opt.isPresent()) {
            var r = opt.get();
            return new String[]{ r.name(), r.modPack() };
        }
        // Fallback: built-in blocks: return default modpack "DEFAULT" with name from BlockRegistry if available
        try {
            var def = com.mtsharpgrain.node.BlockRegistry.get(id);
            if (def != null) {
                String name = "Block " + id;
                // no built-in "name" mapping available - return generic
                return new String[]{ name, "DEFAULT" };
            }
        } catch (Throwable t) {}
        return null;
    }

    @HostAccess.Export
    public String getProperties(String name, String modPack) {
        DynamicBlockRegistry registry = DynamicBlockRegistry.getInstance();
        if (registry == null) return "";
        String mp = modPack == null || modPack.isEmpty() ? packName : modPack;
        return registry.getProperties(name, mp).orElse("");
    }

    /**
     * Returns the numeric block ID for a dynamically-registered block name in the given mod pack.
     *
     * If {@code modPackName} is null or empty, this Matrix instance's {@code packName} is used.
     * The method returns a boxed {@code Integer} (or {@code null}) so callers can distinguish
     * "not found" / registry-unavailable from a valid numeric ID.
     *
     * Exported to JS as Matrix.getId(name, modPackName).
     *
     * @param name the block name as registered by the mod
     * @param modPackName optional mod pack name; when null/empty defaults to the pack associated with this Matrix
     * @return the block ID (negative dynamic ID) or {@code null} if not found or the dynamic registry isn't initialized
     */
    @HostAccess.Export
    public Integer getId(String name, String modPackName) {
        var registry = DynamicBlockRegistry.getInstance();
        if (registry == null) return null;
        String mp = (modPackName == null || modPackName.isEmpty()) ? packName : modPackName;
        return registry.getId(name, mp).orElse(null);
    }

    /**
     * Listen for one block id. {@code event} is
     * {@code place}, {@code break}, {@code mesh}, {@code cull}, {@code left}, or {@code right}.
     * place/break/mesh/cull call {@code fn(x, y, z, blockId)}.
     * left/right are clicks while this id is the held block and call
     * {@code fn(x, y, z, blockId, hasHit)} — {@code hasHit} is false when the click
     * did not land on a chunk, and x/y/z are then 0.
     * mesh fires after that chunk's mesh is attached. cull fires when the block is
     * broken or its chunk is unloaded.
     */
    @HostAccess.Export
    public void setListener(int blockId, String event, Object fn) {
        if (!(fn instanceof Value v) || !v.canExecute()) {
            throw new IllegalArgumentException("setListener expects a function");
        }
        String ev = normalize(event);
        listeners.computeIfAbsent(blockId, ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(ev, ignored -> new CopyOnWriteArrayList<>())
                .add(v);
        if (("mesh".equals(ev) || "cull".equals(ev)) && trackedBlockIds.add(blockId)) {
            com.mtsharpgrain.ModChunkBlocks.track(blockId);
        }
    }

    /** Releases the static chunk-index registrations when this pack context closes. */
    public void close() {
        for (Integer blockId : trackedBlockIds) {
            com.mtsharpgrain.ModChunkBlocks.untrack(blockId);
        }
        trackedBlockIds.clear();
        listeners.clear();
    }

    public void dispatch(String event, int blockId, int x, int y, int z) {
        var list = callbacks(blockId, event);
        if (list == null) return;
        for (Value fn : list) {
            try {
                fn.execute(x, y, z, blockId);
            } catch (Throwable t) {
                System.err.println("[MatrixApi] " + event + " listener failed: " + t.getMessage());
            }
        }
    }

    public void dispatchHand(String event, int blockId, boolean hasHit, int x, int y, int z) {
        var list = callbacks(blockId, event);
        if (list == null) return;
        for (Value fn : list) {
            try {
                fn.execute(x, y, z, blockId, hasHit);
            } catch (Throwable t) {
                System.err.println("[MatrixApi] " + event + " listener failed: " + t.getMessage());
            }
        }
    }

    private List<Value> callbacks(int blockId, String event) {
        var byEvent = listeners.get(blockId);
        if (byEvent == null) return null;
        return byEvent.get(event);
    }

    private static String normalize(String event) {
        if (event == null) throw new IllegalArgumentException("setListener event is required");
        return switch (event.toLowerCase()) {
            case "place", "break", "mesh", "cull", "left", "right" -> event.toLowerCase();
            default -> throw new IllegalArgumentException(
                    "setListener event must be place, break, mesh, cull, left, or right");
        };
    }
}
