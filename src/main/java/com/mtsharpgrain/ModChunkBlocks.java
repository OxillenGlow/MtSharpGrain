package com.mtsharpgrain;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Chunk name ({@code Ck<X>y<Y>z<Z>}, same key {@link RenderManager} uses when
 * it detaches a chunk) to the blocks in that chunk that some pack is listening
 * for mesh or cull events. Replaced at the end of each mesh build.
 */
public final class ModChunkBlocks {

    private static final ConcurrentHashMap<String, List<ModBlockRef>> BY_CHUNK = new ConcurrentHashMap<>();
    /** Block ids that have at least one mesh or cull listener. */
    private static final Set<Integer> TRACKED = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<Integer, AtomicInteger> TRACK_COUNTS = new ConcurrentHashMap<>();

    private ModChunkBlocks() {}

    /** Keeps an ID indexed while at least one live pack listens for mesh/cull. */
    public static void track(int blockId) {
        TRACK_COUNTS.compute(blockId, (id, count) -> {
            AtomicInteger next = count == null ? new AtomicInteger() : count;
            next.incrementAndGet();
            TRACKED.add(id);
            return next;
        });
    }

    /** Releases one pack's interest in an ID and prunes stale chunk refs when unused. */
    public static void untrack(int blockId) {
        AtomicBoolean becameUntracked = new AtomicBoolean(false);
        TRACK_COUNTS.compute(blockId, (id, count) -> {
            if (count == null || count.decrementAndGet() <= 0) {
                TRACKED.remove(id);
                becameUntracked.set(true);
                return null;
            }
            return count;
        });
        if (becameUntracked.get()) {
            BY_CHUNK.replaceAll((key, blocks) -> {
                var remaining = new ArrayList<ModBlockRef>(blocks.size());
                for (var block : blocks) {
                    if (block.id() != blockId) remaining.add(block);
                }
                return List.copyOf(remaining);
            });
            BY_CHUNK.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        }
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
        // A listener may have been removed while the mesh worker was building.
        var current = new ArrayList<ModBlockRef>(blocks.size());
        for (var block : blocks) {
            if (TRACKED.contains(block.id())) current.add(block);
        }
        if (current.isEmpty()) BY_CHUNK.remove(chunkKey);
        else BY_CHUNK.put(chunkKey, List.copyOf(current));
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
