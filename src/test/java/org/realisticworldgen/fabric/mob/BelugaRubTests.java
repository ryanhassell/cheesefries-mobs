package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.season.SeasonCalendar.Season;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.MoultRubGoal.*;

class BelugaRubTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos cell=new BlockPos(15,12,-1);
    private final Vec3 centre=Vec3.atBottomCenterOf(cell).add(0,.035,0);
    private final Map<BlockPos,BlockState> changed=new HashMap<>();
    private int depth=2,reads;
    private boolean edge;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->!edge||((BlockPos)args[0]).getX()<16;
                case "hasChunksAt"->!edge||((BlockPos)args[1]).getX()<16;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertFalse(edge&&p.getX()>=16);
                    reads++;
                    int dy=p.getY()-cell.getY();
                    yield changed.getOrDefault(p,(dy<0?Blocks.GRAVEL:dy<depth?Blocks.WATER:Blocks.AIR).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    @Test void aHighArrivalSettlesBeforeTheFirstTickCounts() {
        var rub=new BelugaRub(cell,Vec3.atBottomCenterOf(cell),0);
        var high=centre.add(.1,.9,0);
        assertTrue(Spots.arrived(high,Vec3.atBottomCenterOf(cell),Spots.ARRIVED));
        assertTrue(bedBlock(sea.getBlockState(BlockPos.containing(high).below())));
        Vec3 step=rub.step(sea,cell,high,Vec3.ZERO);
        assertNotNull(step);
        assertTrue(step.y<0);
        assertEquals(0,rub.held());
        for(int tick=0;tick<28&&step!=null;tick++)step=rub.step(sea,cell,high,Vec3.ZERO);
        assertNull(step,"no infinite roll if the swimmer cannot settle");
        assertEquals(0,rub.held());
    }

    @Test void eightyGroundedTicksWithTwoPassesAndAQuietFinish() {
        for(depth=1;depth<=3;depth++)for(int yaw=0;yaw<360;yaw+=15) {
            var axis=Vec3.directionFromRotation(0,yaw);
            var rub=new BelugaRub(cell,Vec3.atBottomCenterOf(cell),yaw);
            Vec3 p=centre.add(.55,.84,-.35),v=Vec3.ZERO;
            int turns=0,last=0,ticks=0;
            double min=0,max=0;
            while(!rolled(rub.held())) {
                assertTrue(++ticks<=108);
                var motion=rub.step(sea,cell,p,v);
                assertNotNull(motion);
                assertTrue(motion.length()<.075001);
                if(rub.held()>0) {
                    assertEquals(cell,BlockPos.containing(p));
                    assertEquals(.035,p.y-cell.getY(),.0201);
                    double along=p.subtract(centre).dot(axis);
                    if(along>.2||along<-.2) {
                        int sign=along>0?1:-1;
                        if(last!=sign)turns++;
                        last=sign;
                    }
                    min=Math.min(min,along);
                    max=Math.max(max,along);
                }
                p=p.add(motion);
                v=motion.scale(SwimControl.DRAG);
            }
            assertTrue(ticks>HOLD);
            assertEquals(80,rub.held());
            assertEquals(4,turns);
            assertTrue(max-min>.56);
            assertEquals(0,p.distanceTo(centre),1e-6);
            assertEquals(0,v.length(),1e-6);
        }
    }

    @Test void naturalSubstrateAndAnOpenSurfaceAreRequired() {
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.GRAVEL,Blocks.CLAY,Blocks.SAND,Blocks.RED_SAND}) {
            changed.put(cell.below(),block.defaultBlockState());
            assertTrue(BelugaRub.shallow(sea,cell));
        }
        changed.put(cell.below(),Blocks.STONE.defaultBlockState());
        assertFalse(BelugaRub.shallow(sea,cell));
        changed.clear();
        depth=4;
        assertFalse(BelugaRub.shallow(sea,cell));
        depth=1;
        changed.put(cell.above(),Blocks.ICE.defaultBlockState());
        assertFalse(BelugaRub.shallow(sea,cell));
        changed.clear();
        changed.put(cell.south(2),Blocks.STONE.defaultBlockState());
        assertNull(new BelugaRub(cell,Vec3.atBottomCenterOf(cell),0).step(sea,cell,centre,Vec3.ZERO),"nose at a bank");
        changed.clear();
        edge=true;
        reads=0;
        assertNull(new BelugaRub(cell,Vec3.atBottomCenterOf(cell),0).step(sea,cell,centre,Vec3.ZERO));
        assertEquals(0,reads);
    }

    @Test void changedBedOrInterruptionOnTickEightyCannotFinishTheMoult() {
        for(int cause=0;cause<7;cause++) {
            changed.clear();
            depth=2;
            edge=false;
            var rub=new BelugaRub(cell,Vec3.atBottomCenterOf(cell),90);
            Vec3 feet=centre,velocity=Vec3.ZERO;
            for(int t=1;t<80;t++) {
                var movement=rub.step(sea,cell,feet,velocity);
                assertNotNull(movement);
                feet=feet.add(movement);
                velocity=movement.scale(SwimControl.DRAG);
            }
            switch(cause) {
                case 0->changed.put(cell.below(),Blocks.STONE.defaultBlockState());
                case 1->depth=4;
                case 2->feet=feet.add(0,.1,0);
                case 3->velocity=new Vec3(.3,0,0);
                case 4->changed.put(cell.west(2),Blocks.ICE.defaultBlockState());
                case 5->edge=true;
                case 6->feet=feet.add(0,0,.2);
            }
            assertNull(rub.step(sea,cell,feet,velocity));
            assertFalse(rolled(rub.held()));
        }
    }

    @Test void approachJitterAndTheFinalStepUseTheSameContactGeometryAsThePool() {
        var target=Spots.jitter(new Spots.LevelEnv(sea),cell,net.minecraft.util.RandomSource.create(42L),LooseSpots.POINT_R,p->true);
        var feet=Vec3.atBottomCenterOf(cell).add(0,.86,0);
        assertTrue(Spots.arrived(feet,target,SwimControl.ARRIVED));
        var rub=new BelugaRub(cell,target,0);
        var velocity=Vec3.ZERO;
        int contacts=0;
        for(int t=0;t<125&&!rolled(rub.held());t++) {
            if(feet.y-cell.getY()<=.05501)contacts++;
            var step=rub.step(sea,cell,feet,velocity);
            assertNotNull(step);
            feet=feet.add(step);
            velocity=step.scale(SwimControl.DRAG);
            assertEquals(contacts,rub.held());
            assertEquals(cell,BlockPos.containing(feet));
        }
        assertEquals(80,contacts);
        assertTrue(feet.subtract(centre).horizontalDistance()>.01);
    }

    @Test void selectedBedRetainsCapacityAndCanBeReleased() {
        var env=new Spots.LevelEnv(sea);
        var claims=new Spots.Claims();
        var random=net.minecraft.util.RandomSource.create(23L);
        for(int i=0;i<3;i++) {
            var id=new java.util.UUID(i,42);
            var picked=chooseBed(env,claims,id,cell,random,cell::equals,cell.below()::equals,0);
            if(i<2)assertEquals(cell,picked);
            else assertNull(picked);
        }
        claims.release(cell,LooseSpots.RUB,new java.util.UUID(0,42));
        assertEquals(cell,chooseBed(env,claims,new java.util.UUID(2,42),cell,random,cell::equals,cell.below()::equals,1));
    }

    @Test void onlyAnUnmoultedCalmAdultInSummer() {
        for(var season:Season.values())assertEquals(season==Season.SUMMER,wants(season,false,false,false));
        assertFalse(wants(Season.SUMMER,true,false,false));
        assertFalse(wants(Season.SUMMER,false,true,false));
        assertFalse(wants(Season.SUMMER,false,false,true));
        assertFalse(nextMoulted(true,Season.SPRING));
        assertTrue(nextMoulted(true,Season.WINTER));
    }
}
