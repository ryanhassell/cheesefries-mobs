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
import net.minecraft.world.entity.animal.fish.AbstractSchoolingFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Shoal;
import org.realisticworldgen.fabric.mob.ShoalMember;

/** SMALL FAUNA 2.10 (SF-10). The herring: the silver-blue fish of cold and temperate seas in vast shoals that ball up tight when
 *  gannets, whales and orcas attack. THE bait-ball fish (cod do not ball); a warm sea keeps cod.
 *
 *  <ul>
 *  <li><b>Free shoals.</b> The stock puts down groups of eight to twelve ({@link #SCHOOL_MAX} twelve, vanilla's schooling: the
 *      follow-the-leader goal and the school cap) in cold sea water, four to twenty deep.</li>
 *  <li><b>Bait balls.</b> {@code Baitballs} makes a ball of herring where the sea is temperate or colder
 *      ({@code Shoal.start(..., species)}). A herring is a {@link ShoalMember} DIRECTLY (a field and the same four guarded methods
 *      {@code ShoalCodMixin} adds to the cod; no mixin): while it belongs to a {@link Shoal} it runs NO AI of its own, so a ball
 *      of seventy-two costs one shoal's tick. Nothing here ticks per fish beyond one rate-limited flash check.</li>
 *  <li><b>Bounded.</b> A stocked herring is not persistent and is never written to a chunk unless a bucket or a name tag asked it
 *      to stay; a ball's herring are never saved either (a ball is an event that lives in memory).</li>
 *  </ul>
 *  Render contract (2.3 and 2.10): {@link #individual}, {@link #inWater}, {@link #swim}, {@link #flee} (1 in a ball or in a fright),
 *  {@link #variant} (always 0), {@link #flash} (0..1: the body-roll flash of a turn). */
public final class Herring extends AbstractSchoolingFish implements ShoalMember,Mind.Holder,SmallFauna {
    /** The biggest free school (2.10: "vanilla schooling, max 12"). */
    public static final int SCHOOL_MAX=12;
    /** Hitbox (2.1: .4 by .25, .75 of a cod). */
    public static final float WIDTH=.4F,HEIGHT=.25F;
    /** A turn of at least this many degrees in a tick flashes the flank; the flash then fades by {@link #FLASH_FADE} a tick
     *  (about a third of a second). */
    public static final float FLASH_TURN=7F,FLASH_FADE=.09F;
    /** Ticks between looks at the fright in a free school (a ball needs no look: it IS the fright). */
    public static final int LOOK_EVERY=5;

    private static final EntityDataAccessor<Byte> FLEE=SynchedEntityData.defineId(Herring.class,EntityDataSerializers.BYTE);

    private Shoal shoal;
    private boolean stocked;
    private float lastYaw=Float.NaN;
    /** The flash, worked out on each side from the entity's own turn (NOT synced: a ball of seventy-two would send seventy-two
     *  entity-data packets a tick to every watcher while it swirls). */
    private float flashValue;
    private Mind mind;

    public Herring(EntityType<? extends Herring> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3.0);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.HERRING,random);return mind;}

    @Override protected void registerGoals() {
        super.registerGoals();
        Minds.wire(this,mind(),goalSelector);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(FLEE,(byte)0);
    }

    // ---------------------------------------------------------------- the school (vanilla's, with the cap at twelve)

    @Override public int getMaxSchoolSize() {return SCHOOL_MAX;}
    // Removal can bypass the vanilla follow goal's stop, leaving a live leader permanently full.
    @Override public void onRemoval(RemovalReason reason) {
        if(isFollower()) stopFollowing();
        super.onRemoval(reason);
    }
    @Override public int getMaxSpawnClusterSize() {return SCHOOL_MAX;}
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        return super.checkSpawnRules(level,reason)&&(!(level instanceof ServerLevel server)
                ||!SchoolingWater.vanilla(server,reason)||SchoolingWater.herring(server,blockPosition()));
    }

    /** A stocked herring joins a group-mate at its own spawn (the stock puts a group down one after another with no shared spawn
     *  data): it looks, once, for a stocked, free, unshoaled herring within four blocks that is not a follower and whose school
     *  is not full. Vanilla's {@code canBeFollowed} is NOT the filter: it is true only for a leader that already has followers
     *  (javap 26.3: {@code hasFollowers() && schoolSize < max}), so a lone first herring would never pass. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        if(data==null&&stocked&&!isFollower()) {
            var leader=pickLeader(this,level.getEntitiesOfClass(Herring.class,getBoundingBox().inflate(4),h->true));
            if(leader!=null) startFollowing(leader);
        }
        return out;
    }

    /** The first of {@code near} that {@code self} may follow: another stocked herring, not in a bait ball, not itself a follower,
     *  and either with no followers yet (a school of one) or with room left ({@code canBeFollowed}). Pure over its arguments. */
    public static Herring pickLeader(Herring self,Iterable<Herring> near) {
        for(var h:near) {
            if(h!=self&&h.isAlive()&&h.level()==self.level()&&h.stocked&&h.shoal==null
                    &&!h.isFollower()&&(!h.hasFollowers()||h.canBeFollowed())) return h;
        }
        return null;
    }

    // ---------------------------------------------------------------- a member of a bait ball (the cod mixin's four methods)

    @Override public Shoal realisticWorldgen$shoal() {return shoal;}
    @Override public void realisticWorldgen$setShoal(Shoal shoal) {this.shoal=shoal;}
    /** In a shoal a herring does not think: the whole of vanilla's {@code aiStep} is replaced on the server by the shoal's one
     *  step along the velocity it chose for this fish. The client is untouched: it interpolates as it always did. */
    @Override public void aiStep() {
        var own=shoal;
        if(own==null||level().isClientSide()) {super.aiStep();return;}
        own.step(this);
    }
    /** A ball is sixty fish in a few blocks: no cramming, no pushing. */
    @Override public boolean isPushable() {return shoal==null&&super.isPushable();}
    /** The shoal ends as ONE thing; vanilla's chance of despawning one fish would take a ball apart in front of a watcher. */
    @Override public boolean removeWhenFarAway(double distanceSquared) {return shoal==null&&super.removeWhenFarAway(distanceSquared);}

    // ---------------------------------------------------------------- stocked, saved, bucketed

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body keeps WATER_AMBIENT's 64 (ABUNDANCE 2.5). */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    /** A ball's herring are never saved (an orphan with no shoal after a restart); a stocked one only when a bucket or a name tag
     *  asked it to stay. */
    @Override public boolean shouldBeSaved() {
        return shoal==null&&SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(HerringContent.BUCKET_OF_HERRING);}

    /** The stock and a bait ball place it; a spawn egg and a bucket may put it in any water. */
    public static boolean checkSpawnRules(EntityType<Herring> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER)&&level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- the flash and the fright (server, rate-limited)

    @Override public void tick() {
        super.tick();
        flashTick();
    }
    /** The half of a tick that is not vanilla's. On BOTH sides: the turn that makes the flank flash (one subtraction, read from
     *  the entity's own yaw, which the client interpolates; nothing is synced for it). On the server only, every
     *  {@link #LOOK_EVERY} ticks the fright. No entity query here. Public so a test with no ServerLevel can drive it. */
    public void flashTick() {
        float yaw=getYRot();
        float turn=Float.isNaN(lastYaw)?0F:Math.abs(Mth.wrapDegrees(yaw-lastYaw));
        lastYaw=yaw;
        flashValue=flashOf(flashValue,turn);
        if(level().isClientSide()) return;
        if((tickCount+getId())%LOOK_EVERY==0) setFlee(fright(shoal!=null&&shoal.state()==Shoal.State.BALL,shoal!=null,
                shoal==null?mind().fear():0F));
    }

    // ---------------------------------------------------------------- sounds (2.0.7: silent but for the vanilla flop; SF-22 hooks)

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.HERRING_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return hurtVoice();}
    @Override protected SoundEvent getDeathSound() {return deathVoice();}
    /** HOOKS: a vanilla event until SF-22 points them at a voice. */
    protected SoundEvent hurtVoice() {return WildlifeSounds.HERRING_HURT;}
    protected SoundEvent deathVoice() {return WildlifeSounds.HERRING_DEATH;}

    // ---------------------------------------------------------------- the render contract (2.3, 2.10)

    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: the swim cycle's speed. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.12F,0F,1F);}
    /** 0..1: 1 in a ball or a fright. */
    public float flee() {return entityData.get(FLEE)/100F;}
    public int variant() {return 0;}
    /** 0..1: the body-roll flash of a turn. */
    public float flash() {return flashValue;}
    /** Whether it is in a bait ball or any shoal at all (the client does not see the field, so this reads the server only). */
    public boolean inShoal() {return shoal!=null;}
    private void setFlee(float value) {
        byte b=(byte)Math.round(Math.clamp(value,0F,1F)*100);
        if(entityData.get(FLEE)!=b) entityData.set(FLEE,b);
    }

    // ---------------------------------------------------------------- pure rules (the tests)

    /** The flash after one tick: 1 on a turn of at least {@link #FLASH_TURN} degrees, else the previous one faded. */
    public static float flashOf(float previous,float turnDegrees) {
        if(turnDegrees>=FLASH_TURN) return 1F;
        return Math.max(0F,previous-FLASH_FADE);
    }
    /** How frightened the render should show it: 1 in a ball, otherwise the free fish's own fear (0 in any other shoal). */
    public static float fright(boolean balled,boolean inShoal,float fear) {
        if(balled) return 1F;
        return inShoal?0F:Math.clamp(fear,0F,1F);
    }
}
