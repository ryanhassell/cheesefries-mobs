package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Frostling;
import org.realisticworldgen.fabric.fauna.Stoat;
import static org.junit.jupiter.api.Assertions.*;

class GlacierCritterRigTests {
    @Test void stoatWalkReversesDiagonalsAndWrapsBeforeZero() {
        var m=new StoatRenderer.Model(StoatRenderer.Model.layer().bakeRoot());
        var s=new StoatRenderer.State();
        s.walkAnimationSpeed=1;
        m.setupAnim(s);
        assertTrue(m.fr.xRot<0&&m.bl.xRot<0&&m.fl.xRot>0&&m.br.xRot>0);
        s.walkAnimationPos=4/.94F;
        m.setupAnim(s);
        assertTrue(m.fr.xRot>0&&m.bl.xRot>0&&m.fl.xRot<0&&m.br.xRot<0);
        s.walkAnimationPos=-1.25F/.94F;
        m.setupAnim(s);
        float leg=m.fr.xRot,lift=m.bl.y,tail=m.tail.yRot;
        s.walkAnimationPos=6.75F/.94F;
        m.setupAnim(s);
        assertEquals(leg,m.fr.xRot,.0001F);
        assertEquals(lift,m.bl.y,.0001F);
        assertEquals(tail,m.tail.yRot,.0001F);
        assertEquals(3F,GlacierCritterModel.key(-.25F,new float[]{2,6}),.0001F);
    }

    @Test void stoatCrouchesRearsAndReachesIntoItsPounce() {
        var m=new StoatRenderer.Model(StoatRenderer.Model.layer().bakeRoot());
        var s=new StoatRenderer.State();
        s.activity=Stoat.Activity.STALK;
        m.setupAnim(s);
        assertTrue(m.body.y>20.75F);
        s.activity=Stoat.Activity.ALERT;s.alert=1;
        m.setupAnim(s);
        assertTrue(m.body.y<20.75F&&m.body.xRot<0);
        s.activity=Stoat.Activity.POUNCE;s.alert=0;s.pounce=0;
        m.setupAnim(s);
        assertTrue(m.body.xRot<0&&m.fr.xRot>0);
        s.pounce=2;
        m.setupAnim(s);
        assertTrue(m.body.xRot>0&&m.fr.xRot<0&&m.br.xRot>0);
        assertEquals(m.fr.xRot,m.fl.xRot);
        assertEquals(m.br.xRot,m.bl.xRot);
    }

    @Test void frostlingWaddlesThenAlternatesDiggingPaws() {
        var m=new FrostlingRenderer.Model(FrostlingRenderer.Model.layer().bakeRoot());
        var s=new FrostlingRenderer.State();
        s.walkAnimationSpeed=1;s.walkAnimationPos=-.5F;
        m.setupAnim(s);
        assertNotEquals(0F,m.body.zRot);
        s.activity=Frostling.Activity.DIG;
        m.setupAnim(s);
        assertTrue(m.fr.z<m.fl.z&&m.fr.xRot<m.fl.xRot);
        s.ageInTicks=4/.72F;
        m.setupAnim(s);
        assertTrue(m.fr.z>m.fl.z&&m.fr.xRot>m.fl.xRot);
        assertEquals(0F,m.body.zRot);
    }

    @Test void onlyTheTwoTuftsShowAboveTheSnowUntilEmergence() {
        var m=new FrostlingRenderer.Model(FrostlingRenderer.Model.layer().bakeRoot());
        var s=new FrostlingRenderer.State();
        s.activity=Frostling.Activity.BURROW;s.burrow=1;
        m.setupAnim(s);
        int[] counts={0,0};
        m.body.visit(new PoseStack(),(pose,path,box,cube)->{
            boolean exposed=false;
            for(var face:cube.polygons) for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
                if(p.y*16<24) exposed=true;
            }
            counts[0]++;
            if(exposed) {
                counts[1]++;
                assertTrue(path.endsWith("head")&&box>=2);
            }
        });
        assertArrayEquals(new int[]{10,2},counts);
        s.activity=Frostling.Activity.EMERGE;s.burrow=0;
        m.setupAnim(s);
        assertEquals(20.75F,m.body.y,.0001F);
        assertTrue(m.head.xRot<0);
    }
}
