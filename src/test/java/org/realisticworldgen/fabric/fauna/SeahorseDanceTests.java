package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.Function;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.SeahorseRules.*;

class SeahorseDanceTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void meadowQueriesOncePerPickAndKeepsBladeBoundaries() {
        record Claim(BlockPos plant,AABB body) {}
        var centre=new BlockPos(-16,48,15);
        var left=centre.offset(-4,0,0);
        var right=centre.offset(4,0,0);
        var calls=new int[1];
        var owners=new java.util.ArrayList<Claim>();
        owners.add(new Claim(left.above(),new AABB(left.offset(-6,0,0))));
        // On the right the body touches the old search box but does not intersect it.
        owners.add(new Claim(right,new AABB(right.offset(-7,0,0))));
        Function<AABB,List<Claim>> find=box->{
            calls[0]++;
            return owners.stream().filter(c->box.intersects(c.body())).toList();
        };
        var from=Vec3.atCenterOf(centre);
        var far=centre.offset(4,4,4);
        var random=RandomSource.create(847);
        int[] reads={0};
        assertNull(pickFreePlant(from,p->{reads[0]++;return p.equals(far);},
                find,Claim::plant,Claim::body,random));
        assertEquals(257,reads[0]);
        assertEquals(0,calls[0]);
        var blades=List.of(far,left,right);
        assertEquals(right,pickFreePlant(from,blades::contains,find,Claim::plant,Claim::body,random));
        assertEquals(1,calls[0]);
        var control=RandomSource.create(847);
        control.nextDouble();
        assertEquals(control.nextLong(),random.nextLong());
        owners.add(new Claim(right,new AABB(right)));
        assertNull(pickFreePlant(from,blades::contains,find,Claim::plant,Claim::body,random));
        assertEquals(2,calls[0]);
    }

    private static final class Fish extends SeahorseDance.Dancer {
        Vec3 feet,swim=Vec3.ZERO;
        boolean calm=true;
        int now;
        public boolean canUse() {return invited();}
        long clock() {return now;}
        int left,frames,bright,stops;
        Fish(Vec3 p) {feet=p;}
        public Vec3 feet() {return feet;}
        public boolean calm(LevelReader sea) {return calm;}
        public void swim(Vec3 step,int remaining) {
            assertTrue(step.length()<=SWIM_TOP+1e-7);
            swim=step;
            frames++;
            left=remaining;
            if(left>0)assertEquals(GREET_TICKS-bright++,left);
        }
        public void release() {stops++;left=0;swim=Vec3.ZERO;}
        void move(SeahorseDance dance,long now) {
            dance.tick(this,now);
            feet=feet.add(swim);
        }
    }

    private final Vec3 center=new Vec3(15.75,21.05,3.4);
    private BlockPos hazard;
    private Block block=Blocks.AIR;
    private boolean loaded=true;
    private int reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->loaded||((BlockPos)args[0]).getX()<16;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(loaded||p.getX()<16,"unloaded read");
                    reads++;
                    yield (p.equals(hazard)?block:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void bothTickOrdersGetTheWholeTurnAfterTheApproach() {
        for(boolean reverse:new boolean[]{false,true})
            for(var offset:new Vec3[]{new Vec3(3,0,0),new Vec3(0,0,-3),new Vec3(-1,.45,1),new Vec3(.35,0,0)}) {
                var a=new Fish(center.add(offset));
                var b=new Fish(center.subtract(offset));
                var dance=SeahorseDance.invite(sea,a,b,50);
                assertNotNull(dance);
                var start=offset.multiply(1,0,1).normalize();
                for(int tick=50;tick<360&&a.stops==0;tick++) {
                    boolean flip=reverse^(tick%2==0);
                    int before=reads;
                    (flip?b:a).move(dance,tick);
                    (flip?a:b).move(dance,tick);
                    assertEquals(a.frames,b.frames);
                    assertEquals(a.left,b.left);
                    assertTrue(reads-before<=16);
                    assertEquals(0,a.feet.lerp(b.feet,.5).distanceTo(center),1e-6);
                    if(a.left>0) {
                        var p=a.feet.subtract(center);
                        assertEquals(CIRCLE_RADIUS,p.length(),1e-6);
                        assertEquals(1.2,a.feet.distanceTo(b.feet),1e-6);
                        assertEquals(Math.cos(a.bright*Math.PI*2/GREET_TICKS),p.dot(start)/CIRCLE_RADIUS,1e-6);
                    }
                }
                assertTrue(a.frames>GREET_TICKS,"approach did not get its own time");
                assertEquals(GREET_TICKS,a.bright);
                assertEquals(GREET_TICKS,b.bright);
                assertEquals(1,a.stops);
                assertEquals(1,b.stops);
            }
    }

    @Test void alternatingMinecraftSelectorsGiveBothFishEveryFrameAndYieldToPanic() {
        for(boolean panic:new boolean[]{false,true}) {
            var a=new Fish(center.add(3,0,0));
            var b=new Fish(center.add(-3,0,0));
            var first=new GoalSelector();
            var second=new GoalSelector();
            first.addGoal(2,a);
            second.addGoal(2,b);
            second.addGoal(1,new Goal() {
                {setFlags(java.util.EnumSet.of(Flag.MOVE));}
                @Override public boolean canUse() {return panic&&b.bright>=45;}
            });
            assertNotNull(SeahorseDance.invite(sea,a,b,0));
            int done=-1,cost=0;
            for(int i=0;i<310;i++) {
                a.now=b.now=i;
                if(i%2==0)first.tick();else first.tickRunningGoals(false);
                a.feet=a.feet.add(a.swim);
                if(i%2!=0)second.tick();else second.tickRunningGoals(false);
                b.feet=b.feet.add(b.swim);
                if(a.stops>0&&done<0) {done=i;cost=reads;}
            }
            assertEquals(1,a.stops);
            assertEquals(1,b.stops);
            assertFalse(a.invited()||b.invited());
            assertEquals(a.bright,b.bright);
            if(panic)assertTrue(a.bright>=45&&a.bright<=47);
            else assertEquals(GREET_TICKS,a.bright);
            assertEquals(cost,reads,"no more water checks after release");
        }
    }

    @Test void aLatePartnerMustTakeMoveBeforeEitherSwims() {
        var a=new Fish(center.add(.6,0,0));
        var b=new Fish(center.add(-.6,0,0));
        var dance=SeahorseDance.invite(sea,a,b,1);
        for(int i=1;i<=4;i++)a.move(dance,i);
        b.move(dance,4);
        assertEquals(0,a.frames);
        assertEquals(0,b.frames);
        b.move(dance,5);
        a.move(dance,5);
        assertEquals(GREET_TICKS,b.left);
        a.move(dance,6);
        b.move(dance,7);
        assertEquals(1,a.stops);
        assertEquals(1,b.stops);
        assertEquals(0,a.left);
        assertEquals(0,b.left);
    }

    @Test void unclaimedInvitationAndStalledRouteTimeOut() {
        for(boolean both:new boolean[]{false,true}) {
            var a=new Fish(center.add(2,0,0));
            var b=new Fish(center.add(-2,0,0));
            var dance=SeahorseDance.invite(sea,a,b,0);
            for(int i=0;i<110;i++) {
                dance.tick(a,i);
                if(both)dance.tick(b,i);
            }
            assertEquals(1,a.stops);
            assertEquals(1,b.stops);
            assertEquals(0,a.bright);
            if(!both)assertEquals(0,a.frames);
        }
    }

    @Test void alarmGoalLossOrDisplacementReleasesBothEvenDuringApproach() {
        for(int at:new int[]{6,95}) for(int reason=0;reason<3;reason++) {
            var a=new Fish(center.add(3,0,0));
            var b=new Fish(center.add(-3,0,0));
            var dance=SeahorseDance.invite(sea,a,b,0);
            for(int i=0;i<at;i++) {a.move(dance,i);b.move(dance,i);}
            assertEquals(at>50,a.left>0);
            if(reason==0)b.calm=false;
            if(reason==1)dance.stop();
            if(reason==2)a.feet=a.feet.add(.3,0,0);
            a.move(dance,at);
            b.move(dance,at);
            assertEquals(0,a.left);
            assertEquals(0,b.left);
            assertEquals(1,a.stops);
            assertEquals(1,b.stops);
        }
    }

    @Test void preflightAcceptsBladesButRejectsBlockedOrUnloadedWater() {
        var a=new Fish(center.add(3,0,0));
        var b=new Fish(center.add(-3,0,0));
        hazard=BlockPos.containing(center);
        for(var plant:new Block[]{Blocks.KELP,Blocks.KELP_PLANT,Blocks.SEAGRASS,Blocks.TALL_SEAGRASS}) {
            block=plant;
            var dance=SeahorseDance.invite(sea,a,b,0);
            assertNotNull(dance);
            dance.stop();
        }
        for(var hazardBlock:new Block[]{Blocks.STONE,Blocks.AIR,Blocks.ICE}) {
            block=hazardBlock;
            assertNull(SeahorseDance.invite(sea,a,b,0));
        }
        hazard=BlockPos.containing(center.add(2,0,0));
        assertNull(SeahorseDance.invite(sea,a,b,0));
        hazard=null;
        loaded=false;
        assertNull(SeahorseDance.invite(sea,a,b,0));
        loaded=true;
        a.stops=b.stops=0;
        var dance=SeahorseDance.invite(sea,a,b,0);
        dance.tick(a,0);
        dance.tick(b,0);
        loaded=false;
        dance.tick(a,1);
        assertEquals(1,b.stops);
        assertEquals(0,a.frames);
    }

    @Test void aLateBlockAndAnOverlappingPairNeverMoveThroughEachOther() {
        for(double gap:new double[]{.1,.6}) {
            var a=new Fish(center.add(gap,0,0));
            var b=new Fish(center.add(-gap,0,0));
            var dance=SeahorseDance.invite(sea,a,b,0);
            if(gap==.1) {
                assertNull(dance);
                continue;
            }
            dance.tick(a,0);
            dance.tick(b,0);
            hazard=BlockPos.containing(b.feet);
            dance.tick(a,1);
            assertEquals(1,b.stops);
            assertEquals(0,a.frames);
        }
    }

    @Test void distanceAndAlarmVetoesCostNoWorldReads() {
        var a=new Fish(center.add(3.001,0,0));
        var b=new Fish(center.add(-3,0,0));
        assertNull(SeahorseDance.invite(sea,a,b,0));
        a.feet=center;
        b.calm=false;
        assertNull(SeahorseDance.invite(sea,a,b,0));
        assertEquals(0,reads);
    }
}
