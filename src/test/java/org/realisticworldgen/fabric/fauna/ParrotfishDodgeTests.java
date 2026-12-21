package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.PreyFright;
import org.realisticworldgen.fabric.mob.ReefStrikeGoal;
import org.realisticworldgen.fabric.mob.SnapPreyGoal;
import org.realisticworldgen.fabric.mob.Tell;
import static org.junit.jupiter.api.Assertions.*;

class ParrotfishDodgeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private boolean east=true;
    private int reads;
    private final LevelReader water=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->east||((BlockPos)args[0]).getX()<16;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(east||p.getX()<16);
                    reads++;
                    yield blocks.getOrDefault(p,Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });
    private static AABB body(Vec3 pos) {
        return new AABB(pos,pos.add(0,.5,0)).inflate(.4,0,.4);
    }

    @Test void preyIsListedButMissingFromTheVanillaFlinch() {
        var id=FoodWeb.MIDNIGHT_PARROTFISH;
        assertFalse(FoodWeb.takesVanilla(FoodWeb.REEF_SHARK,id));
        assertTrue(ReefStrikeGoal.takes(FoodWeb.REEF_SHARK,id,1,true,false,true,false));
        assertFalse(ReefStrikeGoal.takes(FoodWeb.REEF_SHARK,id,1,true,false,true,true));
        assertFalse(ReefStrikeGoal.takes(FoodWeb.REEF_SHARK,id,1,true,false,false,false));
        assertFalse(ReefStrikeGoal.takes(FoodWeb.REEF_SHARK,id,2,true,false,true,false));
    }

    @Test void allHeadingsTurnAndGainSeparationWithinTheTell() {
        for(int i=0;i<16;i++)for(int j=0;j<16;j++) {
            float yaw=i*22.5F;
            var shark=Vec3.directionFromRotation(0,j*22.5F).scale(2.9);
            var at=Vec3.ZERO;
            var dodge=ParrotfishDodge.begin(at,shark,yaw,40);
            var tell=new Tell(Tell.MIN);
            tell.begin();
            for(int tick=40;!tell.ready();tick++) {
                reads=0;
                var s=dodge.step(water,body(at),yaw,tick);
                assertNotNull(s);
                assertTrue(reads<=16);
                assertTrue(Math.abs(Mth.wrapDegrees(yaw-s.yaw()))<=30.01);
                assertTrue(s.motion().length()<=PreyFright.MAX+.0001);
                var next=at.add(s.motion());
                assertTrue(next.distanceToSqr(shark)>=at.distanceToSqr(shark));
                at=next;
                yaw=s.yaw();
                tell.tick();
            }
            assertTrue(at.distanceTo(shark)>4);
            assertNull(dodge.step(water,body(at),yaw,40+Tell.MIN));
        }
    }

    @Test void aRealMissIsPossibleButNotGuaranteed() {
        var shark=new AABB(-.30,0,-.30,.30,.35,.30);
        for(double start:new double[]{.8,3.3}) {
            var at=new Vec3(start,0,0);
            var dodge=ParrotfishDodge.begin(at,Vec3.ZERO,-90,0);
            for(int i=0;i<Tell.MIN;i++)at=at.add(dodge.step(water,body(at),-90,i).motion());
            assertEquals(start<1,SnapPreyGoal.inReach(shark,body(at),ReefStrikeGoal.REACH+SnapPreyGoal.SLACK));
        }
        assertNull(ParrotfishDodge.begin(Vec3.ZERO,new Vec3(3.501,0,0),0,0));
    }

    @Test void liftOutOfARecessButNeverIntoRockOrAir() {
        var at=new Vec3(15.5,22.24,3.5);
        var dodge=ParrotfishDodge.begin(at,at.add(-2,0,0),-90,0);
        blocks.put(new BlockPos(16,22,3),Blocks.BRAIN_CORAL_BLOCK);
        var step=dodge.step(water,body(at),-90,0);
        assertTrue(step.motion().y>0&&step.motion().horizontalDistanceSqr()==0);
        var higher=at.add(step.motion().scale(2));
        for(var roof:new Block[]{Blocks.AIR,Blocks.ICE,Blocks.STONE,Blocks.KELP_PLANT}) {
            blocks.put(new BlockPos(15,23,3),roof);
            assertNull(dodge.step(water,body(higher),-90,2));
        }
        blocks.clear();
        east=false;
        assertEquals(0,dodge.step(water,body(at),-90,0).motion().x);
        assertNull(dodge.step(water,body(at).inflate(.2),-90,0));
    }
}
