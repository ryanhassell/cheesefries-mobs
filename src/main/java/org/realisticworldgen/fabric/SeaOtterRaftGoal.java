package org.realisticworldgen.fabric;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;

/** A short, two-adult rest inside the looser raft. Each otter steers only itself.
 * The shared invitation lives only on the two goals and expires if either is busy. */
final class SeaOtterRaftGoal extends Goal {
    static final double GAP=.97, REACH=5.5;
    static final int HOLD=180, PART=44;
    private final SeaOtter otter;
    private SeaOtterRaftGoal candidate;
    private Pair pair;
    private boolean running;
    private int nextLook,restUntil,ticks;

    SeaOtterRaftGoal(SeaOtter otter) {
        this.otter=otter;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    boolean paired() {return pair!=null;}

    private boolean idle() {
        // Stay with the normal loose raft for unusually scaled animals.
        if(otter.tickCount<restUntil||!otter.isAlive()||otter.isNoAi()||otter.isBaby()
                ||otter.isPassenger()||otter.isVehicle()||otter.isLeashed()||otter.isInLove()) return false;
        return otter.getScale()<=1.5F&&otter.getScale()>=.6F&&otter.isInWater()&&!otter.hungry()
                &&otter.work()==SeaOtter.Act.FLOAT&&otter.act()==SeaOtter.Act.FLOAT
                &&otter.prey()==SeaOtter.Prey.NONE&&otter.moored()==null&&!otter.wrapped()
                &&otter.warnedOf()==null&&otter.hurtTime==0&&otter.getTarget()==null
                &&Math.abs(otter.surface()-otter.getY()-SeaOtter.FLOAT_SINK)<.28;
    }

    @Override public boolean canUse() {
        candidate=null;
        if(pair!=null) {
            if(pair.valid()) return true;
            release();
        }
        if(otter.tickCount<nextLook||!idle()) return false;
        nextLook=otter.tickCount+30+otter.getRandom().nextInt(30);
        double best=REACH*REACH;
        for(var other:otter.level().getEntitiesOfClass(SeaOtter.class,otter.getBoundingBox().inflate(REACH,.4,REACH))) {
            if(other==otter||other.raft.paired()||other.raft.running||!other.raft.idle()) continue;
            double d=otter.distanceToSqr(other);
            if(d>=best||Math.abs(otter.getY()-other.getY())>.24
                    ||Math.abs(otter.getBbWidth()-other.getBbWidth())>.04) continue;
            candidate=other.raft;
            best=d;
        }
        if(candidate==null) return false;
        if(new Pair(this,candidate).clear()) return true;
        candidate=null;
        return false;
    }

    @Override public void start() {
        if(pair==null) {
            if(candidate==null||candidate.paired()||!candidate.idle()||!idle()) return;
            pair=candidate.pair=new Pair(this,candidate);
        }
        candidate=null;
        ticks=0;
        running=true;
        otter.getNavigation().stop();
        otter.getMoveControl().setWantedPosition(otter.getX(),otter.getY(),otter.getZ(),0);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {return running&&pair!=null&&pair.valid();}
    @Override public void stop() {release();running=false;candidate=null;}

    void release() {
        if(pair==null) return;
        var p=pair;
        p.first.leave();
        p.second.leave();
    }

    private void leave() {
        pair=null;
        candidate=null;
        otter.raftSide(0);
        nextLook=restUntil=otter.tickCount+160+otter.getRandom().nextInt(100);
    }

    @Override public void tick() {
        if(!canContinueToUse()) {release();return;}
        ticks++;
        var other=pair.first==this?pair.second:pair.first;
        if(!other.running) {
            if(ticks>10) release();
            return;
        }
        if(pair.first==this) {
            if((ticks%8==0&&!pair.clear())||(ticks>170&&pair.rest==0)||pair.rest>=HOLD+PART) {
                release();
                return;
            }
            pair.update();
        }
        int side=pair.first==this?pair.side:-pair.side;
        double gap=pair.width*(GAP+.85*Math.clamp((pair.rest-HOLD)/32.0,0,1));
        double dx=other.otter.getX()-otter.getX()-side*pair.ux*gap;
        double dz=other.otter.getZ()-otter.getZ()-side*pair.uz*gap;
        // Share drift and ease off as the paws meet. Keep the existing surface buoyancy.
        var v=otter.getDeltaMovement();
        var w=other.otter.getDeltaMovement();
        double gain=Math.min(.10,.045/Math.max(.001,Math.hypot(dx,dz)));
        double ax=(w.x-v.x)*.5+dx*gain,az=(w.z-v.z)*.5+dz*gain;
        double step=Math.min(.36,.012/Math.max(.001,Math.hypot(ax,az)));
        otter.setDeltaMovement(v.x+ax*step,v.y,v.z+az*step);
        float turn=Math.clamp(Mth.wrapDegrees(pair.yaw-otter.getYRot()),-6,6);
        otter.setYRot(otter.getYRot()+turn);
        otter.yBodyRot=otter.yHeadRot=otter.getYRot();
    }

    private static final class Pair {
        final SeaOtterRaftGoal first,second;
        final double width,ux,uz;
        final float yaw;
        final int side;
        int rest;

        Pair(SeaOtterRaftGoal first,SeaOtterRaftGoal second) {
            this.first=first;
            this.second=second;
            var a=first.otter;
            var b=second.otter;
            width=(a.getBbWidth()+b.getBbWidth())/1.8;
            // Keep the axis-aligned collision boxes apart even on a diagonal approach.
            double direction=Math.atan2(b.getZ()-a.getZ(),b.getX()-a.getX());
            double axis=Math.rint(direction/(Math.PI/2))*(Math.PI/2);
            double angle=axis+Math.clamp(direction-axis,-.16,.16);
            side=Math.cos(angle-Math.toRadians(a.getYRot()))>=0?1:-1;
            yaw=(float)Math.toDegrees(angle)+(side<0?180:0);
            ux=side*Math.cos(angle);
            uz=side*Math.sin(angle);
        }

        boolean valid() {
            var a=first.otter;
            var b=second.otter;
            return a.level()==b.level()&&a.distanceToSqr(b)<49&&Math.abs(a.getY()-b.getY())<.35
                    &&Math.abs(a.getBbWidth()+b.getBbWidth()-1.8*width)<.04
                    &&first.idle()&&second.idle();
        }

        void update() {
            var a=first.otter;
            var b=second.otter;
            boolean aligned=Math.abs(Mth.wrapDegrees(a.getYRot()-yaw))<7&&Math.abs(Mth.wrapDegrees(b.getYRot()-yaw))<7
                    &&Math.abs(a.getY()-b.getY())<.10
                    &&Math.hypot(b.getX()-a.getX()-side*ux*GAP*width,b.getZ()-a.getZ()-side*uz*GAP*width)<.055*width;
            if(aligned||rest>0) rest++;
            boolean reach=aligned&&rest<=HOLD;
            a.raftSide(reach?side:0);
            b.raftSide(reach?-side:0);
        }

        /** Check the short approach and room to drift apart, including both shores of a narrow inlet. */
        boolean clear() {
            var a=first.otter;
            var b=second.otter;
            var level=a.level();
            double cx=(a.getX()+b.getX())*.5,cz=(a.getZ()+b.getZ())*.5;
            double rx=Math.max(Math.abs(a.getX()-cx),Math.abs(ux)*width)+.45*width;
            double rz=Math.max(Math.abs(a.getZ()-cz),Math.abs(uz)*width)+.45*width;
            var area=new AABB(cx-rx,a.getY()-.3,cz-rz,cx+rx,a.getY()+a.getBbHeight(),cz+rz);
            if(!level.getEntitiesOfClass(SeaOtter.class,area.inflate(.12),o->o!=a&&o!=b&&o.isAlive()).isEmpty()) return false;
            var p=new BlockPos.MutableBlockPos();
            for(int x=Mth.floor(area.minX);x<=Mth.floor(area.maxX);x++)
                for(int z=Mth.floor(area.minZ);z<=Mth.floor(area.maxZ);z++) {
                    p.set(x,a.getBlockY(),z);
                    if(!level.hasChunkAt(p)) return false;
                    var water=level.getFluidState(p);
                    if(!water.is(FluidTags.WATER)||p.getY()+water.getHeight(level,p)<a.getY()+.08
                            ||!level.getBlockState(p).getCollisionShape(level,p).isEmpty()
                            ||!level.getBlockState(p.above()).isAir()) return false;
                }
            return true;
        }
    }
}
