package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.LungeGoal;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.WhaleCalfGoal.*;

class WhaleCalfGoalTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private BlockPos blocked;
    private int reads,checks,east=Integer.MAX_VALUE,west=Integer.MIN_VALUE;
    private BlockPos low,high;
    private final LevelReader ocean=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->{
                    if(args[0] instanceof BlockPos first) {
                        checks++;
                        low=first;
                        high=(BlockPos)args[1];
                    }
                    yield InvocationHandler.invokeDefault(proxy,m,args);
                }
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "hasChunk"->{
                    int x=(int)args[0];
                    yield x>=(west>>4)&&x<=(east-1>>4);
                }
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(p.getX()>=west&&p.getX()<east,"read outside loaded water");
                    assertTrue(p.getX()>=low.getX()&&p.getX()<=high.getX()
                            &&p.getY()>=low.getY()&&p.getY()<=high.getY()
                            &&p.getZ()>=low.getZ()&&p.getZ()<=high.getZ(),"unverified column");
                    reads++;
                    yield (p.equals(blocked)?Blocks.ICE:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private static final Vec3 FORWARD=new Vec3(0,0,1);
    private static Swimmer swim(Vec3 at,Vec3 heading,Vec3 drift,boolean young) {
        return swim(at,heading,drift,young,0);
    }
    private static Swimmer swim(Vec3 at,Vec3 heading,Vec3 drift,boolean young,double turn) {
        return new Swimmer(at,heading,drift,turn,young,true,Whale.Work.CRUISE,
                BlowGoal.Breath.DOWN,false,LungeGoal.Phase.NONE);
    }
    private final Swimmer adult=swim(new Vec3(6,10,10),FORWARD,FORWARD.scale(.135),false);
    private final Swimmer calf=swim(adult.feet().add(FLANK,.8,-TRAIL),FORWARD,FORWARD.scale(.135),true);

    @Test void catchesUpOnEitherSideUnderTheWhaleTurnAndDragLimits() {
        for(int side:new int[]{-1,1})for(int yaw:new int[]{0,45,180,270}) {
            swimTogether(side,yaw,yaw==45?.12:.17,0);
        }
    }

    @Test void bothFlanksFollowABendingMigrationRoute() {
        for(int side:new int[]{-1,1})for(double bend:new double[]{-.14,.14})
            swimTogether(side,30,.14,bend);
    }

    private void swimTogether(int side,int yaw,double pace,double bend) {
        var forward=Vec3.directionFromRotation(0,yaw);
        var outward=new Vec3(forward.z,0,-forward.x).scale(side);
        var parent=adult.feet();
        var at=parent.add(forward.scale(-9)).add(outward.scale(12)).add(0,-1,0);
        var drift=forward.scale(.09);
        float facing=yaw,pitch=0;
        for(int t=0;t<340;t++) {
            forward=Vec3.directionFromRotation(0,(float)(yaw+t*bend));
            outward=new Vec3(forward.z,0,-forward.x).scale(side);
            var guide=swim(parent,forward,forward.scale(pace*SwimControl.DRAG),false,Math.toRadians(bend));
            var young=swim(at,Vec3.directionFromRotation(0,facing),drift,true);
            assertEquals(side,nearSide(at,guide,7));
            int before=reads;
            var order=course(ocean,young,guide,side);
            assertNotNull(order,"frame "+t);
            assertTrue(order.speed()>0&&order.speed()<=1.22);
            assertTrue(reads-before<=180,"local water only");
            var d=order.point().subtract(at);
            // SwimControl.tick limits yaw to 8 and pitch to 5 degrees.
            facing=Mth.approachDegrees(facing,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),8);
            pitch=Mth.approachDegrees(pitch,-(float)Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())),5);
            drift=drift.add(Vec3.directionFromRotation(pitch,facing).scale(.02*Whale.SWIM_SPEED*order.speed()));
            at=at.add(drift);
            drift=drift.scale(SwimControl.DRAG);
            parent=parent.add(forward.scale(pace));
            assertTrue(at.subtract(parent).dot(outward)>7.9,"cut across the fins");
        }
        assertEquals(FLANK,at.subtract(parent).dot(outward),.10);
        assertEquals(-TRAIL,at.subtract(parent).dot(forward),.10);
        assertEquals(.8,at.y-parent.y,.08);
    }

    @Test void aCalfBehindTheTailMovesOutBeforeItClosesTheGap() {
        var at=adult.feet().add(0,.8,-12);
        for(int side:new int[]{1,-1}) {
            assertEquals(side,nearSide(at,adult,side==1?2:3));
            var order=course(ocean,swim(at,FORWARD,Vec3.ZERO,true),adult,side);
            assertNotNull(order);
            var velocity=order.point().subtract(at).normalize().scale(order.speed()*.17);
            assertTrue(velocity.x*side>.09&&velocity.z<=.1501);
        }
    }

    @Test void eitherAnimalCanInterruptBeforeAnotherWaterRead() {
        assertNotNull(course(ocean,calf,adult,1));
        int before=checks;
        for(boolean young:new boolean[]{true,false}) {
            var w=young?calf:adult;
            for(var b:BlowGoal.Breath.values())
                reject(w,true,Whale.Work.CRUISE,b,b==BlowGoal.Breath.DOWN,LungeGoal.Phase.NONE);
            for(var h:LungeGoal.Phase.values())if(h!=LungeGoal.Phase.NONE)
                reject(w,true,Whale.Work.CRUISE,BlowGoal.Breath.DOWN,false,h);
            for(var work:Whale.Work.values())if(work!=Whale.Work.CRUISE)
                reject(w,true,work,BlowGoal.Breath.DOWN,false,LungeGoal.Phase.NONE);
            reject(w,false,Whale.Work.CRUISE,BlowGoal.Breath.DOWN,false,LungeGoal.Phase.NONE);
        }
        assertEquals(before,checks);
    }
    private void reject(Swimmer w,boolean calm,Whale.Work work,BlowGoal.Breath b,boolean due,LungeGoal.Phase h) {
        var changed=new Swimmer(w.feet(),w.forward(),w.drift(),w.turn(),w.young(),calm,work,b,due,h);
        assertNull(course(ocean,w.young()?changed:calf,w.young()?adult:changed,1));
    }

    @Test void noAdultsInTowNoSideSwapsOrDistantPursuit() {
        assertNull(course(ocean,adult,adult,1));
        assertNull(course(ocean,calf,calf,1));
        assertNull(course(ocean,calf,adult,-1));
        assertNull(course(ocean,calf,swim(adult.feet(),FORWARD,adult.drift(),false,.06),1));
        assertNull(course(ocean,calf,swim(adult.feet(),FORWARD,Vec3.ZERO,false),1));
        assertNull(course(ocean,swim(calf.feet(),FORWARD.reverse(),calf.drift(),true),adult,1));
        assertNull(course(ocean,swim(calf.feet(),FORWARD,FORWARD.scale(2),true),adult,1));
        assertNull(course(ocean,swim(adult.feet().add(20.01,0,0),FORWARD,Vec3.ZERO,true),adult,1));
        assertNull(course(ocean,swim(calf.feet().add(0,3.3,0),FORWARD,Vec3.ZERO,true),adult,1));
        assertEquals(0,checks);
    }

    @Test void aWallBetweenThePairOrIceInTheNextStrokeBreaksFormation() {
        assertNotNull(course(ocean,calf,adult,1));
        blocked=new BlockPos(10,11,8);
        assertNull(course(ocean,calf,adult,1),"reef between the pair");
        blocked=new BlockPos(14,12,10);
        assertNull(course(ocean,calf,adult,1),"roof over calf's next stroke");
        blocked=null;
        assertNotNull(course(ocean,calf,adult,1));
    }

    @Test void anUnloadedBorderJustOutsideTheCalfStopsAllReads() {
        assertNotNull(course(ocean,calf,adult,1));
        int before=reads;
        east=16;
        assertTrue(calf.feet().x+.9<east);
        assertNull(course(ocean,calf,adult,1));
        assertEquals(before,reads);
        east=Integer.MAX_VALUE;
        west=-16;
        var left=swim(new Vec3(-14.4,10.8,7.2),FORWARD,calf.drift(),true);
        var right=swim(new Vec3(-6,10,10),FORWARD,adult.drift(),false);
        assertNull(course(ocean,left,right,-1));
        assertEquals(before,reads);
        west=Integer.MIN_VALUE;
        assertNotNull(course(ocean,left,right,-1));
    }
}
