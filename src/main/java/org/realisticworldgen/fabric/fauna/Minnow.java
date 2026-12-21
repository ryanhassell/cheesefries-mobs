package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractSchoolingFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.mob.FishRheotaxisGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;

import java.util.EnumSet;
import java.util.function.BiFunction;

/** SMALL FAUNA 2.5 (SF-5). The minnow: the small silvery fish of stream, pond and lake edge, in loose schools of up to
 *  {@link #SCHOOL_MAX} that turn together and scatter when a shadow passes. Everything eats them (the food web lists the
 *  otter, heron, trout, perch, catfish, eel and bluegill), and they are THE bait fish.
 *
 *  It is vanilla's schooling fish (the follow-the-leader goal, the school cap) with five things added:
 *  <ul>
 *  <li><b>Scatter.</b> A person or a fish-eater inside a few blocks (the {@link Minds#MINNOW} mind's fear) sets the school off:
 *      the one that feels it bursts away at {@link #BURST_SPEED}, tells every minnow within {@link #ALERT_REACH}, and each of them
 *      leaves the school on a bearing of its own (so the school comes APART, not away in a line). The burst lasts
 *      {@link #BURST} ticks, the fish then mill about, and at {@link #SCATTER} ticks the school may form again: a scattering fish
 *      neither follows nor is followed until then.</li>
 *  <li><b>Shallows.</b> Water one to {@link #DEEPEST} blocks deep, and never water {@link SpeedClass#FAST} or faster: a minnow
 *      in either swims toward better water, one look every {@link #LOOK_EVERY} ticks.</li>
 *  <li><b>Upstream.</b> In river water with nothing else to do it faces into the current (the cod and salmon's rheotaxis).</li>
 *  <li><b>Bounded.</b> Stocked, not persistent, never saved unless a bucket or a name tag asked it to stay.</li>
 *  </ul>
 *  Render contract (2.3 and 2.5): {@link #individual}, {@link #inWater}, {@link #swim}, {@link #flee} (0..1, 1 through the burst
 *  then easing away), {@link #variant} (always 0), {@link #school} (0..1, how tight the school is: 0 while scattered). */
public final class Minnow extends AbstractSchoolingFish implements Mind.Holder,SmallFauna {
    /** The biggest school (2.5). */
    public static final int SCHOOL_MAX=10;
    /** Ticks of the fast burst, and ticks until the school may form again. */
    public static final int BURST=24,SCATTER=60;
    /** Fear at which it bursts, and the farthest (blocks) the thing it fears may be for that to count. */
    public static final float STARTLE=.7F;
    public static final double NOTICE=7;
    /** How far a startled minnow tells the minnows round it (a box, once per startle). */
    public static final int ALERT_REACH=10;
    /** Ticks between looks at the water it is in. */
    public static final int LOOK_EVERY=20;
    /** The deepest it keeps under the surface (blocks of water above its head). */
    public static final int DEEPEST=3;
    /** The most water it looks up through to find a surface (blocks). */
    public static final int SURFACE_SCAN=24;
    /** Move-control speed of the burst, of milling about, and of a swim to better water. */
    public static final double BURST_SPEED=2.2,MILL_SPEED=.6,SEEK_SPEED=1.0;
    /** The current at which water is too fast for it: {@link SpeedClass#FAST} (2.5: "avoids water faster than RUN"). */
    public static final double TOO_FAST=SpeedClass.FAST.min;

    private static final EntityDataAccessor<Byte> FLEE=SynchedEntityData.defineId(Minnow.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SCHOOL=SynchedEntityData.defineId(Minnow.class,EntityDataSerializers.BYTE);

    private boolean stocked;
    /** Ticks since the school went off, or -1 while calm. */
    private int scatter=-1;
    /** The unit bearing the burst runs along. */
    private double runX,runZ;
    private double targetX,targetY,targetZ;
    private Mind mind;
    /** Client only: 0..1 through the C-start of a burst (the first {@link #C_START} ticks of it), eased with the previous tick's value.
     *  The render contract's {@code scatter}: it reads 1 for the rest of the burst, which the renderer draws as the ordinary dash. */
    public float burst,burstO;
    /** Ticks the C-start takes on the client. */
    public static final int C_START=12;

    public Minnow(EntityType<? extends Minnow> type,Level level) {
        super(type,level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,2.0);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MINNOW,random);return mind;}

    @Override protected void registerGoals() {
        super.registerGoals();
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new BurstGoal());
        goalSelector.addGoal(3,new ShallowsGoal());
        goalSelector.addGoal(6,new UpstreamGoal());
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FLEE,(byte)0);
        data.define(SCHOOL,(byte)25);
    }

    // ---------------------------------------------------------------- the school (vanilla's, with the cap at ten)

    @Override public int getMaxSchoolSize() {return SCHOOL_MAX;}
    // Removal can bypass the vanilla follow goal's stop, leaving a live leader permanently full.
    @Override public void onRemoval(RemovalReason reason) {
        if(isFollower()) stopFollowing();
        super.onRemoval(reason);
    }
    @Override public int getMaxSpawnClusterSize() {return SCHOOL_MAX;}
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        return super.checkSpawnRules(level,reason)&&(!(level instanceof ServerLevel server)
                ||!SchoolingWater.vanilla(server,reason)
                ||SmallFaunaStock.Rules.day(server)&&SchoolingWater.depth(server,blockPosition(),1,6));
    }

    /** A scattering fish leads nobody: the school cannot re-form round it until the scatter is over. */
    @Override public boolean canBeFollowed() {return !scattering()&&super.canBeFollowed();}
    /** ...and follows nobody (vanilla's follow goal hands every fish near a leader to it: {@code addFollowers} calls this). */
    @Override public AbstractSchoolingFish startFollowing(AbstractSchoolingFish leader) {
        if(scattering()||leader instanceof Minnow m&&m.scattering()) return leader;
        return super.startFollowing(leader);
    }

    /** A stocked minnow joins the school its group-mates formed: the stock puts a group down one after another with no shared
     *  spawn data, so each looks for a stocked, free leader within three blocks (once, at its own spawn). */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        if(data==null&&stocked&&!isFollower()) {
            for(var other:level.getEntitiesOfClass(Minnow.class,getBoundingBox().inflate(3),
                    // Vanilla canBeFollowed requires an existing follower. The second fish
                    // must also be able to join a solitary leader to start a school.
                    m->m!=this&&m.stocked&&m.isAlive()&&!m.isFollower()&&!m.scattering()
                            &&(!m.hasFollowers()||m.canBeFollowed()))) {
                startFollowing(other);
                break;
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- stocked, saved, bucketed

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A stocked minnow is never written to a chunk unless something asked it to stay (a bucket, a name tag). */
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(SmallFaunaContent.BUCKET_OF_MINNOW);}

    /** The stock places it; a spawn egg and a bucket may put it in any water. */
    public static boolean checkSpawnRules(EntityType<Minnow> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER)&&level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- sounds (2.0.7: silent but for the vanilla flop; SF-22 hooks)

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.MINNOW_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return hurtVoice();}
    @Override protected SoundEvent getDeathSound() {return deathVoice();}
    /** HOOKS: a vanilla event until SF-22 points them at a voice. */
    protected SoundEvent hurtVoice() {return WildlifeSounds.MINNOW_HURT;}
    protected SoundEvent deathVoice() {return WildlifeSounds.MINNOW_DEATH;}

    // ---------------------------------------------------------------- the render contract (2.3, 2.5)

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: the swim cycle's speed. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.12F,0F,1F);}
    /** 0..1: 1 through the burst, easing to 0 as the school mills about. */
    public float flee() {return entityData.get(FLEE)/100F;}
    public int variant() {return 0;}
    /** 0..1: how tight the school is (0 scattered or alone-and-wary, 1 holding station on a leader). */
    public float school() {return entityData.get(SCHOOL)/100F;}
    private void setFlee(float value) {
        byte b=(byte)Math.round(Math.clamp(value,0F,1F)*100);
        if(entityData.get(FLEE)!=b) entityData.set(FLEE,b);
    }
    private void setSchool(float value) {
        byte b=(byte)Math.round(Math.clamp(value,0F,1F)*100);
        if(entityData.get(SCHOOL)!=b) entityData.set(SCHOOL,b);
    }

    // ---------------------------------------------------------------- pure rules (the tests)

    public enum Phase {CALM,BURST,MILL}
    /** Where in a scatter {@code t} ticks after it began: the burst, then milling about until the school may form again. */
    public static Phase phase(int t) {
        if(t<0||t>=SCATTER) return Phase.CALM;
        return t<BURST?Phase.BURST:Phase.MILL;
    }
    /** The flee value {@code t} ticks into a scatter: 1 through the burst, then easing to 0 by {@link #SCATTER}. */
    public static float fleeOf(int t) {
        if(t<0||t>=SCATTER) return 0F;
        return t<BURST?1F:1F-(float)(t-BURST)/(SCATTER-BURST);
    }
    /** Whether this fear, this near, sets the school off. */
    public static boolean startles(float fear,double distance) {return fear>=STARTLE&&distance<=NOTICE;}
    /** Water too fast for a minnow: {@link SpeedClass#FAST} or faster. */
    public static boolean tooFast(double speed) {return speed>=TOO_FAST;}
    /** Whether a minnow this many blocks under the surface wants to come up. */
    public static boolean tooDeep(int blocksUnderSurface) {return blocksUnderSurface>DEEPEST;}
    /** The bearing a minnow bursts along: away from (fromX, fromZ), turned by {@code turn} radians. A fish on the spot it
     *  fears runs along the turn alone. Always a unit vector. */
    public static double[] bearing(double awayX,double awayZ,double turn) {
        double d=Math.sqrt(awayX*awayX+awayZ*awayZ);
        double x=d<1e-3?1:awayX/d,z=d<1e-3?0:awayZ/d;
        double c=Math.cos(turn),s=Math.sin(turn);
        return new double[]{x*c-z*s,x*s+z*c};
    }
    /** How tight the school is: leading or following within reach 1, following but out of reach .6, alone .25. */
    public static float tightness(boolean leads,boolean follows,boolean inRange) {
        if(leads) return 1F;
        return follows?(inRange?1F:.6F):.25F;
    }

    public boolean scattering() {return scatter>=0;}
    public int scatterTicks() {return scatter;}

    /** Sets this minnow off, away from (fromX, fromZ), once; it leaves its school. Returns whether it started. */
    public boolean startle(double fromX,double fromZ) {
        if(scatter>=0) return false;
        scatter=0;
        var run=bearing(getX()-fromX,getZ()-fromZ,(random.nextDouble()-.5)*1.6);
        runX=run[0];runZ=run[1];
        if(isFollower()) stopFollowing();
        setFlee(1F);setSchool(0F);
        return true;
    }
    /** Tells every minnow within {@link #ALERT_REACH} (one box, once per startle). */
    public void alertSchool(double fromX,double fromZ) {
        for(var other:level().getEntitiesOfClass(Minnow.class,getBoundingBox().inflate(ALERT_REACH),m->m!=this&&m.isAlive()&&!m.scattering()))
            other.startle(fromX,fromZ);
    }
    /** One tick of a scatter. */
    public void scatterTick() {
        if(scatter<0) return;
        scatter++;
        if(isFollower()) stopFollowing();
        setFlee(fleeOf(scatter));
        if(scatter>=SCATTER) {scatter=-1;setFlee(0F);}
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            burstO=burst;
            burst=flee()>=1F?Math.min(1F,burst+1F/C_START):0F;
            return;
        }
        behave();
    }
    /** The server half of a tick, apart from vanilla's: the scatter, the startle check (every fifth tick) and the school's
     *  tightness (every tenth). Public so the tests, which have no ServerLevel to run vanilla's {@code aiStep} in, can drive it. */
    public void behave() {
        if(scatter>=0) {scatterTick();return;}
        int phase=tickCount+getId();
        if(phase%5!=0) return;
        if(isInWater()&&startles(mind().fear(),mind().threatDistance(this))&&mind().threatAt() instanceof Vec3 at
                &&startle(at.x,at.z)) {
            alertSchool(at.x,at.z);
            // The alarm can coincide with a formation update. Stay loose like the fish we alerted.
            return;
        }
        if(phase%10==0) {
            float want=tightness(hasFollowers(),isFollower(),isFollower()&&inRangeOfLeader());
            float now=school();
            setSchool(now+Math.clamp(want-now,-.2F,.2F));
        }
    }

    // ---------------------------------------------------------------- the water it is in

    /** Unobstructed water straight over {@code pos}, up to {@code most}. */
    public static int waterAbove(BlockGetter level,BlockPos pos,int most) {
        int n=0;
        var at=pos.mutable();
        for(int i=1;i<=most;i++) {
            at.setY(pos.getY()+i);
            if(!openWater(level,at)) break;
            n++;
        }
        return n;
    }
    private static boolean openWater(BlockGetter level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return state.getFluidState().is(FluidTags.WATER)&&state.getCollisionShape(level,pos).isEmpty();
    }
    private boolean ready(BlockPos pos) {
        // A ticket alone does not mean the water can be read without waiting for a chunk.
        return level() instanceof ServerLevel server
                ?server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null:level().hasChunkAt(pos);
    }
    private boolean swimSpace(BlockPos pos) {
        return ready(pos)&&openWater(level(),pos);
    }
    /** Where the water's velocity is read from: the river model. A seam for the tests, which have no river. */
    public static volatile BiFunction<BlockGetter,BlockPos,Vec3> flowSource=RiverFlow::velocity;
    private boolean fastAt(BlockPos pos) {
        Vec3 flow=flowSource.apply(level(),pos);
        return flow!=null&&tooFast(Math.hypot(flow.x,flow.z));
    }

    /** The burst, then the milling about. Holds MOVE for the whole scatter so no swim or follow goal undoes it. */
    private final class BurstGoal extends Goal {
        private int retarget;
        BurstGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {return scatter>=0&&isInWater();}
        @Override public boolean canContinueToUse() {return scatter>=0&&isInWater();}
        @Override public boolean isInterruptable() {return false;}
        @Override public void start() {getNavigation().stop();retarget=0;}
        @Override public void stop() {getNavigation().stop();}
        @Override public void tick() {
            // The destination can unload or close between bursts. Try a shorter escape immediately.
            var target=getNavigation().getTargetPos();
            if(target!=null&&!getNavigation().isDone()&&!swimSpace(target)) {
                getNavigation().stop();
                retarget=0;
            }
            if(scatter<BURST) {
                if(--retarget<=0) {
                    retarget=8;
                    swim(8,BURST_SPEED);
                }
            } else if(--retarget<=0) {
                retarget=12+random.nextInt(8);
                // milling about: a short drift where it is, the school not yet back together
                swim(2,MILL_SPEED);
            }
        }
        /** Vanilla fish ignore direct steering when navigation is idle. Request a water
         *  path on each retarget, including in pools only one block deep. */
        private void swim(int reach,double speed) {
            for(int r=reach;r>=1;r--) {
                double x=getX()+runX*r,z=getZ()+runZ*r;
                var pos=BlockPos.containing(x,getY(),z);
                if(!swimSpace(pos)||fastAt(pos))continue;
                getNavigation().moveTo(x,getY(),z,speed);
                return;
            }
            var below=blockPosition().below();
            if(swimSpace(below)&&!fastAt(below))
                getNavigation().moveTo(getX(),below.getY()+.4,getZ(),speed);
            else getNavigation().stop();
        }
    }

    /** Water one to {@link #DEEPEST} blocks deep and no faster than RUN: one look every {@link #LOOK_EVERY} ticks, and a swim
     *  to a better spot within six blocks when it is in water too deep or too fast. */
    private final class ShallowsGoal extends Goal {
        private int look=LOOK_EVERY/2+random.nextInt(LOOK_EVERY),tries;
        ShallowsGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(--look>0) return false;
            look=LOOK_EVERY;
            if(scatter>=0||!isInWater()) return false;
            var here=blockPosition();
            if(!ready(here)) return false;
            boolean tooFast=fastAt(here),deep=tooDeep(waterAbove(level(),here,DEEPEST+2));
            if(!tooFast&&!deep) return false;
            for(int i=0;i<8;i++) {
                double angle=random.nextDouble()*Math.PI*2,r=2+random.nextDouble()*4;
                int x=Mth.floor(getX()+Math.cos(angle)*r),z=Mth.floor(getZ()+Math.sin(angle)*r);
                // the column's water: walk up from this fish's own level to find the surface there
                int y=here.getY();
                var pos=new BlockPos(x,y,z);
                if(!swimSpace(pos)) continue;
                // too deep: come up to two blocks under the surface of the column it picked
                int above=waterAbove(level(),pos,SURFACE_SCAN);
                int ty=deep?y+Math.max(0,above-2):y;
                var target=new BlockPos(x,ty,z);
                if(!openWater(level(),target)||fastAt(target)) continue;
                if(tooDeep(waterAbove(level(),target,DEEPEST+2))) continue;
                targetX=x+.5;targetY=ty+.4;targetZ=z+.5;tries=0;
                return true;
            }
            return false;
        }
        @Override public boolean canContinueToUse() {
            return scatter<0&&isInWater()&&!getNavigation().isDone()&&++tries<=40
                    &&distanceToSqr(targetX,targetY,targetZ)>.8&&swimSpace(BlockPos.containing(targetX,targetY,targetZ));
        }
        @Override public void start() {getNavigation().moveTo(targetX,targetY,targetZ,SEEK_SPEED);}
        @Override public void stop() {getNavigation().stop();}
    }

    /** Rheotaxis for the minnow: in river water, with nothing else to do, turn the nose upstream (the cod's goal refuses
     *  any other fish). One read of the river every {@link FishRheotaxisGoal#RECHECK} ticks. */
    private final class UpstreamGoal extends Goal {
        private int recheck;
        private boolean river;
        private float yaw;
        UpstreamGoal() {setFlags(EnumSet.of(Flag.LOOK));}
        @Override public boolean canUse() {
            if(level().isClientSide()||scatter>=0||!isInWater()||getMoveControl().hasWanted()) return false;
            if(--recheck<=0) {
                recheck=FishRheotaxisGoal.RECHECK;
                Vec3 u=flowSource.apply(level(),blockPosition());
                river=u!=null&&Math.hypot(u.x,u.z)>=FishRheotaxisGoal.MIN_CURRENT;
                if(river) yaw=FishRheotaxisGoal.upstreamYaw(u.x,u.z);
            }
            return river;
        }
        @Override public boolean canContinueToUse() {return canUse();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void tick() {
            setYRot(Mth.rotLerp(.12F,getYRot(),yaw));
            yBodyRot=getYRot();
        }
    }
}
