package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.PatrolWaterGoal.*;

class ReefSharkGlanceTests implements PatrolWaterGoal.World {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos home=new BlockPos(15,62,3);
    private final Spots.Claims claims=new Spots.Claims();
    private Vec3 pos=Vec3.atCenterOf(home),diver=pos.add(8,0,0);
    private long now,hurt=Long.MIN_VALUE;
    public Sea sea() {return (x,y,z)->y>=60&&y<=62;}
    public Spots.Claims claims() {return claims;}
    public long now() {return now;}
    public Vec3 position() {return pos;}
    public double height() {return ReefShark.HEIGHT;}
    public Vec3 swimmerNear(double reach) {return diver;}
    public long hurtAt() {return hurt;}
    public Vec3 attacker() {return diver;}
    public boolean stationBlock(BlockPos pos) {throw new AssertionError();}

    @Test void rightAndLeftAcrossHeadingsButNeverHeadOnBehindOrAtContact() {
        for(int yaw=-180;yaw<180;yaw+=15) {
            var ahead=Vec3.directionFromRotation(0,yaw);
            var right=new Vec3(-ahead.z,0,ahead.x);
            assertEquals(1,ReefSharkGlance.bearing(pos,yaw,pos.add(right.scale(5))));
            assertEquals(-1,ReefSharkGlance.bearing(pos,yaw,pos.add(right.scale(-5))));
            for(var d:new Vec3[]{right.scale(3),right.scale(8),right.scale(4).add(0,3,0),ahead.scale(5),ahead.scale(-5)})
                assertEquals(0,ReefSharkGlance.bearing(pos,yaw,pos.add(d)));
        }
    }

    @Test void wallAirGapOrMissingChunkBreakTheViewWithoutReadingMissingCells() {
        int[] stop={0};
        LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,m,args)->{
                    var cell=(BlockPos)args[0];
                    boolean missing=stop[0]==3&&cell.getX()>=16;
                    if(m.getName().equals("hasChunkAt"))return !missing;
                    assertEquals("getBlockState",m.getName());
                    assertFalse(missing);
                    return (cell.getX()!=17?Blocks.WATER:switch(stop[0]) {
                        case 1 -> Blocks.BRAIN_CORAL_BLOCK;
                        case 2 -> Blocks.AIR;
                        default -> Blocks.WATER;
                    }).defaultBlockState();
                });
        for(;stop[0]<4;stop[0]++)
            assertEquals(stop[0]==0,ReefSharkGlance.open(sea,pos,pos.add(4,0,0)));
    }

    @Test void originalAdultRollCanReachABroadsideAndOnlyOneCheckPerPass() {
        assertTrue(VanillaHabitats.accepts("reef_shark","warm_ocean"));
        int looks=0,passes=0;
        for(int seed=0;seed<128;seed++) {
            pos=Vec3.atCenterOf(home);
            now=0;
            var run=new Run(ReefShark.patrol(false),new UUID(17,seed),home,RandomSource.create(seed*101L));
            var look=new ReefSharkGlance();
            var point=run.tick(this).target();
            if(!ReefSharkGlance.pass(run)) {
                assertFalse(look.due(run,point,0));
                run.release(this);
                continue;
            }
            passes++;
            boolean tried=false;
            for(int t=1;t<200;t++) {
                now=t;
                if(look.due(run,pos,t)) {
                    assertFalse(tried);
                    tried=true;
                    assertTrue(pos.distanceTo(point)<=4);
                    var d=point.subtract(pos);
                    float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
                    if(ReefSharkGlance.bearing(pos,yaw,diver)!=0)looks++;
                }
                pos=pos.add(point.subtract(pos).normalize().scale(ReefShark.TOP));
                if(run.tick(this).target()!=point)break;
            }
            run.release(this);
        }
        assertTrue(looks>0&&looks<passes&&passes<128);
    }

    @Test void boltAndGoalPreemptionDoNotRestartTheLook() {
        var run=new Run(ReefShark.patrol(false).curious(16,1,1,100),new UUID(17,1),home,RandomSource.create(83));
        var look=new ReefSharkGlance();
        var aim=run.tick(this).target();
        assertTrue(look.due(run,aim,1));
        look.stop();
        assertFalse(look.due(run,aim,100));
        hurt=now=2;
        assertEquals(Phase.BOLT,run.tick(this).phase());
        assertFalse(look.due(run,run.target(),200));
    }
}
