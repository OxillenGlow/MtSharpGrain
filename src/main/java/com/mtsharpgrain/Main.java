package com.mtsharpgrain;

import com.jme3.input.MouseInput;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme.igui.IGui;
import com.jme3.asset.plugins.FileLocator;
import com.mtsharpgrain.gui.SquareIGui;
import com.jme3.app.SimpleApplication;
import com.jme3.math.Vector3f;
import com.jme3.renderer.RenderManager;
import com.jme3.math.ColorRGBA;
import com.jme3.system.AppSettings;
import com.jme3.scene.Spatial;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import com.jme3.util.SkyFactory;
import com.tools.AssetConverter;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.Files;
import com.mtsharpgrain.gui.GameState;
import com.mtsharpgrain.gui.WKeyTracker;
import com.mtsharpgrain.js.JsChunkGenerator;
import com.mtsharpgrain.js.mainthread.ModPackManager;
import com.mtsharpgrain.js.mainthread.EngineAccess;
import com.mtsharpgrain.node.Check;
import com.mtsharpgrain.node.OnPrintScript;
import com.mtsharpgrain.node.CommandListener;
import com.mtsharpgrain.storage.WorldData;
import com.mtsharpgrain.gui.Inventory;
import com.mtsharpgrain.gui.FileTree;
import com.mtsharpgrain.gui.OsFileDrop;
import com.mtsharpgrain.storage.WorldGit;
import static java.lang.System.out;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Locale;
import com.tools.SystemStats;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.shadow.DirectionalLightShadowRenderer;
import java.util.Properties;

public class Main extends SimpleApplication {

    public static String version = "v0.2.0(beta?)";
    public static int VIEW_DISTANCE = 6;
    /** False removes the sun shadow renderer so the shadow passes do not run. */
    public static boolean SUN_SHADOWS = true;
    private DirectionalLightShadowRenderer sunShadows;
    private com.mtsharpgrain.RenderManager renderManagermg;
    private BlockSelector blockSelector;
    private WorldAccess worldAccess;
    private com.mtsharpgrain.node.Check check;
    public static final float ZONE_SIZE = 100f;
    private Sun sunObject;
    private Inventory inventory;
    private EngineAccess engineAccess;
    public static String worldname;
    /** Absolute world folder: ~/.mtsharpgrain/worlds/<worldname> */
    public static Path worldDir;
    private Thread vThread;

    private JsChunkGenerator chunkGen;

    private static final long WORLD_SEED = 1234L;

    private static final float BASE_FOV = 85f;
    private static final float SPRINT_FOV = 97f;
    private static final float FOV_LERP_SPEED = 4f;
    private float currentFov = BASE_FOV;
    private WKeyTracker wKeyTracker;
    public static Main INSTANCE;
    private boolean loaded;
    private String pendingPath;
    private SquareIGui gui;
    private ModPackManager modPackManager;
    private Atmosphere atmosphere;
    private BlockOutline blockOutline;
    private PlayFeel playFeel;
    private float statsRefreshTimer;
    private String statsLine = "FPS: --  CPU: --  RAM: --  Screen: --";
    
    
    public static void main(String[] args) {
        AppSettings settings = new AppSettings(true);
        settings.setFullscreen(false);
        settings.setResolution(1280, 720);
        settings.setTitle("MtSharpGrain-" + version);
        settings.setResizable(true);
        settings.setSamples(4);
        // jME 3.10 default is ANGLE GLES3; set explicitly to match the Initializer desktop launcher
        settings.setRenderer(AppSettings.ANGLE_GLES3);
        //settings.setIcons(loadWindowIcons()); this is just weird, it blacks out the game on my computer
        var app = new Main();
        app.setSettings(settings);
        app.setShowSettings(false);
        app.start();
    }

    /** Window / taskbar icons (16, 32, 128). Missing sizes are skipped. */
    private static BufferedImage[] loadWindowIcons() {
        List<BufferedImage> icons = new ArrayList<>();
        for (var size : new int[] {16, 32, 128}) {
            var path = "/Icons/icon-" + size + ".png";
            try (InputStream in = Main.class.getResourceAsStream(path)) {
                if (in != null) {
                    icons.add(ImageIO.read(in));
                }
            } catch (IOException e) {
                System.err.println("Failed to load window icon " + path + ": " + e.getMessage());
            }
        }
        return icons.toArray(BufferedImage[]::new);
    }

    @Override
    public void simpleInitApp() {
        out.println("here2");
        INSTANCE = this;
        loaded = false;
        GameState.guiState = "launcher";

        gui = SquareIGui.create(assetManager, stateManager, inputManager, guiNode, cam.getWidth(), cam.getHeight());
        gui.textFont("DotGothic16/DotGothic16.fnt");
        gui.textFontStyle("bold");
        gui.textSize(0.02f).textColor(ColorRGBA.Blue).textHAlign("right").textVAlign("bottom");
        gui.textScreen("MtSharpGrain-" + version, 1f, 0.045f, true);

        gui.imageSize(0.06f, 0.06f).imageAlpha(true)
                .imageHAlign("center").imageVAlign("center");
        gui.imageScreen("stuff/pointers.blue_4.png", .5f, .5f, true);

        GameState.setModes(false, false);
        float aspectRatio = (float) cam.getWidth() / (float) cam.getHeight();
        cam.setFrustumPerspective(BASE_FOV, aspectRatio, 0.5f, 180.0f);
        currentFov = BASE_FOV;

        TestInit.init(rootNode, flyCam, assetManager, inputManager);

        flyCam.setEnabled(false);
        flyCam.setRotationSpeed(flyCam.getRotationSpeed() * 1.5f);
        flyCam.setMoveSpeed(flyCam.getMoveSpeed() * 5f);
        inputManager.setCursorVisible(true);

        wKeyTracker = new WKeyTracker(inputManager);

        this.sunObject = new Sun(assetManager, rootNode);
        // 2 Hz discrete angle steps on a background thread; pose applied via enqueue
        sunObject.startTicker(this, () -> {
            if (loaded) {
                return cam.getLocation().subtract(rootNode.getLocalTranslation());
            }
            return cam.getLocation();
        });
        loadClientSettings();
        applySunShadows();

        atmosphere = new Atmosphere();
        atmosphere.attach(this, rootNode);
        blockOutline = new BlockOutline(assetManager, rootNode);
        playFeel = new PlayFeel();
        playFeel.attach(inputManager);

        viewPort.setBackgroundColor(new ColorRGBA(247 / 1000f, 45 / 1000f, 0f, 1f));

        try {
            Spatial sky = SkyFactory.createSky(assetManager, "/SkyBox.png", SkyFactory.EnvMapType.EquirectMap);
            sky.setName("sky");
            rootNode.attachChild(sky);
        } catch (Exception e) {
            System.err.println("Failed to load skybox: " + e.getMessage());
            e.printStackTrace();
        }

        com.mtsharpgrain.gui.Master.init(gui, inputManager, stateManager);
        FileTree.installInput(inputManager);
        OsFileDrop.install(this);
    }

    public void enterWorld(String name, String thenPath) {
        if (loaded) leaveWorld();

        worldname = com.mtsharpgrain.storage.WorldGit.sanitize(name);
        worldDir = com.mtsharpgrain.storage.WorldGit.worldDir(worldname);
        System.out.println("World dir: " + worldDir.toAbsolutePath());
        assetManager.registerLocator(worldDir.toString(), FileLocator.class);

        extractFiles(worldDir);
        WorldData.init(worldDir);

        try {
            chunkGen = new JsChunkGenerator(worldDir.resolve("chunkgen.js").toFile(), worldDir);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load chunkgen.js", e);
        }

        blockSelector = new BlockSelector(cam, rootNode);
        worldAccess = new WorldAccess(worldDir.toString(), chunkGen, WORLD_SEED);
        inventory = new Inventory(worldDir.toString());
        worldAccess.setInventory(inventory);
        var player = new Player();
        this.renderManagermg = new com.mtsharpgrain.RenderManager(
                worldAccess, rootNode, assetManager, player, this, chunkGen, WORLD_SEED);
        worldAccess.setRenderManager(this.renderManagermg);

        var printScript = new OnPrintScript();
        printScript.attach();
        var commandListener = new CommandListener(worldAccess, renderManagermg);
        printScript.addListener(commandListener);

        check = new Check(worldAccess, blockSelector, inventory);
        check.setBlockOutline(blockOutline);
        if (!inputManager.hasMapping(Check.MOUSE_LEFT)) {
            inputManager.addMapping(Check.MOUSE_LEFT, new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
            inputManager.addMapping(Check.MOUSE_RIGHT, new MouseButtonTrigger(MouseInput.BUTTON_RIGHT));
            inputManager.addListener(check, Check.MOUSE_LEFT, Check.MOUSE_RIGHT);
        }

        Vector3f spawn = new Vector3f(10000f, 16f, 0f);
        cam.setLocation(spawn);
        player.setWorldPosition(spawn);

        modPackManager = new com.mtsharpgrain.js.mainthread.ModPackManager();
        engineAccess = new EngineAccess(this);
        modPackManager.setEngineAccess(engineAccess);
        worldAccess.addModifier(modPackManager);
        try {
            modPackManager.loadAll(worldDir.resolve("mod"), assetManager, rootNode,
                    worldAccess, renderManagermg, cam, inventory);
        } catch (IOException ex) {
            Logger.getLogger(Main.class.getName()).log(Level.SEVERE, "Failed to load mod packs", ex);
        }
        check.setModPackManager(modPackManager);

        this.vThread = Thread.ofVirtual().start(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                worldAccess.processPendingBlockChanges();
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });

        loaded = true;
        if (playFeel != null) playFeel.setWorld(worldAccess);
        if (blockOutline != null) blockOutline.reattach(rootNode);
        var alreadySeen = "true".equals(WorldData.get("startScreened"));
        var hasIntro = Files.exists(worldDir.resolve("start.txt")) || Files.exists(worldDir.resolve("start.png"));
        if (!alreadySeen && hasIntro && "home".equals(thenPath)) {
            GameState.guiState = "startscreen";
        } else {
                GameState.navigateTo(thenPath);
        }
        if (sunObject != null) sunObject.loadTime();
    } 
    
    public boolean isWPressed() {
        return wKeyTracker != null && wKeyTracker.isPressed();
    }

    @Override
    public void simpleUpdate(float tpf) {
        FileTree.ingest(OsFileDrop.drain());
        FileTree.frame();

        if (gui == null) return;
        if (!loaded) {
            com.mtsharpgrain.gui.Master.tic(gui, null, null);
            drawSystemStats(tpf);
            // angle advanced by ticker; only re-pose so cube follows camera
            if (sunObject != null) sunObject.applyPose(cam.getLocation());
            if (atmosphere != null && sunObject != null) atmosphere.apply(sunObject.getAngleDeg());
            return;
        }

        Vector3f camPos = cam.getLocation();
        Vector3f shift = new Vector3f(
            (float) (Math.floor(camPos.x / ZONE_SIZE) * ZONE_SIZE),
            0,
            (float) (Math.floor(camPos.z / ZONE_SIZE) * ZONE_SIZE)
        );

        if (!shift.equals(Vector3f.ZERO)) {
            rootNode.getLocalTranslation().subtractLocal(shift);
            rootNode.setLocalTranslation(rootNode.getLocalTranslation());
            cam.setLocation(camPos.subtract(shift));
        }

        com.mtsharpgrain.gui.Master.tic(gui, modPackManager, inventory);
        drawSystemStats(tpf);
        for (int[] change : worldAccess.drainCommittedChanges()) {
            renderManagermg.onBlockChanged(change[0], change[1], change[2]);
            if (blockOutline != null) blockOutline.burst(change[0], change[1], change[2]);
        }
        Vector3f trueWorldPos = cam.getLocation().subtract(rootNode.getLocalTranslation());
        renderManagermg.tick(trueWorldPos.x, trueWorldPos.y, trueWorldPos.z);
        if (playFeel != null) playFeel.update(cam, rootNode, tpf);
        if (blockOutline != null && blockSelector != null) {
            blockOutline.update(cam, blockSelector, com.mtsharpgrain.gui.GameState.isOkPlace(), tpf);
        }
        modPackManager.tick(tpf, "Update");
        modPackManager.draw(gui);
        modPackManager.processGuiClicks(tpf);

        // angle advanced by ticker; only re-pose so cube follows player
        sunObject.applyPose(trueWorldPos);
        if (atmosphere != null) atmosphere.apply(sunObject.getAngleDeg());

        boolean isMovingFast = isWPressed();
        float targetFov = isMovingFast ? SPRINT_FOV : BASE_FOV;
        currentFov += (targetFov - currentFov) * Math.min(1f, tpf * FOV_LERP_SPEED);
        float aspect = (float) cam.getWidth() / (float) cam.getHeight();
        cam.setFrustumPerspective(currentFov, aspect, 0.5f, 1200.0f);
    }

    private void drawSystemStats(float tpf) {
        statsRefreshTimer += tpf;
        if (statsRefreshTimer >= 0.25f) {
            float fps = tpf > 0f ? 1f / tpf : 0f;
            float cpu = SystemStats.processCpuPercent();
            String cpuText = cpu < 0f ? "--" : String.format(Locale.ROOT, "%.0f%%", cpu);
            int packs = modPackManager == null ? 0 : modPackManager.getSortedPackNames().size();
            String walk = (playFeel != null && playFeel.isWalking()) ? "walk" : "fly";
            statsLine = String.format(Locale.ROOT,
                    "fps: %.0f  cpu: %s  ram: %d/%d MB  %s  mods: %d   G walk  H home  R return",
                    fps, cpuText, SystemStats.usedRamMb(), SystemStats.totalRamMb(),
                    walk, packs);
            statsRefreshTimer = 0f;
        }

        gui.textFontStyle("bold");
        gui.textSize(0.022f).textColor(ColorRGBA.White)
                .textHAlign("right").textVAlign("bottom");
        gui.textScreen(statsLine, 1f, 0.012f);
    }

    @Override
    public void simpleRender(RenderManager rm) {}

    @Override
    public void reshape(int width, int height) {
        super.reshape(width, height);
        if (cam == null) return;
        float aspectRatio = (float) width / height;
        cam.setFrustumPerspective(BASE_FOV, aspectRatio, 0.5f, 1200.0f);
        currentFov = BASE_FOV;
        // Recreate the input plugin after the GUI delegate. App states render in
        // attachment order, so the input plugin must run after the new GUI delegate
        // has updated each field's mouse-over state.
        if (com.mtsharpgrain.gui.Master.inputPlugin != null) {
            com.mtsharpgrain.gui.Master.inputPlugin.destroy();
            com.mtsharpgrain.gui.Master.inputPlugin = null;
        }

        if (gui instanceof SquareIGui square) {
            square.reshape(width, height);
        } else if (gui != null) {
            gui.destroy();
            gui = SquareIGui.create(assetManager, stateManager, inputManager, guiNode, width, height);
        }

        if (gui != null) {
            com.mtsharpgrain.gui.Master.inputPlugin =
                    com.jme.igui.extras.IGuiInputFieldsAppState.newPlugin(gui, inputManager, stateManager);
        }
        gui.textFont("DotGothic16/DotGothic16.fnt");
        gui.textFontStyle("bold");
        gui.textSize(0.02f).textColor(ColorRGBA.Blue).textHAlign("right").textVAlign("bottom");
        gui.textScreen("MtSharpGrain-" + version, 1f, 0.045f, true);
        gui.textSize(0.02f).textColor(ColorRGBA.White).textHAlign("center").textVAlign("top");
        gui.text("Press [F] to exit full screen [Escape] to close game.", 0.5f, 1f, true);
        gui.imageSize(0.06f, 0.06f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.imageScreen("stuff/pointers.blue_4.png", .5f, .5f, true);

    }
    
    @Override
    public void destroy() {
        if (sunObject != null) {
            sunObject.stopTicker();
            // always attempt save; saveTime no-ops when worldDir == null
            sunObject.saveTime();
        }
        if (modPackManager != null) modPackManager.onClose();
        if (vThread != null) {
            vThread.interrupt();
            try {
                vThread.join(500); // don't hang the exit
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            vThread = null;
        }
        if (worldAccess != null) worldAccess.saveAll();
        if (chunkGen != null) {
            try {
                chunkGen.close();
            } catch (Exception e) {
                System.err.println("[Main] chunkGen.close(): " + e.getMessage());
            }
        }
        if (inventory != null) inventory.onClose();
        super.destroy();
    }

    private static Path resolveWorldDir(String name) {
        var dir = Paths.get(System.getProperty("user.home"), ".mtsharpgrain", "worlds", name);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new RuntimeException("Cannot create world dir: " + dir, e);
        }
        return dir;
    }

    private void extractFiles(Path dir) {
        try {
            AssetConverter.extract("/chunkgen.js", dir.resolve("chunkgen.js").toString());
            AssetConverter.extract("/mods/blocktrailmod.js", dir.resolve("mod/BlockTrail/blocktrailmod.js").toString());
            AssetConverter.extract("/mods/426.js", dir.resolve("mod/GeoHasher/426.js").toString());
            AssetConverter.extract("/mods/bridge.js", dir.resolve("mod/MakeBridges/bridge.js").toString());
            AssetConverter.extract("/mods/confetti.js", dir.resolve("mod/Confetti-MAIN/confetti.js").toString());
            AssetConverter.extract("/mods/teleport.js", dir.resolve("mod/Home-Teleporter/teleport.js").toString());
            AssetConverter.extract("/mods/SurvivalFramework/03_death.js", dir.resolve("mod/LFT-SurvivalSys/death.js").toString());
            AssetConverter.extract("/mods/SurvivalFramework/05_location.js", dir.resolve("mod/LFT-SurvivalSys/location.js").toString());
            AssetConverter.extract("/mods/orbs.js", dir.resolve("mod/Lights/orbs.js").toString());
            AssetConverter.extract("/mods/platform.js", dir.resolve("mod/Platforms/platform.js").toString());
            AssetConverter.extract("/mods/status.js", dir.resolve("mod/LFT-SurvivalSys/status.js").toString());
            AssetConverter.extract("/stuff/start.txt", dir.resolve("start.txt").toString());
            AssetConverter.extract("/stuff/start.png", dir.resolve("start.png").toString());
            AssetConverter.extract("/mods/nostrFinder.js", dir.resolve("mod/Mtsharpgrain-Chatroom-MAIN/nostr.js").toString());
            AssetConverter.extract("/mods/rpg.js", dir.resolve("mod/RPGs/rpg.js").toString());
            AssetConverter.extract("/mods/Lights-MAIN/lights.js", dir.resolve("mod/Lights-MAIN/lights.js").toString());
            // Fun example mods
            AssetConverter.extract("/mods/petCube/main.js", dir.resolve("mod/PetCube/main.js").toString());
            AssetConverter.extract("/mods/creativeInventory/main.js", dir.resolve("mod/CreativeInventory/main.js").toString());
            AssetConverter.extract("/mods/starHunt/main.js", dir.resolve("mod/StarHunt/main.js").toString());
            AssetConverter.extract("/mods/colorTrail/main.js", dir.resolve("mod/ColorTrail/main.js").toString());
            var npcs = dir.resolve("mod/npcs-MAIN");
            for (var name : java.util.List.of(
                    "simple_npcs.js",
                    "npc_drone.js",
                    "npc_attack_drone.js",
                    "npc_bomber.js",
                    "npc_rover.js",
                    "npc_blob.js",
                    "npc_lantern_wisp.js",
                    "npc_moth.js",
                    "npc_stair_beetle.js",
                    "npc_crystal_sentry.js",
                    "npc_miner_bot.js",
                    "npc_shadow_skitter.js")) {
                AssetConverter.extract("/mods/npcs/" + name, npcs.resolve(name).toString());
            }
            System.out.println("Extracted files → " + dir.toAbsolutePath());
        } catch (IOException ex) {
            out.println(ex);
            throw new RuntimeException("Failed extracting world files to " + dir, ex);
        }
    }

    public void leaveWorld() {
        if (!loaded) return;
        if (worldAccess != null) worldAccess.saveAll();
        if (chunkGen != null) {
            try { chunkGen.close(); } catch (Exception ignored) {}
        }
        if (vThread != null) vThread.interrupt();
        if (sunObject != null) sunObject.saveTime();
        if (modPackManager != null) modPackManager.onClose();
        if (inventory != null) inventory.onClose();
        rootNode.detachAllChildren();
        worldAccess = null;
        chunkGen = null;
        modPackManager = null;
        inventory = null;
        renderManagermg = null;
        ChunkMeshBuilder.clearMaterialCache();
        if (playFeel != null) playFeel.setWorld(null);
        loaded = false;
        worldDir = null;
        GameState.navigateTo("launcher");
    }

    /** Chunk radius around the player. Clamped to the same 1..9 range the settings screen uses. */
    public static void setViewDistance(int distance) {
        VIEW_DISTANCE = Math.clamp(distance, 1, 9);
        saveClientSettings();
    }

    /**
     * Turn sun shadow maps on or off. Off drops the {@link DirectionalLightShadowRenderer}
     * from the viewport (no shadow-map passes) and stops the scene inheriting cast/receive.
     */
    public static void setSunShadowsEnabled(boolean enabled) {
        SUN_SHADOWS = enabled;
        saveClientSettings();
        if (INSTANCE != null) INSTANCE.applySunShadows();
    }

    private void applySunShadows() {
        if (SUN_SHADOWS) {
            if (sunShadows == null) {
                var dlsr = new DirectionalLightShadowRenderer(assetManager, 2048, 2);
                dlsr.setLight(sunObject.getLight());
                dlsr.setShadowZExtend(200f);
                dlsr.setShadowZFadeLength(20f);
                viewPort.addProcessor(dlsr);
                sunShadows = dlsr;
            }
            rootNode.setShadowMode(ShadowMode.CastAndReceive);
        } else {
            if (sunShadows != null) {
                viewPort.removeProcessor(sunShadows);
                sunShadows = null;
            }
            rootNode.setShadowMode(ShadowMode.Off);
        }
    }

    private static Path clientSettingsPath() {
        return Path.of(System.getProperty("user.home"), ".mtsharpgrain", "client.properties");
    }

    private static void loadClientSettings() {
        var file = clientSettingsPath();
        if (!Files.exists(file)) return;
        var props = new Properties();
        try (var in = Files.newInputStream(file)) {
            props.load(in);
        } catch (IOException e) {
            System.err.println("[Main] client settings: " + e.getMessage());
            return;
        }
        var rawDist = props.getProperty("viewDistance");
        if (rawDist != null) {
            try {
                VIEW_DISTANCE = Math.clamp(Integer.parseInt(rawDist.trim()), 1, 9);
            } catch (NumberFormatException e) {
                System.err.println("[Main] bad viewDistance: " + rawDist);
            }
        }
        var rawShadows = props.getProperty("sunShadows");
        if (rawShadows != null) SUN_SHADOWS = Boolean.parseBoolean(rawShadows.trim());
    }

    private static void saveClientSettings() {
        var file = clientSettingsPath();
        var props = new Properties();
        props.setProperty("viewDistance", Integer.toString(VIEW_DISTANCE));
        props.setProperty("sunShadows", Boolean.toString(SUN_SHADOWS));
        try {
            Files.createDirectories(file.getParent());
            try (var out = Files.newOutputStream(file)) {
                props.store(out, "MtSharpGrain client");
            }
        } catch (IOException e) {
            System.err.println("[Main] client settings save: " + e.getMessage());
        }
    }
}
