package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LurkGoal;
import org.realisticworldgen.fabric.mob.Spots;
import static org.junit.jupiter.api.Assertions.*;

class PikeShelterTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos cell=new BlockPos(15,62,3);
    private final Vec3 centre=Vec3.atCenterOf(cell);
    private final PikeRules.Shelter hide=new PikeRules.Shelter(true);
    private final PikeRules.Shelter bed=new PikeRules.Shelter(false);
    private final HashMap<BlockPos,Block> blocks=new HashMap<>();
    private int missing=99,reads;
    private boolean slab;
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    if(slab&&p.equals(cell.above()))yield Blocks.OAK_SLAB.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED,true);
                    yield blocks.getOrDefault(p,Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });
    private final ToIntFunction<BlockPos> bits=p->Pike.bits(river,p);

    @Test void clippedLilyExposesTheAmbushWithoutScanningTheBank() {
        assertTrue(VanillaHabitats.accepts("pike","river"));
        blocks.put(cell.above(3),Blocks.LILY_PAD);
        assertTrue(hide.accepts(bits,cell,false));
        hide.chosen(10,false);
        blocks.put(cell.above(3),Blocks.AIR);
        reads=0;
        for(int t=11;t<20;t++)assertTrue(hide.keep(bits,cell,t,false,true,centre));
        assertEquals(0,reads);
        assertFalse(hide.keep(bits,cell,20,false,true,centre));
        assertTrue(reads>0&&reads<=8);
    }

    @Test void floatingPlantNeedsAnUnbrokenWaterColumn() {
        blocks.put(cell.above(3),Blocks.LILY_PAD);
        for(var gap:new Block[]{Blocks.AIR,Blocks.STONE,Blocks.ICE,Blocks.LAVA}) {
            blocks.put(cell.above(),gap);
            assertFalse(hide.accepts(bits,cell,false));
        }
        blocks.remove(cell.above());
        slab=true;
        assertFalse(hide.accepts(bits,cell,false));
        slab=false;
        blocks.clear();
        blocks.put(cell.above(4),Blocks.LILY_PAD);
        assertFalse(hide.accepts(bits,cell,false));
    }

    @Test void nearbyVegetationRetainsAnAlternativeHide() {
        for(var plant:new Block[]{Blocks.KELP_PLANT,Blocks.SEAGRASS,Blocks.TALL_SEAGRASS}) {
            blocks.put(cell.east(),plant);
            blocks.put(cell.above(),Blocks.LILY_PAD);
            assertTrue(hide.accepts(bits,cell,false));
            hide.chosen(0,false);
            blocks.put(cell.above(),Blocks.AIR);
            assertTrue(hide.keep(bits,cell,10,false,true,centre));
            blocks.clear();
            assertFalse(hide.keep(bits,cell,20,false,true,centre));
        }
    }

    @Test void aDisplacedFishLosesThePostBeforeItsNextProbe() {
        hide.chosen(0,false);
        assertTrue(hide.keep(bits,cell,1,false,true,centre.add(.45,0,.35)));
        assertFalse(hide.keep(bits,cell,1,false,true,centre.add(1.05,0,0)));
        assertTrue(hide.keep(bits,cell,1,false,false,centre.add(4,0,0)));
        assertEquals(0,reads);
    }

    @Test void crossingDuskOrDawnEndsThePreviousShift() {
        assertFalse(PikeRules.night(12299));
        assertTrue(PikeRules.night(12300));
        for(var post:new PikeRules.Shelter[]{hide,bed}) {
            post.chosen(6,false);
            assertFalse(post.keep(bits,cell,7,true,true,centre));
            post.chosen(10,true);
            assertFalse(post.keep(bits,cell,11,false,true,centre));
        }
        assertEquals(0,reads);
    }

    @Test void nightNeedsABedAndAPlantWhileAnOpenRestNeedsOnlyTheBed() {
        blocks.put(cell.north(),Blocks.SEAGRASS);
        assertFalse(hide.accepts(bits,cell,true));
        blocks.put(cell.below(2),Blocks.GRAVEL);
        assertTrue(hide.accepts(bits,cell,true));
        blocks.remove(cell.north());
        assertFalse(hide.accepts(bits,cell,true));
        assertTrue(bed.accepts(bits,cell,true));
        bed.chosen(0,true);
        blocks.remove(cell.below(2));
        assertFalse(bed.keep(bits,cell,10,true,true,centre));
    }

    @Test void lostNeighbourAndLostDestinationAreNeverRead() {
        blocks.put(cell.east(),Blocks.SEAGRASS);
        assertTrue(hide.accepts(bits,cell,false));
        hide.chosen(2,false);
        missing=1;
        assertFalse(hide.keep(bits,cell,12,false,true,centre));
        reads=0;
        missing=0;
        assertFalse(hide.accepts(bits,cell,false));
        assertFalse(bed.accepts(bits,cell,true));
        assertEquals(0,reads);
    }

    @Test void coverCanDisappearWhileApproaching() {
        blocks.put(cell,Blocks.SEAGRASS);
        assertTrue(hide.accepts(bits,cell,false));
        hide.chosen(7,false);
        blocks.put(cell,Blocks.STONE);
        assertFalse(hide.keep(bits,cell,17,false,false,centre.add(4,0,0)));
    }

    @Test void exposedDaytimePauseUsesTheFinTrimAndIsVisible() {
        var idle=PikeRules.Hunt.Phase.NONE;
        var bare=PikeRules.mode(true,false,idle,0,false,false,0);
        assertEquals(Pike.Mode.HOVER,bare);
        assertFalse(PikeRules.concealed(bare));
        assertEquals(Pike.Mode.SWIM,PikeRules.mode(true,false,idle,0,false,false,.1));
        assertEquals(Pike.Mode.REST,PikeRules.mode(true,false,idle,0,true,false,0));
        assertEquals(Pike.Mode.LURK,PikeRules.mode(true,false,idle,0,false,true,0));
    }

    @Test void flightStrikeAndSwallowStillOwnThePose() {
        var coil=PikeRules.Hunt.Phase.COIL;
        assertEquals(Pike.Mode.FLEE,PikeRules.mode(true,true,coil,0,false,true,0));
        assertEquals(Pike.Mode.COIL,PikeRules.mode(true,false,coil,0,false,false,0));
        assertEquals(Pike.Mode.SWALLOW,PikeRules.mode(true,false,PikeRules.Hunt.Phase.NONE,1,false,false,0));
    }

    private final Spots.Claims claims=new Spots.Claims();
    private final Spots.Env env=new Spots.Env() {
        public double topY(BlockPos pos) {return pos.getY();}
        public boolean openAt(double x,double y,double z) {return true;}
    };
    private Vec3 at=centre;
    private final Spots.Mover fish=new Spots.Mover() {
        public Vec3 position() {return at;}
        public boolean navigationDone() {return true;}
        public void pathTo(BlockPos p,double speed) {fail();}
        public void stopPath() {}
        public void steerTo(Vec3 p,double speed) {}
    };

    private LurkGoal.Lurk claimed(LurkGoal.Spec spec) {
        var wait=new LurkGoal.Lurk(spec,env,claims,new UUID(5,9),fish,RandomSource.create(4),cell::equals,p->true);
        assertTrue(wait.pick(cell,0));
        at=wait.point();
        assertEquals(LurkGoal.Lurk.Phase.HOLD,wait.tick(1));
        assertEquals(1,claims.holders(cell,spec.kind(),null,0));
        return wait;
    }

    @Test void removedReedsFreeTheOriginalClaim() {
        blocks.put(cell.north(),Blocks.SEAGRASS);
        var wait=claimed(Pike.LURK);
        hide.chosen(0,false);
        blocks.clear();
        var phase=wait.tick(10,p->hide.keep(bits,p,10,false,wait.holding(),at));
        assertEquals(LurkGoal.Lurk.Phase.DONE,phase);
        assertFalse(wait.holding());
        assertEquals(0,claims.holders(cell,Pike.LURK.kind(),null,10));
    }

    @Test void ordinarySturgeonHoldDoesNotNeedPlants() {
        var spec=SturgeonRules.dayHold();
        var wait=claimed(spec);
        for(int t=2;t<=10;t++)assertEquals(LurkGoal.Lurk.Phase.HOLD,wait.tick(t));
        assertEquals(1,claims.holders(cell,spec.kind(),null,10));
        assertEquals(0,reads);
        wait.release();
    }
}
