package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.OpenMoundGoal;
import org.realisticworldgen.fabric.mob.WithdrawGoal;

/** R318. THE MOUND-BREAKER: the long-snouted digger that walks the termite mound savanna of R274 at night, tears a
 *  hole in the flank of a mound, licks the termites out of it and moves on.
 *
 *  R366 supplies the shared goals. The pangolin's rest also has a short approach to its own shelter:
 *  <ul>
 *  <li>IT OPENS MOUNDS ({@link OpenMoundGoal}). The hole it makes stays open and the colony rebuilds it over the
 *      following days through {@link TermiteScarBlock}, so a field carries fresh damage, old scars and repairs at
 *      once. This is the animal's whole reason to exist and it is the one thing it does that changes the world.</li>
 *  <li>IT ROLLS INTO A BALL ({@link WithdrawGoal}). Armour it is already wearing, pulled round itself, and it stops.
 *      A player who stands still gets it to unroll; one who keeps prodding it does not. While it is rolled it takes
 *      almost nothing from a blow, because that is what the armour is FOR and an animal whose defence did not work
 *      would be a decoration.</li>
 *  <li>IT DIGS A BURROW THAT STAYS ({@link DigBurrowGoal}), backs into it when something comes, and sleeps in it by
 *      day. What it leaves behind is a hole in a bank that {@link org.realisticworldgen.fabric.mob.DenGoal} already
 *      counts as a den -- so R318's "its abandoned burrows are shelter for other animals" needs no new machinery: a
 *      badger, a fox or a bear looking for somewhere to lie up simply finds one.</li>
 *  <li>IT IS NOCTURNAL. {@link #awake} is the gate on all of it, and by day it is in its burrow.</li>
 *  </ul>
 *
 *  R302: the USE is what it leaves. A mound a pangolin has opened is a mound a player can reach the comb of without
 *  cutting through cured wall, and the comb gives termites; so following one at night, or reading a field for a fresh
 *  hole in the morning, is worth doing. The INTERACTION is the breach itself, which is a thing to watch and a thing
 *  to interrupt: startle it off a half-open mound and it curls up and the hole stays half-made.
 *
 *  It fights NOTHING. Its answer to everything is the ball or the burrow, which is the animal. */
public final class Pangolin extends PathfinderMob implements Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Withdraws,
        MobBehaviour.Keeps,MobBehaviour.Busy {
    private static final EntityDataAccessor<Byte> MOOD=SynchedEntityData.defineId(Pangolin.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(Pangolin.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(Pangolin.class,EntityDataSerializers.FLOAT);
    static final int ALARMED=1,CURLED=2;

    /** How close a body has to come before it curls, and how long it stays curled once nothing is near. A long hold:
     *  waiting it out is the tactic, and a player who learns that has learned something. */
    public static final double SHY=4.5;
    public static final int HOLD=180;
    /** How much of a blow gets through the scales while it is rolled up. Not nought -- a rolled pangolin can still be
     *  killed, and an invulnerable animal is a puzzle rather than a creature -- but little enough that the armour is
     *  plainly working. */
    public static final float SCALED=.15F;
    /** How long after feeding it is not hungry, in ticks: about an in-game night, so one animal works two or three
     *  mounds a night and not twenty. */
    public static final int FED_FOR=2400;
    /** The hours it is abroad: dusk to dawn on the level's own day time. */
    public static final long DUSK=12800,DAWN=23200;

    private int fed;
    private BlockPos burrow;
    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use; nothing the
     *  client draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.PANGOLIN,random);return mind;}
    private WithdrawGoal curl;
    /** Client only: the moods, eased, so nothing the model draws ever snaps on. */
    public float alarm,alarmO,curled,curledO,work,workO,sleep,sleepO;
    /** Ticks until the next rasp of claws on mound wall, while a breach is being made. */
    private int digIn;
    /** How often the digging is heard: a little longer than the sound itself, so two never overlap. */
    private static final int DIG_EVERY=36;

    public Pangolin(EntityType<? extends Pangolin> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,-1);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,14.0).add(Attributes.MOVEMENT_SPEED,.21)
                .add(Attributes.ARMOR,6.0).add(Attributes.STEP_HEIGHT,1.0);
    }

    /** What the mound-opening goal takes for wall, nursery and healing scar. The nest (TM-5) is none of them, so no goal tears or eats it. */
    public static final java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState>
            MOUND_WALL=state->state.is(WorldgenContent.TERMITE_MOUND),
            MOUND_COMB=state->state.is(WorldgenContent.TERMITE_COMB),
            MOUND_SCAR=state->state.is(WorldgenContent.TERMITE_SCAR);

    @Override protected void registerGoals() {
        curl=new WithdrawGoal(this,SHY,HOLD);
        goalSelector.addGoal(0,new FloatGoal(this));
        // Curling comes first. It is not a last resort for this animal, it is the whole of its answer.
        goalSelector.addGoal(1,curl);
        // R433: and before the curl, the pause: nose up, stock still, testing the air -- a pangolin that has smelt a
        // player downwind stops working the mound and waits, and curls only if the thing comes on.
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,1.1,null);
        goalSelector.addGoal(2,new OpenMoundGoal(this,this,1.0,this::hungry,MOUND_WALL,MOUND_COMB,MOUND_SCAR,
                state->state.getValue(TermiteScarBlock.REPAIR),
                ()->WorldgenContent.TERMITE_SCAR.defaultBlockState(),OpenMoundGoal.Style.PANGOLIN,
                this::licked,org.realisticworldgen.fabric.fauna.TermiteNests::tornBy));
        goalSelector.addGoal(3,new DigBurrowGoal(this,this,this,1.0,()->burrow==null,DigBurrowGoal::earth));
        wiring.drink(4,.9);
        goalSelector.addGoal(4,new PangolinRestGoal(this));
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.85,.7F));
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,7));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(MOOD,(byte)0);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
    }

    // ---------------------------------------------------------------- what the goals set and the model reads

    private boolean mood(int flag) {return (entityData.get(MOOD)&flag)!=0;}
    private void mood(int flag,boolean set) {
        byte held=entityData.get(MOOD);
        byte want=(byte)(set?held|flag:held&~flag);
        if(want!=held) entityData.set(MOOD,want);
    }
    /** R318, R398. THE HISS, said as the alarm arrives. A pangolin has no voice, so this is the only warning it
     *  owns and it is a breath; it is said once, on the transition, because an animal that hissed continuously
     *  would be a kettle. */
    @Override public void setAlarm(boolean alarmed) {
        boolean was=mood(ALARMED);
        mood(ALARMED,alarmed);
        if(alarmed&&!was&&!level().isClientSide())
            playSound(AtmosphereContent.voice("pangolin","hiss"),.7F,.95F+random.nextFloat()*.16F);
    }
    @Override public boolean alarmed() {return mood(ALARMED);}
    /** R318, R398. THE BALL: three hundred scales sliding over each other and seating. Said as it closes and not as
     *  it opens, because unrolling is the slow half and makes almost nothing. */
    @Override public void setWithdrawn(boolean withdrawn) {
        boolean was=mood(CURLED);
        mood(CURLED,withdrawn);
        if(withdrawn&&!was&&!level().isClientSide())
            playSound(AtmosphereContent.voice("pangolin","curl"),.8F,.94F+random.nextFloat()*.14F);
    }
    @Override public boolean withdrawn() {return mood(CURLED);}
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(entityData.get(DOING)!=(byte)doing.ordinal()) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),0,MobBehaviour.Doing.values().length-1)];
    }
    @Override public void setDoingPhase(float phase) {
        if(Math.abs(entityData.get(PHASE)-phase)>.01F) entityData.set(PHASE,phase);
    }
    public float phase() {return entityData.get(PHASE);}
    @Override public BlockPos kept() {return burrow;}
    @Override public void keep(BlockPos pos) {burrow=pos;if(pos!=null) mind().shelterAt(pos);}

    /** NOCTURNAL, and written once. Everything it does is behind this, which is R318's "walks the savanna at night".
     *  Dusk to dawn on the level's own clock, which wraps through midnight, so the test is an OR and not a range. */
    public boolean night() {
        long time=level().getDefaultClockTime()%24000;
        return time>=DUSK||time<DAWN-24000+1000;
    }
    /** Hungry enough to open a mound: at night, and not having fed lately. */
    private boolean hungry() {return fed<=0&&night()&&mind().fear()<.4F;}
    /** Called when it gets through to a nursery: it eats, and now and then it leaves some of what it pulled out on
     *  the ground, which is what a player following one picks up. */
    private void licked(BlockPos at,boolean drops) {
        fed=FED_FOR;
        mind().ate(at);
        // TM-M2: and it takes up to one live worker within 3 blocks (gone, a worker fewer); no chase, no goal, no animation.
        if(level() instanceof net.minecraft.server.level.ServerLevel server) org.realisticworldgen.fabric.fauna.TermiteNests.takeOne(server,position());
        heal(1.5F);
        if(drops&&level() instanceof net.minecraft.server.level.ServerLevel server&&random.nextInt(3)==0)
            Block.popResource(server,at.above(),new ItemStack(WorldgenContent.TERMITES,1+random.nextInt(2)));
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            alarmO=alarm;curledO=curled;workO=work;sleepO=sleep;
            alarm=approach(alarm,mood(ALARMED)?1:0,.09F);
            curled=approach(curled,mood(CURLED)?1:0,.11F);
            boolean working=doing()==MobBehaviour.Doing.DIG||doing()==MobBehaviour.Doing.RAID;
            work=approach(work,working?1:0,.10F);
            boolean asleep=doing()==MobBehaviour.Doing.SLEEP&&!alarmed()&&!withdrawn();
            sleep=approach(sleep,asleep?1:0,asleep?.05F:.14F);
            return;
        }
        if(fed>0) fed--;
        // R318, R398. THE CLAWS INTO THE MOUND, while the breach is actually being made. It is a repeating sound
        // rather than a one-shot because the work takes seconds and a single rasp at the start of it would say the
        // hole was already open; the interval is long enough that it never runs into itself.
        if(doing()==MobBehaviour.Doing.DIG&&--digIn<=0) {
            digIn=DIG_EVERY+random.nextInt(DIG_EVERY/2);
            playSound(AtmosphereContent.voice("pangolin","dig"),.6F,.94F+random.nextFloat()*.16F);
        }
        // Rolled up, it does not travel. The goal stops the navigation; this stops the shove of anything walking
        // into it from rolling it across the savanna like a stone.
        if(withdrawn()) setDeltaMovement(getDeltaMovement().multiply(.3,1,.3));
    }
    private static float approach(float value,float target,float rate) {
        return value+Math.clamp(target-value,-rate,rate);
    }

    /** The armour, doing its job. A rolled pangolin takes a fraction of a blow; an unrolled one is an ordinary
     *  soft-bellied animal, which is the trade a player can see and time. */
    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel level,DamageSource source,float amount) {
        return super.hurtServer(level,source,withdrawn()&&!source.isCreativePlayer()?amount*SCALED:amount);
    }
    @Override public boolean isPushable() {return !withdrawn()&&super.isPushable();}
    @Override public int getMaxHeadYRot() {return 50;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("pangolin","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("pangolin","death");}
    /** R318, R398. NOT NULL any more, and nocturnal: the snuffle is what this animal does all night with its snout
     *  in the dirt, and by day it is asleep in a burrow and says nothing at all. It is the only animal here whose
     *  voice at rest is gated on the hour, and it is gated because the requirement's first sentence is. */
    @Override protected SoundEvent getAmbientSound() {
        return withdrawn()||!night()?null:AtmosphereContent.voice("pangolin","snuffle");
    }
    @Override public int getAmbientSoundInterval() {return 200;}
    @Override protected float getSoundVolume() {return .5F;}
    /** R398. ALL rather than EVENTS, now that it has a knuckle-walker's own step. */
    @Override protected net.minecraft.world.entity.Entity.MovementEmission getMovementEmission() {
        return net.minecraft.world.entity.Entity.MovementEmission.ALL;
    }
    @Override protected void playStepSound(BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {
        playSound(AtmosphereContent.voice("pangolin","step"),.16F,.95F+random.nextFloat()*.2F);
    }

    // ---------------------------------------------------------------- where it lives

    /** R202. Spawned on the mound savanna the model's own rule claims -- hot dry grassland with clay under it that
     *  actually carries mounds -- and never anywhere the engine's biome zoom leans a savanna key onto ground R274
     *  never built one on. {@link MobSpawns#inMoundSavanna} is the same test a census reads offline, so what is
     *  measured is what appears. */
    public static boolean checkSpawnRules(EntityType<Pangolin> type,LevelAccessor level,EntitySpawnReason reason,
            BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return MobSpawns.inMoundSavanna(level,pos);
    }

    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        mind().save(output);
        if(burrow!=null) {output.putInt("BurrowX",burrow.getX());output.putInt("BurrowY",burrow.getY());output.putInt("BurrowZ",burrow.getZ());}
    }
    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",0);
        mind().load(input);
        if(input.getIntOr("BurrowY",Integer.MIN_VALUE)!=Integer.MIN_VALUE)
            burrow=new BlockPos(input.getIntOr("BurrowX",0),input.getIntOr("BurrowY",0),input.getIntOr("BurrowZ",0));
    }
    /** A pangolin is solitary: it does not face the same way as the last one to appear. */
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
}
