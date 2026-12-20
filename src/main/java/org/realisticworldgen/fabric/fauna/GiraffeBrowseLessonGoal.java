package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BrowseHighGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Spots;

/** A calf at its mother's flank watches a real high browse, stretches and catches
 * a falling scrap. Only the ordinary browse claims a leaf or satisfies hunger. */
public final class GiraffeBrowseLessonGoal extends Goal {
    public static final int PLUCK=14,CATCH=30,DURATION=44;
    static final int COOLDOWN=1200;
    private static final int[] TURNS={0,30,-30,60,-60};
    private final Giraffe calf;
    private Giraffe adult;
    private Reach reach;
    private long next,check;
    private int lastFleck;

    GiraffeBrowseLessonGoal(Giraffe animal) {
        calf=animal;
        setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE));
    }

    static boolean calm(Mind.Need need,boolean young) {
        return need==Mind.Need.NONE||need==Mind.Need.COMPANY||!young&&need==Mind.Need.HUNGER;
    }

    private static boolean available(Giraffe g) {
        return g.isAlive()&&!g.isNoAi()&&g.freeForLesson()&&g.hurtTime==0&&g.mind().fear()<.2F
                &&calm(g.mind().need(),g.isBaby())&&!g.isInLove()&&!g.isPassenger()&&!g.isVehicle()
                &&!g.isOnFire()&&g.onGround()&&!g.isInWater()&&!g.isInLava()&&!g.isLeashed()
                &&g.getNavigation().isDone()&&g.getDeltaMovement().horizontalDistanceSqr()<.0004;
    }

    /** In world coordinates, measured at the upper lip of the three baked rigs.
     * The first fleck clears the side of the adult's nose before it falls. */
    record Reach(Vec3 parent,Vec3 young,float yaw,float calfYaw,BlockPos leaf,Vec3 release,Vec3 catchAt) {
        Vec3 fleck(int tick) {
            double t=(tick-PLUCK)/(double)(CATCH-PLUCK);
            return new Vec3(Mth.lerp(t,release.x,catchAt.x),Mth.lerp(t*t,release.y,catchAt.y),
                    Mth.lerp(t,release.z,catchAt.z));
        }
    }

    static Reach reach(Vec3 parent,Vec3 young,float yaw,boolean bull) {
        if(Math.abs(parent.y-young.y)>.3||Math.abs(parent.y-Math.rint(parent.y))>.02) return null;
        double angle=Math.toRadians(yaw);
        var forward=new Vec3(-Math.sin(angle),0,Math.cos(angle));
        var side=new Vec3(forward.z,0,-forward.x);
        var offset=young.subtract(parent);
        double lateral=offset.dot(side);
        if(Math.abs(lateral)<1.45||offset.dot(forward)<.45) return null;
        var lip=parent.add(forward.scale(bull?2.554:2.114)).add(0,3.98,0);
        var release=lip.add(side.scale(Math.copySign(.28,lateral)));
        var toLeaf=release.subtract(young).multiply(1,0,1);
        if(toLeaf.lengthSqr()>2.4*2.4) return null;
        float turn=(float)Math.toDegrees(Math.atan2(-toLeaf.x,toLeaf.z));
        var catchAt=young.add(toLeaf.normalize().scale(.61)).add(0,1.77,0);
        return new Reach(parent,young,yaw,turn,BlockPos.containing(lip.add(0,.08,0)),release,catchAt);
    }

    private static boolean open(ServerLevel level,Vec3 from,Vec3 to,double radius) {
        var box=new AABB(from,to).inflate(radius,0,radius);
        for(var cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            if(!level.isLoaded(cell)||!level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()
                    ||!level.getFluidState(cell).isEmpty()) return false;
        }
        return true;
    }

    private static boolean clear(ServerLevel level,Reach r) {
        // Only check the measured sweep at the pair, never another canopy search.
        return level.isLoaded(r.leaf)&&level.getBlockState(r.leaf).is(BlockTags.LEAVES)
                &&open(level,r.parent.add(0,2,0),r.release,.43)
                &&open(level,r.young.add(0,.6,0),r.catchAt.add(0,.12,0),.28)
                &&open(level,r.release,r.catchAt,.08);
    }

    private boolean paired(ServerLevel level,Giraffe adult) {
        return calf.isBaby()&&calf.getScale()==1&&!calf.stooping()&&available(calf)
                &&adult!=null&&adult.level()==level&&!adult.isBaby()&&adult.stooping()&&available(adult)
                &&(adult.getScale()==1||adult.getScale()==(float)Giraffe.BULL_SCALE);
    }

    @Override public boolean canUse() {
        if(!calf.isBaby()||!(calf.level() instanceof ServerLevel level)) return false;
        long now=level.getGameTime();
        if(now<next||now<check) return false;
        check=now+6;
        if(!available(calf)) return false;
        var parent=calf.nearestAdult();
        if(parent==null||parent.browseStart()<0||now-parent.browseStart()>BrowseHighGoal.BROWSE_MIN-DURATION
                ||now<parent.lesson.next||calf.distanceToSqr(parent)>16) return false;
        if(!paired(level,parent)) return false;
        for(int turn:TURNS) {
            var r=reach(parent.position(),calf.position(),parent.yBodyRot+turn,parent.getScale()>1);
            if(r==null||Math.abs(Mth.wrapDegrees(r.calfYaw-calf.yBodyRot))>115||!clear(level,r)) continue;
            if(!Spots.Claims.of(level).free(r.leaf,BrowseHighGoal.LEAF,parent.getUUID(),1,now)) continue;
            adult=parent;
            reach=r;
            return true;
        }
        return false;
    }

    @Override public void start() {
        long now=calf.level().getGameTime();
        next=adult.lesson.next=now+COOLDOWN;
        lastFleck=-1;
        calf.startLesson(now,reach.calfYaw);
        adult.startLesson(now,reach.yaw);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canContinueToUse() {
        return reach!=null&&calf.lessonTick()>=0&&adult.lessonTick()==calf.lessonTick()
                &&calf.level() instanceof ServerLevel level&&paired(level,adult)
                &&calf.position().distanceToSqr(reach.young)<.0025&&adult.position().distanceToSqr(reach.parent)<.0025
                &&level.isLoaded(reach.leaf)&&level.getBlockState(reach.leaf).is(BlockTags.LEAVES);
    }

    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        int tick=calf.lessonTick();
        var level=(ServerLevel)calf.level();
        if((tick&3)==2&&(!clear(level,reach)||!Spots.Claims.of(level).free(reach.leaf,BrowseHighGoal.LEAF,
                adult.getUUID(),1,level.getGameTime()))) {stop();return;}
        if(tick<PLUCK||tick>CATCH||(tick-PLUCK)%4!=0||lastFleck==tick) return;
        lastFleck=tick;
        var point=reach.fleck(tick);
        if(level.hasNearbyAlivePlayer(point.x,point.y,point.z,40)) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,level.getBlockState(reach.leaf)),
                    point.x,point.y,point.z,1,0,0,0,0);
        }
    }

    @Override public void stop() {
        if(reach==null) return;
        adult.endLesson();
        calf.endLesson();
        reach=null;
        adult=null;
    }
}
