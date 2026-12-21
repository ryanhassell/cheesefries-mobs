package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.PaintedTurtle.Work;
import static org.junit.jupiter.api.Assertions.*;

class TurtleLilyPadTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos pool=new BlockPos(15,62,-2);
    private final Vec3 centre=Vec3.atBottomCenterOf(pool);
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private int missing=99,reads;
    private final LevelReader pond=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var pos=(BlockPos)args[0];
                    assertNotEquals(missing,pos.getX()>>4);
                    reads++;
                    yield map.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private void put(BlockPos pos,Block block) {map.put(pos,block.defaultBlockState());}

    private void setup(Direction dir) {
        reads=0;
        map.clear();
        put(pool,Blocks.WATER);
        put(pool.relative(dir),Blocks.WATER);
        put(pool.relative(dir).above(),Blocks.LILY_PAD);
    }

    private TurtleLilyPad find(Direction dir) {
        return TurtleLilyPad.ahead(pond,centre,dir.toYRot(),Vec3.ZERO);
    }

    @Test void onlyOneNeighborAndOnlyWhenFacingIt() {
        for(var d:Direction.Plane.HORIZONTAL) {
            setup(d);
            assertEquals(d,find(d).facing());
            assertEquals(4,reads);
            assertNull(find(d.getOpposite()));
            assertEquals(5,reads);
            put(pool.relative(d).above(),Blocks.AIR);
            put(pool.relative(d,2).above(),Blocks.LILY_PAD);
            assertNull(find(d));
        }
    }

    @Test void theShellNeedsOpenWaterAndAnOpenSurface() {
        setup(Direction.EAST);
        for(var roof:List.of(Blocks.WATER,Blocks.LILY_PAD,Blocks.STONE,Blocks.OAK_TRAPDOOR)) {
            put(pool.above(),roof);
            assertNull(find(Direction.EAST));
        }
    }

    @Test void aPadOverIceOrAFlowingOrBlockedCellIsUnavailable() {
        for(var cell:List.of(pool,pool.east())) {
            setup(Direction.EAST);
            for(var block:List.of(Blocks.AIR,Blocks.ICE,Blocks.BUBBLE_COLUMN,Blocks.OAK_FENCE)) {
                put(cell,block);
                assertNull(find(Direction.EAST));
            }
            map.put(cell,Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,3));
            assertNull(find(Direction.EAST));
        }
    }

    @Test void removalOrDrainageStopsContact() {
        for(var cell:List.of(pool,pool.east(),pool.east().above())) {
            setup(Direction.EAST);
            var rim=find(Direction.EAST);
            assertNotNull(rim);
            put(cell,Blocks.AIR);
            assertFalse(rim.intact(pond));
        }
    }

    @Test void unloadedNeighborIsNotReadOnArrivalOrDuringTheBite() {
        setup(Direction.EAST);
        var rim=find(Direction.EAST);
        reads=0;
        missing=1;
        assertNull(find(Direction.EAST));
        assertFalse(rim.intact(pond));
        assertEquals(0,reads);
        missing=0;
        assertFalse(rim.intact(pond));
    }

    @Test void aShoveOrDriftStopsTheNibble() {
        setup(Direction.EAST);
        var rim=find(Direction.EAST);
        var beside=centre.add(-.15,.675,0);
        assertTrue(rim.inReach(beside,Vec3.ZERO));
        assertTrue(rim.atRim(beside));
        assertFalse(rim.inReach(beside,new Vec3(.12,.1,0)));
        assertFalse(rim.inReach(centre.add(.22,0,0),Vec3.ZERO));
        assertFalse(rim.inReach(centre.add(0,.86,0),Vec3.ZERO));
        assertFalse(rim.atRim(beside.add(0,-.13,0)));
        assertFalse(rim.ready(beside,Direction.NORTH.toYRot()));
    }

    @Test void alarmDiveDamageOrBaskingTakePriority() {
        assertTrue(TurtleLilyPad.calm(Work.IDLE,0,0,-1,-1));
        assertTrue(TurtleLilyPad.calm(Work.FORAGE,0,0,-1,-1));
        for(var other:List.of(Work.SLIDE,Work.DIVE,Work.BASK))
            assertFalse(TurtleLilyPad.calm(other,0,0,-1,-1));
        assertFalse(TurtleLilyPad.calm(Work.IDLE,1,0,-1,-1));
        assertFalse(TurtleLilyPad.calm(Work.IDLE,0,.8F,-1,-1));
        assertFalse(TurtleLilyPad.calm(Work.IDLE,0,0,100,-1));
        assertFalse(TurtleLilyPad.calm(Work.IDLE,0,0,-1,100));
    }

    @Test void twoBriefExtensionsWithARelease() {
        int starts=0;
        for(int t=-1;t<=TurtleLilyPad.DURATION;t++)
            if(TurtleLilyPad.reaching(t)&&!TurtleLilyPad.reaching(t-1)) starts++;
        assertEquals(2,starts);
        assertFalse(TurtleLilyPad.reaching(-1));
        assertFalse(TurtleLilyPad.reaching(TurtleLilyPad.DURATION-1));
        assertFalse(TurtleLilyPad.reaching(TurtleLilyPad.DURATION));
    }

    @Test void allSidesSettleAndFinishWithinTheOriginalNibbleBudget() {
        for(var d:Direction.Plane.HORIZONTAL) for(double y:new double[]{0,.5,.81})
            for(double offset:new double[]{-.18,.18}) {
                setup(d);
                var original=new HashMap<>(map);
                var pos=centre.add(offset,y,-offset);
                var v=Vec3.ZERO;
                float yaw=d.toYRot()+42;
                var rim=TurtleLilyPad.ahead(pond,pos,yaw,v);
                assertNotNull(rim);
                int bite=-1;
                for(int t=0;t<PaintedTurtle.NIBBLE_TICKS&&bite<TurtleLilyPad.DURATION;t++) {
                    assertTrue(rim.inReach(pos,v));
                    float next=rim.turn(yaw);
                    assertTrue(Math.abs(Mth.wrapDegrees(next-yaw))<=6.001F);
                    yaw=next;
                    if(bite<0&&rim.ready(pos,yaw)) bite=0;
                    if(bite>=0) assertTrue(rim.atRim(pos));
                    var step=rim.paddle(pos,v,TurtleLilyPad.reaching(bite)).add(0,.004,0);
                    assertTrue(step.length()<.08);
                    pos=pos.add(step);
                    v=step.scale(.9).add(0,-.004,0);
                    if(bite>=0) bite++;
                }
                assertEquals(TurtleLilyPad.DURATION,bite);
                assertTrue(rim.ready(pos,yaw));
                assertEquals(original,map);
            }
    }
}
