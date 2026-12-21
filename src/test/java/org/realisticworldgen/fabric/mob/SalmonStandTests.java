package org.realisticworldgen.fabric.mob;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.SalmonRunHotspots;
import org.realisticworldgen.fabric.mob.SalmonStand.Fish;

import static org.junit.jupiter.api.Assertions.*;

class SalmonStandTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 BEAR=new Vec3(2.5,64,8.5);
    private static final BlockPos LIP=new BlockPos(13,64,8),POOL=LIP.east();
    private static final Fish ONE=new Fish(Vec3.atBottomCenterOf(POOL).add(0,.2,0),.001);
    private static final Fish TWO=new Fish(ONE.feet().add(1,0,0),0);
    private final Map<BlockPos,BlockState> changes=new HashMap<>();
    private int missing=-1,reads;
    private Predicate<BlockPos> avoided=p->false,reachable=p->true;

    private BlockState state(BlockPos p) {
        assertNotEquals(missing,p.getX()>>4,"read in an unloaded column");
        reads++;
        return changes.getOrDefault(p,(p.getY()<64?Blocks.GRAVEL:p.getY()==64?Blocks.WATER:Blocks.AIR).defaultBlockState());
    }

    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "equals"->proxy==args[0];
                case "hashCode"->System.identityHashCode(proxy);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getHeight"->384;
                case "getBlockState"->state((BlockPos)args[0]);
                case "getFluidState"->state((BlockPos)args[0]).getFluidState();
                default->{
                    if(m.isDefault()) yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @AfterEach void clear() {SalmonRunHotspots.clear(river);}
    private void leaps(int n) {
        for(int i=0;i<n;i++) SalmonRunHotspots.record(river,10+i,LIP,SalmonRunHotspots.Kind.FALL);
    }
    private BlockPos find(boolean ordinary,Fish... fish) {
        return SalmonStand.find(river,20,BEAR,ordinary,List.of(fish),avoided,reachable);
    }

    @Test void activeLeapClusterWinsOverUnrelatedDenseSchool() {
        var school=List.of(BEAR.add(2,0,0),BEAR.add(3,0,1),BEAR.add(3,0,0),ONE.feet());
        assertTrue(FishTheShallowsGoal.densest(school,5)<3);
        leaps(2);
        assertNull(find(false,ONE));
        assertEquals(0,reads);
        leaps(1);
        var at=find(false,ONE);
        assertEquals(LIP,at);
        assertTrue(FishTheShallowsGoal.canStrikeFrom(List.of(ONE.feet()),at,true));
        assertNull(SalmonStand.find(river,10+SalmonRunHotspots.WINDOW,BEAR,false,List.of(ONE),avoided,reachable));
        assertNull(find(false));
        assertNull(find(false,new Fish(BEAR.add(2,0,0),.01)));
        assertNull(SalmonStand.find(river,20,BEAR.add(-11,0,0),false,List.of(ONE),avoided,reachable));
    }

    @Test void vanillaNeedsTwoSwimmingTogetherAtRealFlowWithNoSyntheticLeaps() {
        assertNull(find(true,ONE,TWO),"still lake");
        changes.put(POOL.south(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2));
        assertNull(find(true,ONE));
        assertNull(find(true,new Fish(ONE.feet(),0),TWO));
        assertNull(find(true,ONE,new Fish(ONE.feet().add(4,0,0),0)));
        assertEquals(LIP,find(true,ONE,TWO));
        assertEquals(0,SalmonRunHotspots.stored(river));
        assertNull(find(false,ONE,TWO),"the vanilla fallback must not invent a planet run");
    }

    @Test void noRouteOrBrokenSightLineGivesTheOldStationSearchItsTurn() {
        var paths=new java.util.concurrent.atomic.AtomicInteger();
        reachable=p->{paths.incrementAndGet();return false;};
        leaps(3);
        assertNull(find(false,ONE));
        assertEquals(1,paths.get());
        changes.put(POOL.south(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2));
        changes.put(LIP.west(3),Blocks.STONE.defaultBlockState());
        assertNull(find(true,ONE,TWO));
        assertEquals(1,paths.get(),"no path probe through a wall");
        changes.clear();
        changes.put(POOL.south(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2));
        assertNull(find(true,ONE,TWO));
        assertEquals(2,paths.get());
    }

    @Test void changesToTheRiverOrAnEmptyPoolCancelThePreference() {
        leaps(3);
        changes.put(POOL.above(),Blocks.ICE.defaultBlockState());
        assertNull(find(false,ONE));
        changes.clear();
        changes.put(LIP,Blocks.GRAVEL.defaultBlockState());
        assertNull(find(false,ONE));
        changes.clear();
        avoided=p->!p.equals(LIP);
        changes.put(LIP.below(),Blocks.WATER.defaultBlockState());
        assertNull(find(false,ONE));
        changes.clear();
        changes.put(LIP,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,8));
        assertNull(find(false,ONE));
        changes.clear();
        avoided=p->true;
        assertNull(find(false,ONE));
    }

    @Test void cannotStrikeThroughTheBankAndSkipsUnloadedWater() {
        leaps(3);
        var farther=new Fish(TWO.feet(),.002);
        avoided=p->!p.equals(LIP);
        assertEquals(LIP,find(false,farther));
        changes.put(POOL,Blocks.STONE.defaultBlockState());
        assertNull(find(false,farther));
        changes.clear();
        missing=1;
        avoided=p->false;
        assertEquals(LIP,find(false,farther));
        assertNull(find(false,new Fish(farther.feet().add(1,0,0),.002)));
        missing=0;
        assertNull(find(false,ONE));
    }
}
