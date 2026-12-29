package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.Heights;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.planet.PlanetModel;

/** One unsaved strip from a mound to the edge of its clearing. */
public final class AntTrail extends FlatSprite {
    private static final Direction[] SIDES={Direction.SOUTH,Direction.WEST,Direction.NORTH,Direction.EAST};
    private boolean natural,bare;

    public AntTrail(EntityType<? extends AntTrail> type,Level level) {super(type,level);}
    @Override public float lieYaw() {return getYRot();}
    @Override public boolean takeableBy(PathfinderMob hunter) {return false;}

    static boolean bareGround(BlockState state) {
        return state.is(Blocks.COARSE_DIRT)||state.is(Blocks.SAND)||state.is(Blocks.RED_SAND);
    }

    private static boolean clear(ServerLevel level,BlockPos home,Direction dir,boolean bare) {
        for(int i=1;i<=2;i++) {
            var step=home.relative(dir,i);
            if(!level.isLoaded(step)||!level.getBlockState(step).isAir())return false;
            var ground=level.getBlockState(step.below());
            if(!(bare?bareGround(ground):ground.is(Blocks.COARSE_DIRT)))return false;
        }
        return true;
    }

    private static int direction(ServerLevel level,BlockPos home,boolean bare) {
        int side=(int)(home.asLong()^(home.asLong()>>>32))&3;
        int best=-1;
        for(int t=0;t<4;t++) {
            int index=(side+t)&3;
            var dir=SIDES[index];
            if(!clear(level,home,dir,bare))continue;
            best=index;
            var rim=home.relative(dir,3);
            if(level.isLoaded(rim)&&level.getBlockState(rim.below()).is(Blocks.GRASS_BLOCK))break;
        }
        return best;
    }

    private void align(BlockPos home,int index) {
        var dir=SIDES[index];
        setPos(home.getX()+.5+1.5*dir.getStepX(),home.getY(),home.getZ()+.5+1.5*dir.getStepZ());
        setYRot(index*90);
    }

    /** A mound occupies the trail's Y. Bare soil lies one block below it. */
    boolean placeAt(ServerLevel level,BlockPos pos) {
        if(!level.hasChunkAt(pos)||!level.getBlockState(pos).isAir())return false;
        var ground=level.getBlockState(pos.below());
        bare=!ground.is(AntContent.MOUND);
        if(bare&&!bareGround(ground))return false;
        var home=bare?pos:pos.below();
        int index=direction(level,home,bare);
        if(index<0)return false;
        align(home,index);
        if(!level.getEntitiesOfClass(AntTrail.class,new AABB(home).inflate(4),
                other->home.equals(other.home())||getBoundingBox().intersects(other.getBoundingBox())).isEmpty())return false;
        natural=true;
        return true;
    }

    /** Try the same seeded positions that generated the hills. No search through terrain. */
    static void stock(ServerLevel level,PlanetModel planet,BlockPos at) {
        if(!AntHills.active(level.getDefaultClockTime(),level.isRaining()))return;
        int x=at.getX()&~15,z=at.getZ()&~15;
        for(int i=-32;i<=32;i+=16)for(int j=-32;j<=32;j+=16) {
            var site=AntHills.candidate(planet.seed,x+i,z+j);
            if(site==null)continue;
            // A trail stays in its mound's chunk. Wait until the next player's count can see it.
            var column=new BlockPos(site.x(),at.getY(),site.z());
            if(!level.isLoaded(column)||!level.isPositionEntityTicking(column))continue;
            var home=new BlockPos(site.x(),Heights.top(level,Heightmap.Types.WORLD_SURFACE,site.x(),site.z()),site.z());
            if(home.distSqr(at)>28*28||!level.getBlockState(home).is(AntContent.MOUND)
                    ||!level.canSeeSky(home.above()))continue;
            var nearby=level.getEntitiesOfClass(FlatSprite.class,new AABB(at).inflate(32));
            int trails=0;
            boolean occupied=false;
            for(var sprite:nearby)if(sprite instanceof AntTrail ant) {
                trails++;
                if(home.equals(ant.home()))occupied=true;
            }
            if(!AntHills.room(nearby.size(),trails))return;
            if(occupied)continue;
            int best=direction(level,home,false);
            if(best<0)continue;
            var trail=new AntTrail(AntContent.TRAIL,level);
            trail.align(home,best);
            level.addFreshEntity(trail);
            return;
        }
    }

    private Direction side() {return SIDES[Math.round(getYRot()/90)&3];}
    private BlockPos home() {
        var dir=side();
        return BlockPos.containing(getX()-1.5*dir.getStepX(),getY(),getZ()-1.5*dir.getStepZ());
    }

    private boolean intact(ServerLevel level,BlockPos home) {
        if(!level.isLoaded(home))return false;
        if(bare)return level.getBlockState(home).isAir()&&bareGround(level.getBlockState(home.below()))
                &&level.canSeeSky(home);
        return level.getBlockState(home).is(AntContent.MOUND)&&level.canSeeSky(home.above());
    }

    // Seed-made trails on bare soil have no colony. Recheck the hill before its next periodic tick.
    boolean activeColony(ServerLevel level) {
        if(bare||level()!=level||!isAlive()||leaving()||isInvisible()
                ||!AntHills.active(level.getDefaultClockTime(),level.isRaining()))return false;
        var home=home();
        return intact(level,home)&&clear(level,home,side(),false);
    }

    @Override protected void periodic() {
        var level=(ServerLevel)level();
        var home=home();
        if(!AntHills.active(level.getDefaultClockTime(),level.isRaining())||!intact(level,home)
                ||!clear(level,home,side(),bare)
                ||level.getNearestPlayer(this,natural?MobCategory.AMBIENT.getDespawnDistance():32)==null)discard();
    }
}
