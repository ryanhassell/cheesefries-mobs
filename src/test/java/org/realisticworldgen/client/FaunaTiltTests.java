package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Unit;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FaunaTiltTests {
    @Test void automaticAnglesDriftAndManualLimits() {
        assertEquals(45f, FaunaStudyView.openingPitch("manta_ray", "black"));
        assertEquals(-50f, FaunaStudyView.openingPitch("manta_ray", "shiny"));
        assertEquals(-42f, FaunaStudyView.openingPitch("whale", "warm"));
        assertEquals(-42f, FaunaStudyView.openingPitch("painted_turtle", "pale"));
        assertEquals(14f, FaunaStudyView.openingPitch("duck", "base"));
        assertEquals(35f, FaunaStudyView.openingPitch("duck", "field_a"));
        assertEquals(14f, FaunaStudyView.openingPitch("komodo_dragon", "base"));
        assertEquals(-50f, FaunaStudyView.openingPitch("komodo_dragon", "field_a"));
        assertEquals(45f, FaunaStudyView.openingPitch("crested_porcupine", "field_a"));
        assertEquals(14f, FaunaStudyView.openingPitch("crested_porcupine", "base"));
        assertEquals(55f, FaunaStudyView.openingPitch("crab", "field_a"));
        assertEquals(14f, FaunaStudyView.openingPitch("crab", "base"));
        assertEquals(-52f, FaunaStudyView.openingPitch("mole", "field_a"));
        assertEquals(14f, FaunaStudyView.openingPitch("mole", "base"));
        assertEquals(-42f, FaunaStudyView.openingPitch("platypus", "field_a"));
        assertEquals(14f, FaunaStudyView.openingPitch("platypus", "base"));
        assertEquals(10f, FaunaStudyView.openingPitch("minecraft_dolphin", "base"));
        assertEquals(10f, FaunaStudyView.openingPitch("glass_frog", "base"));
        for (double dy : new double[]{-3, -2, 0, 2, 3}) {
            assertTrue(Float.isNaN(FaunaStudyView.dragPitch(Float.NaN,45,dy)));
            assertEquals(-48f,FaunaStudyView.dragPitch(-48,-50,dy));
        }
        float underside = FaunaStudyView.dragPitch(Float.NaN,45,-47);
        assertEquals(-69.4f,underside);
        assertEquals(45f,FaunaStudyView.dragPitch(underside,-50,47));
        assertEquals(-80f,FaunaStudyView.dragPitch(underside,45,-500));
        assertEquals(80f,FaunaStudyView.dragPitch(Float.NaN,-50,500));
    }

    @Test void allManualMantaViewsAgreeAndOpeningAnglesAreRestored() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (int h : new int[]{72,134}) {
            var reference = new FaunaStudyView.Frame("manta_ray","base");
            for (String form : List.of("base","black","chevron_b","shiny")) {
                var frame = new FaunaStudyView.Frame("manta_ray",form);
                frame.fit(-52,124,h);
                float originalTilt = frame.incline.xRot, originalScale = frame.zoom;
                float x = frame.origin.x, y = frame.origin.y;
                for (float pitch : new float[]{-80,-57.5f,-30,0,14,45,73,80}) {
                    reference.fit(-52,pitch,124,h);
                    for (float yaw : new float[]{-52,0,70.2f,180,265}) {
                        frame.fit(yaw,pitch,124,h);
                        assertEquals((float)Math.toRadians(pitch),frame.incline.xRot);
                        assertEquals(reference.zoom,frame.zoom,1e-5f,form);
                        assertFrameFits(frame,124,h);
                    }
                }
                frame.fit(-52,Float.NaN,124,h);
                assertEquals(originalTilt,frame.incline.xRot);
                assertEquals(originalScale,frame.zoom);
                assertEquals(x,frame.origin.x);
                assertEquals(y,frame.origin.y);
            }
        }
    }

    @Test void flatSpritesStayFlatAndLongBodiesClearBothPageEdges() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (String species : List.of("earthworm","harvester_ant","ice_worm","mole_crab","starfish",
                "whale","painted_turtle","oarfish","ocean_sunfish","black_bear","moose","dragonfly")) {
            var frame = new FaunaStudyView.Frame(species,WildlifeMorphs.forms().get(species).getFirst());
            for (int h : new int[]{72,134}) {
                frame.fit(-52,124,h);
                float zoom = frame.zoom;
                for (float pitch : new float[]{-80,-62.5f,0,22.5f,80}) {
                    frame.fit(0,pitch,124,h);
                    float tilted = frame.zoom;
                    for (float yaw=7.5f; yaw<360; yaw+=15) {
                        frame.fit(yaw,pitch,124,h);
                        if (frame.flat) {
                            assertEquals(0f,frame.incline.xRot);
                            assertEquals(0f,frame.turn.yRot);
                            assertEquals(zoom,frame.zoom);
                        }
                        assertEquals(tilted,frame.zoom,species);
                        assertFrameFits(frame,124,h);
                    }
                }
            }
        }
    }

    static void assertFrameFits(FaunaStudyView.Frame frame, int w, int h) {
        var bounds = new FaunaStudyView.Bounds();
        bounds.reset();
        var pose = new PoseStack();
        pose.translate(w/2f,h,0);
        pose.scale(frame.zoom,frame.zoom,-frame.zoom);
        pose.translate(0,-1.6010001f,0);
        frame.model.setupAnim(Unit.INSTANCE);
        frame.model.root().render(pose,bounds,0,0);
        assertTrue(bounds.minX>0 && bounds.maxX<w && bounds.minY>0 && bounds.maxY<h);
        assertEquals(w,bounds.minX+bounds.maxX,.05f);
        assertEquals(h,bounds.minY+bounds.maxY,.05f);
    }

    @Test void nativeFitsKeepTheirDefaultAndMirrorAroundTheBody() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var preview = new VanillaFaunaPreview();
        for (var entry : WildlifeMorphs.forms().entrySet()) {
            String species = entry.getKey();
            // Bootstrapping vanilla registries alone does not register the mod's glass frog.
            if (!species.startsWith("minecraft_")) continue;
            for (String form : entry.getValue()) {
                var selection = preview.select(species,form);
                assertNotNull(selection,species);
                var b = selection.bounds();
                float opening = VanillaFaunaPreview.tilt(Float.NaN);
                assertEquals(VanillaFaunaPreview.tilt(10),opening);
                for (int h : new int[]{72,134}) {
                    assertEquals(b.scale(124,h),b.scale(124,h,opening));
                    for (float a : new float[]{-80,-45,-10,0,10,45,80}) {
                        float tilt = VanillaFaunaPreview.tilt(a);
                        float scale = b.scale(124,h,tilt);
                        assertTrue(Float.isFinite(scale) && scale>0 && scale*b.width()<124);
                        assertEquals(scale,b.scale(124,h,-tilt));
                        for (float yaw : new float[]{-52,0,40,76,180}) {
                            assertEquals(b.offset(yaw),b.offset(yaw,opening));
                            assertTrue(b.offset(yaw,tilt).equals(b.offset(yaw+360,tilt),1e-5f));
                            assertEquals(b.offset(yaw,tilt).y,b.offset(yaw+180,-tilt).y,1e-5f);
                        }
                    }
                }
            }
        }
    }
}
