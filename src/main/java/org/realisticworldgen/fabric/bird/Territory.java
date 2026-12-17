package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** BIRDS-NESTS 2.6 (BN-11). TERRITORY AND SONG POSTS. A bird with an active nest chases a same-type non-mate adult that
 *  comes within the species' {@code Kind.territory} (robin 12, kingfisher 24, hummingbird 6, wren 10; colonial birds 1 to 3):
 *  a 40 to 80 tick chase with the chase call, the intruder flushed away ({@link BirdBehaviour#away}), a cooldown of 400.
 *  Males sing from two or three song posts near the territory's edge, chosen by {@link Spots#pick} and changed through the
 *  day. The decisions are pure ({@link #chases}, {@link #posts}, {@link #postAt}). */
public final class Territory {
    private Territory() {}

    public static final int CHASE_MIN=40,CHASE_MAX=80,COOLDOWN=400,LOOK_EVERY=20,POST_SWITCH=1200;

    /** Whether a bird with an active nest chases {@code other}: the same type, an adult, not its mate, inside the radius, and
     *  the cooldown over. */
    public static boolean chases(boolean hasActiveNest,double radius,UUID mate,UUID other,boolean sameType,boolean otherAdult,
                                 double distance,int cooldown) {
        if(!hasActiveNest||radius<=0||cooldown>0) return false;
        if(!sameType||!otherAdult) return false;
        if(mate!=null&&mate.equals(other)) return false;
        return distance<=radius;
    }

    public static int chaseLength(RandomSource random) {return CHASE_MIN+random.nextInt(CHASE_MAX-CHASE_MIN+1);}

    /** Two or three song posts near the edge of the territory (at 60 % to 100 % of its radius from the nest), picked by {@link
     *  Spots#pick} from a bounded scan, never the same cell twice. */
    public static List<BlockPos> posts(Spots.Env env,BlockPos nest,double radius,RandomSource random,java.util.function.Predicate<BlockPos> valid) {
        int r=(int)Math.max(2,Math.round(radius));
        var cells=Spots.scan(env,nest,r,3,random,c->{
            double dx=c.getX()-nest.getX(),dz=c.getZ()-nest.getZ(),d=Math.sqrt(dx*dx+dz*dz);
            return d>=radius*.6&&d<=radius&&valid.test(c);
        },12,Math.max(20,(int)(radius*radius*2)));
        var out=new ArrayList<BlockPos>();
        int want=2+random.nextInt(2);
        var rest=new ArrayList<>(cells);
        while(out.size()<want&&!rest.isEmpty()) {
            var got=Spots.pick(random,rest,c->random.nextDouble(),1.0);
            if(got==null) break;
            out.add(got);rest.remove(got);
        }
        return out;
    }

    /** The post in use at a game time: it changes through the day, and each bird starts on its own (so two singers on
     *  one territory do not take the same post). */
    public static int postAt(int posts,long gameTime,UUID who) {
        if(posts<=0) return -1;
        long h=BirdRoutine.mix(who.getLeastSignificantBits()^who.getMostSignificantBits());
        return (int)Math.floorMod(gameTime/POST_SWITCH+h,(long)posts);
    }

    /** The chase goal (one per nester): looks at most every {@link #LOOK_EVERY} ticks for a same-type non-mate adult inside the
     *  territory, runs at it for 40 to 80 ticks with the chase call, and flushes it away. */
    public static final class ChaseGoal extends Goal {
        private final PathfinderMob bird;
        private final BirdBehaviour.Nester nester;
        private int look,cooldown,ticks,length;
        private PathfinderMob target;
        /** How the bird goes after a point: the move control by default; a flier or a clinger says how. */
        private final java.util.function.Consumer<Vec3> pursue;
        private final java.util.function.Supplier<net.minecraft.sounds.SoundEvent> cry;

        public ChaseGoal(PathfinderMob bird,BirdBehaviour.Nester nester) {
            this(bird,nester,null);
        }
        /** @param pursue BN-12: how the bird runs at a point (null: {@code MoveControl.setWantedPosition} at speed 1.25). */
        public ChaseGoal(PathfinderMob bird,BirdBehaviour.Nester nester,java.util.function.Consumer<Vec3> pursue) {
            this(bird,nester,pursue,null);
        }
        /** SF2-41a: {@code cry} is the sound of the chase starting (null: the shared parrot-phantom stand-in). */
        public ChaseGoal(PathfinderMob bird,BirdBehaviour.Nester nester,java.util.function.Consumer<Vec3> pursue,
                         java.util.function.Supplier<net.minecraft.sounds.SoundEvent> cry) {
            this.cry=cry!=null?cry:()->SoundEvents.PARROT_IMITATE_PHANTOM;
            this.pursue=pursue!=null?pursue:v->bird.getMoveControl().setWantedPosition(v.x,v.y,v.z,1.25);
            this.bird=bird;this.nester=nester;
            setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
            look=bird.getRandom().nextInt(LOOK_EVERY);
        }
        @Override public boolean canUse() {
            if(cooldown>0) cooldown--;
            double radius=nester.kind().territory();
            if(radius<=0||nester.nest()==null||--look>0) return false;
            look=LOOK_EVERY;
            if(bird instanceof AgeableMob a&&a.isBaby()) return false;
            var near=bird.level().getEntitiesOfClass(bird.getClass(),bird.getBoundingBox().inflate(radius,6,radius),m->m!=bird&&m.isAlive());
            PathfinderMob best=null;double bd=Double.MAX_VALUE;
            for(var m:near) {
                boolean adult=!(m instanceof AgeableMob am)||!am.isBaby();
                double d=m.distanceTo(bird);
                if(!chases(true,radius,nester.mate(),m.getUUID(),true,adult,d,cooldown)) continue;
                if(d<bd) {bd=d;best=m;}
            }
            target=best;
            return target!=null;
        }
        @Override public boolean canContinueToUse() {return target!=null&&target.isAlive()&&ticks<length;}
        @Override public void start() {
            ticks=0;length=chaseLength(bird.getRandom());
            var sound=cry.get();
            if(sound!=null) bird.playSound(sound,.5F,1.9F);
        }
        @Override public void tick() {
            ticks++;
            // After the intruder, not at its block: a point behind it on the side it is fleeing to.
            if(ticks%8==1) {
                var aim=Spots.behind(bird.getUUID(),target.position(),target.position().subtract(bird.position()),-.6,.8);
                bird.getNavigation().stop();
                pursue.accept(aim);
            }
            bird.getLookControl().setLookAt(target,40,40);
        }
        @Override public void stop() {
            cooldown=COOLDOWN;
            if(target!=null&&target instanceof BirdBehaviour.Nester n&&bird.distanceTo(target)<nester.kind().territory()+4) {
                var away=BirdBehaviour.away(target,bird.position(),Math.max(12,nester.kind().territory()+4),2);
                n.goTo(away);
            }
            target=null;
        }
    }
}
