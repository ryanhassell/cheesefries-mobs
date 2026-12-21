package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverOtter;
import static org.junit.jupiter.api.Assertions.*;

class OtterProvisionTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private static ItemStack item(Item item) {return new ItemStack(Holder.direct(item));}
    private final BlockPos seat=new BlockPos(15,62,-2);
    private final ItemStack fish=item(Items.SALMON);
    private final OtterProvision offer=new OtterProvision(fish,new UUID(3,5),seat);

    @Test void independentHuntingStartsOnlyAtThreeQuarters() {
        assertTrue(RiverOtter.dependent(-24000));
        assertTrue(RiverOtter.dependent(-6001));
        for(int age:new int[]{-6000,-1,0,6000}) assertFalse(RiverOtter.dependent(age));
        assertEquals(110,OtterProvision.EAT);
    }

    @Test void oneRealFishIsFedOnlyAtTheFinalSwallow() {
        for(Item source:new Item[]{Items.SALMON,Items.COD,Items.TROPICAL_FISH}) {
            var stack=item(source);
            stack.set(DataComponents.CUSTOM_NAME,Component.literal("Pool catch"));
            var meal=stack.copy();
            var parent=new AtomicReference<>(stack);
            var pup=new AtomicReference<>(ItemStack.EMPTY);
            var transfer=new OtterProvision(stack,new UUID(3,5),seat);
            assertTrue(transfer.give(parent.get(),meal,pup.get(),parent::set,pup::set));
            assertSame(stack,pup.get());
            assertTrue(ChaseFishGoal.sameMeal(pup.get(),meal));
            assertTrue(parent.get().isEmpty());
            assertFalse(transfer.give(parent.get(),meal,pup.get(),parent::set,pup::set));
            assertFalse(ChaseFishGoal.swallow(parent.get(),meal,parent::set));
            assertTrue(ChaseFishGoal.swallow(pup.get(),meal,pup::set));
            assertFalse(ChaseFishGoal.swallow(pup.get(),meal,pup::set));
        }
    }

    @Test void swappedRenamedOrStackedCatchesAndOccupiedMouthsStayPut() {
        var meal=fish.copy();
        for(var hand:new ItemStack[]{fish.copy(),ItemStack.EMPTY,item(Items.COD)})
            assertFalse(offer.give(hand,meal,ItemStack.EMPTY,s->fail(),s->fail()));
        assertFalse(offer.give(fish,meal,item(Items.STICK),s->fail(),s->fail()));
        fish.setCount(2);
        assertFalse(offer.give(fish,meal,ItemStack.EMPTY,s->fail(),s->fail()));
        fish.setCount(1);
        fish.set(DataComponents.CUSTOM_NAME,Component.literal("Different"));
        assertFalse(offer.give(fish,meal,ItemStack.EMPTY,s->fail(),s->fail()));
        assertFalse(OtterProvision.fish(item(Items.PUFFERFISH)));
        assertFalse(OtterProvision.fish(item(Items.COOKED_SALMON)));
    }

    @Test void prefersThePupSideOfTheSameBank() {
        var origin=seat.east(4);
        assertTrue(offer.score(seat,origin)>offer.score(origin,origin));
        assertTrue(offer.score(seat.east(6),origin)>offer.score(seat.east(7),origin));
        assertEquals(-4,offer.score(seat.east(8),origin));
    }

    @Test void noWorldReadsBeyondTheLoadedCorridor() {
        Vec3 here=Vec3.atCenterOf(seat);
        int[] checks={0};
        var level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,m,args)->{
                    assertEquals("hasChunksAt",m.getName());
                    checks[0]++;
                    assertEquals(seat,args[0]);
                    return ((BlockPos)args[1]).getX()<16;
                });
        assertFalse(OtterProvision.inReach(level,here,here.add(6.01,0,0)));
        assertFalse(OtterProvision.inReach(level,here,here.add(0,1.26,0)));
        assertEquals(0,checks[0]);
        assertFalse(OtterProvision.inReach(level,here.add(6,0,0),here));
        assertTrue(OtterProvision.inReach(level,here,here.add(0,0,5)));
        assertEquals(2,checks[0]);
    }

    @Test void pupStopsShortOfAnAdultOnAContinuousLoadedBank() {
        var from=Vec3.atBottomCenterOf(seat);
        var body=AABB.ofSize(from.add(0,.15,0),.4,.3,.4);
        var parent=from.add(3,0,0);
        var obstacle=seat.east();
        var blocks=new java.util.HashMap<BlockPos,BlockState>();
        var loaded=new java.util.concurrent.atomic.AtomicBoolean(true);
        var level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,m,args)->switch(m.getName()) {
                    case "hasChunksAt" -> loaded.get();
                    case "getBlockState" -> {
                        assertTrue(loaded.get(),"unloaded approach read");
                        var p=(BlockPos)args[0];
                        yield blocks.getOrDefault(p,(p.getY()<seat.getY()?Blocks.STONE:Blocks.AIR).defaultBlockState());
                    }
                    default -> throw new AssertionError(m);
                });
        assertTrue(OtterPerchGoal.clear(level,body,parent));
        assertEquals(1,OtterPerchGoal.aim(from,parent).distanceTo(parent),1e-6);
        assertTrue(OtterPerchGoal.clear(level,body,from.add(-6,0,0)));
        assertFalse(OtterPerchGoal.clear(level,body,from.add(6.01,0,0)));
        assertFalse(OtterPerchGoal.clear(level,body,from.add(1.5,0,0)));
        assertFalse(OtterPerchGoal.clear(level,body,parent.add(0,1,0)));
        for(var block:new Block[]{Blocks.WATER,Blocks.OAK_FENCE,Blocks.STONE}) {
            blocks.put(obstacle,block.defaultBlockState());
            assertFalse(OtterPerchGoal.clear(level,body,parent));
        }
        blocks.clear();
        for(var block:new Block[]{Blocks.AIR,Blocks.WATER,Blocks.MAGMA_BLOCK}) {
            blocks.put(obstacle.below(),block.defaultBlockState());
            assertFalse(OtterPerchGoal.clear(level,body,parent));
        }
        blocks.clear();
        loaded.set(false);
        assertFalse(OtterPerchGoal.clear(level,body,parent));
    }

    @Test void surfaceApproachReachesAStationaryPupThenCoastsClear() {
        for(double distance:new double[]{1.6,2.5,3.74,3.75,4.5,5.6,5.98})
            for(double initial:new double[]{0,.035,.07}) swim(distance,initial);
    }

    private void swim(double distance,double velocity) {
        var here=Vec3.ZERO;
        var to=new Vec3(distance,.40,0);
        var move=new MoveControl<>(null);
        int t=0;
        for(;t<OtterProvision.WAIT&&here.distanceTo(to)>OtterProvision.REACH;t++) {
            if(t%5==0) offer.steer(move,here,to);
            assertEquals(0,move.getWantedY());
            velocity+=move.getSpeedModifier()*.27*SwimControl.factor(RiverOtter.SWIM_TOP,.27);
            here=here.add(velocity,0,0);
            velocity*=SwimControl.DRAG;
        }
        assertTrue(here.distanceTo(to)<=OtterProvision.REACH);
        offer.cancel(move,here);
        assertEquals(0,move.getSpeedModifier());
        assertTrue(to.x-here.x-velocity/(1-SwimControl.DRAG)>.75);
    }

    @Test void aNewBreathingOrderSurvivesCancellation() {
        var move=new MoveControl<>(null);
        offer.steer(move,Vec3.ZERO,new Vec3(4,0,0));
        move.setWantedPosition(4,2,0,.7);
        offer.cancel(move,Vec3.ZERO);
        assertEquals(2,move.getWantedY());
        assertEquals(.7,move.getSpeedModifier());
    }
}
