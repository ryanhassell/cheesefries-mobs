package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BisonSaltTests {
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos face=new BlockPos(15,64,-16);
    private final BisonSalt visit=new BisonSalt(Blocks.CALCITE);
    private final HashMap<BlockPos,BlockState> changes=new HashMap<>();
    private BlockPos missing;
    // A chunk edge excludes the entire column, including the pile above its support.
    private boolean unavailable(BlockPos p) {
        return missing!=null&&missing.getX()==p.getX()&&missing.getZ()==p.getZ();
    }
    private int reads;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                return switch(method.getName()) {
                    case "hasChunkAt" -> !unavailable(p);
                    case "getBlockState" -> {
                        assertFalse(unavailable(p),"read outside loaded columns");
                        reads++;
                        yield changes.getOrDefault(p,(p.equals(face)?Blocks.CALCITE:Blocks.AIR).defaultBlockState());
                    }
                    default -> throw new AssertionError(method.getName());
                };
            });

    @Test void muzzleCanReachTheSameFaceFromEveryDirection() {
        for(float scale:new float[]{1,(float)Bison.BULL_SCALE})for(int yaw=0;yaw<360;yaw+=15) {
            double angle=Math.toRadians(yaw);
            var feet=Vec3.atBottomCenterOf(face.above()).add(.96*scale*Math.sin(angle),0,-.96*scale*Math.cos(angle));
            assertEquals(face,visit.contact(level,feet,yaw,scale));
            assertNull(visit.contact(level,feet.add(0,.125,0),yaw,scale));
            assertNull(visit.contact(level,feet.add(.3,0,0),yaw,scale));
        }
    }

    @Test void noPeekIntoMissingChunkOrThroughCover() {
        var feet=Vec3.atBottomCenterOf(face.above().north());
        missing=face;
        assertNull(visit.contact(level,feet,0,1));
        assertEquals(0,reads);
        missing=face.east().above();
        assertNull(visit.contact(level,feet,0,1));
        missing=null;
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.WHEAT,Blocks.SNOW,Blocks.STONE}) {
            changes.put(face.above(),block.defaultBlockState());
            assertNull(visit.contact(level,feet,0,1));
        }
        changes.clear();
        changes.put(face.above(2).west(),Blocks.STONE.defaultBlockState());
        assertNull(visit.contact(level,feet,0,1));
    }

    @Test void singleLayerClaimsThePileItselfOnlyOnClearSupportedGround() {
        // Same layer property and collision as the registered salt pile.
        var taste=new BisonSalt(Blocks.CALCITE,Blocks.SNOW);
        var pile=face.above();
        var feet=Vec3.atBottomCenterOf(pile.north());
        changes.put(face,Blocks.STONE.defaultBlockState());
        changes.put(pile,Blocks.SNOW.defaultBlockState());
        for(float scale:new float[]{1,(float)Bison.BULL_SCALE}) {
            assertEquals(pile,taste.contact(level,feet,0,scale));
            assertNull(taste.contact(level,feet,90,scale));
            assertNull(taste.contact(level,feet.add(0,0,-1),0,scale));
        }
        assertNull(visit.contact(level,feet,0,1));
        missing=pile.east();
        assertNull(taste.contact(level,feet,0,1));
        missing=null;
        changes.put(pile.above(),Blocks.STONE.defaultBlockState());
        assertNull(taste.contact(level,feet,0,1));
        changes.remove(pile.above());
        for(var floor:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.WATER,Blocks.MAGMA_BLOCK,Blocks.CACTUS}) {
            changes.put(face,floor.defaultBlockState());
            assertNull(taste.contact(level,feet,0,1));
        }
        changes.put(face,Blocks.CALCITE.defaultBlockState());
        assertEquals(pile,taste.contact(level,feet,0,1));
        for(int n=2;n<=8;n++) {
            changes.put(pile,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,n));
            assertNull(taste.contact(level,feet,0,1));
        }
        changes.remove(pile);
        assertEquals(face,taste.contact(level,feet,0,1));
    }

    @Test void noFallbackForMissingOrOrdinaryRock() {
        var feet=Vec3.atBottomCenterOf(face.above().north());
        assertNull(new BisonSalt(null).contact(level,feet,0,1));
        assertNull(new BisonSalt(Blocks.AIR).contact(level,feet,0,1));
        assertEquals(0,reads);
        changes.put(face,Blocks.QUARTZ_BLOCK.defaultBlockState());
        assertNull(visit.contact(level,feet,0,1));
        assertEquals(1,reads);
    }

    private final UUID adult=new UUID(1,1),other=new UUID(2,2);
    private final Spots.Claims claims=new Spots.Claims();
    private final BisonSalt taste=new BisonSalt(Blocks.CALCITE,Blocks.SNOW);

    private void bank() {
        changes.clear();
        for(var p:BlockPos.betweenClosed(face.offset(-4,0,-4),face.offset(4,0,4)))
            changes.put(p.immutable(),Blocks.STONE.defaultBlockState());
        changes.put(face.above(),Blocks.SNOW.defaultBlockState());
    }

    @Test void oneStepLeadsToTheExistingMuzzleContactOnEverySide() {
        var pile=face.above();
        for(float scale:new float[]{1,(float)Bison.BULL_SCALE})for(var dir:Direction.Plane.HORIZONTAL) {
            bank();
            var from=Vec3.atBottomCenterOf(pile.relative(dir,2));
            float yaw=dir.getOpposite().toYRot();
            assertNull(taste.contact(level,from,yaw,scale));
            var target=taste.reserve(level,from,scale,claims,adult,RandomSource.create(97),5);
            assertNotNull(target);
            assertEquals(pile,target.salt());
            assertEquals(pile.relative(dir),target.feet());
            assertTrue(from.distanceTo(target.stand())<=1.25);
            assertEquals(pile,taste.contact(level,target.stand(),yaw,scale));
            assertTrue(claims.held(pile,LooseSpots.LICK,5));
            assertTrue(claims.held(target.feet(),SaigaRoute.STAND,5));
            assertNull(taste.reserve(level,from,scale,claims,other,RandomSource.create(1),6));
            target.release(claims,adult);
            assertEquals(0,claims.size());
        }
    }

    @Test void independentVisitorsCanChooseDifferentOpenPiles() {
        bank();
        var center=face.above();
        changes.remove(center);
        changes.put(center.west(2),Blocks.SNOW.defaultBlockState());
        changes.put(center.east(2),Blocks.SNOW.defaultBlockState());
        var seen=new java.util.HashSet<BlockPos>();
        var random=RandomSource.create(847);
        for(int i=0;i<32;i++) {
            var picked=taste.reserve(level,Vec3.atBottomCenterOf(center),1,claims,adult,random,i);
            assertNotNull(picked);
            seen.add(picked.salt());
            picked.release(claims,adult);
        }
        assertEquals(java.util.Set.of(center.west(2),center.east(2)),seen);
        assertEquals(0,claims.size());
    }

    @Test void checksTheWholeStrideAndTheMuzzleWithoutReadingMissingCells() {
        var pile=face.above();
        var from=Vec3.atBottomCenterOf(pile.north(2));
        float scale=(float)Bison.BULL_SCALE;
        bank();
        var target=taste.reserve(level,from,scale,claims,adult,RandomSource.create(6),1);
        assertNotNull(target);
        target.release(claims,adult);
        for(var p:new BlockPos[]{pile,pile.west(),pile.north(2).east(),pile.north(3)}) {
            missing=p;
            assertFalse(taste.clear(level,from,scale,target));
            assertNull(taste.reserve(level,from,scale,claims,adult,RandomSource.create(3),2));
        }
        missing=null;
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.MAGMA_BLOCK,Blocks.AIR,
                Blocks.OAK_SLAB,Blocks.WATER,Blocks.CACTUS}) {
            bank();
            changes.put(face.north(2).east(),block.defaultBlockState());
            assertFalse(taste.clear(level,from,scale,target));
        }
        for(int dy=0;dy<=2;dy++) {
            bank();
            changes.put(pile.north(2).west().above(dy),Blocks.STONE.defaultBlockState());
            assertNull(taste.reserve(level,from,scale,claims,adult,RandomSource.create(5),2));
        }
        assertEquals(0,claims.size());
    }

    @Test void theStrollDoesNotClaimAnOccupiedStanceOrSeekBuriedSalt() {
        bank();
        var pile=face.above();
        var from=Vec3.atBottomCenterOf(pile.north(2));
        assertTrue(claims.claim(pile.north(),SaigaRoute.STAND,other,1,0));
        assertNull(taste.reserve(level,from,1,claims,adult,RandomSource.create(31),1));
        assertFalse(claims.held(pile,LooseSpots.LICK,1));
        assertEquals(1,claims.holders(pile.north(),SaigaRoute.STAND,adult,1));
        claims.release(pile.north(),SaigaRoute.STAND,other);
        assertNull(taste.reserve(level,from.add(0,0,-.5),1,claims,adult,RandomSource.create(31),1));
        assertNull(taste.reserve(level,from.add(0,.5,0),1,claims,adult,RandomSource.create(31),1));
        assertNull(taste.reserve(level,from,Bison.CALF_SCALE,claims,adult,RandomSource.create(31),1));
        changes.put(pile,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,2));
        assertNull(taste.reserve(level,from,1,claims,adult,RandomSource.create(31),1));
        changes.remove(pile);
        changes.put(face,Blocks.CALCITE.defaultBlockState());
        reads=0;
        assertNull(taste.reserve(level,from,1,claims,adult,RandomSource.create(31),1));
        assertEquals(25,reads);
        assertEquals(0,claims.size());
    }
}
