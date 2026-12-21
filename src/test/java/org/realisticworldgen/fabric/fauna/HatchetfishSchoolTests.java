package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.HatchetfishDepthTests.body;

class HatchetfishSchoolTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {HatchetfishDepthTests.bootstrap();}
    private final HatchetfishDepthTests water=new HatchetfishDepthTests();
    private final HatchetfishSchool trail=new HatchetfishSchool();
    private static final Vec3 HEAD=new Vec3(7.5,52.5,7.5);

    private void straight(Vec3 head) {
        for(int i=0;i<=120;i++)trail.record(i,head.add(0,0,(i-120)*.054));
    }

    private HatchetfishSchool.Course guide(Vec3 p,long now) {
        return trail.follow(water.sea,now,1,body(p),Vec3.ZERO,0);
    }

    @Test void interruptionsForgetTheOldCurveAndNeverPullAnAlarmedOrDisplacedFishBack() {
        straight(HEAD);
        Vec3 p=HEAD.add(.56,0,-1.08);
        assertNotNull(guide(p,120));
        assertNotNull(guide(p,121)); // Follower ticks before the lead.
        water.reads=0;
        assertNull(guide(p,122));
        assertNull(trail.follow(water.sea,120,1,body(p),new Vec3(0,0,.25),0));
        assertNull(trail.follow(water.sea,120,13,body(p),Vec3.ZERO,0));
        trail.record(121,HEAD.add(4,0,0));
        assertNull(guide(p,121));
        assertEquals(0,water.reads);
        straight(HEAD);
        trail.reset();
        assertNull(guide(p,120));
        trail.record(121,HEAD);
        assertNull(guide(p,121));
        straight(HEAD);
        trail.record(124,HEAD);
        assertNull(guide(p,124));
    }

    @Test void noSchoolThroughAReefOrMissingColumnAndNoTurnIntoAnObstructedTail() {
        straight(HEAD);
        Vec3 p=HEAD.add(.56,0,-1.08);
        assertTrue(HatchetfishSchool.connected(water.sea,HEAD,HEAD.add(0,0,-5)));
        water.blocks.put(new BlockPos(7,52,5),Blocks.BRAIN_CORAL_BLOCK.defaultBlockState());
        assertFalse(HatchetfishSchool.connected(water.sea,HEAD,HEAD.add(0,0,-5)));
        water.blocks.clear();
        assertNotNull(guide(p,120));
        for(var b:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.ICE,Blocks.BUBBLE_COLUMN}) {
            water.blocks.put(new BlockPos(7,53,6),b.defaultBlockState());
            assertNull(guide(p,120));
        }
        water.blocks.clear();
        for(int sign:new int[]{-1,1}) {
            water.missing=sign>0?1:-2;
            var edge=new Vec3(sign*15.8,52.5,7.5);
            assertFalse(HatchetfishSchool.connected(water.sea,edge,edge.add(sign*2,0,0)));
            straight(edge);
            assertNull(guide(edge.add(0,0,-1),120));
        }
    }

    private static Vec3 oldTarget(int id) {
        return HEAD.add(PelagicFish.forward(90).scale((Math.floorMod(id,5)-2)*.53))
                .subtract(PelagicFish.forward(0).scale(1.18+.42*(id%3)));
    }

    @Test void noSharedTargetForIdsFifteenApart() {
        assertEquals(oldTarget(11),oldTarget(26));
        straight(HEAD);
        var p=body(HEAD.add(0,0,-1.08));
        var left=trail.follow(water.sea,120,1,p,Vec3.ZERO,0);
        var right=trail.follow(water.sea,120,2,p,Vec3.ZERO,0);
        assertTrue(left.yaw()<-25&&right.yaw()>25);
    }

    @Test void schoolOfSixTurnsInOrderOnBothHandsWithPelagicThrustAndDrag() {
        for(int hand:new int[]{-1,1}) {
            straight(HEAD);
            Vec3 lead=HEAD;
            Vec3[] fish=new Vec3[5],v=new Vec3[5];
            float[] yaw=new float[5];
            int[] turn=new int[5];
            double[] across={.56,-.56,1.12,-1.12,0};
            double nearest=100;
            for(int i=0;i<5;i++) {
                fish[i]=lead.add(across[i],0,i<2?-1.08:-2.16);
                v[i]=new Vec3(0,0,.052);
            }
            for(int t=1;t<=125;t++) {
                float bearing=hand*Math.clamp((t-20)*7,0,35);
                lead=lead.add(PelagicFish.forward(bearing).scale(.054));
                trail.record(120+t,lead);
                for(int i=0;i<5;i++) {
                    var c=trail.follow(water.sea,120+t,i+1,body(fish[i]),v[i],yaw[i]);
                    assertNotNull(c);
                    yaw[i]=Mth.approachDegrees(yaw[i],c.yaw(),7);
                    if(turn[i]==0&&yaw[i]*hand>6)turn[i]=t;
                    v[i]=v[i].lerp(PelagicFish.forward(yaw[i]).scale(c.speed()),.32);
                    fish[i]=fish[i].add(v[i]);
                    v[i]=v[i].scale(.96);
                }
                for(int i=0;i<5;i++) {
                    nearest=Math.min(nearest,lead.distanceTo(fish[i]));
                    assertFalse(body(lead).intersects(body(fish[i])));
                    for(int j=0;j<i;j++) {
                        assertFalse(body(fish[i]).intersects(body(fish[j])));
                        nearest=Math.min(nearest,fish[i].distanceTo(fish[j]));
                    }
                }
            }
            assertTrue(nearest>.38,"nearest "+nearest);
            for(int i=0;i<5;i++) {
                assertTrue(turn[i]>(i<2?30:50)&&turn[i]<=(i<2?41:61),"turn "+turn[i]);
                assertTrue(Math.abs(yaw[i]-hand*35)<6);
                assertTrue(fish[i].distanceTo(lead)<3);
            }
        }
    }

    @Test void aNewSchoolAssemblesFromTheFiveFishClientFixtureWithoutAnExistingTrail() {
        Vec3[] p=new Vec3[5],v=new Vec3[5];
        float[] yaw=new float[5];
        for(int i=0;i<5;i++) {
            p[i]=HEAD.add(i*.89,0,0);
            v[i]=Vec3.ZERO;
            yaw[i]=90;
        }
        for(int tick=0;tick<113;tick++) {
            trail.record(tick,p[0]);
            for(int i=0;i<5;i++) {
                double speed=.059;
                if(i>0) {
                    var c=trail.follow(water.sea,tick,i,body(p[i]),v[i],yaw[i]);
                    if(tick<6)assertNull(c);
                    else {
                        assertNotNull(c);
                        yaw[i]=Mth.approachDegrees(yaw[i],c.yaw(),7);
                        speed=c.speed();
                    }
                }
                v[i]=v[i].lerp(PelagicFish.forward(yaw[i]).scale(speed),.32);
                p[i]=p[i].add(v[i]);
                v[i]=v[i].scale(.96);
            }
        }
        for(int i=1;i<5;i++) {
            assertTrue(p[0].distanceTo(p[i])>.44&&p[0].distanceTo(p[i])<6);
            for(int j=0;j<i;j++)assertFalse(body(p[i]).intersects(body(p[j])));
        }
    }
}
