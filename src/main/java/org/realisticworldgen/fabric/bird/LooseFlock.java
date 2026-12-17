package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** BIRDS-NESTS 2.6 (BN-11). A LOOSE FLOCK for flocking perching birds (robins in winter, ptarmigan in winter, ducks on water):
 *  members hold SLOTS round a leader point ({@link Spots#slot}, spacing 1.5 to 3), the slots reshuffled every 200 ticks, and
 *  the leader is the member with the lowest UUID rank among those within 16 of the asker, not the nearest, so a flock
 *  drifts as a loose cloud. Replaces {@code FollowLeaderGoal} for birds. Pure over {@link Member}s. */
public final class LooseFlock {
    private LooseFlock() {}

    public static final double REACH=16,SPACING_MIN=1.5,SPACING_MAX=3;
    public static final int RESHUFFLE=200,LOOK_EVERY=20;
    /** {@link Spots#slot}'s Vogel spiral puts the nearest slots about .77 of its spacing apart; asking for 1.3 times the flock's
     *  spacing makes the nearest two members at least the spacing apart. */
    static final double SLOT_SCALE=1.3;

    public record Member(UUID id,Vec3 position) {}

    /** The leader as {@code self} sees it: the lowest UUID among the members (self included) within {@link #REACH} of self. The
     *  same member leads for everyone who can see it, whoever is nearest. */
    public static UUID leader(UUID self,Vec3 at,List<Member> members) {
        UUID lead=self;
        for(var m:members) {
            if(m.id().equals(self)) continue;
            if(m.position().distanceTo(at)>REACH) continue;
            if(m.id().compareTo(lead)<0) lead=m.id();
        }
        return lead;
    }

    /** A UUID shuffled for an epoch (200 ticks), so the slot order is reshuffled without any state: ranks are by the mixed id. */
    static UUID shuffled(UUID id,long epoch) {
        long a=BirdRoutine.mix(id.getMostSignificantBits()^(epoch*0x9E3779B97F4A7C15L));
        long b=BirdRoutine.mix(id.getLeastSignificantBits()+epoch);
        return new UUID(a,b);
    }

    /** The slot point of {@code self} round {@code centre} (where the leader stands) for the epoch. {@code kin} excludes self and
     *  the leader; the leader holds rank 0 as a phantom, so the first ring of followers starts one slot out. */
    public static Vec3 slot(UUID self,Vec3 centre,List<Member> kin,double spacing,long gameTime) {
        long epoch=gameTime/RESHUFFLE;
        var others=new ArrayList<Spots.Kin>(kin.size()+1);
        others.add(new Spots.Kin(new UUID(Long.MIN_VALUE,Long.MIN_VALUE),centre));
        for(var k:kin) others.add(new Spots.Kin(shuffled(k.id(),epoch),k.position()));
        return Spots.slot(shuffled(self,epoch),centre,others,spacing*SLOT_SCALE);
    }

    /** Where the flock as a whole wanders: the leader goes to a jittered area point; followers hold their slots round it. */
    public static final class FlockGoal extends Goal {
        private final PathfinderMob bird;
        private final BooleanSupplier active;
        private final double spacing;
        private int look;
        private Spots.Approach walk;
        private boolean leading;
        private long lastEpoch=-1;

        /** @param active whether the bird flocks now (winter, on water). */
        public FlockGoal(PathfinderMob bird,BooleanSupplier active,double spacing) {
            this.bird=bird;this.active=active;
            this.spacing=Math.max(SPACING_MIN,Math.min(SPACING_MAX,spacing));
            setFlags(EnumSet.of(Flag.MOVE));
            look=bird.getRandom().nextInt(LOOK_EVERY);
        }
        private List<PathfinderMob> mates() {
            return bird.level().getEntitiesOfClass(bird.getClass(),bird.getBoundingBox().inflate(REACH,6,REACH),
                    m->m!=bird&&m.isAlive()&&!(m instanceof AgeableMob a&&a.isBaby())).stream().map(m->(PathfinderMob)m).toList();
        }
        @Override public boolean canUse() {
            if(bird instanceof AgeableMob a&&a.isBaby()) return false;
            if(--look>0) return false;
            look=LOOK_EVERY;
            return active.getAsBoolean()&&!mates().isEmpty();
        }
        @Override public boolean canContinueToUse() {return active.getAsBoolean();}
        @Override public void start() {walk=null;}
        @Override public void tick() {
            long now=bird.level().getGameTime();
            if(walk!=null) {
                var st=walk.tick();
                if(st==Spots.State.MOVING&&now/RESHUFFLE==lastEpoch) return;
            }
            if(now%LOOK_EVERY!=0&&walk!=null) return;
            var near=mates();
            var members=new ArrayList<Member>();
            for(var m:near) members.add(new Member(m.getUUID(),m.position()));
            var lead=leader(bird.getUUID(),bird.position(),members);
            leading=lead.equals(bird.getUUID());
            lastEpoch=now/RESHUFFLE;
            Vec3 target;
            var env=new Spots.LevelEnv(bird.level());
            if(leading) {
                // The leader drifts: a jittered point 3 to 7 blocks off, changed when it gets there.
                var random=bird.getRandom();
                var cells=Spots.scan(env,bird.blockPosition(),6,2,random,p->env.openAt(p.getX()+.5,p.getY()+1.05,p.getZ()+.5)&&!bird.level().getBlockState(p).isAir(),6);
                var spot=Spots.pick(random,cells,p->random.nextDouble(),1);
                if(spot==null) return;
                target=Spots.jitter(env,spot.above(),random,.45);
            } else {
                Vec3 centre=null;
                for(var m:near) if(m.getUUID().equals(lead)) centre=m.position();
                if(centre==null) return;
                var kin=new ArrayList<Member>();
                for(var m:members) if(!m.id().equals(lead)) kin.add(m);
                target=slot(bird.getUUID(),centre,kin,spacing,now);
            }
            walk=Spots.approach(bird,target,.9);
        }
        @Override public void stop() {walk=null;bird.getNavigation().stop();}
    }
}
