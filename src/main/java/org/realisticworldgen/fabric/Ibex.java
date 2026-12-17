package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.ClashGoal;
import org.realisticworldgen.fabric.mob.HighGroundGoal;
import org.realisticworldgen.fabric.mob.LickGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** R331. The ibex of the crags above the treeline.
 *
 *  THE ANIMAL IS A BARGAIN, and R331 states both sides of it in one sentence: it "stands where a player cannot
 *  follow, on ledges a block wide ... coming down to the mineral licks of R287 to work the salty rock with its
 *  tongue -- WHICH IS WHERE IT IS REACHABLE." An animal that only ever went up would be a texture on a cliff; an
 *  animal that wandered the valley would be a goat. What makes it worth having is that it is unreachable MOST of the
 *  time and reachable for a reason, on ground a player can get to, and that the player can bring the reason about.
 *
 *  <h2>Up is a behaviour, not a statistic</h2>
 *  {@link HighGroundGoal} is the animal at rest: it samples a ring of columns, walks to the highest standable block
 *  it can find, and holds there. Frightened, it runs the same search at once, accepts a smaller gain and pays for it
 *  with speed -- so a player climbing a scree slope watches an ibex climb AWAY, which is what R331 promises and what
 *  a panic goal gets wrong every time, because a panic goal runs along the contour.
 *
 *  <h2>Sure-footed BY RIGHT</h2>
 *  R331's own words, and they are taken literally, because the alternative is an animal that falls off the thing it
 *  is defined by. It is NARROW -- {@link #WIDE} of a block -- which is what lets vanilla's own walk evaluator path it
 *  onto a shelf one block across. It carries {@link Attributes#STEP_HEIGHT} of a block and a bit, so it walks up a
 *  stair of rock instead of jumping at it, which is what stops the hop-and-clatter a goat does on broken ground. And
 *  it takes NO FALL DAMAGE: not reduced, none. An animal whose requirement is "it walks the cliff without falling"
 *  must not be killed by the one time the pathfinder is wrong about a ledge.
 *
 *  <h2>The lick</h2>
 *  {@link LickGoal} through {@link org.realisticworldgen.fabric.mob.MineralLicks}, which is R287's hook and says so.
 *  R287's licks are not built; what answers today is the salt this mod already has, INCLUDING A SALT PILE A PLAYER
 *  PUTS DOWN. That is the whole interaction working now: an ibex is out of reach on a ledge, a player lays salt at
 *  the bottom of the crag, and within a few minutes the animal comes down to it and stays for
 *  {@link LickGoal#STAY} ticks -- which is long on purpose, because a lick an animal touches and bolts from would
 *  not have made it reachable at all.
 *
 *  <h2>The clash</h2>
 *  R331: "in season the males rear and clash horns with a crack that carries." {@link ClashGoal} is that rhythm --
 *  apart, rear, charge, CRACK -- and the crack is played at several times a mob sound's usual range, because
 *  carrying across a valley is the part a player who is not watching actually meets. The season is the planet's own
 *  year, read through {@link BirdSeason}: that class is where the year landed first and the year belongs to the
 *  planet rather than to the birds, so the rut is a window in it like any other, half a year out of step across the
 *  equator, in the AUTUMN rather than the spring a bird breeds in.
 *
 *  <h2>What a player gets</h2>
 *  The horn (R302), which is the requirement's last line, and which is a tool rather than a trophy: an ibex horn
 *  works salt off rock the way the animal's own tongue does ({@link IbexHornItem}). */
public final class Ibex extends Animal implements Mind.Holder,MobBehaviour.Keeps,MobBehaviour.Alarmable,ClashGoal.ClashPartner {
    /** The whole of the animal: standing on its ledge, walking, climbing, licking, and the four beats of the rut. */
    public enum Work {STAND,WALK,CLIMB,LICK,BACK,REAR,CHARGE,STRUCK}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Ibex.class,EntityDataSerializers.BYTE);
    /** WHETHER IT IS A MALE, which on this animal is the same question as "does it carry the big horns", and is the
     *  one thing a player reads at distance. Decided once at spawn and sent. */
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(Ibex.class,EntityDataSerializers.BOOLEAN);

    /** How wide and tall it is. The width is the load-bearing number of the whole animal: under a block, so a ledge
     *  one block across is ground it can be pathed onto. */
    public static final float WIDE=.62F,TALL=1.15F;
    /** What it has, how fast it moves, how fast it climbs away, and how high a step it takes in its stride. */
    public static final double STAND=16,SPEED=.22,CLIMB_SPEED=1.45,STEP=1.15;
    /** How close something has to be before it goes up. Deliberately generous: an ibex does not wait to be sure. */
    public static final double AFRAID_WITHIN=13;
    /** How far it will look for salt, and how far DOWN -- which is the direction a cliff animal's salt is in, and is
     *  the whole reason {@link LickGoal} takes the two separately. */
    public static final int LICK_REACH=34,LICK_DOWN=30,LICK_UP=6;
    /** Where in the year the rut is, as a share of it, and how wide the window is. Autumn: three quarters through,
     *  half a year from the spring {@link BirdSeason#BREEDING_MIDDLE} a bird nests in. */
    public static final float RUT_MIDDLE=.75F,RUT_HALF=.08F;

    private LickGoal licking;
    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use; nothing the
     *  client draws reads it. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.IBEX,random);return mind;}
    private ClashGoal clashing;
    private HighGroundGoal climbing;
    private BlockPos kept;
    private int alarm;
    private boolean atLick;
    private ClashGoal.Beat beat;
    /** Client only, eased: how far the head is down at the salt, how far it is reared, and how hard it was just hit. */
    public float lick,lickO,rear,rearO,struck,struckO;

    public Ibex(EntityType<? extends Ibex> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,20)
                // SURE-FOOTED BY RIGHT, and this is half of it: a step of more than a block means it WALKS up a
                // stair of rock rather than jumping at it, which is what turns a crag from an obstacle course into
                // ground.
                .add(Attributes.STEP_HEIGHT,STEP);
    }

    /** NO PANIC GOAL, and for this animal that is the most important line in the class. A flee goal runs along the
     *  ground, because that is what a path is; an ibex frightened on a crag goes UP. {@link HighGroundGoal} carries
     *  both halves -- the resting want for height and the frightened one -- so there is never a moment when the two
     *  fight each other for the MOVE flag, which is exactly what would happen if the climb and the panic were two
     *  goals. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        // R433: a mind first. It WATCHES a player on the scree below, the whistle going up the face, and then goes --
        // UP, which is where an ibex's escape is -- at its flight distance, and the herd hears the whistle.
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,CLIMB_SPEED,Minds.UPHILL);
        climbing=new HighGroundGoal(this,1.0,CLIMB_SPEED,AFRAID_WITHIN,Ibex::afraidOf);
        goalSelector.addGoal(2,climbing);
        clashing=new ClashGoal(this,1.2,this::rutting,Ibex::weight,this::showing,
                AtmosphereContent.voice("ibex","clash"));
        goalSelector.addGoal(3,clashing);
        licking=new LickGoal(this,1.0,LICK_REACH,LICK_DOWN,LICK_UP,licking->atLick=licking);
        goalSelector.addGoal(4,licking);
        // Its needs, where its wander was: a drink, a graze, its herd, and rest.
        wiring.drink(5,.9).forage(5,.9,Minds.GRAZE).cohesion(5,1.0).rest(6);
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.8,100));
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,10));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }
    /** What sends it up: a player who is not a spectator or in creative, and an untamed wolf. The same two things
     *  R298's musk ox names, because they are the two things on this planet that actually come at a big herbivore. */
    public static boolean afraidOf(Entity entity) {
        if(entity instanceof Wolf wolf) return !wolf.isTame();
        return entity instanceof Player player&&!player.isSpectator()&&!player.isCreative();
    }
    /** How hard one pushes in the rut: its own condition and whether it is grown. A male with the big horns wins
     *  against a young one, usually. */
    private static double weight(LivingEntity animal) {
        if(!(animal instanceof Ibex ibex)) return 1;
        return (ibex.isBaby()?.3:1)*(ibex.male()?1:.55)*(.6+ibex.getHealth()/Math.max(1,ibex.getMaxHealth())*.4);
    }
    /** Whether this animal is in the rut: a male, grown, in the autumn window of the planet's own year at the place
     *  it is standing. The cheapest question first, so most of the time this costs two field reads. */
    private boolean rutting() {
        if(!male()||isBaby()) return false;
        float phase=BirdSeason.phase(level(),blockPosition());
        float off=Math.abs(phase-RUT_MIDDLE);
        return Math.min(off,1-off)<=RUT_HALF;
    }
    private void showing(ClashGoal.Beat beat) {this.beat=beat;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.STAND.ordinal());
        data.define(MALE,false);
    }
    public Work working() {return Work.values()[Mth.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public boolean male() {return entityData.get(MALE);}
    private void setWork(Work next) {if(working()!=next) entityData.set(WORK,(byte)next.ordinal());}
    @Override public BlockPos kept() {return kept;}
    @Override public void keep(BlockPos pos) {kept=pos;}
    /** R331, R398. THE WHISTLE, said the instant the alarm arrives. An ibex's alarm call is what a herd on a face a
     *  kilometre off hears before a player has seen any of them, so it belongs to the moment of seeing and not to a
     *  timer -- and it is said once, not held, which is what {@code alarm<=0} tests. */
    @Override public void setAlarm(boolean alarmed) {
        if(!alarmed) return;
        if(alarm<=0&&!level().isClientSide()) playSound(AtmosphereContent.voice("ibex","alarm"),1F,.96F+random.nextFloat()*.14F);
        alarm=Math.max(alarm,50);
    }
    @Override public boolean alarmed() {return alarm>0;}
    @Override public boolean clashing() {return clashing!=null&&clashing.clashing();}

    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(
            net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,
            net.minecraft.world.entity.SpawnGroupData data) {
        entityData.set(MALE,random.nextInt(10)<4);
        return super.finalizeSpawn(level,difficulty,reason,data);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(alarm>0) alarm--;
        // One place decides what the client draws, in the order of what beats what: the rut, then the salt, then
        // the climb, then whether it is moving at all.
        if(beat!=null) {
            setWork(switch(beat) {
                case BACKING->Work.BACK;
                case REARING->Work.REAR;
                case CHARGING->Work.CHARGE;
                case STRUCK->Work.STRUCK;
            });
            return;
        }
        if(atLick) {setWork(Work.LICK);return;}
        if(climbing!=null&&climbing.fleeingUpward()) {setWork(Work.CLIMB);return;}
        setWork(getDeltaMovement().horizontalDistance()>.02?Work.WALK:Work.STAND);
    }
    private void ease() {
        lickO=lick;rearO=rear;struckO=struck;
        float down=working()==Work.LICK?1:0;
        lick=Mth.clamp(lick+Mth.clamp(down-lick,-.045F,.045F),0,1);
        float up=working()==Work.REAR?1:working()==Work.CHARGE?.35F:0;
        rear=Mth.clamp(rear+Mth.clamp(up-rear,-.11F,.11F),0,1);
        // The hit is the one thing that must snap on and fall off slowly: a recoil that eased IN would land late.
        struck=working()==Work.STRUCK?1:Math.max(0,struck-.055F);
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202, R331. The crag above the treeline ({@link MobSpawns#onCrag}), asked of the planet model rather than of
     *  a biome: vanilla has no "above the treeline" and this planet computes a real one. */
    public static boolean checkSpawnRules(EntityType<Ibex> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.onCrag(level,pos);
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}
    /** R433. FED BY A PLAYER'S HAND: remembered, as a friend it lets come much nearer than a stranger (Mind#fedBy). */
    @Override public net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=CragLife.IBEX.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }
    // R311's carcass hook was here, and is gone with the carcass: this animal drops its meat as every animal does,
    // and what eats it comes to the ITEM (org.realisticworldgen.fabric.mob.Meat).
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }
    /** SURE-FOOTED BY RIGHT, the other half. No fall damage at all, in any amount, from any height. R331 says "it
     *  walks the cliff without falling", and an animal defined by a ledge must not be killed by the one tick the
     *  pathfinder misjudges one. */
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return false;}
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("ibex","bleat");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("ibex","hurt");}
    /** R398. A hoof on bare rock, which is the only thing this animal ever stands on, with the mountain behind it. */
    @Override protected void playStepSound(BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {
        playSound(AtmosphereContent.voice("ibex","step"),.20F,.94F+random.nextFloat()*.18F);
    }
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("ibex","death");}
    @Override protected float getSoundVolume() {return .7F;}
    @Override public float getVoicePitch() {return (male()?.85F:1.05F)+random.nextFloat()*.12F;}
    @Override public int getAmbientSoundInterval() {return 300;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    /** A kid is half the animal and carries no horns worth the name. */
    private static final EntityDimensions KID=EntityDimensions.scalable(.4F,.7F).withEyeHeight(.6F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?KID:super.getDefaultDimensions(pose);
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        mind().save(output);
        if(kept!=null) {
            output.putInt("LickX",kept.getX());output.putInt("LickY",kept.getY());output.putInt("LickZ",kept.getZ());
        }
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        mind().load(input);
        int x=input.getIntOr("LickX",Integer.MIN_VALUE);
        kept=x==Integer.MIN_VALUE?null:new BlockPos(x,input.getIntOr("LickY",0),input.getIntOr("LickZ",0));
        alarm=0;beat=null;atLick=false;
    }
    /** Whether it is at a face working salt right now, for the census and for R287 when it lands. */
    public boolean licking() {return atLick;}
    /** Where it is working, so R287's licks can wear the ground bare round one. */
    public BlockPos lickAt() {return licking==null?null:licking.lick();}
}
