package org.realisticworldgen.fabric.mob;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverLee;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.planet.RiverLifeSpeeds;

import static org.junit.jupiter.api.Assertions.*;

/** A water channel, positive X downstream. Real block shapes, lee search, body sweep and chunk bounds. */
class OtterCurrentTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 START=new Vec3(8.5,6.05,8.5),FISH=new Vec3(4.5,6.05,7.5);
    private static final BlockPos ROCK=new BlockPos(4,6,10);
    private static final Vec3 POCKET=new Vec3(6.2,START.y,10.5);
    private final Map<BlockPos,Block> bed=new HashMap<>();
    private int missing=Integer.MAX_VALUE,reads,samples;
    private Vec3 flow=new Vec3(.07,0,0);
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getHeight"->384;
                case "getBlockState"->{
                    var at=(BlockPos)args[0];
                    assertNotEquals(missing,at.getX()>>4,"block read outside the loaded river");
                    reads++;
                    yield bed.getOrDefault(at,Blocks.WATER).defaultBlockState();
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });
    private final OtterCurrent hunt=new OtterCurrent((level,at)->{
        assertNotEquals(missing,at.getX()>>4,"flow read outside the loaded river");
        samples++;
        return flow;
    });

    private static AABB body(Vec3 p) {return new AABB(p.add(-.4,0,-.4),p.add(.4,.55,.4));}
    private Vec3 turn(int chase) {return hunt.approach(river,body(START),FISH,1,chase,0);}

    @Test void aRockUpstreamMakesTheSameFastFishCatchableOnlyInItsLee() {
        flow=new Vec3(.1,0,0);
        var rock=BlockPos.containing(FISH).west();
        assertFalse(hunt.allows(river,FISH,1));
        bed.put(rock,Blocks.COBBLESTONE);
        assertTrue(hunt.allows(river,FISH,1));
        assertTrue(hunt.allows(river,FISH.add(2,0,0),1));
        assertFalse(hunt.allows(river,FISH.add(3,0,0),1));
        assertFalse(hunt.allows(river,FISH.add(0,0,1),1));
        assertFalse(hunt.allows(river,FISH.add(-2,0,0),1));
        bed.clear();
        assertFalse(hunt.allows(river,FISH,1));
    }

    @Test void bothBreaksAreStrictAndObeyTheStrengthRule() {
        bed.put(ROCK,Blocks.STONE);
        flow=new Vec3(RiverLifeSpeeds.OTTER_CHASE_MAX,0,0);
        assertTrue(hunt.allows(river,FISH,1));
        assertFalse(hunt.allows(river,FISH,1.01));
        flow=new Vec3(RiverLifeSpeeds.FISH_HARD,0,0);
        assertNull(turn(1));
        assertEquals(POCKET,hunt.approach(river,body(START),FISH,1.01,1,0));
        assertTrue(hunt.allows(river,FISH,0));
        assertNull(hunt.approach(river,body(START),FISH,0,2,0));
    }

    @Test void takingAwayTheRockStraightensTheChaseAndDoesNotTriggerAnEarlySearch() {
        assertNull(turn(1));
        bed.put(ROCK,Blocks.STONE);
        int before=samples;
        for(int tick=2;tick<=20;tick++) assertNull(turn(tick));
        assertEquals(before,samples);
        assertEquals(POCKET,turn(21));
        assertEquals(POCKET,turn(22));
        bed.clear();
        assertNull(turn(23));
        bed.put(ROCK,Blocks.STONE);
        assertNull(turn(24));
    }

    private static Vec3 wanted(MoveControl<?> control) {
        return new Vec3(control.getWantedX(),control.getWantedY(),control.getWantedZ());
    }

    private record Track(Vec3 end,double peak,int bends) {}

    // Level swim at cruising speed. Apply the amphibious control's yaw limit, forward push and drag
    // to the actual MOVE_TO orders. Keep the fish's aim level with the otter's feet.
    private Track pursue(Vec3 targetAt,double yaw) {
        var swim=new MoveControl<>(null);
        var fish=targetAt.add(0,-.2,0);
        Vec3 here=START,velocity=new Vec3(-.1*Math.cos(yaw),0,.1*Math.sin(yaw));
        double peak=here.z;
        int bends=0;
        for(int tick=1;tick<=35;tick++) {
            assertTrue(hunt.allows(river,fish,1));
            hunt.steer(swim,river,body(here),fish,1,tick,velocity.horizontalDistanceSqr(),1);
            Vec3 target=wanted(swim);
            if(target.equals(POCKET)) {
                bends++;
                assertEquals(.55,swim.getSpeedModifier());
            } else {
                assertEquals(targetAt,target);
                assertEquals(1,swim.getSpeedModifier());
            }
            var dir=target.subtract(here);
            double turn=Math.atan2(dir.z,-dir.x)-yaw,limit=Math.toRadians(12);
            yaw+=Math.clamp(Math.atan2(Math.sin(turn),Math.cos(turn)),-limit,limit);
            double push=RiverOtter.SWIM_TOP*swim.getSpeedModifier()/SwimControl.TOP_PER_PUSH;
            velocity=velocity.add(-Math.cos(yaw)*push,0,Math.sin(yaw)*push);
            assertFalse(body(here).collidedAlongVector(velocity,java.util.List.of(new AABB(ROCK))));
            here=here.add(velocity);
            peak=Math.max(peak,here.z);
            velocity=velocity.scale(SwimControl.DRAG);
            if(here.distanceTo(fish)<=ChaseFishGoal.TAKE) break;
        }
        assertTrue(here.distanceTo(fish)<=ChaseFishGoal.TAKE);
        return new Track(here,peak,bends);
    }

    @Test void theTurnClearsTheStoneAndReturnsToTheFish() {
        bed.put(ROCK,Blocks.STONE);
        var track=pursue(FISH,0);
        assertTrue(track.bends>=5&&track.bends<=8);
        assertTrue(track.peak>START.z+.45&&track.end.z<START.z);
    }

    @Test void inFastWaterTheOtterEntersTheLeeAndLosesTheFishIfTheRockGoes() {
        flow=new Vec3(.1,0,0);
        var target=new Vec3(5.5,START.y,10.5);
        bed.put(ROCK,Blocks.COBBLESTONE);
        assertEquals(0,RiverLee.factor(river,START.x,START.y,START.z,1,0));
        var track=pursue(target,Math.PI/4);
        assertEquals(8,track.bends);
        var end=track.end;
        assertTrue(RiverLee.factor(river,end.x,end.y,end.z,1,0)>0);
        bed.clear();
        assertFalse(hunt.allows(river,target.add(0,-.2,0),1));
    }

    @Test void cancellationReleasesOnlyItsOwnSwimOrder() {
        bed.put(ROCK,Blocks.STONE);
        var swim=new MoveControl<>(null);
        hunt.steer(swim,river,body(START),FISH,1,1,0,1);
        assertEquals(POCKET,wanted(swim));
        hunt.cancel(swim,START);
        assertEquals(START,wanted(swim));
        assertEquals(0,swim.getSpeedModifier());
        hunt.steer(swim,river,body(START),FISH,1,2,0,1);
        assertEquals(FISH.add(0,.2,0),wanted(swim));
        swim.setWantedPosition(8,12,8,1.2);
        hunt.cancel(swim,START);
        assertEquals(new Vec3(8,12,8),wanted(swim));
        assertEquals(1.2,swim.getSpeedModifier());
    }

    @Test void aChaseIsNeverHeldInTheEddy() {
        bed.put(ROCK,Blocks.STONE);
        assertEquals(POCKET,turn(1));
        assertEquals(POCKET,turn(8));
        assertNull(turn(9));
        assertNull(turn(20));
        assertEquals(POCKET,turn(21));
        hunt.cancel(new MoveControl<>(null),START);
        assertNull(turn(22));
    }

    @Test void aChangeOfQuarryHeadingOrFlowInterruptsTheLeg() {
        bed.put(ROCK,Blocks.STONE);
        assertEquals(POCKET,turn(1));
        assertNull(hunt.approach(river,body(START),START.add(5,0,0),1,2,0));
        assertNull(turn(3));
        assertEquals(POCKET,turn(21));
        flow=new Vec3(-.07,0,0);
        assertNull(turn(22));
        flow=null;
        assertTrue(hunt.allows(river,FISH,1));
        assertNull(turn(41));
    }

    @Test void shortDownstreamAndCrossStreamChasesStayDirect() {
        bed.put(ROCK,Blocks.STONE);
        for(Vec3 step:new Vec3[]{new Vec3(-2,0,0),new Vec3(4,0,0),new Vec3(0,0,6)})
            assertNull(hunt.approach(river,body(START),START.add(step),1,1,0));
        assertNull(hunt.approach(river,body(START),FISH,1,1,.26*.26));
        assertEquals(0,reads);
    }

    @Test void dryPocketAndTooTightAnExitDoNotDrawTheOtterIntoARock() {
        bed.put(ROCK,Blocks.STONE);
        bed.put(BlockPos.containing(POCKET),Blocks.AIR);
        assertNull(turn(1));
        bed.remove(BlockPos.containing(POCKET));
        assertEquals(POCKET,turn(21));
        bed.put(new BlockPos(6,6,9),Blocks.STONE);
        assertNull(turn(22));
        bed.remove(new BlockPos(6,6,9));
        assertNull(hunt.approach(river,body(START),new Vec3(2.5,START.y,10.5),1,41,0));
    }

    @Test void evenABlockedCornerOfTheOtterCancelsTheBend() {
        bed.put(ROCK,Blocks.STONE);
        assertEquals(POCKET,turn(1));
        bed.put(new BlockPos(5,6,10),Blocks.AIR);
        assertNull(turn(2));
    }

    @Test void unloadedFishAndUpstreamProbeNeverReadAcrossTheBorder() {
        missing=-1;
        flow=new Vec3(.1,0,0);
        assertFalse(hunt.allows(river,new Vec3(-.5,6,8),1));
        assertEquals(0,samples);
        assertFalse(hunt.allows(river,new Vec3(2.5,6,8),1));
        assertNull(hunt.approach(river,body(new Vec3(3.5,6,8)),new Vec3(.25,6,8),1,1,0));
        assertEquals(0,reads);
    }

    @Test void aSideChunkLostAlongTheBankStopsTheSearchBeforeTheFirstRockRead() {
        missing=-1;
        flow=new Vec3(0,0,.07);
        var from=new Vec3(1.5,6,8.5);
        var fish=new Vec3(1.5,6,4.5);
        assertNull(hunt.approach(river,body(from),fish,1,1,0));
        assertEquals(0,reads);
        missing=Integer.MAX_VALUE;
        bed.put(new BlockPos(-1,6,4),Blocks.STONE);
        assertEquals(new Vec3(-.5,6,6.2),hunt.approach(river,body(from),fish,1,21,0));
    }

    @Test void losingAChunkOrBeingMovedAwayDuringTheTurnDropsThePoint() {
        bed.put(ROCK,Blocks.STONE);
        assertEquals(POCKET,turn(1));
        missing=0;
        assertNull(turn(2));
        missing=Integer.MAX_VALUE;
        assertEquals(POCKET,turn(21));
        int before=reads;
        assertNull(hunt.approach(river,body(START.add(200,0,0)),FISH,1,22,0));
        assertEquals(before,reads);
    }

    @Test void reversingTheRiverAcrossTheOriginReversesTheShelter() {
        flow=new Vec3(-.07,0,0);
        bed.put(new BlockPos(-5,6,10),Blocks.STONE);
        var from=new Vec3(-START.x,START.y,START.z);
        var fish=new Vec3(-FISH.x,FISH.y,FISH.z);
        assertEquals(new Vec3(-POCKET.x,POCKET.y,POCKET.z),hunt.approach(river,body(from),fish,1,1,0));
    }
}
