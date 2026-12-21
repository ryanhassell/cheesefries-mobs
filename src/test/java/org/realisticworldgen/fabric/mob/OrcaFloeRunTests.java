package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Orca;
import org.realisticworldgen.fabric.mob.WashFloeGoal.Phase;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.WashFloeGoal.Phase.*;

class OrcaFloeRunTests {
    private static final BlockPos ICE=new BlockPos(-1,63,0);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Map<BlockPos,Block> changed=new HashMap<>();
    private int missingX=Integer.MIN_VALUE;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                boolean loaded=(p.getX()>>4)!=missingX;
                if(method.getName().equals("hasChunkAt")) return loaded;
                assertEquals("getBlockState",method.getName());
                assertTrue(loaded,"read through an unloaded chunk");
                Block normal=p.equals(ICE)?Blocks.ICE:p.getY()>ICE.getY()?Blocks.AIR:Blocks.WATER;
                return changed.getOrDefault(p,normal).defaultBlockState();
            });
    private final OrcaFloeRun east=OrcaFloeRun.lane(ICE,-12,.5,0);

    private static AABB body(Vec3 p) {
        return new AABB(p.x-.95,p.y,p.z-.95,p.x+.95,p.y+1.9,p.z+.95);
    }

    @Test void requireOpenWaterBeforeAndBeyondRealFloatingIce() {
        for(Block b:new Block[]{Blocks.ICE,Blocks.BLUE_ICE,Blocks.PACKED_ICE,Blocks.FROSTED_ICE}) {
            changed.put(ICE,b);
            assertTrue(east.open(sea));
        }
        for(BlockPos obstacle:new BlockPos[]{ICE,ICE.below(),ICE.below(4),ICE.west(6).north(),
                ICE.west(2),ICE.east(2),ICE.east(2).above(),ICE.east(3).below()}) {
            changed.clear();
            changed.put(obstacle,Blocks.STONE);
            assertFalse(east.open(sea),obstacle.toString());
        }
        changed.clear();
        changed.put(ICE.west(5),Blocks.PACKED_ICE);
        assertFalse(east.open(sea));
    }

    @Test void oneWaveCanReachOnlyTheSameContiguousRim() {
        changed.put(ICE.south(2),Blocks.BLUE_ICE);
        assertFalse(east.onRim(sea,ICE.south(2)));
        changed.put(ICE.south(),Blocks.ICE);
        assertTrue(east.onRim(sea,ICE.south(2)));
        changed.put(ICE.east(),Blocks.ICE);
        assertFalse(east.onRim(sea,ICE.east()));
        changed.put(ICE.south(2).east(2),Blocks.ICE);
        assertFalse(east.onRim(sea,ICE.south(2)));
    }

    private Phase progress(Phase phase,int age,Vec3 p) {
        return east.advance(sea,phase,age,p,body(p),Vec3.ZERO,east.forward());
    }

    @Test void reverseArrivalsTurnBeforeLeavingAndEachWaveHasFiniteReach() {
        var p=east.start();
        for(int i=0;i<=15;i++) {
            double heading=Math.toRadians(180-12*i);
            var facing=new Vec3(Math.cos(heading),0,Math.sin(heading));
            assertEquals(i<14?LINE:RUN,east.advance(sea,LINE,36+i,p,body(p),Vec3.ZERO,facing));
        }
        assertEquals(LINE,east.advance(sea,LINE,40,p,body(p),new Vec3(-.2,0,0),east.forward()));
        assertTrue(east.inWave(east.edge().add(0,0,1.3),.9));
        assertFalse(east.inWave(east.edge().add(0,0,2.6),.9));
    }

    @Test void timersCannotWashFromOffStationOrFarAway() {
        assertEquals(NONE,progress(LINE,71,east.start().add(0,0,2)));
        assertEquals(NONE,progress(RUN,41,east.start()));
        assertEquals(NONE,progress(DIVE,15,east.start()));
        assertEquals(NONE,progress(DIVE,9,east.edge().add(.6,-1.5,1.2)));
        assertEquals(NONE,progress(DIVE,9,east.edge().add(.6,0,0)));
    }

    @Test void cancelOnNewObstructionOrUnavailableChunkAtTheMomentOfRelease() {
        Vec3 p=east.edge().add(.6,-1.7,0);
        assertEquals(WASH,progress(DIVE,9,p));
        changed.put(ICE.east(2).above(),Blocks.STONE);
        assertEquals(NONE,progress(DIVE,9,p));
        changed.clear();
        changed.put(ICE.east().below(3).south(),Blocks.BLUE_ICE);
        assertEquals(NONE,progress(DIVE,9,p));
        changed.clear();
        for(int x:new int[]{-1,0}) {
            missingX=x;
            assertFalse(east.open(sea));
            assertEquals(NONE,progress(DIVE,9,p));
        }
    }

    @Test void fourLanesRunPlungeAndWashOnceFromEveryShore() {
        for(Direction face:Direction.Plane.HORIZONTAL) {
            changed.clear();
            for(int i=-5;i<=5;i++) changed.put(ICE.relative(face.getClockWise(),i),Blocks.ICE);
            for(int i=0;i<4;i++) {
                var pod=ICE.relative(face.getOpposite(),10);
                var lane=OrcaFloeRun.lane(ICE,pod.getX()+.5,pod.getZ()+.5,(i-1.5)*WashFloeGoal.ABREAST);
                assertTrue(lane.open(sea));
                assertEquals(face,lane.face());
                swim(lane);
            }
        }
    }

    // Integrate SwimControl's pitch limit, Orca travelInWater thrust and .9 drag from a formed line.
    private void swim(OrcaFloeRun lane) {
        Vec3 p=lane.start(),drift=Vec3.ZERO;
        Phase phase=LINE;
        int age=0,waves=0;
        double pitch=0;
        for(int t=1;t<=150;t++) {
            var next=lane.advance(sea,phase,++age,p,body(p),drift,lane.forward());
            if(next==NONE) {
                assertEquals(WASH,phase,"early stop at "+p);
                assertEquals(1,waves);
                return;
            }
            if(next!=phase) {
                if(next==RUN) assertEquals(36,t);
                if(next==DIVE) assertTrue(lane.along(p)<0);
                if(next==WASH) {
                    assertEquals(DIVE,phase);
                    assertTrue(lane.along(p)>=.5&&body(p).maxY<ICE.getY());
                    waves++;
                }
                phase=next;age=0;
            }
            var aim=lane.aim(phase,p).subtract(p);
            assertTrue(aim.dot(lane.forward())>0);
            double target=Math.atan2(-aim.y,aim.horizontalDistance());
            pitch+=Math.clamp(target-pitch,-Math.toRadians(5),Math.toRadians(5));
            var thrust=lane.forward().scale(Math.cos(pitch)).add(0,-Math.sin(pitch),0);
            drift=drift.add(thrust.scale(lane.pace(phase,p)*Orca.SWIM_SPEED*.021));
            assertTrue(OrcaFloeRun.clear(sea,body(p).expandTowards(drift)),"clip at "+p);
            p=p.add(drift);
            drift=drift.scale(.9);
        }
        fail("stuck on the ice");
    }
}
