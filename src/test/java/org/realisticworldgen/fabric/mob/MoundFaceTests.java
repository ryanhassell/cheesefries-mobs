package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.TermiteLife;
import org.realisticworldgen.planet.TermiteMounds;

import static org.junit.jupiter.api.Assertions.*;

class MoundFaceTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    // Plain blocks let the test exercise the search before mod registration.
    private static boolean visible(boolean opening, boolean scar, int repair, boolean missing) {
        var mound=new TermiteMounds.Mound(-.5,15.5,105,1.2,.85,0,0,1.6,.1,7,0,0,1,.7,42,23,false);
        var grid=new TermiteLife.Grid() {
            public BlockState get(int x,int y,int z) {
                assertTrue(x>=-6&&x<=4&&z>=10&&z<=20);
                if(y>106||opening&&x==0&&y==106&&z==15)return Blocks.AIR.defaultBlockState();
                if(!missing&&x==-1&&y==106&&z==15)return (scar?Blocks.CLAY:Blocks.STONE).defaultBlockState();
                return Blocks.DIRT.defaultBlockState();
            }
            public void set(int x,int y,int z,BlockState state,int flags) {fail("Survey must be read only");}
        };
        return OpenMoundGoal.exposedWall(grid,mound,s->s.is(Blocks.STONE),s->s.is(Blocks.CLAY),s->repair);
    }

    @Test void rejectsBuriedWallsAndEmptySites() {
        assertFalse(visible(false,false,0,false));
        assertFalse(visible(true,false,0,true));
        assertTrue(visible(true,false,0,false));
    }

    // Small 847, savanna, (1209,100,-425). One wall, with grass at foot level
    // in all four directions. The routing and final contact checks must agree.
    @Test void grassyApronKeepsLowWallVisible() {
        var p=new BlockPos(1209,100,-425);
        var mound=new TermiteMounds.Mound(p.getX()+.5,p.getZ()+.5,100,1.2,.85,0,0,1.6,.1,7,0,0,1,.7,42,23,false);
        for(var cover:new Block[]{Blocks.AIR,Blocks.SHORT_GRASS,Blocks.TALL_DRY_GRASS,
                Blocks.GLASS,Blocks.WATER,Blocks.DIRT,Blocks.POWDER_SNOW}) {
            var raw=new TermiteLife.Grid() {
                public BlockState get(int x,int y,int z) {
                    if(p.equals(new BlockPos(x,y,z)))return Blocks.STONE.defaultBlockState();
                    return (y==100?cover:Blocks.DIRT).defaultBlockState();
                }
                public void set(int x,int y,int z,BlockState state,int flags) {fail("Do not clear vegetation");}
            };
            var view=OpenMoundGoal.survey(raw,(x,z)->true);
            boolean clear=cover==Blocks.AIR||cover==Blocks.SHORT_GRASS||cover==Blocks.TALL_DRY_GRASS;
            assertEquals(clear,OpenMoundGoal.exposedWall(view,mound,s->s.is(Blocks.STONE),s->false,s->0));
            assertEquals(clear?p:null,OpenMoundGoal.findIn(view,p.east(2),4,mound,s->s.is(Blocks.STONE),s->false,s->false,s->0));
            assertEquals(cover==Blocks.AIR,OpenMoundGoal.exposedWall(raw,mound,s->s.is(Blocks.STONE),s->false,s->0));
        }
    }

    @Test void grassOnTheFarSideCannotAuthorizeContactThroughTheNearSide() {
        var wall=new BlockPos(8,82,9);
        var eye=new Vec3(7.47,82.7,8.53);
        var near=wall.west();
        // The adult stands clear of the blocks on the NW diagonal, ray crossing the west cell.
        for(var cover:new Block[]{Blocks.AIR,Blocks.SHORT_GRASS,Blocks.TALL_DRY_GRASS,Blocks.GLASS,
                Blocks.STONE_SLAB,Blocks.OAK_FENCE,Blocks.VINE,Blocks.POWDER_SNOW,Blocks.SWEET_BERRY_BUSH,
                Blocks.MAGMA_BLOCK,Blocks.CACTUS,Blocks.CAMPFIRE,Blocks.SEAGRASS}) {
            boolean open=cover==Blocks.AIR||cover==Blocks.SHORT_GRASS||cover==Blocks.TALL_DRY_GRASS;
            assertEquals(open,OpenMoundGoal.clearSipLine(eye,wall,pos->{
                if(pos.equals(near))return cover.defaultBlockState();
                if(pos.equals(wall.east()))return Blocks.SHORT_GRASS.defaultBlockState();
                return Blocks.AIR.defaultBlockState();
            }),cover.toString());
        }
        assertFalse(OpenMoundGoal.clearSipLine(eye,wall,pos->pos.equals(near)?null:Blocks.AIR.defaultBlockState()));
    }

    @Test void missingNeighbourIsNotAnOpeningAndIsRetriedNextLook() {
        var from=new BlockPos(0,82,8);
        var checks=new java.util.HashSet<net.minecraft.world.level.ChunkPos>();
        class Edge implements TermiteLife.Grid {
            boolean westLoaded;
            public BlockState get(int x,int y,int z) {
                if(x<0) {
                    assertTrue(westLoaded,"Unloaded column read");
                    return Blocks.AIR.defaultBlockState();
                }
                return (x==0&&y==82&&z==8?Blocks.STONE:Blocks.DIRT).defaultBlockState();
            }
            public void set(int x,int y,int z,BlockState state,int flags) {fail();}
        }
        var raw=new Edge();
        var edge=OpenMoundGoal.survey(raw,(x,z)->{
            assertTrue(checks.add(new net.minecraft.world.level.ChunkPos(x,z)),"Rechecked chunk within one survey");
            return x>=0;
        });
        assertNull(OpenMoundGoal.findIn(edge,from,OpenMoundGoal.RANGE,null,s->s.is(Blocks.STONE),s->false,s->false,s->0));
        assertEquals(9,checks.size());
        raw.westLoaded=true;
        var loaded=OpenMoundGoal.survey(raw,(x,z)->true);
        assertEquals(from,OpenMoundGoal.findIn(loaded,from,OpenMoundGoal.RANGE,null,s->s.is(Blocks.STONE),s->false,s->false,s->0));
    }

    @Test void respectsScarRecoveryAndExposure() {
        assertFalse(visible(true,true,1,false));
        assertTrue(visible(true,true,2,false));
        assertFalse(visible(false,true,3,false));
    }
}
