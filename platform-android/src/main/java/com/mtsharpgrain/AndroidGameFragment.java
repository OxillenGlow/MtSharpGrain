package com.mtsharpgrain;

import com.jme3.app.AndroidHarnessFragment;
import com.jme3.app.LegacyApplication;
import com.jme3.app.SimpleApplication;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Box;
import com.jme3.system.AppSettings;

/**
 * jME GLES host. Desktop {@code Main} is not on this classpath yet:
 * IGui still uses java.awt fonts and OsFileDrop imports LWJGL/GLFW.
 */
public class AndroidGameFragment extends AndroidHarnessFragment {
    @Override
    protected LegacyApplication createApplication() {
        var app = new SimpleApplication() {
            @Override
            public void simpleInitApp() {
                var box = new Geometry("marker", new Box(1, 1, 1));
                var mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
                mat.setColor("Color", ColorRGBA.Blue);
                box.setMaterial(mat);
                rootNode.attachChild(box);
                viewPort.setBackgroundColor(new ColorRGBA(0.05f, 0.05f, 0.08f, 1f));
            }
        };
        var settings = new AppSettings(true);
        settings.setTitle("MtSharpGrain");
        app.setSettings(settings);
        app.setShowSettings(false);
        return app;
    }
}
