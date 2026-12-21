package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.MoleCrab;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.HeronCrab.Result.*;

class HeronCrabTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 bird=new Vec3(14.3,20,8.5),target=bird.add(1.2,0,0);
    private final BlockPos cell=BlockPos.containing(target);
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int missing=90,reads;
    private final LevelReader beach=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield blocks.getOrDefault(p,p.getY()<20?Blocks.SAND:Blocks.AIR).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private boolean canReach(Vec3 spot) {
        return HeronCrab.reachable(beach,bird,bird.add(0,1.45,0),-90,spot);
    }

    @Test void theShippedTagAndTheDietBothAllowTheWader() throws Exception {
        String path="data/realistic_worldgen/tags/entity_type/eats/mole_crab.json";
        try(var stream=getClass().getClassLoader().getResourceAsStream(path)) {
            assertNotNull(stream);
            var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            var listed=new HashSet<String>();
            json.getAsJsonArray("values").forEach(value->listed.add(value.getAsString()));
            assertEquals(Set.of(FoodWeb.DUCK,FoodWeb.HERON),listed);
            assertTrue(FoodWeb.allows(FoodWeb.HERON,FoodWeb.MOLE_CRAB,1));
            assertTrue(MoleCrab.takeable(true,false,true,listed.contains(FoodWeb.HERON)));
            assertFalse(MoleCrab.takeable(true,false,true,false));
        }
    }

    @Test void shallowWaterAndTheWetLipBothWork() {
        assertFalse(canReach(target));
        blocks.put(cell,Blocks.WATER);
        assertTrue(canReach(target));
        blocks.remove(cell);
        blocks.put(cell.below().north(),Blocks.WATER);
        for(var floor:new Block[]{Blocks.SAND,Blocks.RED_SAND,Blocks.GRAVEL,Blocks.CLAY}) {
            blocks.put(cell.below(),floor);
            assertTrue(canReach(target));
        }
        blocks.put(cell.below(),Blocks.STONE);
        assertFalse(canReach(target));
    }

    @Test void waterTwoBlocksAwayIsTooFar() {
        blocks.put(cell.below().north(2),Blocks.WATER);
        assertFalse(canReach(target));
        blocks.put(cell.below().north(),Blocks.WATER);
        assertTrue(canReach(target));
    }

    @Test void noTakingThroughIceDeepWaterOrPlants() {
        blocks.put(cell,Blocks.WATER);
        for(var lid:new Block[]{Blocks.ICE,Blocks.WATER,Blocks.STONE,Blocks.LILY_PAD}) {
            blocks.put(cell.above(),lid);
            assertFalse(canReach(target));
        }
        blocks.clear();
        blocks.put(cell,Blocks.STONE);
        assertFalse(canReach(target));
    }

    @Test void theBillMustHaveAClearPath() {
        blocks.put(cell,Blocks.WATER);
        blocks.put(cell.west().above(),Blocks.STONE);
        assertFalse(canReach(target));
        blocks.remove(cell.west().above());
        assertTrue(canReach(target));
    }

    @Test void aCrabBehindTheBirdOrBeyondTheBillCannotStartAStrike() {
        assertFalse(canReach(bird.add(-1.2,0,0)));
        assertFalse(canReach(bird.add(1.51,0,0)));
        assertFalse(canReach(bird.add(.1,0,0)));
        assertFalse(canReach(target.add(0,1.2,0)));
        assertEquals(0,reads);
        assertEquals(-90,HeronCrab.toward(bird,target),1e-6);
    }

    @Test void missingCrabOrWaterColumnsNeverTriggerARead() {
        missing=0;
        assertFalse(canReach(target));
        assertEquals(0,reads);
        missing=1;
        blocks.put(cell.below().east(),Blocks.WATER);
        assertFalse(canReach(target));
        blocks.put(cell.below().west(),Blocks.WATER);
        assertTrue(canReach(target));
    }

    @Test void aDrainingBeachInterruptsTheLastStrikeTick() {
        var edge=cell.below().north();
        blocks.put(edge,Blocks.WATER);
        for(int t=0;t<HeronCrab.CONTACT;t++) assertEquals(AIM,HeronCrab.result(t,canReach(target),0,0));
        blocks.remove(edge);
        assertEquals(MISS,HeronCrab.result(HeronCrab.CONTACT,canReach(target),0,0));
    }

    @Test void aHopAtTheLastInstantBreaksTheStrike() {
        assertEquals(AIM,HeronCrab.result(0,true,2,2));
        assertEquals(MISS,HeronCrab.result(HeronCrab.CONTACT,true,2,3));
    }

    @Test void burialRemovalOrALostSightLineEndsThePeck() {
        for(boolean eligible:new boolean[]{MoleCrab.takeable(true,false,false,true),
                MoleCrab.takeable(false,false,true,true),MoleCrab.takeable(true,true,true,true),canReach(target)}) {
            for(int t=0;t<=HeronCrab.CONTACT;t++) assertEquals(MISS,HeronCrab.result(t,eligible,1,1));
        }
    }

    @Test void contactFollowsBillExtensionAndOnlyOnce() {
        int takes=0;
        for(int t=0;t<Heron.STRIKE_TICKS;t++) {
            var result=HeronCrab.result(t,true,1,1);
            if(t<HeronCrab.CONTACT) assertEquals(AIM,result);
            if(result==TAKE) {assertEquals(4,t);takes++;}
        }
        assertEquals(1,takes);
    }
}
