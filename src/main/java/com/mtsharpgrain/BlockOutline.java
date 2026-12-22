package com.mtsharpgrain;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.debug.WireBox;
import com.jme3.scene.shape.Box;

/** White cell frame on the targeted block, plus a short flash when a cell changes. */
public final class BlockOutline {

    private final Geometry frame;
    private final Geometry flash;
    private final Vector3f flashBase = new Vector3f();
    private float flashTime;

    public BlockOutline(AssetManager assetManager, Node root) {
        frame = new Geometry("BlockOutline", new WireBox(0.505f, 0.505f, 0.505f));
        var line = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        line.setColor("Color", ColorRGBA.White);
        line.getAdditionalRenderState().setWireframe(true);
        frame.setMaterial(line);
        frame.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
        root.attachChild(frame);

        flash = new Geometry("PlaceFlash", new Box(0.5f, 0.5f, 0.5f));
        var glow = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        glow.setColor("Color", new ColorRGBA(1f, 0.85f, 0.4f, 0.35f));
        glow.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Alpha);
        flash.setMaterial(glow);
        flash.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Transparent);
        flash.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
        root.attachChild(flash);
    }

    public void update(Camera cam, BlockSelector selector, boolean show, float tpf) {
        if (flashTime > 0f) {
            flashTime -= Math.max(0f, tpf);
            float k = Math.max(0.05f, flashTime / 0.22f);
            flash.setLocalScale(k);
            flash.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
            if (flashTime <= 0f) {
                flash.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            }
        }
        if (!show || selector == null) {
            frame.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        var hit = selector.raycast();
        if (hit == null || !BlockSelector.isChunkHit(hit)) {
            frame.setCullHint(com.jme3.scene.Spatial.CullHint.Always);
            return;
        }
        var sel = selector.selectionFrom(hit, false);
        frame.setLocalTranslation(sel.x + 0.5f, sel.y + 0.5f, sel.z + 0.5f);
        frame.setCullHint(com.jme3.scene.Spatial.CullHint.Inherit);
    }

    public void reattach(Node root) {
        if (frame.getParent() == null) root.attachChild(frame);
        if (flash.getParent() == null) root.attachChild(flash);
    }

    public void burst(int x, int y, int z) {
        flashBase.set(x + 0.5f, y + 0.5f, z + 0.5f);
        flash.setLocalTranslation(flashBase);
        flash.setLocalScale(1f);
        flashTime = 0.22f;
    }
}
