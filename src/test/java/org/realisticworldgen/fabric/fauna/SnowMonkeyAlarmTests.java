package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class SnowMonkeyAlarmTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Vec3 ADULT=new Vec3(.5,65,.5),RUNNER=ADULT.add(5,0,0);
    private final Spots.Claims claims=new Spots.Claims();
    private int edge=Integer.MIN_VALUE,checks;
    private Block west=Blocks.AIR;
    private boolean shelf;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var pos=(BlockPos)args[0];
                if(method.getName().equals("hasChunkAt")) {
                    checks++;
                    return pos.getX()>=edge;
                }
                assertTrue(pos.getX()>=edge,"read beyond loaded bank");
                var block=pos.getY()<65?Blocks.SNOW_BLOCK:Blocks.AIR;
                if(shelf&&(Math.abs(pos.getX())>4||Math.abs(pos.getZ())>4))block=Blocks.AIR;
                if(pos.getX()<-2&&pos.getY()==65)block=west;
                return switch(method.getName()) {
                    case "getBlockState" -> block.defaultBlockState();
                    case "getFluidState" -> block.defaultBlockState().getFluidState();
                    default -> throw new AssertionError(method);
                };
            });

    private BlockPos choose(Vec3 feet,Vec3 runner,int seed) {
        return SnowMonkey.retreat(level,claims,new UUID(0,seed),feet,runner,RandomSource.create(seed),0);
    }

    @Test void onlyNearbyRunningStartsAnAlarm() {
        assertFalse(SnowMonkey.alarmedBy(false,1));
        assertTrue(SnowMonkey.alarmedBy(true,6));
        assertFalse(SnowMonkey.alarmedBy(true,6.01));
    }

    @Test void evenDistantListenersRetreatFromTheirOwnFeetWithRoomForJitter() {
        var taken=new HashSet<BlockPos>();
        for(int id=0;id<6;id++) {
            Vec3 start=id==0?ADULT:ADULT.add(-9,0,0);
            var cell=choose(start,RUNNER,id);
            assertNotNull(cell);
            assertTrue(taken.add(cell),"competing claims");
            for(double x:new double[]{-.3,.3})for(double z:new double[]{-.3,.3}) {
                var target=Vec3.atBottomCenterOf(cell).add(x,0,z);
                assertTrue(target.distanceTo(start)>=8&&target.distanceTo(start)<=12);
                assertTrue(target.distanceTo(RUNNER)>start.distanceTo(RUNNER));
            }
        }
    }

    @Test void sideStepAtTheSpringInsteadOfHeadingBackTowardsTheRunner() {
        int id=0;
        for(var danger:List.of(Blocks.WATER,Blocks.POWDER_SNOW,Blocks.FIRE,Blocks.SWEET_BERRY_BUSH)) {
            west=danger;
            var cell=choose(ADULT,RUNNER,id++);
            assertNotNull(cell);
            assertTrue(cell.getX()>=-2&&cell.getX()<=0&&Math.abs(cell.getZ())>=8);
        }
    }

    @Test void directionTracksTheSprinterAroundTheWholeBank() {
        for(int turn=0;turn<16;turn++) {
            Vec3 start=ADULT.add(.37,0,-.45);
            Vec3 direction=Vec3.directionFromRotation(0,22.5F*turn);
            Vec3 threat=start.add(direction.scale(5));
            var cell=choose(start,threat,turn);
            assertNotNull(cell);
            Vec3 delta=Vec3.atBottomCenterOf(cell).subtract(start);
            assertTrue(delta.dot(direction)<0);
            assertTrue(delta.length()>=8&&delta.length()<=12);
        }
    }

    @Test void shortRetreatOnSmallShelfAndNoSearchOutsideLoadedTerrain() {
        shelf=true;
        var shorter=choose(ADULT,RUNNER,1);
        assertNotNull(shorter);
        assertTrue(shorter.getX()<0&&shorter.getX()>=-4&&Math.abs(shorter.getZ())<=4);
        edge=1;
        checks=0;
        assertNull(choose(ADULT,RUNNER,2));
        assertTrue(checks<=2500,"two bounded scans with five heights per column");
    }
}
