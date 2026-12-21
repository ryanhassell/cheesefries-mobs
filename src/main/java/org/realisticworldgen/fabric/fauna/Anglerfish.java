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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

/** MORE FAUNA MF-B15 (design/more-fauna/anglerfish.md). The deep-sea anglerfish: a small black fish of the dark open ocean whose
 *  glowing bulb is the only light down there. It hangs still at a post with the bulb swaying; a prey that drifts near the bulb makes
 *  it jig (the tell), then it gulps; it is sated for a quarter to half a day. A player within four blocks puts the light out and it
 *  backs away. Its goals are in {@link AnglerfishGoals}, its numbers in {@link AnglerfishRules}, its registration in
 *  {@link AnglerfishContent}.
 *
 *  <p>A vanilla fish subclass ({@link AbstractFish}): bucketable, flops out of water, panics when hurt. Vanilla's avoid-player goal
 *  is NOT added: this fish does not flee, it goes dark. A fish let out of a bucket has no band and no startle: it hangs in the
 *  tank and glows. Stocked, not persistent, never written to a chunk unless a bucket or a name tag asked it to stay.
 *
 *  <p>Render contract ({@link Pose}, synced; {@link #gulpTick}; {@link #individual}; {@link #inWater}; {@link #swim}). The glow
 *  layer follows the pose (anglerfish.md 9). */
public final class Anglerfish extends AbstractFish implements SmallFauna {
    /** Hitbox (design 3): .4 by .3, cod-length, the head's depth. */
    public static final float WIDTH=.4F,HEIGHT=.3F;
    public static final double MAX_HEALTH=4;
    /** Ticks the pose SWALLOW shows after a gulp, and the ticks the jaw is held open. */
    public static final int SWALLOW_TICKS=12;

    /** The render states (anglerfish.md 9): what the model animates and which glow sheet it draws. */
    public enum Pose {
        HOVER,DRIFT,TEMPT,GULP,SWALLOW,SATED,DARK,FLOP;
        /** The glow sheet of this pose: LIT, BRIGHT, DIM or NONE (anglerfish.md 9). */
        public Glow glow() {
            return switch(this) {
                case HOVER,DRIFT -> Glow.LIT;
                case TEMPT,GULP -> Glow.BRIGHT;
                case SWALLOW,SATED,FLOP -> Glow.DIM;
                case DARK -> Glow.NONE;
            };
        }
    }
    public enum Glow {NONE,DIM,LIT,BRIGHT}
    /** The one voice (MF-V3): the gulp, {@code mob.anglerfish.gulp}. */
    public enum Voice {GULP("gulp");
        /** The part of the event name: {@code mob.anglerfish.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="anglerfish";

    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(Anglerfish.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> GULP=SynchedEntityData.defineId(Anglerfish.class,EntityDataSerializers.INT);

    private boolean stocked;
    // Mob registers goals inside super(), before this class's field initializers run.
    // Both goals and the pose reader must keep the same lure for this fish's lifetime.
    private AnglerfishGoals.Lure lure;
    private final AnglerfishSearch search=new AnglerfishSearch();
    private int searchStart=-1,searchStop=-1;
    /** The water column's top and the bed's top (world y) from the last read. NaN before the first read. */
    private double surfaceTop=Double.NaN,bedTop=Double.NaN;
    private int bandIn;
    /** True while the drift goal is moving to a new post (the DRIFT pose). */
    boolean drifting;

    public Anglerfish(EntityType<? extends Anglerfish> type,Level level) {
        super(type,level);
        bandIn=random.nextInt(AnglerfishRules.BAND_EVERY);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,MAX_HEALTH);
    }

    @Override protected void registerGoals() {
        // NOT super: vanilla's fish flee a player (AvoidEntityGoal) and swim at random. This fish goes dark and holds still.
        goalSelector.addGoal(0,new PanicGoal(this,1.25));
        goalSelector.addGoal(1,new AnglerfishGoals.AmbushSnap(this,lure()));
        goalSelector.addGoal(2,new AnglerfishGoals.BandGoal(this));
        goalSelector.addGoal(3,new AnglerfishGoals.LureGoal(this,lure()));
        goalSelector.addGoal(4,new AnglerfishGoals.DriftGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,(byte)Pose.HOVER.ordinal());
        data.define(GULP,-1);
    }

    @Override public boolean canBreatheUnderwater() {return true;}

    // ---------------------------------------------------------------- stocked, saved, bucketed

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** The stock removes one far from every player; MISC alone would keep it to 128 blocks. */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public ItemStack getBucketItemStack() {return new ItemStack(AnglerfishContent.BUCKET_OF_ANGLERFISH);}

    /** A deep ocean biome can still select a surface cell or the bed. Keep natural spawns in the dark band. */
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        return super.checkSpawnRules(level,reason)&&(!(level instanceof ServerLevel server)
                ||!SchoolingWater.vanilla(server,reason)
                ||SchoolingWater.band(server,blockPosition(),AnglerfishRules.DARK_BELOW,AnglerfishRules.OFF_BED));
    }

    /** A spawn egg and a bucket may put it in any water. */
    public static boolean checkSpawnRules(EntityType<Anglerfish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET) return true;
        return level.getFluidState(pos).is(FluidTags.WATER)&&level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    // ---------------------------------------------------------------- sounds (anglerfish.md 8: the cod's flop, hurt and death; the gulp is its own event)

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.ANGLERFISH_FLOP;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.ANGLERFISH_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.ANGLERFISH_DEATH;}
    /** MF-V3: plays the voice's event where the fish is (the server calls it as the gulp lands). */
    public void voice(Voice voice) {FaunaVoice.say(this,ANIMAL,voice.part,1F);}

    // ---------------------------------------------------------------- the lure

    public AnglerfishGoals.Lure lure() {
        if(lure==null) lure=new AnglerfishGoals.Lure();
        return lure;
    }

    /** The bulb in the world: a little ahead of the snout and above the mouth, where the rod leans it (3 units of rod, 40 degrees). */
    public Vec3 bulb() {
        float yaw=getYRot()*Mth.DEG_TO_RAD;
        Vec3 forward=new Vec3(-Mth.sin(yaw),0,Mth.cos(yaw));
        return position().add(0,HEIGHT*.85,0).add(forward.scale(.32));
    }

    // ---------------------------------------------------------------- the column

    boolean haveColumn() {return !Double.isNaN(surfaceTop)&&!Double.isNaN(bedTop);}
    public double surfaceTop() {return surfaceTop;}
    public double bedTop() {return bedTop;}
    /** Sets the column by hand (a test's seam). */
    public void setColumn(double surfaceTop,double bedTop) {this.surfaceTop=surfaceTop;this.bedTop=bedTop;}
    /** Reads the water column here: the top of the water and the top of the bed. Bounded: 96 up, 96 down. */
    void readColumn() {
        double top=org.realisticworldgen.fabric.mob.SwimControl.surfaceAbove(this,96);
        if(Double.isNaN(top)) {surfaceTop=bedTop=Double.NaN;return;}
        var cursor=new BlockPos.MutableBlockPos(blockPosition().getX(),blockPosition().getY(),blockPosition().getZ());
        int y=blockPosition().getY(),floor=y;
        for(int i=0;i<96;i++) {
            cursor.setY(y-i);
            if(!level().getFluidState(cursor).is(FluidTags.WATER)) {floor=y-i+1;break;}
            floor=y-i;
        }
        surfaceTop=top;bedTop=floor;
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        serverTick();
    }
    /** The server half of {@link #aiStep}: the band read, the panic's dark lure, and the synced pose. Public so a test can drive it. */
    public void serverTick() {
        var lure=lure();
        if(--bandIn<=0) {bandIn=AnglerfishRules.BAND_EVERY;if(!fromBucket()) readColumn();}
        long now=level().getGameTime();
        // Hurt: the lure goes dark while it panics (vanilla's PanicGoal runs the escape).
        if(hurtTime>0&&!lure.dark(now)) lure.startle(now,AnglerfishRules.darkFor(random),null);
        var pose=poseNow(now);
        setPose(pose);
        // An idle lure can advertise without inventing a victim or
        // starting the much quicker tell used by a real strike.
        boolean free=pose==Pose.HOVER&&isAlive()&&!fromBucket()&&!isNoAi()
                &&!isPassenger()&&!isVehicle()&&getTarget()==null&&hurtTime==0
                &&!horizontalCollision&&!verticalCollision&&getScale()==1;
        byte event=search.step(level(),now,getId(),position(),surfaceTop,bedTop,lure,free);
        if(event!=0)level().broadcastEntityEvent(this,event);
        if(lure.gulpedAt>=0&&entityData.get(GULP)!=(int)(lure.gulpedAt&0x7fffffffL)) {
            entityData.set(GULP,(int)(lure.gulpedAt&0x7fffffffL));
            voice(Voice.GULP);   // MF-V3: once per gulp (the synced tick is new)
        }
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==AnglerfishSearch.START) {
            searchStart=tickCount;
            searchStop=-1;
        } else if(event==AnglerfishSearch.STOP)searchStop=tickCount;
        else super.handleEntityEvent(event);
    }

    public float searchAge(float partial) {
        return searchStart<0?-1:tickCount-searchStart+partial;
    }

    public float searchWeight(float partial) {
        return searchStop<0?1:Math.clamp(1-(tickCount-searchStop+partial)/4F,0,1);
    }

    /** The pose now, pure on the lure and the clock. */
    public Pose poseNow(long now) {
        var lure=lure();
        if(!isInWater()) return Pose.FLOP;
        if(lure.dark(now)) return Pose.DARK;
        if(lure.lunging) return Pose.GULP;
        if(lure.gulpedAt>=0&&now-lure.gulpedAt<SWALLOW_TICKS) return Pose.SWALLOW;
        if(lure.tell.winding()) return Pose.TEMPT;
        if(lure.sated(now)) return Pose.SATED;
        return drifting?Pose.DRIFT:Pose.HOVER;
    }
    private void setPose(Pose pose) {
        byte b=(byte)pose.ordinal();
        if(entityData.get(POSE)!=b) entityData.set(POSE,b);
    }

    // ---------------------------------------------------------------- the render contract

    public Pose pose() {
        int i=entityData.get(POSE);
        return Pose.values()[Math.clamp(i,0,Pose.values().length-1)];
    }
    /** The game tick of the last gulp, -1 when none (the model times the jaw from it). */
    public int gulpTick() {return entityData.get(GULP);}
    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: the swim cycle's speed. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.06F,0F,1F);}
}
