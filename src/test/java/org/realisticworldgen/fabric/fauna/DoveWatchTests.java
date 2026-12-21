package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DoveWatchTests {
    @Test void centreAndOuterDovesCountWithinTheVisibleCommute() {
        Vec3 forward=new Vec3(0,0,1);
        assertTrue(DoveWatch.aimed(Vec3.ZERO,forward,forward.scale(96)));
        assertTrue(DoveWatch.aimed(Vec3.ZERO,forward,new Vec3(4.7,1.1,30)));
        assertFalse(DoveWatch.aimed(Vec3.ZERO,forward,forward.scale(96.01)));
        assertFalse(DoveWatch.aimed(Vec3.ZERO,forward,forward.scale(-30)));
        assertFalse(DoveWatch.aimed(Vec3.ZERO,forward,new Vec3(5,0,30)));
        assertFalse(DoveWatch.aimed(Vec3.ZERO,forward,new Vec3(0,2,30)));
        assertFalse(DoveWatch.aimed(Vec3.ZERO,forward,new Vec3(4,0,5)));
        assertFalse(DoveWatch.aimed(Vec3.ZERO,forward,Vec3.ZERO));
    }

    @Test void aMissRestartsTheWatchAndAClueIsShownOncePerObserver() {
        var first=new DoveWatch.Focus();
        var second=new DoveWatch.Focus();
        assertFalse(first.observe(40));
        assertFalse(first.observe(45));
        assertFalse(first.observe(45));
        assertFalse(second.observe(45));
        assertFalse(second.observe(50));
        assertFalse(first.observe(55));
        assertTrue(second.observe(55));
        assertFalse(first.observe(60));
        assertTrue(first.observe(65));
        for(int t=70;t<=300;t+=5) {
            assertFalse(first.observe(t));
            assertFalse(second.observe(t));
        }
    }

    @Test void returningToAnInactiveChunkRequiresAnotherFullLook() {
        var focus=new DoveWatch.Focus();
        assertFalse(focus.observe(0));
        assertFalse(focus.observe(5));
        long later=1L<<34;
        assertFalse(focus.observe(later));
        assertFalse(focus.observe(later+5));
        assertTrue(focus.observe(later+10));
    }
}
