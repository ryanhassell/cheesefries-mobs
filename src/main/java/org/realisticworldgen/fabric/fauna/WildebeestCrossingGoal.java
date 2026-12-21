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
import java.util.UUID;
import java.util.function.Function;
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
        private UUID caller;
        private Vec3 origin;
        private long calledAt,lastPresent;
        private boolean finished;
        Wave(Reach reach,long now,RandomSource random) {
            this.reach=reach;
            start=now+100+random.nextInt(201);
        }
        void enter(long now) {splash=Math.min(splash,now);}

        // LF2-B3b. One grunt across the waiting front and at most one answer.
        // Use the crossing's own clock and membership, never another herd scan.
        boolean listening(long now) {
            if(finished||splash!=Long.MAX_VALUE||now>start-14)return false;
            return caller==null?now>=start-72&&now<=start-44:now>=calledAt+24&&now<=calledAt+30;
        }
        boolean grunt(long now,UUID who,Vec3 here) {
            if(!listening(now))return false;
            if(caller==null) {
                caller=who;origin=here;lastPresent=calledAt=now;
            } else {
                double d=origin.distanceToSqr(here);
                if(now-lastPresent>1||caller.equals(who)||d<1||d>12*12)return false;
                finished=true;
            }
            return true;
        }
        // Either tick order is valid. An unloaded or interrupted caller
        // cannot leave the rest of the wave answering an empty bank.
        void present(long now,UUID who,boolean calm) {
            if(!who.equals(caller))return;
            if(!calm||now-lastPresent>1)finished=true;
            lastPresent=now;
        }
        void leave(UUID who) {
            if(who.equals(caller))finished=true;
        }
        long departure(boolean first,int delay) {
            if(first) return start;
            // A lost or trapped scout must not strand the herd.
            return Math.min(start+60,splash)+delay;
        }
    }

    static BlockPos bankCell(Spots.Env env,Spots.Claims claims,UUID id,BlockPos aim,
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
        var herd=level.getEntitiesOfClass(Wildebeest.class,mob.getBoundingBox().inflate(18,6,18),
                w->w!=mob&&w.isAlive()&&!w.isNoAi()&&!w.isInWater()&&reach.along(w.getX(),w.getZ())<1);
        // A calf may be encountered before its caregiver in the entity list.
        for(var other:herd) if(!other.isBaby()) other.crossing.join(level,next,false,now);
        for(var other:herd) if(other.isBaby()) other.crossing.join(level,next,false,now);
        return true;
    }

    // Copy the crossing plan once. Never wait for a missing adult or turn back in the water.
    record Lane(BlockPos bank,BlockPos exit,int delay) {}
    static Lane beside(Lane adult,Reach reach,Spots.Env env,Spots.Claims claims,UUID id,RandomSource random,
                       Predicate<BlockPos> valid,Function<BlockPos,BlockPos> landing,long now) {
        var bank=LooseSpots.nearby(env,claims,BANK,1,id,adult.bank,2,1,random,
                p->(p.getX()!=adult.bank.getX()||p.getZ()!=adult.bank.getZ())
                        &&claims.free(p,BANK,id,1,now)&&valid.test(p),now);
        if(bank==null) return null;
        double across=(bank.getZ()-adult.bank.getZ())*reach.dx-(bank.getX()-adult.bank.getX())*reach.dz;
        int sign=across<0?-1:1;
        var aim=adult.exit.offset((int)Math.round(-reach.dz*sign),0,(int)Math.round(reach.dx*sign));
        var exit=env.loaded(aim)?landing.apply(aim):null;
        if(exit==null||Math.abs(exit.getY()-adult.exit.getY())>1) {
            claims.release(bank,BANK,id);
            return null;
        }
        return new Lane(bank,exit,adult.delay+2+random.nextInt(5));
    }

    private boolean join(ServerLevel level,Wave next,boolean first,long now) {
        if(wave!=null||mob.alarmed()) return false;
        var reach=next.reach;
        var env=new Spots.LevelEnv(level);
        var claims=Spots.Claims.of(level);
        Predicate<BlockPos> valid=p->{
            double along=reach.along(p.getX()+.5,p.getZ()+.5);
            return along>=-3&&along<=0&&MigrateRouteGoal.standable(level,p);
        };
        if(!first&&mob.isBaby()) {
            var mother=mob.motherOf();
            if(mother!=null&&mother.crossing.wave==next) {
                var adult=mother.crossing;
                var lane=beside(new Lane(adult.place,adult.exit,adult.delay),reach,env,claims,mob.getUUID(),
                        mob.getRandom(),valid,p->{
                            var dry=surface(level,p.getX(),p.getZ());
                            return MigrateRouteGoal.standable(level,dry)?dry:null;
                        },now);
                if(lane!=null) return assign(next,lane);
            }
        }
        int offset=first?0:mob.getRandom().nextInt(15)-7;
        int x=reach.bankX-(int)Math.round(reach.dz*offset),z=reach.bankZ+(int)Math.round(reach.dx*offset);
        if(!env.loaded(new BlockPos(x,0,z))) return false;
        var site=bankCell(env,claims,mob.getUUID(),surface(level,x,z),mob.getRandom(),valid,now);
        if(site==null) return false;
        int jitter=MigrateRouteGoal.SPREAD_JITTER;
        double side=-(site.getX()-reach.bankX)*reach.dz+(site.getZ()-reach.bankZ)*reach.dx
                +mob.getRandom().nextInt(2*jitter+1)-jitter;
        int fx=reach.farX+(int)Math.round(reach.dx*2-reach.dz*side);
        int fz=reach.farZ+(int)Math.round(reach.dz*2+reach.dx*side);
        if(!env.loaded(new BlockPos(fx,0,fz))) {
            claims.release(site,BANK,mob.getUUID());
            return false;
        }
        return assign(next,new Lane(site,surface(level,fx,fz),first?0:1+mob.getRandom().nextInt(28)));
    }

    private boolean assign(Wave next,Lane lane) {
        place=lane.bank;
        exit=lane.exit;
        wave=next;
        delay=lane.delay;
        leftAt=enteredAt=landedAt=-1;
        return true;
    }

    private static BlockPos surface(ServerLevel level,int x,int z) {
        return new BlockPos(x,Heights.free(level,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
    }

    // Share the waiting call's arrival radius with repathing and the dry-bank jump.
    static boolean atBank(BlockPos bank,Vec3 feet) {
        return Vec3.atCenterOf(bank).distanceToSqr(feet)<=2;
    }

    // Allow the full probe plus the staggered lanes and run-out, but drop a relocated animal.
    static boolean inReach(BlockPos target,BlockPos here) {
        return target.distSqr(here)<=(MAX_SPAN+16)*(MAX_SPAN+16);
    }

    private boolean active() {
        return mob.isAlive()&&!mob.isNoAi()&&!mob.isPassenger()
                &&inReach(leftAt<0?place:exit,mob.blockPosition());
    }

    private boolean holdBank(long now) {
        return mob.level().hasChunkAt(place)&&mob.level().hasChunkAt(exit)
                &&Spots.Claims.of(mob.level()).claim(place,BANK,mob.getUUID(),1,now);
    }

    @Override public boolean canUse() {
        if(wave==null) return false;
        long now=mob.level().getGameTime();
        if(now>=wave.start||!active()||!holdBank(now)) {stop();return false;}
        return true;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {
        if(!canUse()) return;
        started=true;
        mob.getNavigation().stop();
        mob.setMilling(true);
        Spots.Mover.of(mob).pathTo(place,1.12);
    }
    @Override public boolean canContinueToUse() {
        if(wave==null||!active()) return false;
        long now=mob.level().getGameTime();
        if(landedAt>=0) return now-landedAt<64&&mob.level().hasChunkAt(runTo)&&mob.distanceToSqr(Vec3.atCenterOf(runTo))>3;
        return now-wave.start<Math.max(500,200+12*wave.reach.width());
    }

    @Override public void tick() {
        if(!started) return;
        if(!canContinueToUse()) {stop();return;}
        if(landedAt>=0) return;
        long now=mob.level().getGameTime();
        var r=wave.reach;
        if(now<wave.departure(delay==0,delay)) {
            if(now%20==0) {
                if(!holdBank(now)) {stop();return;}
                if(!atBank(place,mob.position())) Spots.Mover.of(mob).pathTo(place,1.12);
            }
            if(wave.caller!=null&&!wave.finished&&now<=wave.calledAt+30&&wave.caller.equals(mob.getUUID()))
                wave.present(now,mob.getUUID(),mob.calmAtBank());
            if(wave.listening(now)&&mob.readyToGrunt()&&atBank(place,mob.position())
                    &&wave.grunt(now,mob.getUUID(),mob.position()))mob.gruntAtBank();
            mob.getLookControl().setLookAt(exit.getX()+.5,exit.getY(),exit.getZ()+.5);
            return;
        }
        if(leftAt<0) {
            // The clock releases the wave, but each animal must reach its own bank.
            // After committing, keep paddling even if the starting bank unloads.
            if((!mob.isInWater()&&!atBank(place,mob.position()))||!holdBank(now)) {stop();return;}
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
        if(wave!=null)wave.leave(mob.getUUID());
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
