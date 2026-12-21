package org.realisticworldgen.fabric.mob;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.ChumStrike.Step.*;

class ChumStrikeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 start=new Vec3(14.5,20.5,4.5),target=start.add(1.55,0,0);
    private BlockPos wall;
    private int missing=-1,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"read unloaded chunk");
                    reads++;
                    yield (p.equals(wall)?Blocks.STONE:p.getY()>20?Blocks.AIR:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void tenTickTellSixTickClosureThenOneBite() {
        assertTrue(new ChumGoal(null,1).requiresUpdateEveryTick());
        for(int yaw=0;yaw<360;yaw+=15)for(double range:new double[]{1.01,1.38,1.77}) {
            var run=new ChumStrike();
            Vec3 food=start.add(Vec3.directionFromRotation(0,yaw).scale(range)).add(0,.12,0);
            Vec3 pos=start;
            for(int i=1;i<=10;i++) {
                assertEquals(TELL,run.step(sea,pos,food,1.78,false));
                assertEquals(i,run.tell.ticks());
            }
            for(int i=0;i<6;i++) {
                assertEquals(LUNGE,run.step(sea,pos,food,1.78,true));
                assertFalse(run.tell.winding());
                Vec3 push=run.push(food.subtract(pos));
                assertTrue(push.length()<=.210001);
                pos=pos.add(push);
            }
            assertEquals(.65,pos.distanceTo(food),.001);
            assertEquals(BITE,run.step(sea,pos,food,1.78,true));
            assertEquals(MISS,run.step(sea,pos,food,1.78,true));
        }
    }

    @Test void failedContactNeverEatsFromTheStagingPoint() {
        var run=new ChumStrike();
        for(int i=0;i<16;i++)assertNotEquals(BITE,run.step(sea,start,target,1.6,true));
        assertEquals(MISS,run.step(sea,start,target,1.6,true));
        run.reset();
        for(int i=0;i<10;i++)assertEquals(TELL,run.step(sea,start,target,1.6,true));
        assertEquals(MISS,run.step(sea,start,target,1.6,false));
    }

    @Test void obstacleOnAnyFrameOrLossOfWaterInterruptsIncludingAtContact() {
        for(int interrupt=1;interrupt<=17;interrupt++) {
            var run=new ChumStrike();
            Vec3 pos=start;
            wall=null;
            for(int i=1;i<interrupt;i++) {
                if(run.step(sea,pos,target,1.6,true)==LUNGE)pos=pos.add(run.push(target.subtract(pos)));
            }
            wall=BlockPos.containing(target);
            assertEquals(MISS,run.step(sea,pos,target,1.6,true));
            assertFalse(run.tell.winding());
            wall=null;
            assertEquals(MISS,run.step(sea,pos,target,1.6,true));
            run.reset();
            assertEquals(TELL,run.step(sea,start,target,1.6,true));
            assertEquals(1,run.tell.ticks());
        }
        assertFalse(ChumStrike.clear(sea,start,start.add(0,1,0)));
        var run=new ChumStrike();
        assertEquals(TELL,run.step(sea,start,target,1.6,true));
        assertEquals(MISS,run.step(sea,start,target.add(1,0,0),1.6,true));
    }

    @Test void noCorridorReadsBeforeArrivalOrAcrossAnUnloadedEdge() {
        var run=new ChumStrike();
        assertEquals(APPROACH,run.step(sea,start,target.add(4,0,0),1.6,true));
        assertEquals(APPROACH,run.step(sea,start,target.add(0,.55,0),1.6,true));
        assertEquals(APPROACH,run.step(sea,start,start.add(.4,0,0),1.6,true));
        missing=1;
        assertEquals(MISS,run.step(sea,start,target,1.6,true));
        assertEquals(0,reads);
    }

    @Test void contactUsesTheMouthAndTheActualFloatingFish() {
        for(double height:new double[]{.02,.45,.89,.99}) {
            var item=new Vec3(14.6,20+height,4.5);
            Vec3 aim=ChumStrike.aim(item);
            assertTrue(aim.y>=20.19&&aim.y<=20.79);
            assertTrue(ChumStrike.contact(aim.add(-.65,0,0),item));
        }
        assertFalse(ChumStrike.contact(start,start.add(.12,-.18,0)));
        assertFalse(ChumStrike.contact(start,start.add(.65,.31,0)));
        assertFalse(ChumStrike.contact(start,start.add(.83,0,0)));
    }

    @Test void sharedScavengerRulesStillDistinguishFleshAndDroppedStacks() {
        assertEquals(GatherGoal.Mouthful.DONE,GatherGoal.mouthful(false,false,false));
        assertEquals(GatherGoal.Mouthful.FED,GatherGoal.mouthful(false,false,true));
        assertEquals(GatherGoal.Mouthful.NONE,GatherGoal.mouthful(true,false,true));
        assertEquals(GatherGoal.Mouthful.FED,GatherGoal.mouthful(true,true,false));
        assertEquals(2,GatherGoal.nearest(java.util.List.of(1,3,2,9),i->i*i,16,i->i>=2));
    }

    @Test void rawFishOnlyAndOneCopyOffTheStack() {
        for(var item:new net.minecraft.world.item.Item[]{Items.COD,Items.SALMON,Items.TROPICAL_FISH}) {
            var stack=new ItemStack(Holder.direct(item),10);
            assertTrue(ChumStrike.offered(stack,true,false));
            assertFalse(ChumStrike.offered(stack,false,false));
            assertFalse(ChumStrike.offered(stack,true,true));
            assertEquals(9,GatherGoal.remainder(stack).getCount());
            assertEquals(10,stack.getCount());
            assertTrue(GatherGoal.remainder(stack.copyWithCount(1)).isEmpty());
            stack.set(DataComponents.CUSTOM_NAME,Component.literal("kept"));
            assertFalse(ChumStrike.offered(stack,true,false));
        }
        for(var item:new net.minecraft.world.item.Item[]{Items.COOKED_COD,Items.PUFFERFISH,Items.STICK})
            assertFalse(ChumGoal.chum(item,true,false));
        assertFalse(ChumStrike.offered(ItemStack.EMPTY,true,false));
    }

    @Test void noPupsNoSatedNoAlarmTwoPlacesAndExistingCooldown() {
        assertTrue(ChumStrike.eligible(false,false,true,false));
        assertFalse(ChumStrike.eligible(true,false,true,false));
        assertFalse(ChumStrike.eligible(false,true,true,false));
        assertFalse(ChumStrike.eligible(false,false,false,false));
        assertFalse(ChumStrike.eligible(false,false,true,true));
        var c=new Spots.Claims();
        var cell=BlockPos.containing(target);
        UUID a=new UUID(0,1),b=new UUID(0,2),d=new UUID(0,3);
        assertTrue(ChumGoal.take(c,cell,a,1));
        assertTrue(ChumGoal.take(c,cell,b,1));
        assertFalse(ChumGoal.open(c,cell,d,2));
        assertFalse(ChumGoal.take(c,cell,d,2));
        c.release(cell,ChumGoal.CLAIM,a);
        assertTrue(ChumGoal.take(c,cell,d,3));
        var random=RandomSource.create(52);
        for(int i=0;i<64;i++) {
            int night=ReefStrikeGoal.satiety(random,true),day=ReefStrikeGoal.satiety(random,false);
            assertTrue(night>=1200&&night<=2400&&day>=2400&&day<=3600);
        }
    }
}
