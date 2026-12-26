package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Orca.Work.*;
import static org.realisticworldgen.fabric.OrcaFamilyRoll.*;

class OrcaFamilyRollTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private int checks,reads,missing=Integer.MAX_VALUE;
    private BlockPos obstacle,low,high;
    private Block material=Blocks.AIR;
    private final LevelReader water=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "hasChunksAt"->{
                    if(args[0] instanceof BlockPos p) {low=p;high=(BlockPos)args[1];checks++;}
                    yield InvocationHandler.invokeDefault(proxy,m,args);
                }
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    if(low!=null) assertTrue(low.getX()<=p.getX()&&p.getX()<=high.getX()
                            &&low.getY()<=p.getY()&&p.getY()<=high.getY()
                            &&low.getZ()<=p.getZ()&&p.getZ()<=high.getZ());
                    reads++;
                    yield (p.equals(obstacle)?material:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private final Vec3 feet=new Vec3(12,10,8),f=new Vec3(0,0,1),v=f.scale(.18);
    private final Swim cow=new Swim(feet,f,v),calf=new Swim(flank(feet,0,1),f,v);
    private final OrcaFamilyRoll adult=new OrcaFamilyRoll(),young=new OrcaFamilyRoll();

    @Test void flankStaysAtFullWidthOnBothSidesEvenWhenTheCowDives() {
        for(int side:new int[]{-1,1}) for(int yaw=0;yaw<360;yaw+=15) {
            var forward=Vec3.directionFromRotation(0,yaw);
            var delta=flank(feet,yaw,side).subtract(feet);
            assertEquals(Orca.FLANK,side*(delta.x*forward.z-delta.z*forward.x),.001);
            assertEquals(-1.4,delta.dot(forward),.001);
            assertEquals(0,delta.y);
        }
    }

    @Test void movingPairCanFinishAtSwimControlSpeedsWithoutExtraSteering() {
        for(int side:new int[]{-1,1}) for(int yaw:new int[]{0,45,180})
            for(double pace:new double[]{.16,.335}) for(boolean adultFirst:new boolean[]{true,false})
                cruise(side,yaw,pace,adultFirst);
    }

    private void cruise(int side,int yaw,double pace,boolean adultFirst) {
        var mother=new OrcaFamilyRoll();
        var child=new OrcaFamilyRoll();
        var forward=Vec3.directionFromRotation(0,yaw);
        var at=flank(feet,yaw,side);
        var drift=forward.scale(pace*SwimControl.DRAG);
        float lead=0,answer=0;
        // Let the two swimmers settle for one check interval. The goal
        // steers before travel and the pair is evaluated just after it.
        for(int t=-CHECK;t<LENGTH;t++) {
            var pos=feet.add(forward.scale(pace*(t+CHECK+(adultFirst?1:0))));
            var d=flank(pos,yaw,side).subtract(at);
            if(d.length()>=SwimControl.ARRIVED)
                drift=drift.add(d.normalize().scale(.021*1.1*Orca.SWIM_SPEED));
            at=at.add(drift);
            drift=drift.scale(SwimControl.DRAG);
            if(t<0) continue;
            if(adultFirst&&mother.active()) assertTrue(mother.renew(t,false));
            int before=reads;
            child.meet(water,t,mother,side,true,new Swim(pos,forward,forward.scale(pace*SwimControl.DRAG)),
                    new Swim(at,forward,drift));
            assertTrue(child.active()&&mother.active(),"interrupted at "+t+" pace "+pace+" lag "+d);
            assertTrue(reads-before>0&&reads-before<=1200);
            assertEquals(side>0?FAMILY_LEFT:FAMILY_RIGHT,mother.work());
            assertNotEquals(mother.work(),child.work());
            if(!adultFirst) assertTrue(mother.renew(t,false));
            // Use the same phase quantisation the client receives.
            float phase=Math.round(child.phase(t)*100)/100F;
            lead=ease(lead,mother.work(),phase,false);
            answer=ease(answer,child.work(),phase,true);
            if(t==DELAY) {assertTrue(lead*side>.6F);assertEquals(0,answer,0F);}
            if(t==DELAY+12) {assertEquals(side,lead);assertEquals(-side,answer);}
        }
        assertEquals(0,lead,0F);
        assertEquals(0,answer,.02);
        assertFalse(child.renew(LENGTH,true));
        child.meet(water,LENGTH,mother,side,true,cow,calf);
        assertFalse(child.active()||mother.active());
    }

    @Test void fullAndInterruptedRollsEaseBackToCruiseOnEitherSide() {
        for(var work:new Orca.Work[]{FAMILY_RIGHT,FAMILY_LEFT}) for(boolean calf:new boolean[]{false,true})
            for(int ticks:new int[]{LENGTH,DELAY+13,1}) {
                float bank=0;
                for(int t=0;t<ticks;t++) {
                    float phase=Math.round(t/(float)LENGTH*100)/100F;
                    bank=ease(bank,work,phase,calf);
                }
                // A full adult right roll finishes at -0.0. The next client tick targets +0.0.
                for(int t=0;t<8;t++) {
                    float previous=bank;
                    bank=ease(bank,t==0&&ticks<LENGTH?PASS:CRUISE,0,calf);
                    assertEquals(Math.max(0,Math.abs(previous)-.15F),Math.abs(bank),0F);
                }
                assertEquals(0F,bank);
            }
    }

    @Test void theCalfCannotKeepAnUntickedMotherRolling() {
        young.meet(water,0,adult,1,true,cow,calf);
        young.meet(water,1,adult,1,true,cow,calf);
        assertTrue(young.active()&&adult.active());
        young.meet(water,2,adult,1,true,cow,calf);
        assertFalse(young.active()||adult.active());
    }

    @Test void aBlockedFlankReturnsControlWithoutReadingAcrossTheBorder() {
        var start=new Vec3(10.4,10.25,6.6);
        var goal=calf.feet().add(0,.25,0);
        assertTrue(openFlank(water,start,goal,1.1F,.9F));
        assertTrue(reads>0&&reads<=36);
        for(var pos:new BlockPos[]{new BlockPos(11,10,6),new BlockPos(15,11,7)}) {
            obstacle=pos;
            material=Blocks.ICE;
            assertFalse(openFlank(water,start,goal,1.1F,.9F));
            material=Blocks.KELP_PLANT;
            assertTrue(openFlank(water,start,goal,1.1F,.9F));
        }
        missing=1;
        int before=reads;
        assertFalse(openFlank(water,start,goal.add(.2,0,0),1.1F,.9F));
        assertEquals(before,reads);
    }

    @Test void aSiblingCannotStealThePairOrBypassRest() {
        var sibling=new OrcaFamilyRoll();
        young.meet(water,0,adult,1,true,cow,calf);
        sibling.meet(water,1,adult,1,true,cow,calf);
        assertTrue(young.active()&&adult.active());
        assertFalse(sibling.active());
        assertFalse(adult.renew(2,false),"missed renewal");
        assertFalse(young.renew(1,false),"calf matured");
        adult.finish();
        assertFalse(young.active());
        int once=reads;
        for(int t=2;t<REST;t++) {
            young.meet(water,t,adult,1,true,cow,calf);
            sibling.meet(water,t,adult,1,true,cow,calf);
        }
        assertEquals(once,reads);
        young.meet(water,REST,adult,1,true,cow,calf);
        assertTrue(young.active()&&adult.active());
    }

    @Test void anOrderOrLowAirCancelsWithoutAnotherWaterRead() {
        for(var work:Orca.Work.values()) {
            if(work==CRUISE||work==FAMILY_LEFT||work==FAMILY_RIGHT) {
                assertTrue(cruising(work,300,300));
                assertFalse(cruising(work,299,300));
            } else assertFalse(cruising(work,300,300));
        }
        young.meet(water,0,adult,1,true,cow,calf);
        assertTrue(young.active());
        int before=reads;
        young.meet(water,1,adult,1,false,cow,calf);
        assertFalse(young.active()||adult.active());
        assertEquals(before,reads);
        float bank=1;
        for(int t=0;t<7;t++) bank=ease(bank,PASS,.45F,false);
        assertEquals(0,bank);
    }

    @Test void rejectWrongFlankCloseApproachTurnAndDivergenceBeforeCheckingWater() {
        for(var other:new Swim[]{new Swim(flank(feet,0,-1),f,v),new Swim(feet.add(3,0,-1.4),f,v),
                new Swim(feet.add(4,0,-1.4),f,v),new Swim(feet.add(3.35,0,0),f,v),
                new Swim(calf.feet().add(0,1,0),f,v),new Swim(calf.feet(),f.reverse(),v),
                new Swim(calf.feet(),f,Vec3.ZERO),new Swim(calf.feet(),f,v.scale(1.5))}) {
            var child=new OrcaFamilyRoll();
            child.meet(water,0,adult,1,true,cow,other);
            assertFalse(child.active()||adult.active());
        }
        assertEquals(0,checks);
        young.meet(water,0,adult,1,true,cow,calf);
        young.meet(water,1,adult,1,true,cow,new Swim(calf.feet(),f,v.add(.2,0,0)));
        assertFalse(young.active()||adult.active());
        assertEquals(1,checks);
    }

    @Test void roomForTheDorsalPaddlesAndTailMustStayWetAndLoaded() {
        missing=1;
        assertFalse(loaded(water,feet,feet.add(3.6,0,0),1.1F));
        assertTrue(loaded(water,feet,calf.feet(),1.1F));
        young.meet(water,0,adult,1,true,cow,calf);
        assertEquals(0,reads,"calf fin reaches the unloaded chunk");
        assertEquals(1,checks);
        missing=Integer.MAX_VALUE;
        for(int t=1;t<CHECK;t++) young.meet(water,t,adult,1,true,cow,calf);
        assertEquals(1,checks);
        young.meet(water,CHECK,adult,1,true,cow,calf);
        assertTrue(young.active());
        int before=reads;
        missing=1;
        young.meet(water,CHECK+1,adult,1,true,cow,calf);
        assertFalse(young.active()||adult.active());
        assertEquals(before,reads);
        missing=Integer.MAX_VALUE;
        for(var pos:new BlockPos[]{new BlockPos(12,13,8),new BlockPos(14,10,9),new BlockPos(12,9,4)})
            for(var block:new Block[]{Blocks.AIR,Blocks.ICE,Blocks.KELP}) {
                var child=new OrcaFamilyRoll();
                var mother=new OrcaFamilyRoll();
                obstacle=null;
                child.meet(water,0,mother,1,true,cow,calf);
                assertTrue(child.active());
                material=block;
                obstacle=pos;
                child.meet(water,1,mother,1,true,cow,calf);
                assertFalse(child.active()||mother.active());
            }
    }
}
