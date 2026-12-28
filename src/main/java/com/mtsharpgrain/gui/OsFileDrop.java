package com.mtsharpgrain.gui;

import com.jme3.app.Application;
import com.jme3.system.lwjgl.LwjglWindow;
import org.lwjgl.sdl.SDL_Event;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.lwjgl.sdl.SDLEvents.SDL_EVENT_DROP_FILE;

/** OS drag-and-drop onto the game window. jME 3.10 uses SDL3 (not GLFW). */
public final class OsFileDrop {
    private OsFileDrop() {}

    private static final ConcurrentLinkedQueue<Path> QUEUE = new ConcurrentLinkedQueue<>();
    private static boolean installed;

    public static void install(Application app) {
        if (installed || app == null || !(app.getContext() instanceof LwjglWindow window)) return;
        window.registerSdlEventListener((SDL_Event event) -> {
            if (event.type() != SDL_EVENT_DROP_FILE) return;
            var name = event.drop().dataString();
            if (name != null && !name.isBlank()) QUEUE.add(Path.of(name));
        });
        installed = true;
    }

    public static List<Path> drain() {
        var out = new ArrayList<Path>();
        Path p;
        while ((p = QUEUE.poll()) != null) out.add(p);
        return out;
    }
}