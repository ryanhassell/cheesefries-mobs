package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MudWallowTests {
    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos CENTRE=new BlockPos(15,65,4);
    private final HashMap<BlockPos,Block> cells=new HashMap<>();
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt" -> true;
                case "getBlockState" -> cells.getOrDefault((BlockPos)args[0],Blocks.AIR).defaultBlockState();
                default -> throw new AssertionError("Unexpected operation "+method);
            });
    private void bed() {
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) cells.put(CENTRE.offset(x,-1,z),Blocks.MUD);
    }

    @Test void mudRequiresPermissionAndLoadedNeighbours() {
        bed();
        assertFalse(WallowGoal.bare(level,CENTRE));
        assertFalse(WallowGoal.bareOrMud(level,CENTRE,p->false));
        assertTrue(WallowGoal.bareOrMud(level,CENTRE,p->true));
        for(var block:new Block[]{Blocks.DIRT,Blocks.COARSE_DIRT,Blocks.PACKED_MUD,Blocks.MUD_BRICKS,Blocks.CLAY}) {
            cells.put(CENTRE.below(),block);
            boolean dry=block==Blocks.DIRT||block==Blocks.COARSE_DIRT;
            assertEquals(dry,WallowGoal.bare(level,CENTRE));
            assertEquals(dry,WallowGoal.bareOrMud(level,CENTRE,p->fail("Unexpected mud check")));
        }
    }

    @Test void rollRejectsAnyLostSupportFloodOrObstruction() {
        bed();
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
            var feet=CENTRE.offset(x,0,z);
            cells.remove(feet.below());
            assertFalse(WallowGoal.mudPad(level,CENTRE));
            cells.put(feet.below(),Blocks.MUD);
            cells.put(feet,Blocks.WATER);
            assertFalse(WallowGoal.mudPad(level,CENTRE));
            cells.remove(feet);
            cells.put(feet.above(),Blocks.OAK_LOG);
            assertFalse(WallowGoal.mudPad(level,CENTRE));
            cells.remove(feet.above());
        }
        assertTrue(WallowGoal.mudPad(level,CENTRE));
    }

    @Test void oneRhinoClaimsOnlyTheCentreOfTheBed() {
        bed();
        var claims=new Spots.Claims();
        var first=new UUID(3,4);
        var second=new UUID(3,5);
        assertEquals(CENTRE,find(claims,first));
        assertNull(find(claims,second));
        claims.release(CENTRE,WallowGoal.CLAIM,first);
        assertEquals(CENTRE,find(claims,second));
    }
    private BlockPos find(Spots.Claims claims,UUID id) {
        return WallowGoal.findSpot(new Spots.LevelEnv(level),claims,id,CENTRE.west(4),RandomSource.create(93),
                p->WallowGoal.bareOrMud(level,p,c->true),p->WallowGoal.flatGrass(level,p),12);
    }

    @Test void theDryApproachRadiusWouldStartARollOffTheMud() {
        var target=Vec3.atBottomCenterOf(CENTRE);
        double top=Blocks.MUD.defaultBlockState().getCollisionShape(level,CENTRE.below()).max(net.minecraft.core.Direction.Axis.Y);
        var grounded=target.add(0,top-1,0);
        assertTrue(WallowGoal.onMud(grounded,target));
        assertTrue(WallowGoal.onMud(grounded.add(.5,0,0),target));
        assertFalse(WallowGoal.onMud(grounded.add(.6,0,0),target));
        assertFalse(WallowGoal.onMud(grounded.add(0,1,0),target));
    }
}
