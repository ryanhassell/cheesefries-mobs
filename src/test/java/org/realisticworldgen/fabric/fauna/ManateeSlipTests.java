package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SwimControl;
import static org.junit.jupiter.api.Assertions.*;

class ManateeSlipTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 FEET=new Vec3(14.5,62.45,7.5), TRACK=new Vec3(0,0,.3);
    private int floor=60,bank=Integer.MAX_VALUE,missing=Integer.MAX_VALUE,reads;
    private BlockPos corner;
    private BlockState wall=Blocks.MUD.defaultBlockState();
    private final LevelReader water=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    if(p.getX()>=bank||p.equals(corner))yield wall;
                    yield (p.getY()<=floor?Blocks.SAND:p.getY()>63?Blocks.AIR:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private static AABB box(Vec3 at,double size) {
        return AABB.ofSize(at.add(0,.4*size,0),.95*size,.8*size,.95*size);
    }

    private ManateeSlip slip(double side) {
        return ManateeSlip.choose(water,box(FEET,1),FEET,FEET.add(-side,1,-4),TRACK,new Vec3(1,0,0));
    }

    @Test void onlyRiddenFastBoatsAndTheStrongerHorizontalSignal() {
        assertFalse(Manatee.boatDucks(false,.4));
        assertFalse(Manatee.boatDucks(true,0));
        assertFalse(Manatee.boatDucks(true,.15));
        assertTrue(Manatee.boatDucks(true,.151));
        assertEquals(TRACK,ManateeSlip.motion(TRACK.add(0,1,0),.1,0));
        assertEquals(new Vec3(-.4,0,0),ManateeSlip.motion(TRACK,-.4,0));
    }

    @Test void headOnTurnsIntoTheChannelInsteadOfRunningAheadOrOntoTheBank() {
        // Original direction points right along the track, with zero lateral separation.
        assertEquals(0,FEET.subtract(FEET.add(0,1,-4)).x);
        var route=slip(0);
        assertTrue(route.aim().x>FEET.x+3);
        assertEquals(61.45,route.aim().y,.001);
        bank=16;
        assertFalse(route.clear(water,box(FEET,1),FEET));
        for(var obstacle:new BlockState[]{Blocks.MUD.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.ICE.defaultBlockState(),Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,4)}) {
            wall=obstacle;
            assertTrue(slip(0).aim().x<FEET.x-3);
        }
        // Already to one side of the keel. Sink here instead of crossing its path.
        assertEquals(FEET.x,slip(1).aim().x,.001);
        floor=61;
        assertNull(slip(1));
        wall=Blocks.SEAGRASS.defaultBlockState();
        assertTrue(slip(1).aim().x>FEET.x);
    }

    @Test void adultShoulderNeedsRoomEvenWhenACalfCanPass() {
        var feet=FEET.add(0,0,.18);
        var boat=feet.add(0,1,-4);
        corner=new BlockPos(16,62,8);
        var facing=new Vec3(1,0,0);
        assertTrue(ManateeSlip.choose(water,box(feet,1),feet,boat,TRACK,facing).aim().x<feet.x);
        assertTrue(ManateeSlip.choose(water,box(feet,.5),feet,boat,TRACK,facing).aim().x>feet.x);
        corner=new BlockPos(16,61,7);
        // A submerged shelf offers a lane but less room to sink.
        assertTrue(slip(0).aim().x<FEET.x);
        corner=new BlockPos(16,63,7);
        assertTrue(slip(0).aim().x<FEET.x);
        corner=null;
        var exposed=FEET.add(0,1,0);
        assertNotNull(ManateeSlip.choose(water,box(exposed,1),exposed,boat,TRACK,facing));
    }

    @Test void aPassingBoatDoesNotCallTheAnimalBackIntoItsWake() {
        var past=FEET.add(0,1,4);
        var aim=ManateeSlip.choose(water,box(FEET,1),FEET,past,TRACK,TRACK).aim();
        assertEquals(FEET.x,aim.x,.001);
        assertTrue(aim.z<FEET.z-3);
        assertFalse(new ManateeSlip(aim).clear(water,box(FEET,1),FEET.add(0,0,12)));
    }

    @Test void noUnloadedReadsOrBottomlessColumnWalks() {
        floor=-2048;
        missing=1;
        assertTrue(slip(0).aim().x<FEET.x);
        assertTrue(reads<=60);
        reads=0;
        missing=0;
        assertNull(slip(0));
        assertEquals(0,reads);
    }

    @Test void swimTurnsAcrossTheTrackThenCoastsAboveTheBed() {
        for(int angle=0;angle<360;angle+=30)for(double size:new double[]{.5,1}) {
            var track=Vec3.directionFromRotation(0,angle);
            var feet=FEET;
            var velocity=Vec3.ZERO;
            float yaw=angle,pitch=0;
            var route=ManateeSlip.choose(water,box(feet,size),feet,feet.subtract(track.scale(4)),
                    track.scale(.3),track);
            assertNotNull(route);
            boolean released=false;
            for(int t=0;t<Manatee.DUCK_TICKS;t++) {
                double pace=released?0:route.speed(feet,velocity,Vec3.directionFromRotation(pitch,yaw));
                if(pace==0)released=true;
                else {
                    if(t%5==0)assertTrue(route.clear(water,box(feet,size),feet));
                    var to=route.aim().subtract(feet);
                    float heading=(float)(Mth.atan2(to.z,to.x)*Mth.RAD_TO_DEG)-90;
                    yaw+=Math.clamp(Mth.wrapDegrees(heading-yaw),-10,10);
                    float dip=(float)(-Mth.atan2(to.y,to.horizontalDistance())*Mth.RAD_TO_DEG);
                    pitch+=Math.clamp(Math.clamp(dip,-70,70)-pitch,-5,5);
                    velocity=velocity.add(Vec3.directionFromRotation(pitch,yaw)
                            .scale(pace*SwimControl.factor(Manatee.SWIM_TOP,Manatee.SWIM_SPEED)));
                }
                feet=feet.add(velocity);
                velocity=velocity.scale(SwimControl.DRAG);
                assertTrue(feet.y>61);
            }
            var delta=feet.subtract(FEET);
            assertTrue(released);
            assertTrue(Math.abs(delta.x*track.z-delta.z*track.x)>2.5);
            assertTrue(Math.abs(delta.dot(track))<1);
            assertTrue(feet.y<61.85);
        }
    }
}
