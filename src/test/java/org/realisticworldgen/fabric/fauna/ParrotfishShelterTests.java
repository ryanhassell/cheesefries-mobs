package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.PreyFright;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.ParrotfishShelter.*;

class ParrotfishShelterTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos head=new BlockPos(15,22,3);
    private final Vec3 home=Vec3.atBottomCenterOf(head.above()).add(0,.13,0);
    private final Map<BlockPos,Block> blocks=new HashMap<>(Map.of(head,Blocks.BRAIN_CORAL_BLOCK));
    private boolean eastLoaded=true;
    private int reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->eastLoaded||((BlockPos)args[0]).getX()<16;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(eastLoaded||p.getX()<16,"unloaded read");
                    reads++;
                    yield blocks.getOrDefault(p,Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private ParrotfishShelter east() {
        return choose(sea,head,-90,p->false);
    }

    @Test void favorAShelteredFaceAndKeepTwoClaimsOutOfTheSameSlot() {
        blocks.put(head.west(2),Blocks.BRAIN_CORAL_BLOCK);
        var first=east();
        assertEquals(head.west(),first.bed());
        var second=choose(sea,head.west(2),-90,first::overlaps);
        assertNotNull(second);
        assertFalse(first.overlaps(second.bed()));
        assertTrue(first.overlaps(first.bed().below()));
        assertTrue(first.overlaps(first.bed().above()));
        assertNull(choose(sea,head,0,p->true),"all pockets claimed");
    }

    @Test void glideAtDuskRestBesideTheHeadAndRiseBeforeCrossingAtDawn() {
        for(var dir:Direction.Plane.HORIZONTAL)for(int turn:new int[]{0,45,90,180}) {
            var bed=choose(sea,head,dir.toYRot(),p->false);
            assertEquals(dir,bed.out());
            Vec3 at=home.add(.038,-.03,.022);
            float yaw=dir.toYRot()+turn;
            for(boolean night:new boolean[]{true,false}) {
                boolean vert=false,finished=false;
                for(int t=0;t<80;t++) {
                    int cost=reads;
                    var step=bed.step(sea,at,yaw,night);
                    assertNotNull(step);
                    assertTrue(reads-cost<=3);
                    assertTrue(step.motion().length()<=.075001);
                    assertTrue(Math.abs(Mth.wrapDegrees(step.yaw()-yaw))<=11.001);
                    at=at.add(step.motion());
                    yaw=step.yaw();
                    var box=new AABB(at,at.add(0,.5,0)).inflate(.4,0,.4);
                    assertFalse(box.intersects(new AABB(head)),"cut across the coral");
                    assertTrue(step.action()<=0,"no daytime bite on the way back");
                    if(step.action()==(night?DOWN:UP))vert=true;
                    if(night&&step.action()==REST||!night&&step.done()) {
                        assertTrue(vert);
                        finished=true;
                        break;
                    }
                }
                assertTrue(finished,"stalled at "+at);
                if(night) {
                    assertEquals(bed.bed(),BlockPos.containing(at));
                    var still=bed.step(sea,at,yaw,true);
                    assertEquals(REST,still.action());
                    assertEquals(Vec3.ZERO,still.motion());
                } else assertTrue(at.distanceTo(home)<.05);
            }
        }
    }

    @Test void lostWaterBlockedExitDisplacementAndUnloadedBordersReleaseTheFish() {
        var slot=east();
        var at=Vec3.atBottomCenterOf(slot.bed()).add(0,.24,0);
        for(var p:new BlockPos[]{slot.bed(),slot.bed().above(),slot.bed().relative(slot.along().getOpposite())}) {
            for(var obstruction:new Block[]{Blocks.AIR,Blocks.ICE}) {
                blocks.put(p,obstruction);
                assertNull(slot.step(sea,at,0,true));
                assertNull(slot.step(sea,at,0,false));
            }
            blocks.remove(p);
        }
        assertNull(slot.step(sea,at.add(.3,0,0),0,true));
        eastLoaded=false;
        int before=reads;
        assertNull(slot.step(sea,at,0,true));
        assertEquals(before,reads);
        assertNotEquals(slot.bed(),east().bed());
        for(var d:Direction.Plane.HORIZONTAL)blocks.put(head.relative(d),Blocks.STONE);
        assertNull(east(),"keep the original over-coral fallback");
    }

    @Test void threeNeighborsSettleByTheExistingClientDeadline() {
        var claims=new java.util.ArrayList<ParrotfishShelter>();
        for(int n=-1;n<=1;n++) {
            var coral=head.offset(3*n,0,0);
            blocks.put(coral,Blocks.BRAIN_CORAL_BLOCK);
            var target=Vec3.atBottomCenterOf(coral.above()).add(0,.13,0);
            var at=target.add(.3,0,.02);
            float yaw=n==-1?-90:90;
            var spot=choose(sea,coral,yaw,p->claims.stream().anyMatch(s->s.overlaps(p)));
            assertNotNull(spot);
            claims.add(spot);
            int ticks=0;
            while(at.distanceToSqr(target)>.005) {
                at=at.lerp(target,.23);
                assertTrue(++ticks<117);
            }
            while(true) {
                assertTrue(++ticks<117);
                var step=spot.step(sea,at,yaw,true);
                assertNotNull(step);
                if(step.action()==REST)break;
                at=at.add(step.motion());
                yaw=step.yaw();
            }
            assertEquals(spot.bed(),BlockPos.containing(at));
        }
        assertEquals(3,claims.stream().map(ParrotfishShelter::bed).distinct().count());
    }

    @Test void changingToDaylightMidGlideAlwaysGivesAClearReturn() {
        var slot=east();
        var at=home;
        float yaw=-90;
        for(int pause=0;pause<60;pause++) {
            var back=at;
            float facing=yaw;
            for(int tick=0;;tick++) {
                assertTrue(tick<80,"stalled after interruption at "+pause);
                var up=slot.step(sea,back,facing,false);
                assertNotNull(up);
                assertTrue(up.action()==0||up.action()==UP);
                if(up.done())break;
                facing=up.yaw();
                back=back.add(up.motion());
                assertFalse(new AABB(back,back.add(0,.5,0)).inflate(.4,0,.4).intersects(new AABB(head)));
            }
            var next=slot.step(sea,at,yaw,true);
            at=at.add(next.motion());
            yaw=next.yaw();
        }
    }

    @Test void aSharkShoveWinsWithoutTheFishFleeingItsOwnEscapeStroke() {
        var swim=new Vec3(.075,0,0);
        var shove=PreyFright.shove(new Vec3(1,0,0),Vec3.ZERO,.2);
        assertEquals(0,alert(0,false,true,swim));
        int left=alert(0,false,true,swim.add(shove));
        assertEquals(35,left);
        for(int i=0;i<35;i++)left=alert(left,false,false,new Vec3(.15,.025,0));
        assertEquals(0,left);
        assertEquals(35,alert(0,true,true,Vec3.ZERO));
    }
}
