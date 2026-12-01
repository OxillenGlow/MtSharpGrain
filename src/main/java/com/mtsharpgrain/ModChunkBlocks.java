package com.mtsharpgrain;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chunk name ({@code Ck<X>y<Y>z<Z>}, same key {@link RenderManager} uses when
 * it detaches a chunk) to the blocks in that chunk that some pack is listening
 * for mesh or cull events. Replaced at the end of each mesh build.
 */
public final class ModChunkBlocks {

    private static final ConcurrentHashMap<String, List<ModBlockRef>> BY_CHUNK = new ConcurrentHashMap<>();
    /** Block ids that have at least one mesh or cull listener. */
    private static final Set<Integer> TRACKED = ConcurrentHashMap.newKeySet();

    private ModChunkBlocks() {}

    public static void track(int blockId) {
        TRACKED.add(blockId);
    }

    public static boolean tracks(int blockId) {
        return TRACKED.contains(blockId);
    }

    public static String key(int chunkX, int chunkY, int chunkZ) {
        return "Ck" + chunkX + "y" + chunkY + "z" + chunkZ;
    }

    public static String keyFromWorld(int worldX, int worldY, int worldZ) {
        return key(worldX >> 4, worldY >> 4, worldZ >> 4);
    }

    public static void replace(String chunkKey, List<ModBlockRef> blocks) {
        if (chunkKey == null) return;
        if (blocks == null || blocks.isEmpty()) {
            BY_CHUNK.remove(chunkKey);
            return;
        }
        BY_CHUNK.put(chunkKey, List.copyOf(blocks));
    }

    /** Drops the chunk entry. Empty list if this chunk was never indexed. */
    public static List<ModBlockRef> remove(String chunkKey) {
        var removed = BY_CHUNK.remove(chunkKey);
        return removed == null ? List.of() : removed;
    }

    /** Drops one world cell so a later chunk cull does not see a block already broken. */
    public static void removeBlock(int worldX, int worldY, int worldZ) {
        String chunkKey = keyFromWorld(worldX, worldY, worldZ);
        BY_CHUNK.computeIfPresent(chunkKey, (key, list) -> {
            var next = new ArrayList<ModBlockRef>(list.size());
            for (var block : list) {
                if (block.x() != worldX || block.y() != worldY || block.z() != worldZ) next.add(block);
            }
            return next.isEmpty() ? null : List.copyOf(next);
        });
    }
}
