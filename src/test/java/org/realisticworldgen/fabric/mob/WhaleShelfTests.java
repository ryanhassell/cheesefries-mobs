package org.realisticworldgen.fabric.mob;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WhaleShelfTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    static final class Sea implements BlockGetter,WhaleShelf.Chunks {
        Predicate<BlockPos> rock=p->false;
        int reads,cx,cz,missing=Integer.MIN_VALUE;
        @Override public BlockGetter loaded(int x,int z) {
            cx=x;cz=z;
            return x==missing?null:this;
        }
        @Override public int getMinY() {return -64;}
        @Override public int getHeight() {return 384;}
        @Override public BlockEntity getBlockEntity(BlockPos p) {return null;}
        @Override public FluidState getFluidState(BlockPos p) {return getBlockState(p).getFluidState();}
        @Override public BlockState getBlockState(BlockPos p) {
            assertEquals(cx,p.getX()>>4);
            assertEquals(cz,p.getZ()>>4);
            assertNotEquals(missing,cx);
            reads++;
            return (rock.test(p)?Blocks.STONE:Blocks.WATER).defaultBlockState();
        }
    }

    private final Sea sea=new Sea();
    private final AABB adult=new AABB(-1.2,20,-1.2,2.2,23.4,2.2);
    private final AABB young=new AABB(-.35,20,-.35,1.35,21.7,1.35);

    @Test void openWaterPreservesTheMigrationBearingAndBoundsTheScan() {
        for(int angle=0;angle<360;angle+=5) {
            double a=Math.toRadians(angle);
            sea.reads=0;
            Vec3 course=WhaleShelf.choose(sea,adult,Math.sin(a),Math.cos(a),-1,false);
            assertEquals(Math.sin(a),course.x,1e-8);
            assertEquals(Math.cos(a),course.z,1e-8);
            assertTrue(sea.reads<=640,"blocks read "+sea.reads);
        }
    }

    @Test void detectsSingleBlockReefsBetweenOldFourBlockSamplesAtEveryHeight() {
        for(int z=3;z<=16;z++)for(int x=-2;x<=2;x++)for(int y=18;y<=23;y++) {
            var rock=new BlockPos(x,y,z);
            sea.rock=rock::equals;
            Vec3 course=WhaleShelf.choose(sea,adult,0,1,1,false);
            assertTrue(course==null||course.z<.99,"missed "+rock);
        }
    }

    @Test void adultSkirtsTheRidgeButACalfFitsTheSameChannel() {
        sea.rock=p->p.getZ()==7&&p.getX()==2;
        assertTrue(WhaleShelf.choose(sea,adult,0,1,1,false).x<-.6);
        assertEquals(1,WhaleShelf.choose(sea,young,0,1,1,false).z,1e-8);
        assertFalse(WhaleShelf.water(Blocks.OAK_SLAB.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED,true)));
        assertTrue(WhaleShelf.water(Blocks.KELP_PLANT.defaultBlockState()));
    }

    @Test void diagonalShoulderHitsAndNegativeChunkBordersAreNotSkipped() {
        double u=Math.sqrt(.5);
        // A corner of the moving box enters the adjacent column.
        sea.rock=p->p.getX()==4&&p.getZ()==8;
        Vec3 turn=WhaleShelf.choose(sea,adult,u,u,1,false);
        assertTrue(turn==null||Math.abs(turn.x-u)>.1);
        sea.rock=p->false;
        sea.missing=-2;
        var shifted=adult.move(-12,0,-30);
        assertTrue(WhaleShelf.choose(sea,shifted,-1,0,1,false).x>-.1);
        sea.missing=-1;
        assertNull(WhaleShelf.choose(sea,shifted,0,1,1,false));
    }

    @Test void narrowChannelAndShoalMatchTheExistingCetaceanGameTest() {
        sea.rock=p->p.getX()<-2||p.getX()>17||Math.abs(p.getZ())>2;
        var east=WhaleShelf.choose(sea,adult,0,1,1,false);
        assertEquals(1,east.x,1e-8);
        var bank=sea.rock;
        sea.rock=p->bank.test(p)||p.equals(new BlockPos(8,18,0));
        assertNull(WhaleShelf.choose(sea,adult,0,1,1,false));
    }

    @Test void aWhaleFollowsTheShelfThenRejoinsItsRouteWithoutHittingIt() {
        // Whale travel applies .85 * .02 push then .9 drag. SwimControl turns by <=8 degrees/tick.
        for(int side:new int[]{-1,1})for(int start:new int[]{5,12,16}) {
            sea.rock=p->p.getZ()>=start&&p.getZ()<=start+2&&Math.abs(p.getX())<12;
            Vec3 position=Vec3.ZERO,velocity=new Vec3(0,0,.153),course=null;
            double yaw=0;
            for(int tick=0;tick<350;tick++) {
                if(tick%WhaleRouteGoal.THINK==0) {
                    course=WhaleShelf.choose(sea,adult.move(position),0,1,side,false);
                    assertNotNull(course);
                    if(tick==0)assertEquals(start<16?1:Math.sqrt(.5),-side*course.x,1e-8);
                }
                double turn=Math.toDegrees(Math.atan2(-course.x,course.z))-yaw;
                yaw+=Math.clamp(turn,-8,8);
                velocity=velocity.add(Vec3.directionFromRotation(0,(float)yaw).scale(.017));
                position=position.add(velocity);
                velocity=velocity.scale(.9);
                assertFalse(adult.move(position).intersects(new AABB(-11,18,start,12,24,start+3)),"contact at "+tick);
            }
            assertEquals(1,course.z,1e-8);
            assertTrue(position.z>26);
        }
    }
}
