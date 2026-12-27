package com.mtsharpgrain.gui;

import com.jme.igui.IGuiMouseEvent;
import com.jme.igui.extras.IGuiInputFields;
import com.jme.igui.extras.IGuiInputFieldsAppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.math.ColorRGBA;
import com.mtsharpgrain.node.BlockRegistry;
import com.mtsharpgrain.node.BlockRegistry.BlockDef;
import com.mtsharpgrain.Main;
import com.mtsharpgrain.js.mainthread.ModPackManager;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import java.nio.file.Files;
import java.nio.file.Paths;
import com.mtsharpgrain.storage.WorldData;

/**
 *
 * @author oxillenglow
 */
public class Master {
    // amount of block types (0..x inclusive => x+1 buttons)
    public static int x = 10;
    public static int blockType = 0;
    public static int pageStart = 1;
    public static boolean in;
    public static IGuiInputFields inputPlugin;
    public static Console console = new Console(20); // show up to 20 lines
    private static boolean opened=false;
    private static boolean openedI=false;
    public static String niceBlocks = "▁▂▃▄▅▆▇█";
    private static boolean hoverHome = false;
    private static boolean hoverMods = false;
    private static boolean hoverClose = false;
    private static boolean hoverHelp = false;
    private static boolean hoverGithub = false;
    private static boolean hoverWebsite = false;
    private static boolean hoverSettings = false;
    
    public static void init(SquareIGui gui, InputManager inputManager, AppStateManager stateManager){
   
        Master.inputPlugin = IGuiInputFieldsAppState.newPlugin(gui, inputManager, stateManager);
        
        
        console.setCommandHandler((String cmd) -> {
            System.out.println(cmd);
            switch (cmd) {
                case "/clear":
                    console.getLines().clear();
                    break;

                case "help":
                case "/help":
                    console.println("Commands: /clear, /help, !break x y z, !place x y z id, (any other will be ignored)");
                    break;
                default:
                    break;
            } 
        });
        
        // Force output to be captured
        System.out.println("=== CONSOLE CAPTURE ACTIVE ===");
        // Also manually add a line to the console (bypassing System.out)
        console.println("Console ready");
        console.println("Type /help for commands");
    }

    public static void tic(SquareIGui gui, ModPackManager modPackManager, Inventory inventory) {
        

        gui.textSize(0.022f);
        gui.textHAlign("center");
        gui.textVAlign("top");
        String path = GameState.guiState;

        if (path != null && (path.equals("launcher") || path.startsWith("launcher/"))) {
            Launcher.draw(gui);
            return;
        }
        
        gui.text(path, 0.5f, 1f, false);
        
        
        if ("play".equals(path)) {
            modPackManager.disableAllDrawing();
            inventory.drawMini(gui);
            drawBreakPercentage(gui);
            drawConsole(gui);
            gui.textSize(0.025f).textColor(ColorRGBA.Blue).textHAlign("right").textVAlign("top");
            gui.textScreen("Press [F] to exit full screen [Escape] to close game."+niceBlocks.charAt(((int) (System.currentTimeMillis()/100))%8), 0.9f, 1f);
        } else if ("home".equals(path)) {
            drawPersistentNav(gui, path);
            modPackManager.disableAllDrawing();
            drawBGandButtons(gui);
            drawSavedModsList(gui, modPackManager);
            inventory.draw(gui);
            drawConsole(gui);
        } else if ("home/files".equals(path)) {
            drawPersistentNav(gui, path);
            if (modPackManager != null) modPackManager.disableAllDrawing();
            if (com.mtsharpgrain.Main.worldDir != null) FileTree.useRoot(com.mtsharpgrain.Main.worldDir);
            FileTree.draw(gui, 0.46f, 0.46f, 0.88f, 0.78f);
        } else if ("home/modview".equals(path)) {
            drawPersistentNav(gui, path);
            modPackManager.disableAllDrawing();
            gui.textHAlign("center");
            gui.textVAlign("center");
            gui.imageSize(1.1f, 1f)
            .imageAlpha(true)
            .imageHAlign("left")
            .imageVAlign("center");
            gui.image("/self/bkg.png", 0f, 0.5f, false);
            drawModTable(com.mtsharpgrain.Main.worldname, gui, modPackManager);
            
        } else if (path.startsWith("home/modview/")) {
            drawPersistentNav(gui, path);
            gui.textHAlign("center");
            gui.textVAlign("center");
            
            gui.imageSize(1f, 0.9f)
            .imageAlpha(true)
            .imageHAlign("center")
            .imageVAlign("center");
            gui.image("/cc0/white_pixel.png", 0.5f, 0.5f, false);
            pixelPanel(gui, 0.5f, 0.5f, 0.92f, 0.82f, new ColorRGBA(0f, 0f, 0f, 0.24f));

            String packName = path.substring("home/modview/".length());
            drawModDetail(gui, modPackManager, packName);
            // The ONLY place a mod's own GuiApi elements are allowed to draw.
            modPackManager.setOnlyDrawing(packName);
        } else if ("home/settings".equals(path)) {
            drawPersistentNav(gui, path);
            if (modPackManager != null) modPackManager.disableAllDrawing();
            drawSettings(gui);
        } else if ("startscreen".equals(path)) {
            modPackManager.disableAllDrawing();
            drawStartScreen(gui);
        } else {
            // Unknown/stale path (e.g. saved from an old session) — fall back to home.
            GameState.navigateTo("home");
            drawSavedModsList(gui, modPackManager);
            modPackManager.disableAllDrawing();
            inventory.draw(gui);
        }
    }

    private static void drawPersistentNav(SquareIGui gui, String path) {
        float bx = 1.04f;
        float byHome  = 0.97f;
        float byMods  = 0.91f;
        float byClose = 0.85f;
        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.image("/self/HomeB.png", bx,  byHome, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_IN) {
                hoverHome = true;
            }
            if (event == IGuiMouseEvent.MOUSE_OUT) {
                hoverHome = false;
            }
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                GameState.navigateTo("home");
            }
            return true;
        });

        if (hoverHome) {
            tooltip(gui,"Home ▇█▇",bx, byHome);
        }
        
        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.image("/self/ModB.png", bx,  byMods, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_IN) {
                hoverMods = true;
            }
            if (event == IGuiMouseEvent.MOUSE_OUT) {
                hoverMods = false;
            }
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                GameState.navigateTo("home/modview");
            }
            return true;
        });

        if (hoverMods) {
            tooltip(gui,"Open simple mods manager",bx, byMods);
        }
        
        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.image("/self/X-closeB.png", bx, byClose, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_IN) {
                hoverClose = true;
            }
            if (event == IGuiMouseEvent.MOUSE_OUT) {
                hoverClose = false;
            }
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                FlyCamToggle.enterPlayMode();
            }
            return true;
        });

        if (hoverClose) {
            tooltip(gui,"Close/Return",bx, byClose);
        }

        // External links and help sit directly beneath the navigation controls.
        float byHelp = 0.79f;
        float byGithub = 0.73f;
        float byWebsite = 0.67f;

        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.image("/self/HelpB.png", bx, byHelp, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_IN) hoverHelp = true;
            if (event == IGuiMouseEvent.MOUSE_OUT) hoverHelp = false;
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                GameState.navigateTo("startscreen");
            }
            return true;
        });
        if (hoverHelp) tooltip(gui, "Help ?", bx, byHelp);

        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.image("/self/GithubB.png", bx, byGithub, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_IN) hoverGithub = true;
            if (event == IGuiMouseEvent.MOUSE_OUT) hoverGithub = false;
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                com.tools.AiGeneratedTools.openWebpage("https://github.com/OxillenGlow/MtSharpGrain");
                opened = true;
            }
            return true;
        });
        if (hoverGithub) tooltip(gui, opened ? "Opened!" : "Github source code", bx, byGithub);

        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.image("/self/WebsiteB.png", bx, byWebsite, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_IN) hoverWebsite = true;
            if (event == IGuiMouseEvent.MOUSE_OUT) hoverWebsite = false;
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                com.tools.AiGeneratedTools.openWebpage("https://oxillenglowdist.itch.io/mt-sharpgrain");
                openedI = true;
            }
            return true;
        });
        if (hoverWebsite) tooltip(gui, openedI ? "Opened!" : "Itch.io page", bx, byWebsite);

        // Sits with the right-hand button rail; opens the settings screen.
        float bySettings = 0.61f;
        gui.imageSize(0.05f, 0.05f).imageAlpha(true)
           .imageHAlign("center").imageVAlign("center");
        gui.image("/self/GearB.png", bx, bySettings, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_IN) hoverSettings = true;
            if (event == IGuiMouseEvent.MOUSE_OUT) hoverSettings = false;
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                GameState.navigateTo("home/settings");
            }
            return true;
        });
        if (hoverSettings) tooltip(gui, "Settings", bx, bySettings);
    }

    private static void pixelPanel(SquareIGui gui, float x, float y, float width, float height, ColorRGBA tint) {
        gui.imageSize(width, height).imageAlpha(true).imageHAlign("center").imageVAlign("center").imageColor(tint);
        gui.image("/cc0/white_pixel.png", x, y, false);
        gui.imageColor(ColorRGBA.White);
    }

    private static void drawBlockTypeSelector(SquareIGui gui) {
        gui.textHAlign("center");
        gui.textVAlign("bottom");

        float y = 0f; // bottom of screen

        // status/help line, sits just above the button row
        gui.textColor(ColorRGBA.White);
        gui.text("< -10 / +10 > to browse  |  Selected: [" + blockType + "]", 0.5f, y + 0.045f, null);
        
        float leftMargin = 0.05f;
        float rightMargin = 0.95f;

        // total slots: "< -10" + 10 numbers + "+10 >"
        int totalSlots = 12;
        float slotSpacing = (rightMargin - leftMargin) / (totalSlots - 1);

        // "< -10" clickable, shifts page down by 10
        gui.textColor(ColorRGBA.Blue);
        gui.text("< -10", leftMargin, y, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                pageStart -= 10;
            }
            return true;
        });

        // 10 number buttons for the current page
        for (int i = 0; i < 10; i++) {
            final int blockIndex = pageStart + i;
            float xpos = leftMargin + slotSpacing * (i + 1);

            BlockDef def = BlockRegistry.get(blockIndex);
            ColorRGBA color;
            try {
                color = def.diffuse();
            }catch(Exception e) {color = ColorRGBA.Black;}
            
            gui.textColor(color);

            String label = "[" + blockIndex + "]";
            gui.text(label, xpos, y, (event, arg) -> {
                if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                    blockType = blockIndex;
                }
                return true;
            });
        }

        // "+10 >" clickable, shifts page up by 10
        gui.textColor(ColorRGBA.Blue);
        gui.text("+10 >", rightMargin, y, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                pageStart += 10;
            }
            return true;
        });
    }
    
    private static void drawSettings(SquareIGui gui) {
        gui.imageColor(ColorRGBA.White);
        gui.imageSize(1.1f, 1f).imageAlpha(true).imageHAlign("left").imageVAlign("center");
        gui.image("/self/bkg.png", 0f, 0.5f, false);
        pixelPanel(gui, 0.46f, 0.52f, 0.78f, 0.50f, new ColorRGBA(0f, 0f, 0f, 0.42f));

        gui.textHAlign("center").textVAlign("center");
        gui.textSize(0.04f).textColor(ColorRGBA.White);
        gui.text("Settings", 0.46f, 0.70f, null);

        float yDist = 0.56f;
        gui.textSize(0.032f).textColor(ColorRGBA.Blue);
        gui.text("[-]", 0.16f, yDist, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) Main.setViewDistance(Main.VIEW_DISTANCE - 1);
            return true;
        });
        gui.textColor(ColorRGBA.White);
        gui.text("Render distance: " + Main.VIEW_DISTANCE, 0.46f, yDist, null);
        gui.textColor(ColorRGBA.Blue);
        gui.text("[+]", 0.76f, yDist, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) Main.setViewDistance(Main.VIEW_DISTANCE + 1);
            return true;
        });
        gui.textSize(0.018f).textColor(ColorRGBA.Gray);
        gui.text("chunks around you (1-9)", 0.46f, 0.50f, null);

        var on = Main.SUN_SHADOWS;
        gui.textSize(0.032f).textColor(on ? ColorRGBA.Green : ColorRGBA.Red);
        gui.text("Sun shadows: [" + (on ? "ON" : "OFF") + "]", 0.46f, 0.40f, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) Main.setSunShadowsEnabled(!Main.SUN_SHADOWS);
            return true;
        });
        gui.textSize(0.02f).textColor(ColorRGBA.Gray);
        gui.text(on ? "Shadow maps on. Looks better, costs frames."
                    : "Shadow pass off. No sun shadows, higher FPS.",
                0.46f, 0.33f, null);
    }
   
    // ── home/modview: table of mods with enable/disable ────────────────
    private static void drawModTable(String worldName, SquareIGui gui, ModPackManager modPackManager) {
        String effectiveWorldName = (worldName == null || worldName.isEmpty()) ? "my_world" : worldName;
        
        gui.textHAlign("left");
        gui.textVAlign("top");

        gui.textColor(ColorRGBA.White);
        pixelPanel(gui, 0.34f, 0.53f, 0.62f, 0.62f, new ColorRGBA(0f, 0f, 0f, 0.42f));
        gui.textSize(0.022f);

        gui.textColor(ColorRGBA.White);
        gui.text("Installed Mods:\n*click* on one to view it      press[Buttons] to disable", 0.05f, 0.85f, null);
        gui.textSize(0.022f);
        gui.textHAlign("right");
        gui.textVAlign("top");
        gui.textColor(ColorRGBA.Blue);
        gui.text("[Open mods folder]", 0.55f, 0.95f, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT && Main.worldDir != null) {
                com.tools.AiGeneratedTools.openFolder(Main.worldDir.resolve("mod"));
            }
            return true;
        });
        gui.textColor(ColorRGBA.Cyan);
        gui.text("[File tree]", 0.78f, 0.95f, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT && Main.worldDir != null) {
                FileTree.useRoot(Main.worldDir);
                FileTree.reveal(Main.worldDir.resolve("mod"));
                GameState.navigateTo("home/files");
            }
            return true;
        });
        gui.textSize(0.022f);
        gui.textHAlign("left");
        gui.textVAlign("top");
        
        float y = 0.75f;
        float rowSpacing = 0.03f;

        for (String packName : modPackManager.getSortedPackNames()) {
            boolean enabled = modPackManager.isEnabled(packName);

            gui.textColor(ColorRGBA.White);
            
            gui.text("- world/" + effectiveWorldName + "/mod/  " + packName, 0.01f, y, (event, arg) -> {
                if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                    GameState.navigateTo("home/modview/" + packName);
                }
                return true;
            });

            gui.textColor(ColorRGBA.Yellow);
            gui.text("[Reload mod]", 0.20f, y, (event, arg) -> {
                if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                    try {
                        modPackManager.reloadPack(packName);
                    } catch (IOException ex) {
                        System.err.println("Failed to reload pack '" + packName + "': " + ex.getMessage());
                    }
                }
                return true;
            });
            
            gui.textColor(enabled ? ColorRGBA.Green : ColorRGBA.Red);
            gui.text(enabled ? "[Enabled]" : "[Disabled]", 0.45f, y, (event, arg) -> {
                if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                    modPackManager.setEnabled(packName, !enabled);
                }
                return true;
            });

            boolean isSaved = modPackManager.isSaved(packName);
            gui.textColor(isSaved ? ColorRGBA.Yellow : ColorRGBA.Gray);
            gui.text(isSaved ? "[Saved]" : "[Save]", 0.65f, y, (event, arg) -> {
                if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                    modPackManager.setSaved(packName, !isSaved);
                }
                return true;
            });

            y -= rowSpacing;
        }
    }

    // ── home/modview/<pack>: the only place that pack's own GuiApi draws ──
    private static void drawModDetail(SquareIGui gui, ModPackManager modPackManager, String packName) {
        gui.textHAlign("left");
        gui.textVAlign("top");

        gui.textColor(ColorRGBA.White);

        float previousZ = gui.getZIndex();
        gui.zIndex(previousZ + 100f);
        
        gui.textSize(0.022f);
        gui.zIndex(previousZ);

        gui.textColor(ColorRGBA.White);
        gui.text("Viewing: " + packName, 0.05f, 0.88f, null);

        if (modPackManager.getMod(packName) == null) {
            gui.textColor(ColorRGBA.Red);
            gui.text("This mod pack no longer exists.", 0.05f, 0.80f, (event, arg) -> true);
        } else {
            boolean javaEnabled = modPackManager.isJavaEnabled(packName);
            gui.textColor(javaEnabled ? ColorRGBA.Green : ColorRGBA.Gray);
            gui.text("Allow Java: [" + (javaEnabled ? "ON" : "OFF") + "]", 0.05f, 0.80f, (event, arg) -> {
                if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                    modPackManager.setJavaEnabled(packName, !modPackManager.isJavaEnabled(packName));
                }
                return true;
            });
            gui.textColor(ColorRGBA.Cyan);
            gui.text("[File tree]", 0.40f, 0.80f, (event, arg) -> {
                if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT && Main.worldDir != null) {
                    var packDir = Main.worldDir.resolve("mod").resolve(packName);
                    FileTree.useRoot(Main.worldDir);
                    FileTree.reveal(packDir);
                    GameState.navigateTo("home/files");
                }
                return true;
            });
        }
    }
    
    private static void drawBGandButtons(SquareIGui gui) {
        gui.textHAlign("center");
        gui.textVAlign("center");
        gui.imageSize(1.1f, 1f)
            .imageAlpha(true)
            .imageHAlign("left")
            .imageVAlign("center");
            gui.image("/self/bkg.png", 0f, 0.5f, false);
        
        // Play image button; keep the existing /self/bkg.png background.
        gui.imageSize(0.28f, 0.12f).imageAlpha(true)
                .imageHAlign("center").imageVAlign("center");
        gui.image("/self/PlayB.png", 0.5f, 0.5f, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) FlyCamToggle.enterPlayMode();
            return true;
        });
        gui.textSize(0.02f).textColor(ColorRGBA.Cyan).textHAlign("center").textVAlign("center");
        gui.text("[File tree]", 0.5f, 0.38f, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT && Main.worldDir != null) {
                FileTree.useRoot(Main.worldDir);
                GameState.navigateTo("home/files");
            }
            return true;
        });
        gui.imageSize(1f, 0.9f);

    }

    // ── home: saved mods list, right side ───────────────────────────────
    private static void drawSavedModsList(SquareIGui gui, ModPackManager modPackManager) {
        gui.textHAlign("right");
        gui.textVAlign("top");

        gui.textColor(ColorRGBA.White);
        gui.textSize(0.03f);
        gui.text("Saved Mods:", 0.95f, 0.80f, null);

        gui.textSize(0.025f);
        float y = 0.70f;
        float rowSpacing = 0.023f;

        List<String> savedNames = modPackManager.getSavedPackNames();
        if (savedNames.isEmpty()) {
            gui.textColor(ColorRGBA.Gray);
            gui.text("(none)", 0.80f, y, null);
        } else {
            for (String packName : savedNames) {
                gui.textColor(ColorRGBA.Yellow);
                gui.text(packName, 0.95f, y, (event, arg) -> {
                    if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                        GameState.navigateTo("home/modview/" + packName);
                    }
                    return true;
                });
                y -= rowSpacing;
            }
        }
    
        gui.textSize(0.02f); // restore the size tic() set before this call
    }

    private static void drawBreakPercentage(SquareIGui gui) {
        if (!(com.mtsharpgrain.WorldAccess.percent == 0)){
            gui.textHAlign("center");
            gui.textVAlign("center");
            gui.textSize(0.04f);
            gui.textColor(ColorRGBA.fromRGBA255(0, 0, 0, 150));
            gui.textScreen(String.valueOf(niceBlocks.charAt(Math.min((int) (com.mtsharpgrain.WorldAccess.percent / 100.0 * 7), 7))), 0.5f, 0.45f, null);
            gui.textSize(0.025f);
            gui.textColor(ColorRGBA.Yellow);
            gui.textScreen("[breaking/placing]"+ com.mtsharpgrain.WorldAccess.percent +"%", 0.5f, 0.45f, null);
        }
    }
    
    static boolean showTerminal = false;
    
    private static void drawConsole(SquareIGui gui) {
        gui.textHAlign("right");
        gui.textVAlign("top");
        gui.textSize(0.02f);
        gui.zIndex(9999999);
        var terminalbtn = showTerminal? "[X - Close]": ("play".equals(GameState.guiState))?"":"[< Terminal]";
        gui.text(terminalbtn, 1f, 0.4f, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                showTerminal = !showTerminal;
            }
            return true;
        });
        gui.zIndex(0);
        if (!showTerminal) return;
        if (inputPlugin == null) {
            System.err.println("drawConsole: inputPlugin is null – call newPlugin() first!");
            return;
        }
        
        gui.textHAlign("left");
        gui.textVAlign("bottom");
        gui.textSize(0.01f);
        gui.textColor(ColorRGBA.Green);

        Object[] lines = console.getLines().toArray();
        float y = 0.07f;
        for (int i = lines.length - 1; i >= 0 && y < 0.36f; i--) {
            String line = lines[i].toString();
            int endIndex = Math.min(50, line.length());
            gui.text(line.substring(0, endIndex), 0.65f, y, false);
            y += 0.025f;
        }

        gui.textHAlign("left");
        gui.textVAlign("bottom");
        gui.textSize(0.08f);
        gui.textColor(Master.in?ColorRGBA.Yellow:ColorRGBA.Gray);

        // Key handler (updates the console buffer)
        Consumer<KeyInputEvent> keyHandler = e -> {
            if (!e.isPressed()) return;
            int keyCode = e.getKeyCode();
            if (keyCode == KeyInput.KEY_RETURN || keyCode == KeyInput.KEY_NUMPADENTER) {
                console.submit();
                return;
            }
            char c = e.getKeyChar();
            String cur = console.getCurrentInput();
            if (c == '\b') {
                if (cur.length() > 0)
                    console.setCurrentInput(cur.substring(0, cur.length() - 1));
            } else if (c >= 32 && c < 127) {
                console.setCurrentInput(cur + c);
            }
        };

        var flash = (Master.in && (System.currentTimeMillis() / 200) % 2 == 1) ? ">" : "";

        inputPlugin.input("______",
            0.65f, 0.01f,
            (mouse, bool) -> {
                if (mouse == IGuiMouseEvent.MOUSE_IN){
                    in = true;
                    return true;
                }
                    in = false;
                return false;
            },
            keyHandler,
            false
        );
        
        gui.textSize(0.02f);
    
        gui.text("YOU:"+console.getCurrentInput() + flash, 0.65f,0.03f, false);
        gui.zIndex(0f);
    }

    private static void drawStartScreen(SquareIGui gui) {
        // ── background image (fullscreen if present) ───────────────────────
        try {
            gui.imageSize(1f, 1f)
                .imageAlpha(true)
                .imageHAlign("center")
                .imageVAlign("center");
            gui.imageScreen("start.png", 0.5f, 0.5f);
        } catch (Exception e) {}

        // ── yellow text from start.txt ─────────────────────────────────────
        try {
            var worldDir = Main.worldDir;
            var txt = worldDir.resolve("start.txt");
            gui.textHAlign("center");
            gui.textVAlign("center");
            gui.textColor(ColorRGBA.Yellow);
            gui.textSize(0.025f);
            try {
                var lines = Files.readAllLines(txt);
                float y = 0.7f;
                for (var line : lines) {
                    gui.textScreen(line, 0.5f, y, null);
                    y -= 0.04f;
                }
            } catch (IOException e) {
                System.err.println("[startscreen] failed to read start.txt: " + e.getMessage());
            }
        } catch (Exception e){}

        // ── big red [ Play Now ] bottom-right ──────────────────────────────
        gui.textHAlign("right");
        gui.textVAlign("bottom");
        gui.textColor(ColorRGBA.Red);
        gui.textSize(0.05f);
        gui.textScreen("[ Play Now ]", 0.5f, 0.02f, (event, arg) -> {
            if (event == IGuiMouseEvent.MOUSE_PRESSED_LEFT) {
                WorldData.set("startScreened", "true");
                GameState.navigateTo("home");
            }
            return true;
        });
    }
    
    private static void tooltip(SquareIGui gui, String message, float x, float y) {
        float width = 0.025f + message.length() * 0.015f;
        pixelPanel(gui, x + width * 0.5f, y+0.005f, width, 0.052f, new ColorRGBA(0.08f, 0.10f, 0.13f, 0.96f));
        gui.textHAlign("left");
        gui.textVAlign("center");
        gui.textSize(0.025f);
        gui.textColor(ColorRGBA.White);
        gui.text(message, x + 0.012f, y, false);
    }
}
