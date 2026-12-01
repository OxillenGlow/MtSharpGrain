package com.mtsharpgrain.js.mainthread;

import com.jme3.asset.AssetManager;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.mtsharpgrain.RenderManager;
import com.mtsharpgrain.WorldAccess;
import com.mtsharpgrain.gui.Inventory;
import com.mtsharpgrain.js.BlockApi;
import com.mtsharpgrain.storage.WorldData;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CompletableFuture;

/**
 * Runtime for exactly one mod pack.
 *
 * <p>Background packs: context is owned by a virtual thread; work arrives via
 * {@link ModBridge}. MAIN-suffix packs ({@code mainThreadMode=true}): context
 * lives on the render thread, ticks use only the "Update" tag / optional
 * {@code update(tpf)}, and {@link EngineAccess} runs without enqueue because
 * the caller is already on the main thread.
 */
public final class JSModifier {

    private volatile JsApiBootstrap bootstrap;
    private volatile ModBridge bridge;
    private volatile Thread runtimeThread;
    private volatile boolean initialized;
    private volatile boolean failed;
    private ModPackManager ownerManager;
    private String packName;
    /** True when pack name ends with "MAIN" — runs on render thread, Update-only. */
    private final boolean mainThreadMode;
    private final ConcurrentLinkedQueue<PendingMessage> pendingMessages =
            new ConcurrentLinkedQueue<>();
    private TimerManager timerManager;
    private EngineAccess engineAccess;
    private volatile boolean contextClosed;
    private record PendingMessage(String data, String fromPack) {}

    public JSModifier(boolean mainThreadMode) {
        this.mainThreadMode = mainThreadMode;
    }

    /** Background (virtual-thread) packs use the no-arg constructor. */
    public JSModifier() {
        this(false);
    }

    public boolean isMainThreadMode() {
        return mainThreadMode;
    }

    /** Installs the mailbox before init so messages can be buffered during startup. */
    public void attachBridge(ModBridge bridge) {
        this.bridge = bridge;
    }

    public void init(AssetManager assetManager, Node rootNode, WorldAccess worldAccess,
                     RenderManager renderManager, Camera cam, Path packDir,
                     String packName, ModPackManager modPackManager,
                     Inventory inventory, EngineAccess engineAccess) {
        this.ownerManager = modPackManager;
        this.packName = packName;
        this.engineAccess = engineAccess;
        this.contextClosed = false;
        WorldAccessor worldAccessor = new RealWorldAccessor(worldAccess);
        BlockApi blockApi = new BlockApi(worldAccess, renderManager, engineAccess);
        this.timerManager = new TimerManager(bridge);
        JsApiBootstrap created = new JsApiBootstrap(
            assetManager, worldAccessor, blockApi, cam, rootNode, packDir,
            packName, modPackManager, inventory, engineAccess, timerManager,
            mainThreadMode, bridge,
            "ON".equals(WorldData.get("MODJAVA-" + packName, "OFF")));
        created.getNodeRegistry().registerFixed(0L, rootNode);
        bootstrap = created;
        initialized = true;
    }

    /** Evaluates one script. Must be called by this pack's owning virtual thread. */
    public void runJs(File scriptFile) throws IOException {
        requireRuntimeThread();
        if (!scriptFile.isFile()) {
            throw new IOException("Script file not found: " + scriptFile.getAbsolutePath());
        }
        try {
            bootstrap.getContext().eval(Source.newBuilder("js", scriptFile).build());
        } catch (PolyglotException e) {
            System.err.println("[JSModifier] error running script '" + scriptFile.getName()
                    + "': " + e.getMessage());
            throw e;
        }
    }

    /**
     * Runs the mailbox loop on the current virtual thread. The manager calls
     * this only after init() and alphabetical script loading have completed.
     */
    public void startMainLoop(ModBridge bridge) {
        this.bridge = bridge;
        this.runtimeThread = Thread.currentThread();
        try {
            // Messages received before init() or while scripts were loading must
            // be delivered only after all scripts have had a chance to define
            // onReceive(). This also keeps those callbacks on the owner thread.
            PendingMessage pending;
            while ((pending = pendingMessages.poll()) != null) {
                deliverMessageOnOwnerThread(pending.data(), pending.fromPack());
            }

            while (!bridge.shouldStop()) {
                Runnable task;
                try {
                    task = bridge.takeTask();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (bridge.isPoison(task)) break;
                try {
                    ownerManager.enterPack(packName);
                    task.run();
                } catch (Throwable error) {
                    System.err.println("[JSModifier] task failed: " + error.getMessage());
                } finally {
                    ownerManager.exitPack();
                }
            }
        } finally {
            closeContextOnOwnerThread();
        }
    }

    public CompletableFuture<Void> submitTick(float tpf, String tag) {
        return submit(() -> {
            bootstrap.getTickRegistry().tickTag(tpf, tag);
            callOptionalUpdate(tpf);
        });
    }

    public CompletableFuture<Void> submitTickAll(float tpf) {
        return submit(() -> {
            bootstrap.getTickRegistry().tick(tpf);
        });
    }

    /** Runs a tagged callback without invoking the optional per-frame update hook. */
    public CompletableFuture<Void> submitTaggedTick(float tpf, String tag) {
        return submit(() -> bootstrap.getTickRegistry().tickTag(tpf, tag));
    }

    private void callOptionalUpdate(float tpf) {
        Value update = bootstrap.getContext().getBindings("js").getMember("update");
        if (update != null && update.canExecute()) {
            try {
                update.execute(tpf);
            } catch (PolyglotException e) {
                System.err.println("[JSModifier] update() threw: " + e.getMessage());
            }
        }
    }

    public CompletableFuture<Boolean> validateBlockChange(int x, int y, int z, int blockId) {
        return submit(() -> bootstrap.getBlockChangeRegistry()
                .checkBlockChange(x, y, z, blockId));
    }

    /** Called only by this pack's owning virtual thread to avoid self-queue deadlock. */
    boolean validateBlockChangeOnOwnerThread(int x, int y, int z, int blockId) {
        requireRuntimeThread();
        return bootstrap.getBlockChangeRegistry().checkBlockChange(x, y, z, blockId);
    }

    void beginOwnerThread() {
        runtimeThread = Thread.currentThread();
        ownerManager.enterPack(packName);
    }

    void endOwnerThread() {
        if (ownerManager != null) ownerManager.exitPack();
    }

    public CompletableFuture<Void> deliverMessage(String data, String fromPack) {
        if (!initialized) {
            if (failed || bridge == null) {
                CompletableFuture<Void> rejected = new CompletableFuture<>();
                rejected.completeExceptionally(new IllegalStateException("Mod runtime is not ready"));
                return rejected;
            }
            pendingMessages.offer(new PendingMessage(data, fromPack));
            return CompletableFuture.completedFuture(null);
        }
        return submit(() -> {
            deliverMessageOnOwnerThread(data, fromPack);
        });
    }

    private void deliverMessageOnOwnerThread(String data, String fromPack) {
        requireRuntimeThread();
        Value fn = bootstrap.getContext().getBindings("js").getMember("onReceive");
        if (fn != null && fn.canExecute()) fn.execute(data, fromPack);
    }

    public CompletableFuture<Void> notifySpatialLeftClick(String name) {
        return submit(() -> bootstrap.getSpatialClickRegistry().notifyLeftClick(name));
    }

    public CompletableFuture<Void> notifySpatialRightClick(String name) {
        return submit(() -> bootstrap.getSpatialClickRegistry().notifyRightClick(name));
    }

    public CompletableFuture<Void> notifyGuiClick(float tpf, String tag) {
        return submit(() -> bootstrap.getTickRegistry().tickTag(tpf, tag));
    }

    private <T> CompletableFuture<T> submit(java.util.concurrent.Callable<T> callable) {
        if (mainThreadMode) {
            // MAIN packs: execute immediately on the render thread
            CompletableFuture<T> result = new CompletableFuture<>();
            try {
                requireRuntimeThread();
                ownerManager.enterPack(packName);
                try {
                    result.complete(callable.call());
                } finally {
                    ownerManager.exitPack();
                }
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
            return result;
        }
        ModBridge currentBridge = bridge;
        if (currentBridge == null || !initialized || failed) {
            CompletableFuture<T> rejected = new CompletableFuture<>();
            rejected.completeExceptionally(new IllegalStateException("Mod runtime is not ready"));
            return rejected;
        }
        return currentBridge.submitCallable(callable);
    }

    private CompletableFuture<Void> submit(Runnable task) {
        if (mainThreadMode) {
            return submit(() -> {
                task.run();
                return null;
            });
        }
        ModBridge currentBridge = bridge;
        if (currentBridge == null || !initialized || failed) {
            CompletableFuture<Void> rejected = new CompletableFuture<>();
            rejected.completeExceptionally(new IllegalStateException("Mod runtime is not ready"));
            return rejected;
        }
        return currentBridge.submitCallable(() -> {
            task.run();
            return null;
        });
    }

    /** Must run on this pack's Graal owner thread. */
    public void setJavaEnabledOnOwnerThread(boolean enabled) {
        requireRuntimeThread();
        JsApiBootstrap current = bootstrap;
        if (current != null && !contextClosed) current.getJavaApi().setEnabled(enabled);
    }

    public GuiApi getGuiApi() {
        JsApiBootstrap current = bootstrap;
        return current == null ? null : current.getGuiApi();
    }

    /** Render-thread-only Java GUI draw; it does not enter Graal. */
    public void draw(com.jme.igui.IGui gui) {
        GuiApi api = getGuiApi();
        if (api != null) api.draw(gui);
    }

    /** Render-thread-only GUI click drain; callbacks are queued to the pack. */
    public void processGuiClicks(float tpf) {
        GuiApi api = getGuiApi();
        if (api == null) return;
        for (String tag : api.drainClickedTags()) notifyGuiClick(tpf, tag);
    }

    /** Render-thread-only draw gate; it only changes Java GUI state. */
    public void setDraw(boolean draw) {
        GuiApi api = getGuiApi();
        if (api != null) api.setDraw(draw);
    }

    public boolean isInitialized() {
        return initialized && !failed;
    }

    public void markFailed() {
        failed = true;
    }

    public void shutdown() {
        ModBridge currentBridge = bridge;
        if (currentBridge != null) currentBridge.requestShutdown();
        Thread currentThread = runtimeThread;
        if (currentThread != null) currentThread.interrupt();
        if (timerManager != null) timerManager.shutdown();
        var current = bootstrap;
        if (current != null && current.getWsApi() != null) {
            current.getWsApi().shutdown();
        }
        // MAIN packs have no mailbox loop finalizer, so close their Context on
        // the render thread (or enqueue the close there).
        if (mainThreadMode && current != null && !contextClosed && engineAccess != null) {
            engineAccess.post(this::closeContextOnOwnerThread);
        }
    }

    /** Closes the API and Context on their owning thread. */
    private void closeContextOnOwnerThread() {
        if (contextClosed) return;
        JsApiBootstrap current = bootstrap;
        if (current == null) return;
        try {
            current.getDataApi().save();
        } catch (Throwable error) {
            System.err.println("[JSModifier] failed to save data: " + error.getMessage());
        }
        try {
            current.getJavaApi().close();
        } catch (Throwable error) {
            System.err.println("[JSModifier] failed to close Java API: " + error.getMessage());
        }
        try {
            current.getMatrixApi().close();
        } catch (Throwable error) {
            System.err.println("[JSModifier] failed to close Matrix API: " + error.getMessage());
        }
        try {
            current.getContext().close();
        } catch (Throwable error) {
            System.err.println("[JSModifier] failed to close context: " + error.getMessage());
        }
        contextClosed = true;
    }

    /** Closes a context when startup failed before the mailbox loop began. */
    void abortStartup() {
        closeContextOnOwnerThread();
    }

    private void requireRuntimeThread() {
        if (!initialized) throw new IllegalStateException("Mod runtime is not initialized");
        if (runtimeThread == null) return;
        if (Thread.currentThread() == runtimeThread) return;
        // MAIN packs may be entered from the render thread after bindMainThread()
        if (mainThreadMode && ownerManager != null && ownerManager.isRenderThread()) return;
        throw new IllegalStateException("Graal context accessed outside its owning mod thread");
    }

    /**
     * MAIN packs only: bind the Graal owner to the render thread after scripts
     * have been evaluated on that same thread.
     */
    public void bindMainThread() {
        if (!mainThreadMode) {
            throw new IllegalStateException("bindMainThread only valid for MAIN packs");
        }
        this.runtimeThread = Thread.currentThread();
        // Deliver any messages that arrived during script load
        PendingMessage pending;
        while ((pending = pendingMessages.poll()) != null) {
            try {
                deliverMessageOnOwnerThread(pending.data(), pending.fromPack());
            } catch (Throwable t) {
                System.err.println("[JSModifier] pending message failed: " + t.getMessage());
            }
        }
    }

    /**
     * MAIN packs only: invoke "Update"-tagged callbacks and optional top-level
     * {@code update(tpf)} directly on the render thread. No bridge, no enqueue.
     */
    public void runUpdateDirect(float tpf) {
        if (!mainThreadMode || !initialized || failed || bootstrap == null) return;
        requireRuntimeThread();
        try {
            ownerManager.enterPack(packName);
            bootstrap.getTickRegistry().tickTag(tpf, "Update");
            callOptionalUpdate(tpf);
        } catch (Throwable t) {
            System.err.println("[JSModifier] runUpdateDirect failed: " + t.getMessage());
        } finally {
            ownerManager.exitPack();
        }
    }

    /**
     * MAIN packs: drain mailbox tasks that arrived from background packs
     * (messages, block events). Called from the render-thread tick path.
     */
    public void drainBridgeOnMain() {
        if (!mainThreadMode || bridge == null || !initialized || failed) return;
        for (int i = 0; i < 64; i++) { // bounded drain per frame
            Runnable task = bridge.pollTask();
            if (task == null) break;
            if (bridge.isPoison(task)) {
                // ignore poison during normal play; shutdown handles close
                continue;
            }
            try {
                ownerManager.enterPack(packName);
                task.run();
            } catch (Throwable error) {
                System.err.println("[JSModifier] MAIN drain task failed: " + error.getMessage());
            } finally {
                ownerManager.exitPack();
            }
        }
    }

    /**
     * Called by ModPackManager on the owning mod's virtual thread (via ModBridge.submitTask)
     * to notify the pack of a block event that originated on the render/world thread.
     */
    public void notifyBlockEventFromManager(int worldX, int worldY, int worldZ, int blockId, String event) {
        // Must be running on the owner thread (ModBridge ensures that in the caller).
        if (bootstrap == null) return;
        try {
            // delegate to the per-pack block loader registry
            bootstrap.getBlockLoaderRegistry().notifyEvent(blockId, packName, event, worldX, worldY, worldZ);
        } catch (Throwable t) {
            System.err.println("[JSModifier] notifyBlockEventFromManager failed: " + t.getMessage());
        }
    }

    /** Dispatches Matrix listeners without ever entering a Graal context from a foreign thread. */
    public void notifyMatrixBlockEventFromManager(int worldX, int worldY, int worldZ,
                                                   int blockId, String event) {
        dispatchMatrixTask(() -> {
            if (bootstrap != null) {
                bootstrap.getMatrixApi().dispatch(event, blockId, worldX, worldY, worldZ);
            }
        });
    }

    /** Dispatches a held-item click listener on this pack's context-owning thread. */
    public void notifyMatrixHandEventFromManager(String event, int blockId, boolean hasHit,
                                                  int worldX, int worldY, int worldZ) {
        dispatchMatrixTask(() -> {
            if (bootstrap != null) {
                bootstrap.getMatrixApi().dispatchHand(event, blockId, hasHit, worldX, worldY, worldZ);
            }
        });
    }

    private void dispatchMatrixTask(Runnable task) {
        if (!initialized || failed || bootstrap == null) return;
        if (!mainThreadMode) {
            submit(task);
            return;
        }

        Runnable onMain = () -> {
            if (!initialized || failed || bootstrap == null) return;
            requireRuntimeThread();
            ownerManager.enterPack(packName);
            try {
                task.run();
            } catch (Throwable error) {
                System.err.println("[JSModifier] Matrix listener failed: " + error.getMessage());
            } finally {
                ownerManager.exitPack();
            }
        };
        if (engineAccess == null) return;
        if (engineAccess.isMainThread()) onMain.run();
        else engineAccess.post(onMain);
    }
}
