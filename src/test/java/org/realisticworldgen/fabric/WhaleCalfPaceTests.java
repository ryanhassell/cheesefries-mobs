package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.UUID;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.realisticworldgen.client.WhaleModel;
import org.realisticworldgen.client.WhaleRenderState;
import org.realisticworldgen.fabric.mob.SwimMotion;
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

class WhaleCalfPaceTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final UUID CALF=new UUID(1,2),OTHER=new UUID(1,3);
    private static final Vec3 FORWARD=new Vec3(0,0,1);
    private static final double PUSH=.02*Whale.SWIM_SPEED,DRAG=SwimControl.DRAG;
    private int missing=Integer.MAX_VALUE,reads;
    private BlockPos wall;
    private final LevelReader ocean=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    reads++;
                    assertNotEquals(missing,p.getX()>>4);
                    yield (p.equals(wall)?Blocks.ICE:Blocks.WATER).defaultBlockState();
                }
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private static Swimmer swim(Vec3 pos,Vec3 heading,Vec3 drift,boolean baby) {
        return new Swimmer(pos,heading,drift,0,baby,true,Whale.Work.CRUISE,
                BlowGoal.Breath.DOWN,false,LungeGoal.Phase.NONE);
    }
    private final Swimmer parent=swim(new Vec3(6,10,10),FORWARD,FORWARD.scale(.153),false);
    private final Swimmer trailing=swim(parent.feet().add(9,.8,-13),FORWARD,FORWARD.scale(.13),true);

    private static Vec3 push(Vec3 v,Vec3 axis,double modifier) {return v.add(axis.scale(PUSH*modifier));}
    private record Trip(int caught,double leastPace,double minSide,double endGap) {}

    // Project the baked blades onto the cross-track axis, including the calf's approach yaw.
    private static final class Sweep {
        final ModelPart root=WhaleModel.createBodyLayer().bakeRoot();
        final WhaleModel model=new WhaleModel(root);
        final WhaleRenderState state=new WhaleRenderState();
        final SwimMotion motion=Whale.Swim.motion();
        double reach(boolean calf,float yaw,float turn,double speed) {
            state.ageScale=calf?.5F:1;
            state.individual=calf?.37F:0;
            state.effort=(float)Math.min(1,speed/.15);
            state.stroke+=motion.rate(state.effort);
            state.turn=Math.clamp(turn/4F,-1,1);
            model.setupAnim(state);
            double[] width={0};
            float angle=yaw*Mth.DEG_TO_RAD;
            var p=new Vector3f();
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                    width[0]=Math.max(width[0],Math.abs(p.x*Mth.cos(angle))+Math.abs(p.z*Mth.sin(angle)));
                }
            });
            return width[0];
        }
    }

    private Trip crossing(int side,int yaw,boolean parentFirst,boolean respond) {
        Vec3 axis=Vec3.directionFromRotation(0,yaw);
        Vec3 outward=new Vec3(axis.z,0,-axis.x).scale(side);
        Vec3 guide=parent.feet(),at=guide.add(outward.scale(9.2)).add(axis.scale(-13)).add(0,.8,0);
        Vec3 drift=axis.scale(.13),adultDrift=axis.scale(.153);
        float facing=yaw;
        var pace=new WhaleCalfPace();
        double slow=1,near=100,gap=100;
        int caught=999;
        boolean check=yaw==0&&side==1&&respond;
        Sweep big=check?new Sweep():null,small=check?new Sweep():null;
        double clearance=100;
        for(int t=0;t<300;t++) {
            var adult=swim(guide,axis,adultDrift,false);
            var calf=swim(at,Vec3.directionFromRotation(0,facing),drift,true);
            double speed=1;
            if(parentFirst) {
                if(respond) speed=pace.speed(t,calf,adult);
                adultDrift=push(adultDrift,axis,speed);
                guide=guide.add(adultDrift);
                adultDrift=adultDrift.scale(DRAG);
                adult=swim(guide,axis,adultDrift,false);
            }
            var order=course(ocean,calf,adult,side);
            assertNotNull(order,"escort lost at "+t);
            if(respond) pace.observe(t,CALF,calf,adult);
            var d=order.point().subtract(at);
            float prior=facing;
            facing=Mth.approachDegrees(facing,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),8);
            drift=push(drift,Vec3.directionFromRotation(0,facing),order.speed());
            at=at.add(drift);
            drift=drift.scale(DRAG);
            if(!parentFirst) {
                if(respond) speed=pace.speed(t,swim(at,Vec3.directionFromRotation(0,facing),drift,true),adult);
                adultDrift=push(adultDrift,axis,speed);
                guide=guide.add(adultDrift);
                adultDrift=adultDrift.scale(DRAG);
            }
            assertTrue(speed>=WhaleCalfPace.SLOW&&speed<=1);
            slow=Math.min(slow,speed);
            gap=guide.subtract(at).dot(axis)-TRAIL;
            near=Math.min(near,at.subtract(guide).dot(outward));
            if(check) {
                double combined=big.reach(false,0,0,adultDrift.length()/DRAG)
                        +small.reach(true,facing-yaw,facing-prior,drift.length()/DRAG);
                clearance=Math.min(clearance,at.subtract(guide).dot(outward)-combined);
            }
            if(gap<=1&&caught==999) caught=t+1;
        }
        if(check) assertTrue(clearance>.25,"fin clearance "+clearance);
        return new Trip(caught,slow,near,gap);
    }
    @Test void coastingHelpsARealEscortOrderCatchUpOnBothSidesInEitherTickOrder() {
        for(int side:new int[]{-1,1}) for(int yaw:new int[]{0,45}) for(boolean first:new boolean[]{true,false}) {
            var ordinary=crossing(side,yaw,first,false);
            var together=crossing(side,yaw,first,true);
            assertEquals(1,ordinary.leastPace);
            assertEquals(WhaleCalfPace.SLOW,together.leastPace);
            assertTrue(together.caught+90<ordinary.caught&&together.caught<160);
            assertTrue(together.minSide>FLANK-.1);
            assertEquals(0,together.endGap,.2);
        }
    }

    @Test void onlyTheTrailingCalfOnAnOpenFlankCanAskForTime() {
        var pace=new WhaleCalfPace();
        for(var rejected:new Swimmer[]{
                parent,swim(parent.feet().add(FLANK,0,-TRAIL),FORWARD,trailing.drift(),true),
                swim(parent.feet().add(FLANK,0,9),FORWARD,trailing.drift(),true),
                swim(parent.feet().add(0,0,-12),FORWARD,trailing.drift(),true),
                swim(parent.feet().add(9,0,-16),FORWARD,trailing.drift(),true),
                swim(parent.feet().add(13,0,-10),FORWARD,trailing.drift(),true),
                swim(parent.feet().add(9,3.1,-13),FORWARD,trailing.drift(),true),
                swim(trailing.feet(),FORWARD.reverse(),trailing.drift(),true),
                swim(trailing.feet(),FORWARD,Vec3.ZERO,true)}) {
            pace.observe(10,CALF,rejected,parent);
            assertEquals(1,pace.speed(10,trailing,parent));
        }
        pace.observe(10,CALF,trailing,trailing);
        assertEquals(1,pace.speed(10,trailing,parent));
        pace.observe(10,CALF,trailing,parent);
        assertEquals(WhaleCalfPace.SLOW,pace.speed(10,trailing,parent));
        var closer=swim(parent.feet().add(9,.8,-5),FORWARD,trailing.drift(),true);
        assertTrue(pace.speed(10,closer,parent)>.9);
        var beside=swim(parent.feet().add(9,.8,-TRAIL),FORWARD,trailing.drift(),true);
        assertEquals(1,pace.speed(10,beside,parent));
    }

    @Test void lostSightDoesNotLeaveASlowOrderOrForceAChunk() {
        var pace=new WhaleCalfPace();
        assertNotNull(course(ocean,trailing,parent,1));
        pace.observe(10,CALF,trailing,parent);
        assertTrue(pace.speed(11,trailing,parent)<1);
        wall=BlockPos.containing(trailing.feet().add(0,.9,0).lerp(parent.feet().add(0,1.7,0),.5));
        assertNull(course(ocean,trailing,parent,1));
        pace.release(11,CALF);
        assertEquals(1,pace.speed(11,trailing,parent));
        wall=null;
        int before=reads;
        missing=1;
        assertNull(course(ocean,trailing,parent,1));
        assertEquals(before,reads);
    }

    @Test void staleOrUnrelatedSignalsCannotMaintainOrCancelAnEscort() {
        var pace=new WhaleCalfPace();
        pace.observe(15,CALF,trailing,parent);
        pace.observe(16,OTHER,trailing,parent);
        pace.release(16,OTHER);
        assertTrue(pace.speed(16,trailing,parent)<1);
        assertEquals(1,pace.speed(17,trailing,parent));
        assertEquals(1,pace.speed(18,trailing,parent));
    }

    @Test void theWaitIsBoundedEvenWhenTheCalfCannotGetCloser() {
        var pace=new WhaleCalfPace();
        for(int t=0;t<=WhaleCalfPace.LIMIT+WhaleCalfPace.REST;t++) {
            pace.observe(t,CALF,trailing,parent);
            boolean resting=t>=WhaleCalfPace.LIMIT&&t<WhaleCalfPace.LIMIT+WhaleCalfPace.REST;
            assertEquals(resting?1:WhaleCalfPace.SLOW,pace.speed(t,trailing,parent));
        }
    }

    @Test void eitherAnimalCanBreakFormationBeforeTheNextRouteOrder() {
        for(var w:new Swimmer[]{parent,trailing}) {
            for(var b:BlowGoal.Breath.values())
                interrupted(w,true,Whale.Work.CRUISE,b,b==BlowGoal.Breath.DOWN,LungeGoal.Phase.NONE);
            for(var work:Whale.Work.values())if(work!=Whale.Work.CRUISE)
                interrupted(w,true,work,BlowGoal.Breath.DOWN,false,LungeGoal.Phase.NONE);
            for(var hunt:LungeGoal.Phase.values())if(hunt!=LungeGoal.Phase.NONE)
                interrupted(w,true,Whale.Work.CRUISE,BlowGoal.Breath.DOWN,false,hunt);
            interrupted(w,false,Whale.Work.CRUISE,BlowGoal.Breath.DOWN,false,LungeGoal.Phase.NONE);
        }
        assertEquals(0,reads);
    }

    private void interrupted(Swimmer w,boolean calm,Whale.Work work,BlowGoal.Breath breath,boolean due,LungeGoal.Phase hunt) {
        var changed=new Swimmer(w.feet(),w.forward(),w.drift(),0,w.young(),calm,work,breath,due,hunt);
        var pace=new WhaleCalfPace();
        pace.observe(30,CALF,trailing,parent);
        assertTrue(pace.speed(30,trailing,parent)<1);
        assertEquals(1,pace.speed(31,w.young()?changed:trailing,w.young()?parent:changed));
        assertEquals(1,pace.speed(31,trailing,parent));
    }
}
