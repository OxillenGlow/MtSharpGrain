package com.mtsharpgrain.gui;

import com.jme3.app.Application;
import com.jme3.system.lwjgl.LwjglWindow;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWDropCallback;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/** OS drag-and-drop onto the game window. GLFW allows one drop callback; jME 3.9 does not set one. */
public final class OsFileDrop {
    private OsFileDrop() {}

    private static final ConcurrentLinkedQueue<Path> QUEUE = new ConcurrentLinkedQueue<>();
    private static GLFWDropCallback callback;
    private static boolean installed;

    public static void install(Application app) {
        if (installed || app == null || !(app.getContext() instanceof LwjglWindow window)) return;
        var handle = window.getWindowHandle();
        if (handle == 0L) return;
        callback = GLFWDropCallback.create((win, count, names) -> {
            for (int i = 0; i < count; i++) {
                var name = GLFWDropCallback.getName(names, i);
                if (name != null && !name.isBlank()) QUEUE.add(Path.of(name));
            }
        });
        GLFW.glfwSetDropCallback(handle, callback);
        installed = true;
    }

    public static List<Path> drain() {
        var out = new ArrayList<Path>();
        Path p;
        while ((p = QUEUE.poll()) != null) out.add(p);
        return out;
    }
}
