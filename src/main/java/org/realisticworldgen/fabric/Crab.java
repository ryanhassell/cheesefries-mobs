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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.mob.BurrowGoal;
import org.realisticworldgen.fabric.mob.FleeToWaterGoal;
import org.realisticworldgen.fabric.mob.HoldGroundGoal;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** R289. The shore crab of the rocky and sandy shores, the tide pools, the mangroves and the strand line.
 *
 *  Everything it does is one of the four things R289 names, and all four are the shared goals of R366 rather than a
 *  private copy of them: it SCUTTLES FOR WATER when a body comes near ({@link FleeToWaterGoal}), it RAISES ITS CLAWS AND
 *  HOLDS ITS GROUND when running has not helped ({@link HoldGroundGoal}), it BURIES ITSELF in wet sand
 *  ({@link BurrowGoal}), and it WALKS SIDEWAYS, which is this class's own and is the only one of the four that is not a
 *  goal at all.
 *
 *  THE SIDEWAYS WALK is a body rotation, not a path. A crab paths like anything else -- vanilla's navigation is good and
 *  there is no reason to fight it -- but it carries its body across its line of travel, leading with one side and
 *  swapping sides now and then as a real one does. So the heading the navigation produces is turned a quarter circle
 *  before it becomes the body's yaw, and the model's gait reads the walk animation the game already tracks. The eyes go
 *  on looking where the animal is going, because a crab's eyes are on stalks precisely so that they can.
 *
 *  It is passive and it fights nothing: the threat display is a bluff and does no harm, which is what a shore crab's
 *  display is. It drops crab meat, which cooks. */
public final class Crab extends PathfinderMob implements Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Displays,
        MobBehaviour.Burrower,MobBehaviour.Keeps,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    private static final EntityDataAccessor<Byte> MOOD=SynchedEntityData.defineId(Crab.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> BURROW=SynchedEntityData.defineId(Crab.class,EntityDataSerializers.FLOAT);
    static final int ALARMED=1,DISPLAYING=2;
    /** How close a body has to come before it runs, how far it will look for water, and how close before it turns. */
    public static final double SHY=5.0,CORNERED=2.2;
    public static final int WATER_REACH=12;
    /** How long the threat display is held once it starts. */
    public static final int STAND=70;
    /** How far above and below sea level the strand it spawns on reaches. */
    public static final int ABOVE_SEA=6,BELOW_SEA=2;

    /** Which side it is leading with, +1 or -1, and how long before it thinks about swapping. */
    private int leading=1,swap;
    /** Where it keeps its burrow. */
    private BlockPos kept;
    private FleeToWaterGoal flee;
    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use; nothing the
     *  client draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.CRAB,random);return mind;}
    /** Client only: the three moods, eased, so nothing the model draws ever snaps on. */
    public float alarm,alarmO,display,displayO,burrow,burrowO;
    private final CrabSift sift;

    public float siftTime(float partialTicks) {return sift==null?0:sift.time(partialTicks);}

    public Crab(EntityType<? extends Crab> type,Level level) {
        super(type,level);
        sift=level.isClientSide()?new CrabSift():null;
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,0);
        leading=random.nextBoolean()?1:-1;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6.0).add(Attributes.MOVEMENT_SPEED,.26);
    }

    @Override protected void registerGoals() {
        flee=new FleeToWaterGoal(this,1.55,SHY,WATER_REACH);
        goalSelector.addGoal(0,new FloatGoal(this));
        // Holding its ground comes FIRST, and asks the flee goal whether there was anywhere to go: an animal that would
        // rather run only turns and displays when running is not an answer.
        goalSelector.addGoal(1,new HoldGroundGoal(this,CORNERED,STAND,()->flee.foundWater()));
        goalSelector.addGoal(2,flee);
        // R433: FREEZE first -- a crab that has seen a player stops, claws up, and only goes for the water when the thing
        // is on it; the flee and the stand above answer the close threat, from what it has noticed.
        Minds.wire(this,mind(),goalSelector).wary(3,1.3,Minds.TO_WATER);
        goalSelector.addGoal(4,new BurrowGoal(this,1.0,120,400,14,220));
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.8,.6F));
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,6));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(MOOD,(byte)0);
        data.define(BURROW,0F);
    }

    // ---------------------------------------------------------------- what the goals set and the model reads

    private boolean mood(int flag) {return (entityData.get(MOOD)&flag)!=0;}
    private void mood(int flag,boolean set) {
        byte held=entityData.get(MOOD);
        byte want=(byte)(set?held|flag:held&~flag);
        if(want!=held) entityData.set(MOOD,want);
    }
    @Override public void setAlarm(boolean alarmed) {mood(ALARMED,alarmed);}
    @Override public boolean alarmed() {return mood(ALARMED);}
    /** R289, R398. THE BLUFF, said as the claws go up. Both of this animal's own voices are said from the transition
     *  into the state rather than from the state itself, because a crab holding a threat display for three seconds
     *  clacks once at the start of it; one that clacked for the whole three seconds would be a rattlesnake. */
    @Override public void setDisplaying(boolean displaying) {
        boolean was=mood(DISPLAYING);
        mood(DISPLAYING,displaying);
        if(displaying&&!was&&!level().isClientSide())
            playSound(AtmosphereContent.voice("crab","threat"),.5F,.92F+random.nextFloat()*.24F);
    }
    @Override public boolean displaying() {return mood(DISPLAYING);}
    @Override public void setBurrowing(float amount) {
        float was=entityData.get(BURROW);
        if(Math.abs(was-amount)>.01F) entityData.set(BURROW,amount);
        // The digging-in, once, as the animal starts going down. Coming back OUT is silent, because a crab backing
        // out of wet sand makes nothing a player could hear.
        if(was<DIGGING_IN&&amount>=DIGGING_IN&&!level().isClientSide())
            playSound(AtmosphereContent.voice("crab","bury"),.45F,.9F+random.nextFloat()*.25F);
    }
    /** How far down counts as having started to bury: enough that a jitter in the goal's easing cannot ring it. */
    private static final float DIGGING_IN=.12F;
    @Override public float burrowed() {return entityData.get(BURROW);}
    /** WET SAND, and nothing else: the tideline's own ground. A crab does not bury itself in a meadow. */
    @Override public boolean canBurrowInto(BlockState state) {
        return state.is(Blocks.SAND)||state.is(Blocks.RED_SAND)||state.is(Blocks.GRAVEL)||state.is(Blocks.CLAY)
                ||state.is(Blocks.MUD);
    }
    @Override public BlockPos kept() {return kept;}
    @Override public void keep(BlockPos pos) {kept=pos;}

    // ---------------------------------------------------------------- the sideways walk

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            alarmO=alarm;displayO=display;burrowO=burrow;
            alarm=approach(alarm,mood(ALARMED)?1:0,.1F);
            display=approach(display,mood(DISPLAYING)?1:0,.14F);
            burrow=approach(burrow,burrowed(),.06F);
            sift.tick(level(),position(),yBodyRot,tickCount+getId(),
                    isAlive()&&!isNoAi()&&!isInWater()&&!isPassenger()&&!isVehicle()&&hurtTime==0
                    &&getScale()==1&&walkAnimation.speed()<.015F&&alarm==0&&display==0&&burrow==0);
            return;
        }
        // Leading side swapped now and then, and always after it has been standing still, so a crab that sets off again
        // does not always set off the same way.
        if(swap>0) swap--;
        var travel=getDeltaMovement();
        if(travel.horizontalDistanceSqr()<1e-4) {if(swap==0) {leading=random.nextBoolean()?1:-1;swap=60;}return;}
        if(swap==0&&random.nextInt(140)==0) {leading=-leading;swap=80;}
        // The body crosses the line of travel; the head goes on looking where it is going.
        float heading=(float)(Mth.atan2(travel.z,travel.x)*(180/Math.PI));
        float sideways=heading-90*leading;
        yBodyRot=rotlerp(yBodyRot,sideways,14);
        setYRot(yBodyRot);
    }
    private static float rotlerp(float from,float to,float most) {
        float difference=Mth.wrapDegrees(to-from);
        return from+Math.clamp(difference,-most,most);
    }
    private static float approach(float value,float target,float rate) {
        return value+Math.clamp(target-value,-rate,rate);
    }
    /** A buried crab is not there to be hit or pushed: it is under the sand. */
    @Override public boolean isInvulnerableTo(net.minecraft.server.level.ServerLevel level,DamageSource source) {
        return burrowed()>=.99F&&!source.isCreativePlayer()||super.isInvulnerableTo(level,source);
    }
    @Override public boolean isPushable() {return burrowed()<.5F&&super.isPushable();}

    // ---------------------------------------------------------------- where it lives

    /** R202. Spawned on the strand the model's own shore rule claims, never on a beach biome the rule did not make.
     *  {@link MobSpawns#onTheStrand} is the same test a census reads offline, so what is measured is what appears. */
    public static boolean checkSpawnRules(EntityType<Crab> type,LevelAccessor level,EntitySpawnReason reason,
            BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return level.getRawBrightness(pos,0)>4&&MobSpawns.onTheStrand(level,pos,ABOVE_SEA,BELOW_SEA);
    }

    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("crab","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("crab","death");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected float getSoundVolume() {return .35F;}
    @Override public float getVoicePitch() {return super.getVoicePitch()*1.7F;}
    /** R398. The emission was EVENTS, which is what silenced the animal's footfalls -- and the right thing to do
     *  while the only step it could make was a block's own, since a crab is not a boot on gravel. It has its own
     *  now, so the emission is ALL and {@link #playStepSound} says what a crab actually is: eight chitin points on
     *  rock, at a third the volume of anything else in this mod. */
    @Override protected net.minecraft.world.entity.Entity.MovementEmission getMovementEmission() {return net.minecraft.world.entity.Entity.MovementEmission.ALL;}
    @Override protected void playStepSound(BlockPos pos,BlockState state) {
        playSound(AtmosphereContent.voice("crab","step"),.14F,1F+random.nextFloat()*.3F);
    }
    @Override public int getMaxHeadYRot() {return 45;}

    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Leading",leading);
        mind().save(output);
        if(kept!=null) {output.putInt("BurrowX",kept.getX());output.putInt("BurrowY",kept.getY());output.putInt("BurrowZ",kept.getZ());}
    }
    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        leading=input.getIntOr("Leading",1)>=0?1:-1;
        mind().load(input);
        if(input.getIntOr("BurrowY",Integer.MIN_VALUE)!=Integer.MIN_VALUE)
            kept=new BlockPos(input.getIntOr("BurrowX",0),input.getIntOr("BurrowY",0),input.getIntOr("BurrowZ",0));
    }
    /** A crab does not all face one way when a group appears. */
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
}
