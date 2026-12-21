package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.PatrolWaterGoal;
import org.realisticworldgen.fabric.mob.Spots;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.PatrolWaterGoal.*;

class ReefNurseryTests implements PatrolWaterGoal.World {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Patrol pup=ReefShark.patrol(true);
    private final UUID id=new UUID(17,83);
    private final BlockPos home=new BlockPos(15,61,3);
    private final Spots.Claims claims=new Spots.Claims();
    private int depth=3,reads,missing=99;
    private boolean drop,island;
    private long tick,hurt=Long.MIN_VALUE;
    private Vec3 swimmer;
    private BlockPos changed;
    private BlockState replacement;

    private int depthAt(int x) {return drop&&x>=16?12:depth;}

    private BlockState block(BlockPos pos) {
        assertNotEquals(missing,pos.getX()>>4);
        reads++;
        if(pos.equals(changed))return replacement;
        int water=island&&Math.hypot(pos.getX()-home.getX(),pos.getZ()-home.getZ())>=5?10:depthAt(pos.getX());
        return (pos.getY()>62?Blocks.AIR:pos.getY()<=62-water?
                Blocks.SAND:Blocks.WATER).defaultBlockState();
    }

    private final LevelReader flats=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->block((BlockPos)args[0]);
                case "getFluidState"->block((BlockPos)args[0]).getFluidState();
                default->throw new AssertionError(m);
            });

    public Sea sea() {return (x,y,z)->(x>>4)!=missing&&y<=62&&y>62-depthAt(x);}
    public Spots.Claims claims() {return claims;}
    public long now() {return tick;}
    public Vec3 position() {return Vec3.atCenterOf(home);}
    public double height() {return ReefShark.PUP_HEIGHT;}
    public Vec3 swimmerNear(double reach) {return swimmer;}
    public long hurtAt() {return hurt;}
    public Vec3 attacker() {return position().add(-2,0,0);}
    public boolean stationBlock(BlockPos pos) {throw new AssertionError();}

    private Vec3 at(BlockPos cell) {return ReefNursery.point(flats,pup,cell,height());}
    private Run route(Patrol p,int seed) {
        return new Run(p,id,home,RandomSource.create(seed),(c,h)->ReefNursery.point(flats,p,c,h));
    }

    @Test void openNurseryCountsWaterCellsAndUsesTheFluidSurface() {
        assertTrue(VanillaHabitats.accepts("reef_shark","warm_ocean"));
        for(depth=1;depth<=6;depth++) {
            reads=0;
            Vec3 target=at(home);
            assertTrue(reads<=13);
            if(depth<2||depth>4)assertNull(target);
            else if(depth<=3)assertEquals(62+8.0/9-UNIT,target.y+height(),.0001);
            else assertEquals(61,target.y,.0001);
        }
    }

    @Test void coralFloorIsFineButNoOverhangOrWaterloggedObstacle() {
        changed=home.below(2);
        replacement=Blocks.BRAIN_CORAL_BLOCK.defaultBlockState();
        assertNotNull(at(home));
        replacement=Blocks.MAGMA_BLOCK.defaultBlockState();
        assertNull(at(home));
        changed=home.above(2);
        replacement=Blocks.STONE.defaultBlockState();
        assertNull(at(home));
        changed=home;
        replacement=Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        assertNull(at(home));
    }

    @Test void dryOrFlowingOrBrokenWaterDoesNotCount() {
        for(var block:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.WATER.defaultBlockState()
                .setValue(BlockStateProperties.LEVEL,3),Blocks.LAVA.defaultBlockState()}) {
            changed=home;
            replacement=block;
            assertNull(at(home));
        }
    }

    @Test void noChunkRequestAndNoReadAtAnUnloadedCandidate() {
        missing=1;
        assertNull(at(home.east()));
        assertEquals(0,reads);
        assertNotNull(at(home));
        var run=route(pup,42);
        assertTrue(run.tick(this).target().x<16);
    }

    @Test void jitterCannotCarryTheBoxOffTheReef() {
        drop=true;
        for(int seed=0;seed<48;seed++) {
            var run=route(pup,seed);
            var step=run.tick(this);
            assertEquals(Phase.MOVE,step.phase());
            assertTrue(step.target().x+ReefShark.PUP_WIDTH/2<16);
            assertEquals(run.legCell().getX()+.5,step.target().x);
            assertEquals(1,claims.holders(run.legCell(),pup.kind(),null,tick));
            run.release(this);
        }
    }

    @Test void shortTurnsOnASmallShelfReuseTheSecondSample() {
        island=true;
        var run=route(pup,91);
        var target=run.tick(this).target();
        assertNotNull(target);
        double distance=target.subtract(position()).horizontalDistance();
        assertTrue(distance>=2*ARRIVED&&distance<5);
        assertTrue(reads<=33*13);
    }

    @Test void visitsCheckTheDestinationWithoutResamplingEachTick() {
        var run=route(pup,51);
        var target=run.tick(this).target();
        assertNotNull(target);
        reads=0;
        for(tick=1;tick<10;tick++)assertEquals(target,run.tick(this).target());
        assertEquals(0,reads);
        assertEquals(target,run.tick(this).target());
        assertTrue(reads>0&&reads<=13);
    }

    @Test void deepSwimmerDoesNotLurePupAwayFromTheFlats() {
        drop=true;
        swimmer=position().add(10,0,0);
        var run=route(pup.curious(16,1,1,100),75);
        assertTrue(run.tick(this).target().x<16);
        assertEquals(1,run.queries);
        assertNotNull(run.legCell());
    }

    @Test void curiousPassOnFlatsStillWorksAndReleasesItsClaim() {
        swimmer=position();
        var run=route(pup.curious(16,1,1,100),75);
        var step=run.tick(this);
        assertEquals(Phase.MOVE,step.phase());
        assertNull(run.legCell());
        var cell=BlockPos.containing(step.target().x,home.getY(),step.target().z);
        assertEquals(1,claims.holders(cell,pup.kind(),null,tick));
        depth=9;
        tick=10;
        assertNull(run.tick(this).target());
        assertEquals(0,claims.holders(cell,pup.kind(),null,tick));
    }

    @Test void noRepeatedScansWhenNoNurseryIsInReach() {
        depth=12;
        var run=route(pup,41);
        assertNull(run.tick(this).target());
        int first=reads;
        assertTrue(first>0&&first<=32*13);
        for(tick=1;tick<20;tick++)assertNull(run.tick(this).target());
        assertEquals(first,reads);
        depth=4;
        assertNotNull(run.tick(this).target());
    }

    @Test void losingAChunkDropsTheOldOrderAndFreesTheSite() {
        var run=route(pup,41);
        var first=run.tick(this).target();
        var cell=run.legCell();
        missing=cell.getX()>>4;
        tick=10;
        assertNotEquals(first,run.tick(this).target());
        assertEquals(0,claims.holders(cell,pup.kind(),null,tick));
    }

    @Test void boltOverridesFailedSearchAndCanCrossDeepWater() {
        depth=12;
        var run=route(pup,4);
        assertNull(run.tick(this).target());
        hurt=tick=1;
        var step=run.tick(this);
        assertEquals(Phase.BOLT,step.phase());
        assertTrue(step.target().x>position().x+15);
        assertEquals(pup.boltSpeed()*pup.cruise(),step.speed());
    }

    @Test void adultPatrolCanStillUseDeepWater() {
        depth=12;
        var run=new Run(ReefShark.patrol(false),id,home,RandomSource.create(15));
        var step=run.tick(this);
        assertEquals(Phase.MOVE,step.phase());
        assertTrue(step.target().y<55);
        assertEquals(0,reads);
    }

    @Test void previousRadiusAloneStillSelectsADeepLeg() {
        depth=12;
        var previous=new Run(pup,id,home,RandomSource.create(15));
        assertTrue(previous.tick(this).target().y<55);
        previous.release(this);
        assertNull(route(pup,15).tick(this).target());
    }

    @Test void farSwimmerOnAnotherFlatCannotExtendTheNursery() {
        swimmer=position().add(15.9,0,0);
        var run=route(pup.curious(16,1,1,100),55);
        var destination=run.tick(this).target();
        assertNotNull(run.legCell());
        assertTrue(destination.subtract(position()).horizontalDistance()<=pup.radius()+.71);
    }

    @Test void sharedMantaAndWhaleSharkPatrolsKeepTheirUsualLegPoints() {
        depth=26;
        for(var settings:new Patrol[]{MantaRay.PATROL.stations((byte)0,1,0,0),WhaleShark.PATROL}) {
            var run=new Run(settings,id,home,RandomSource.create(92));
            var destination=run.tick(this).target();
            var c=run.legCell();
            assertNotNull(c);
            assertEquals(legPoint(sea(),settings,id,c.getX(),c.getY(),c.getZ(),height(),true),destination);
            run.release(this);
        }
        assertEquals(0,reads);
    }

    @Test void invalidationDoesNotStealAPreemptingRetreat() {
        var run=route(pup,2);
        assertEquals(Phase.MOVE,run.tick(this).phase());
        var cell=run.legCell();
        depth=12;
        hurt=tick=10;
        assertEquals(Phase.BOLT,run.tick(this).phase());
        assertEquals(0,claims.holders(cell,pup.kind(),null,tick));
    }
}
