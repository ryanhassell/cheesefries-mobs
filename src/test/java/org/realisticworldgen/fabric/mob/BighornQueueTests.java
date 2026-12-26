package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BighornQueueTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    private final BlockPos pile=new BlockPos(15,64,-16);
    private final MineralLicks.Site shelf=new MineralLicks.Site(List.of(pile),true);
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private final Spots.Claims claims=new Spots.Claims();
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        boolean loaded=missing==null||!p.atY(missing.getY()).equals(missing);
        return switch(method.getName()) {
            case "hasChunkAt" -> loaded;
            case "getBlockState" -> {
                assertTrue(loaded);
                yield map.getOrDefault(p,(p.getY()<64?Blocks.STONE:Blocks.AIR).defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });

    private BighornQueue waitFor(UUID who) {
        return BighornQueue.reserve(level,shelf,pile.west(5),claims,who,0,pile::equals);
    }

    @Test void allEightLayerHeightsLeaveTwoModelPixelsAboveTheFeet() {
        for(int count=1;count<=8;count++) {
            var state=Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,count);
            var collision=state.getCollisionShape(level,pile);
            double feet=collision.isEmpty()?0:collision.max(Direction.Axis.Y);
            assertEquals(2,16*(state.getShape(level,pile).max(Direction.Axis.Y)-feet),.001);
        }
    }

    @Test void aPlayerPileHasRoomForAnEntireWaitingBandWithoutTakingTheLick() {
        var owner=new UUID(5,0);
        assertTrue(claims.claim(pile,LooseSpots.LICK,owner,1,0));
        var places=new HashSet<BlockPos>();
        for(int n=1;n<=8;n++) {
            var who=new UUID(5,n);
            var slot=waitFor(who);
            assertNotNull(slot);
            if(n==1)assertEquals(pile.west(2),slot.feet());
            assertTrue(places.add(slot.feet()));
            assertTrue(slot.safe(level));
            assertTrue(claims.refresh(slot.feet(),BighornQueue.WAIT,who,10));
        }
        assertNull(waitFor(new UUID(5,9)));
        assertEquals(1,claims.holders(pile,LooseSpots.LICK,null,10));
        var first=new BighornQueue(pile.west(2),pile);
        first.release(claims,new UUID(5,1));
        assertEquals(first,waitFor(new UUID(5,9)));
        assertTrue(claims.held(pile,LooseSpots.LICK,10));
    }

    @Test void recheckTheWaitingPlaceAndTheStepBetweenItAndTheSalt() {
        var slot=waitFor(new UUID(1,2));
        assertNotNull(slot);
        for(var cell:List.of(slot.feet(),pile.west())) {
            for(var hazard:List.of(Blocks.AIR,Blocks.MAGMA_BLOCK,Blocks.WATER,Blocks.CACTUS,Blocks.CAMPFIRE)) {
                map.put(cell.below(),hazard.defaultBlockState());
                assertFalse(slot.safe(level));
                map.clear();
            }
            map.put(cell.above(),Blocks.OAK_LEAVES.defaultBlockState());
            assertFalse(slot.safe(level));
            map.clear();
            missing=cell;
            assertFalse(slot.safe(level));
            missing=null;
        }
        assertNull(BighornQueue.reserve(level,shelf,pile,claims,new UUID(5,1),0,p->false));
    }

    @Test void aShelfDoesNotUseItsOwnFacesForWaitingOrSendSheepAcrossAGap() {
        var row=List.of(pile.below(),pile.east().below(),pile.east(2).below(),
                pile.south().below(),pile.south().east().below(),pile.south().east(2).below());
        var ledge=MineralLicks.ledge(pile,row);
        assertNotNull(ledge);
        var id=new UUID(1,9);
        var spot=BighornQueue.reserve(level,ledge,pile,claims,id,0,row::contains);
        assertNotNull(spot);
        assertFalse(row.contains(spot.feet().below()));
        spot.release(claims,id);
        for(int x=-2;x<=4;x++)for(int z=-2;z<=3;z++) {
            var p=pile.offset(x,-1,z);
            if(!row.contains(p))map.put(p,Blocks.AIR.defaultBlockState());
        }
        assertNull(BighornQueue.reserve(level,ledge,pile,claims,id,1,row::contains));
        assertEquals(0,claims.size());
    }

    @Test void aMissingSummitColumnDoesNotBlockAnAvailableSaltVisit() {
        missing=pile.east();
        var probe=HighGroundGoal.loadedSummits(level,p->level.getBlockState(p).isAir());
        var at=new BlockPos.MutableBlockPos();
        for(int dy=16;dy>=0;dy--)assertFalse(probe.test(at.set(missing.above(dy))));
        assertTrue(probe.test(at.set(pile)));
        assertFalse(probe.test(at.set(pile.below())));
        assertFalse(probe.test(at.set(missing)));
        missing=null;
        assertTrue(HighGroundGoal.loadedSummits(level,p->level.getBlockState(p).isAir()).test(at));
    }
}
