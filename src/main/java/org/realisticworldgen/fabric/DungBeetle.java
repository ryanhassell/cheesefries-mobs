package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.RollBallGoal;

/** R321, R302, FR-B1. THE DUNG BEETLE: a small animal that is always rolling its ball.
 *
 *  <h2>What it does (FR-B1, user 2026-10-27)</h2>
 *  "Get rid of the poop block, just have it always roll." There is no dung block any more and no pat to cut a ball from,
 *  so the beetle ALWAYS has its ball. It rolls it a few blocks along a straight bearing (walking backward, the hind
 *  pair on the ball), rests beside it, and takes a new bearing: that is {@link RollBallGoal}, and it writes no block.
 *  The ground it works is no longer changed; {@link RichEarthBlock} is made by beavers, spent salmon and
 *  termite mounds.
 *
 *  <h2>Its size (FR-B1, user: "make it smaller too")</h2>
 *  The body is about {@link #BODY_BLOCKS} blocks long, the ball {@link #BALL_BLOCKS} across (still bigger than the
 *  beetle), and the hitbox at most {@link #MAX_WIDTH} wide. It was 0.78 blocks.
 *
 *  It is harmless and fights nothing. */
public final class DungBeetle extends PathfinderMob implements Mind.Holder {
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(DungBeetle.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> SIZE=SynchedEntityData.defineId(DungBeetle.class,EntityDataSerializers.FLOAT);

    public static final float SMALLEST=.88F,BIGGEST=1.06F;
    /** FR-B1. The ordinary beetle's body length and its ball's width, in blocks, and the widest the hitbox may be. The
     *  model is scaled to the first two ({@code DungBeetleModel}) and {@link SavannaLife#DUNG_BEETLE} is sized to the
     *  third; a test holds all three. */
    public static final float BODY_BLOCKS=.30F,BALL_BLOCKS=.375F,MAX_WIDTH=.45F;

    /** Client only: the eased roll pose, 0 (resting beside the ball) to 1 (rolling it). */
    public float roll,rollO;
    /** Client only: how far the ball has turned, which is the thing that says it is ROLLING and not being carried. */
    public float spin,spinO;

    /** R433. What it knows and fears ({@link Mind}): very little, and a beetle freezes rather than runs. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.DUNG_BEETLE,random);return mind;}
    public DungBeetle(EntityType<? extends DungBeetle> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,-1);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4.0).add(Attributes.MOVEMENT_SPEED,.22);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        // R433: a beetle that feels a footfall stops dead and waits, and scuttles only from one on top of it.
        Minds.wire(this,mind(),goalSelector).wary(1,1.2,null);
        goalSelector.addGoal(2,new RollBallGoal(this,p->entityData.set(PHASE,(byte)p.ordinal())));
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.7,.8F));
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,4));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PHASE,(byte)RollBallGoal.Phase.IDLE.ordinal());
        data.define(SIZE,1F);
    }

    // ---------------------------------------------------------------- what the goal sets and the model reads

    /** FR-B1: always. The beetle never loses, cuts or buries its ball. */
    public boolean hasBall() {return true;}
    public RollBallGoal.Phase phase() {
        return RollBallGoal.Phase.values()[Math.clamp(entityData.get(PHASE),0,RollBallGoal.Phase.values().length-1)];
    }
    /** How big this beetle is, 1 being the ordinary one. */
    public float size() {return entityData.get(SIZE);}

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            rollO=roll;spinO=spin;
            boolean rolling=phase()==RollBallGoal.Phase.ROLL;
            roll=approach(roll,rolling?1:0,.12F);
            // The ball turns by the distance the animal has actually travelled, not by the clock: a ball that spun
            // while the beetle was stopped would read as a wheel spinning on ice.
            spin=spinAfter(spin,Math.hypot(getX()-xo,getZ()-zo),rolling);
        }
    }
    /** The ball's turn after the animal has travelled {@code distance} blocks: by the distance and only while rolling, so a
     *  ball never spins while the beetle stands still. */
    public static float spinAfter(float spin,double distance,boolean rolling) {
        return rolling?spin+(float)(distance/BALL_RADIUS):spin;
    }
    /** The ball's radius in blocks, which is what its turn per block travelled is computed from. */
    public static final float BALL_RADIUS=BALL_BLOCKS/2;

    private static float approach(float value,float target,float rate) {
        return value+Mth.clamp(target-value,-rate,rate);
    }

    @Override public int getMaxHeadYRot() {return 35;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("dung_beetle","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("dung_beetle","death");}
    /** R321, R398. STRIDULATION, which is the only sound this animal has and is not a voice at all: an insect has no
     *  lungs to drive one with. R321 names no behaviour for it to speak at, so an ambient rasp, a rasp when it is
     *  struck and a rasp as it dies is the whole of what it gets -- and that is the honest answer for a beetle. */
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("dung_beetle","stridulate");}
    @Override public int getAmbientSoundInterval() {return 240;}
    @Override protected float getSoundVolume() {return .28F;}
    @Override public float getVoicePitch() {return super.getVoicePitch()*1.9F;}
    @Override protected net.minecraft.world.entity.Entity.MovementEmission getMovementEmission() {
        return net.minecraft.world.entity.Entity.MovementEmission.EVENTS;
    }
    /** A beetle falls no further than it can walk off, and takes nothing for it: it is armoured and it is light. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return false;}

    // ---------------------------------------------------------------- where it lives

    /** R202. Spawned on the grazed grassland and savanna the model's own rule claims: warm open country, not desert,
     *  not closed canopy, and not a wet hollow. R321 puts the beetle "anywhere grazing animals" are, so the
     *  rule is the country the grazers are in and not the mound field, which is why it is wider than the pangolin's
     *  and why the two overlap rather than coincide. */
    public static boolean checkSpawnRules(EntityType<DungBeetle> type,LevelAccessor level,EntitySpawnReason reason,
            BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return MobSpawns.onGrazedGrassland(level,pos);
    }

    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putFloat("Size",size());
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(SIZE,input.getFloatOr("Size",1F));
        mind().load(input);
    }
    /** Each beetle its own size and its own heading, so a group of them is a group of individuals. */
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        entityData.set(SIZE,SMALLEST+random.nextFloat()*(BIGGEST-SMALLEST));
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
}
