package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.Heights;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.planet.PlanetModel;

/** One unsaved strip from a mound to the edge of its clearing. */
public final class AntTrail extends FlatSprite {
    private static final Direction[] SIDES={Direction.SOUTH,Direction.WEST,Direction.NORTH,Direction.EAST};

    public AntTrail(EntityType<? extends AntTrail> type,Level level) {super(type,level);}
    @Override public float lieYaw() {return getYRot();}
    @Override public boolean takeableBy(PathfinderMob hunter) {return false;}

    private static boolean clear(ServerLevel level,BlockPos home,Direction dir) {
        for(int i=1;i<=2;i++) {
            var step=home.relative(dir,i);
            if(!level.isLoaded(step)||!level.getBlockState(step).isAir()
                    ||!level.getBlockState(step.below()).is(Blocks.COARSE_DIRT))return false;
        }
        return true;
    }

    /** Try the same seeded positions that generated the hills. No search through terrain. */
    static void stock(ServerLevel level,PlanetModel planet,BlockPos at) {
        if(!AntHills.active(level.getDefaultClockTime(),level.isRaining()))return;
        int x=at.getX()&~15,z=at.getZ()&~15;
        for(int i=-32;i<=32;i+=16)for(int j=-32;j<=32;j+=16) {
            var site=AntHills.candidate(planet.seed,x+i,z+j);
            if(site==null||!level.isLoaded(new BlockPos(site.x(),at.getY(),site.z())))continue;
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
            int side=(int)(home.asLong()^(home.asLong()>>>32))&3;
            int best=-1;
            for(int t=0;t<4;t++) {
                int index=(side+t)&3;
                var dir=SIDES[index];
                if(!clear(level,home,dir))continue;
                best=index;
                var rim=home.relative(dir,3);
                if(level.isLoaded(rim)&&level.getBlockState(rim.below()).is(Blocks.GRASS_BLOCK))break;
            }
            if(best<0)continue;
            var dir=SIDES[best];
            var trail=new AntTrail(AntContent.TRAIL,level);
            trail.setPos(home.getX()+.5+1.5*dir.getStepX(),home.getY(),home.getZ()+.5+1.5*dir.getStepZ());
            trail.setYRot(best*90);
            level.addFreshEntity(trail);
            return;
        }
    }

    private Direction side() {return SIDES[Math.round(getYRot()/90)&3];}
    private BlockPos home() {
        var dir=side();
        return BlockPos.containing(getX()-1.5*dir.getStepX(),getY(),getZ()-1.5*dir.getStepZ());
    }

    @Override protected void periodic() {
        var level=(ServerLevel)level();
        var home=home();
        if(!AntHills.active(level.getDefaultClockTime(),level.isRaining())||!level.isLoaded(home)
                ||!level.getBlockState(home).is(AntContent.MOUND)||!level.canSeeSky(home.above())
                ||!clear(level,home,side())||level.getNearestPlayer(this,32)==null)discard();
    }
}
