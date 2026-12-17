package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MigrateRouteGoal;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.function.Predicate;

/** LF2-B3b. The next migration hop can invite a herd to a crossing. Only the
 * scout probes the river. Everyone holds a separate place on the near bank.
 * A shared clock survives the loss of the scout once the plunge starts. */
final class WildebeestCrossingGoal extends Goal {
    static final byte SCOUT=113,BANK=114;
    static final int CHECK=100,MAX_SPAN=64;
    final Wildebeest mob;
    private long checkAfter;
    private Wave wave;
    private BlockPos place,exit,runTo;
    private int delay;
    private long leftAt,enteredAt,landedAt;
    private boolean started;

    WildebeestCrossingGoal(Wildebeest mob) {
        this.mob=mob;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    interface Channel {boolean wet(int x,int z);}
    record Reach(int bankX,int bankZ,int farX,int farZ,double dx,double dz) {
        double along(double x,double z) {return (x-bankX-.5)*dx+(z-bankZ-.5)*dz;}
        double width() {return along(farX+.5,farZ+.5);}
    }

    /** Inspect only the aimed hop for an entry. Continue across a wider channel
     * for the exit, never treating the distance limit as dry ground. */
    static Reach find(int x,int z,int goalX,int goalZ,Channel channel) {
        double len=Math.hypot(goalX-x,goalZ-z);
        if(len<1||channel.wet(x,z)) return null;
        double dx=(goalX-x)/len,dz=(goalZ-z)/len;
        int bx=x,bz=z;
        boolean in=false;
        for(int i=1;i<=MAX_SPAN;i++) {
            if(!in&&i>Math.ceil(len)) break;
            int px=x+(int)Math.round(dx*i),pz=z+(int)Math.round(dz*i);
            if(channel.wet(px,pz)) in=true;
            else if(in) return new Reach(bx,bz,px,pz,dx,dz);
            else {bx=px;bz=pz;}
        }
        return null;
    }

    static final class Wave {
        final Reach reach;
        final long start;
        long splash=Long.MAX_VALUE;
        Wave(Reach reach,long now,RandomSource random) {
            this.reach=reach;
            start=now+100+random.nextInt(201);
        }
        void enter(long now) {splash=Math.min(splash,now);}
        long departure(boolean first,int delay) {
            if(first) return start;
            // A lost or trapped scout must not strand the herd.
            return Math.min(start+60,splash)+delay;
        }
    }

    static BlockPos bankCell(Spots.Env env,Spots.Claims claims,java.util.UUID id,BlockPos aim,
                             RandomSource random,Predicate<BlockPos> valid,long now) {
        return LooseSpots.nearby(env,claims,BANK,1,id,aim,4,3,random,
                p->claims.free(p,BANK,id,1,now)&&valid.test(p),now);
    }

    /** Called only when the migration goal is actually about to take a hop. */
    boolean intercept(ServerLevel level,int x,int z) {
        long now=level.getGameTime();
        if(wave!=null||now<checkAfter||mob.isInWater()) return false;
        checkAfter=now+CHECK;
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        var here=mob.blockPosition();
        var key=new BlockPos(Math.floorDiv(here.getX(),32),0,Math.floorDiv(here.getZ(),32));
        var claims=Spots.Claims.of(level);
        if(!claims.claim(key,SCOUT,mob.getUUID(),1,now)) return false;
        // A short-lived claim also throttles unsuccessful probes in this part of the herd.
        var reach=find(here.getX(),here.getZ(),x,z,(a,b)->{
            var c=planet.column(a,b);
            return c.channelDistance()<1&&Double.isFinite(c.riverWater())&&c.riverWater()>planet.config.seaLevel()+1&&c.riverWater()-c.height()>=.5;
        });
        return reach!=null&&invite(level,reach);
    }

    boolean invite(ServerLevel level,Reach reach) {
        long now=level.getGameTime();
        var next=new Wave(reach,now,mob.getRandom());
        if(!join(level,next,true,now)) return false;
        for(var other:level.getEntitiesOfClass(Wildebeest.class,mob.getBoundingBox().inflate(18,6,18),
                w->w!=mob&&w.isAlive()&&!w.isNoAi()&&!w.isInWater()&&reach.along(w.getX(),w.getZ())<1)) {
            other.crossing.join(level,next,false,now);
        }
        return true;
    }

    private boolean join(ServerLevel level,Wave next,boolean first,long now) {
        if(wave!=null||mob.alarmed()) return false;
        var reach=next.reach;
        int offset=first?0:mob.getRandom().nextInt(15)-7;
        int x=reach.bankX-(int)Math.round(reach.dz*offset),z=reach.bankZ+(int)Math.round(reach.dx*offset);
        var env=new Spots.LevelEnv(level);
        if(!env.loaded(new BlockPos(x,0,z))) return false;
        var site=bankCell(env,Spots.Claims.of(level),mob.getUUID(),surface(level,x,z),mob.getRandom(),
                p->{
                    double along=reach.along(p.getX()+.5,p.getZ()+.5);
                    return along>=-3&&along<=0&&MigrateRouteGoal.standable(level,p);
                },now);
        if(site==null) return false;
        int jitter=MigrateRouteGoal.SPREAD_JITTER;
        double side=-(site.getX()-reach.bankX)*reach.dz+(site.getZ()-reach.bankZ)*reach.dx
                +mob.getRandom().nextInt(2*jitter+1)-jitter;
        int fx=reach.farX+(int)Math.round(reach.dx*2-reach.dz*side);
        int fz=reach.farZ+(int)Math.round(reach.dz*2+reach.dx*side);
        if(!env.loaded(new BlockPos(fx,0,fz))) {
            Spots.Claims.of(level).release(site,BANK,mob.getUUID());
            return false;
        }
        place=site;
        exit=surface(level,fx,fz);
        wave=next;
        delay=first?0:1+mob.getRandom().nextInt(28);
        leftAt=enteredAt=landedAt=-1;
        return true;
    }

    private static BlockPos surface(ServerLevel level,int x,int z) {
        return new BlockPos(x,Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
    }

    @Override public boolean canUse() {
        if(wave==null) return false;
        if(mob.level().getGameTime()>=wave.start) {stop();return false;}
        return true;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        started=true;
        mob.getNavigation().stop();
        mob.setMilling(true);
        Spots.Mover.of(mob).pathTo(place,1.12);
    }
    @Override public boolean canContinueToUse() {
        if(wave==null) return false;
        long now=mob.level().getGameTime();
        if(landedAt>=0) return now-landedAt<64&&mob.distanceToSqr(Vec3.atCenterOf(runTo))>3;
        return now-wave.start<Math.max(500,200+12*wave.reach.width());
    }

    @Override public void tick() {
        long now=mob.level().getGameTime();
        if(landedAt>=0) return;
        if(!started) return;
        var r=wave.reach;
        if(now<wave.departure(delay==0,delay)) {
            if(now%20==0) {
                Spots.Claims.of(mob.level()).claim(place,BANK,mob.getUUID(),1,now);
                if(mob.distanceToSqr(Vec3.atCenterOf(place))>2) Spots.Mover.of(mob).pathTo(place,1.12);
            }
            mob.getLookControl().setLookAt(exit.getX()+.5,exit.getY(),exit.getZ()+.5);
            return;
        }
        if(leftAt<0) {
            leftAt=now;
            mob.setMilling(false);
            if(mob.onGround()) mob.getJumpControl().jump();
        }
        if(mob.isInWater()&&enteredAt<0) {
            wave.enter(now);
            mob.voice(Wildebeest.Voice.SPLASH_RUSH);
            enteredAt=now;
        }
        if(!mob.isInWater()&&mob.onGround()&&r.along(mob.getX(),mob.getZ())>=r.width()-.5) {
            landedAt=now;
            mob.setPlunging(false);
            mob.setAlarm(true);
            runTo=exit.offset((int)Math.round(16*r.dx),0,(int)Math.round(16*r.dz));
            if(new Spots.LevelEnv(mob.level()).loaded(runTo)) {
                runTo=surface((ServerLevel)mob.level(),runTo.getX(),runTo.getZ());
                Spots.Mover.of(mob).pathTo(runTo,Wildebeest.RUN);
            }
            return;
        }
        // Hand off to the continuous swim while the plunge model is paddling.
        mob.setPlunging(now-leftAt<Wildebeest.PLUNGE_TICKS*5/6);
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(exit.getX()+.5,exit.getY(),exit.getZ()+.5,Wildebeest.RUN);
        // FloatGoal lifts the animal to the lip. A stroke must carry it forward
        // during that lift too, or it can bob against a vertical bank indefinitely.
        if(enteredAt>=0&&!mob.onGround()) {
            var velocity=mob.getDeltaMovement();
            double push=stroke(velocity.x*r.dx+velocity.z*r.dz);
            mob.setDeltaMovement(velocity.x+push*r.dx,velocity.y,velocity.z+push*r.dz);
        }
        if(mob.horizontalCollision) mob.getJumpControl().jump();
    }

    static double stroke(double forward) {return Math.clamp(.15-forward,0,.035);}

    boolean swimming() {return started&&enteredAt>=0&&landedAt<0;}

    @Override public void stop() {
        if(place!=null) Spots.Claims.of(mob.level()).release(place,BANK,mob.getUUID());
        if(started) mob.getNavigation().stop();
        mob.setMilling(false);
        mob.setPlunging(false);
        checkAfter=mob.level().getGameTime()+CHECK;
        wave=null;
        place=null;
        started=false;
    }
}
