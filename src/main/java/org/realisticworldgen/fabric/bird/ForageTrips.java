package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** BIRDS-NESTS 2.6 (BN-11). FORAGING TRIPS TO REMEMBERED AREAS. A bird remembers up to three feeding AREAS (a centre and a
 *  radius of 4 to 8, never a block), each scored by recent success; it goes to one chosen by softmax ({@link Spots#pick}-style,
 *  so not always the best), forages there for 400 to 1200 ticks (a nesting parent's trips are shorter, 200 to 600), and
 *  comes back to the nest or its home area. Each visit re-picks a cell INSIDE the area ({@link Spots.Area#sample}) and
 *  claims it, so a bird never returns to the same block and two birds do not share one. Pure memory + a thin goal. */
public final class ForageTrips {
    public static final int MAX_AREAS=3,TRIP_MIN=400,TRIP_MAX=1200,NEST_TRIP_MIN=200,NEST_TRIP_MAX=600;
    public static final double RADIUS_MIN=4,RADIUS_MAX=8;
    /** Success pulls the score towards 1, a miss towards -.5, with a memory of about five visits. */
    static final double KEEP=.8;
    /** Score units of softmax temperature. */
    public static final double TEMP=.6;

    /** One remembered area and how well it has fed the bird lately. */
    public static final class Memory {
        public Spots.Area area;
        public double score;
        Memory(Spots.Area area,double score) {this.area=area;this.score=score;}
    }

    private final ArrayList<Memory> areas=new ArrayList<>(MAX_AREAS);

    public List<Memory> areas() {return List.copyOf(areas);}

    /** A fresh area as a bird first finds food at {@code at}: a radius of 4 to 8. */
    public static Spots.Area areaAt(RandomSource random,Vec3 at) {
        return new Spots.Area(at,RADIUS_MIN+random.nextDouble()*(RADIUS_MAX-RADIUS_MIN));
    }

    /** Remembers a visit that fed ({@code fed}) or did not. A visit inside an existing area updates it and nudges its centre
     *  toward the visit; one outside is a new area; a fourth evicts the worst. */
    public void visited(RandomSource random,Vec3 at,boolean fed) {
        for(var m:areas) {
            if(m.area.contains(at)) {
                m.score=m.score*KEEP+(fed?1:-.5)*(1-KEEP)*3;
                if(fed) m.area=new Spots.Area(m.area.centre().lerp(at,.25),m.area.radius());
                return;
            }
        }
        if(!fed) return;
        if(areas.size()>=MAX_AREAS) {
            Memory worst=areas.get(0);
            for(var m:areas) if(m.score<worst.score) worst=m;
            areas.remove(worst);
        }
        areas.add(new Memory(areaAt(random,at),.6));
    }

    /** Score of an area seeded from a scan, before any real meal: below a fed area's .6, so a visit that feeds wins it over. */
    static final double SEED_SCORE=.3;

    /** BN-11 fix. The area to go to when the bird is hungry. A bird that remembers areas chooses among them ({@link #choose});
     *  one with an EMPTY memory seeds its first area from a {@link Spots#scan} of foraging cells ({@code valid}) within 8 of
     *  {@code from}, so a first trip can happen at all (memory is otherwise filled only by trips). Null when it is not hungry
     *  with nothing remembered, or no foraging cell is near. */
    public Spots.Area firstArea(RandomSource random,Spots.Env env,BlockPos from,Predicate<BlockPos> valid,boolean hungry) {
        if(!areas.isEmpty()) return choose(random);
        if(!hungry) return null;
        var cell=Spots.pick(random,Spots.scan(env,from,8,2,random,valid,6),p->0,1);
        if(cell==null) return null;
        var area=areaAt(random,Vec3.atCenterOf(cell));
        areas.add(new Memory(area,SEED_SCORE));
        return area;
    }

    /** The area to go to: softmax over the scores at {@link #TEMP}. Null when it remembers none. */
    public Spots.Area choose(RandomSource random) {
        if(areas.isEmpty()) return null;
        double best=Double.NEGATIVE_INFINITY;
        for(var m:areas) best=Math.max(best,m.score);
        double total=0;
        double[] w=new double[areas.size()];
        for(int i=0;i<w.length;i++) {w[i]=Math.exp((areas.get(i).score-best)/TEMP);total+=w[i];}
        double roll=random.nextDouble()*total;
        for(int i=0;i<w.length;i++) {roll-=w[i];if(roll<=0) return areas.get(i).area;}
        return areas.get(w.length-1).area;
    }

    /** Ticks a trip lasts: 400 to 1200, or 200 to 600 for a parent with a nest. */
    public static int tripLength(RandomSource random,boolean nesting) {
        return nesting?NEST_TRIP_MIN+random.nextInt(NEST_TRIP_MAX-NEST_TRIP_MIN+1):TRIP_MIN+random.nextInt(TRIP_MAX-TRIP_MIN+1);
    }

    /** A cell inside the area for this visit, claimed (one forager a cell), or null. */
    public static BlockPos cell(Spots.Area area,Spots.Claims claims,java.util.UUID who,RandomSource random,Predicate<BlockPos> valid,long now) {
        return area.choose(claims,FORAGE,1,who,random,2,valid,now);
    }
    public static final byte FORAGE=(byte)'F';

    // ---------------------------------------------------------------- the goal

    /** The goal owns travel and claims. Each species owns its feeding animation and calls
     *  {@link #fed()} only when it actually takes food. */
    public static final class TripGoal extends Goal {
        private final PathfinderMob bird;
        private final BirdBehaviour.Nester host;
        private final ForageTrips memory=new ForageTrips();
        private final Predicate<BlockPos> habitat;
        private final BooleanSupplier safe,hungry,feeding;
        private final Runnable depart;
        private Spots.Area area;
        private Spots.Approach walk;
        private BlockPos cell,previous;
        private Vec3 home;
        private int left,wait,dwell,travel;
        private boolean active,returning,wading;
        private long resumeUntil=-1;

        public TripGoal(PathfinderMob bird,BirdBehaviour.Nester host,Predicate<BlockPos> habitat,
                        BooleanSupplier safe,BooleanSupplier hungry,BooleanSupplier feeding,Runnable depart) {
            this.bird=bird;
            this.host=host;
            this.habitat=habitat;
            this.safe=safe;
            this.hungry=hungry;
            this.feeding=feeding;
            this.depart=depart;
            setFlags(EnumSet.of(Flag.MOVE));
            wait=bird.getRandom().nextInt(100);
        }

        public boolean active() {return active;}
        public boolean travelling() {return active&&walk!=null;}
        public boolean atFood() {return active&&dwell>0;}
        public List<Memory> areas() {return memory.areas();}

        public void fed() {
            memory.visited(bird.getRandom(),bird.position(),true);
            if(active||resumeUntil>=bird.level().getGameTime()) left=1;
        }

        /** A flamingo's higher-priority sweep takes the MOVE flag. Resume the same trip
         *  when that goal finishes, unless nesting, flight or danger intervenes. */
        public void yieldToFeed() {
            if(active&&!returning) resumeUntil=bird.level().getGameTime()+420;
        }

        private boolean available() {
            return !(bird instanceof AgeableMob a&&a.isBaby())&&!host.sitting()&&!host.flight().flying()&&safe.getAsBoolean();
        }

        private boolean valid(BlockPos p) {
            return !p.equals(previous)&&bird.level().hasChunkAt(p)&&habitat.test(p);
        }

        @Override public boolean canUse() {
            if(!available()) {resumeUntil=-1;return false;}
            if(feeding.getAsBoolean()) return false;
            if(resumeUntil>=bird.level().getGameTime()&&left>0) return true;
            resumeUntil=-1;
            if(--wait>0) return false;
            wait=100+bird.getRandom().nextInt(100);
            if(!hungry.getAsBoolean())return false;
            // Old hunting grounds must not send a bird across the world after migration.
            memory.areas.removeIf(m->m.area.centre().distanceToSqr(bird.position())>32*32);
            area=memory.firstArea(bird.getRandom(),new Spots.LevelEnv(bird.level()),bird.blockPosition(),this::valid,true);
            return area!=null;
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return active&&available();}
        @Override public void start() {
            active=true;
            returning=false;
            depart.run();
            if(resumeUntil<0) {
                var nest=host.nest();
                left=tripLength(bird.getRandom(),nest!=null);
                // A high nest needs the bird's flight controller. Return to the starting
                // area on foot and leave the final flight to the nesting goal.
                home=bird.position();
                if(nest!=null&&Math.abs(nest.getY()-bird.getY())<=1&&nest.distSqr(bird.blockPosition())<=16*16
                        &&bird.level().hasChunkAt(nest)) {
                    home=Spots.jitter(new Spots.LevelEnv(bird.level()),nest,bird.getRandom(),.4);
                }
            }
            resumeUntil=-1;
        }

        private void release() {
            if(cell!=null) {
                Spots.Claims.of(bird.level()).release(cell,FORAGE,bird.getUUID());
                previous=cell;
                cell=null;
            }
            dwell=0;
            walk=null;
        }

        // Ground navigation can stall in knee-deep water. Follow a straight route only
        // across contiguous feeding habitat. Banks and obstacles still need pathfinding.
        private boolean shallowRoute(Vec3 to) {
            if(!bird.isInWater()||Math.abs(to.y-bird.getY())>1)return false;
            Vec3 from=bird.position();
            int steps=(int)Math.ceil(from.distanceTo(to)*2);
            if(steps>32)return false;
            for(int i=1;i<=steps;i++) {
                var pos=BlockPos.containing(from.lerp(to,(double)i/steps));
                if(!bird.level().hasChunkAt(pos)||!bird.level().getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)
                        ||!habitat.test(pos))return false;
            }
            return true;
        }

        private Spots.State advance() {
            var to=walk.target();
            if(Spots.arrived(bird,to,.65))return Spots.State.ARRIVED;
            if(travel%10==0)wading=shallowRoute(to);
            if(!wading||!bird.isInWater())return walk.tick();
            bird.getNavigation().stop();
            bird.getMoveControl().setWantedPosition(to.x,to.y,to.z,.9);
            var direction=to.subtract(bird.position()).multiply(1,0,1).normalize();
            var motion=bird.getDeltaMovement();
            // Ease into a roughly 1.5 block/second wade, preserving vertical motion.
            bird.setDeltaMovement(motion.lerp(new Vec3(direction.x*.075,motion.y,direction.z*.075),.45));
            return Spots.State.MOVING;
        }

        @Override public void tick() {
            var level=bird.level();
            long now=level.getGameTime();
            if(cell!=null&&bird.tickCount%40==0&&!Spots.Claims.of(level).refresh(cell,FORAGE,bird.getUUID(),now)) {
                bird.getNavigation().stop();
                release();
            }
            if(!returning)left--;
            if(feeding.getAsBoolean()) {
                // Let one complete dip or strike finish, then leave this cell.
                if(dwell>0)dwell=1;
                return;
            }
            if(!returning&&left<=0) {
                release();
                returning=true;
                walk=Spots.approach(bird,home,.9);
                travel=200;
            }
            if(walk!=null) {
                var result=advance();
                if(result==Spots.State.MOVING&&--travel>0)return;
                walk=null;
                bird.getNavigation().stop();
                if(returning) {active=false;return;}
                if(result==Spots.State.ARRIVED) dwell=60+bird.getRandom().nextInt(41);
                else release();
                return;
            }
            if(dwell>0) {
                if(--dwell>0)return;
                memory.visited(bird.getRandom(),Vec3.atCenterOf(cell),false);
                release();
            }
            if(left%10!=0)return;
            cell=cell(area,Spots.Claims.of(level),bird.getUUID(),bird.getRandom(),this::valid,now);
            if(cell==null)return;
            travel=140;
            walk=Spots.approach(bird,Spots.jitter(new Spots.LevelEnv(level),cell,bird.getRandom(),.4),.9);
        }

        @Override public void stop() {
            active=false;
            release();
            if(resumeUntil<0) {area=null;home=null;}
            bird.getNavigation().stop();
        }
    }
}
