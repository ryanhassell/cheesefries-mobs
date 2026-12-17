package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;

class AdultMotionTests {
    static List<Float> snapshot(ModelPart root) {
        List<Float> out = new ArrayList<>();
        root.getAllParts().forEach(p -> out.addAll(List.of(p.x,p.y,p.z,p.xRot,p.yRot,p.zRot,
            p.xScale,p.yScale,p.zScale,p.visible ? 1f : 0f)));
        assertTrue(out.stream().allMatch(Float::isFinite));
        return out;
    }

    static <T extends Enum<T>> void cycle(ModelPart root, T initial, Consumer<T> animate) {
        animate.accept(initial);
        var rest = snapshot(root);
        boolean moved = false;
        for (var pose : initial.getDeclaringClass().getEnumConstants()) {
            animate.accept(pose);
            var once = snapshot(root);
            moved |= !once.equals(rest);
            animate.accept(pose);
            assertEquals(once, snapshot(root), pose + " accumulated a transform");
            animate.accept(initial);
            assertEquals(rest, snapshot(root), pose + " changed the next pose");
        }
        assertTrue(moved);
    }

    @Test void bigCat() {
        for (boolean cub : new boolean[]{true,false}) {
            var root = (cub ? SnowLeopardModel.createCubLayer() : SnowLeopardModel.createBodyLayer()).bakeRoot();
            var model = new SnowLeopardModel(root,cub);
            var s = new SnowLeopardRenderState();
            s.isBaby = cub;
            s.ageInTicks = 17;
            cycle(root,s.pose,p -> { s.pose = p; model.setupAnim(s); });
        }
    }

    @Test void ostrich() {
        var root = OstrichModel.createBodyLayer().bakeRoot();
        var model = new OstrichModel(root,false);
        var s = new OstrichRenderState();
        s.ageInTicks = 13;
        cycle(root,s.work,p -> { s.work = p; model.setupAnim(s); });
    }

    @Test void moose() {
        var root = MooseModel.createBodyLayer().bakeRoot();
        var model = new MooseModel(root);
        var s = new MooseRenderState();
        s.ageInTicks = 11;
        cycle(root,s.pose,p -> { s.pose = p; model.setupAnim(s); });
    }

    @Test void bison() {
        var root = BisonModel.createBodyLayer().bakeRoot();
        var model = new BisonModel(root,false);
        var s = new BisonRenderState();
        s.ageInTicks = 12;
        cycle(root,s.work,p -> { s.work = p; model.setupAnim(s); });
    }

    @Test void saiga() {
        var root = SaigaModel.createBodyLayer().bakeRoot();
        var model = new SaigaModel(root);
        var s = new SaigaRenderState();
        s.ageInTicks = 15;
        cycle(root,s.pose,p -> { s.pose = p; model.setupAnim(s); });
    }

    @Test void rhinoceros() {
        var root = RhinocerosModel.createBodyLayer().bakeRoot();
        var model = new RhinocerosModel(root,false);
        var s = new RhinocerosRenderState();
        s.ageInTicks = 12;
        cycle(root,s.work,p -> { s.work = p; model.setupAnim(s); });
    }

    @Test void penguinDisplaysHaveDifferentTiming() {
        var a = PenguinModel.Design.ADELIE;
        var b = PenguinModel.Design.EMPEROR;
        var ra = PenguinModel.createBodyLayer(a).bakeRoot();
        var rb = PenguinModel.createBodyLayer(b).bakeRoot();
        var small = new PenguinModel(ra,a);
        var large = new PenguinModel(rb,b);
        var s = new PenguinRenderState();
        s.upright = s.call = 1;
        s.individual = 0;
        s.callPhase = .125f;
        small.setupAnim(s);
        large.setupAnim(s);
        float tailA = ra.getChild("body").getChild("tail").yRot;
        float tailB = rb.getChild("body").getChild("tail").yRot;
        assertNotEquals(tailA,tailB,.01f);
        s.call = 0;
        small.setupAnim(s);
        large.setupAnim(s);
        assertEquals(ra.getChild("body").getChild("tail").yRot,
                     rb.getChild("body").getChild("tail").yRot,.00001f);
    }
}
