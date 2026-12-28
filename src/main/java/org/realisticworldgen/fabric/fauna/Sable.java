package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.StripBerriesGoal;
import org.realisticworldgen.fabric.mob.Trees;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.Year;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** SMALL FAUNA 2.20 (SF-20). The sable: Martes zibellina, the marten of the dense taiga -- slim, short-legged, dark glossy brown
 *  with a paler head and a pale throat patch, round ears, a bushy tail. It climbs well, dens in logs and under roots, hunts small
 *  mammals, eats berries, and stands up on its hind legs to look.
 *
 *  <h2>The one CREATURE</h2>
 *  Every other small animal of this program is put down by {@link SmallFaunaStock}; the sable is a real biome spawn on the boreal
 *  selector ({@code SmallFaunaContent.sableAttributes}), persistent, and checked by {@link #checkSpawnRules}: the planet model's
 *  {@code sableColumn}, a standing trunk close by, and no sable within {@link #APART} blocks. So it is NOT in the stock table
 *  (a test asserts it) and adds nothing to {@link SmallFaunaBudget}.
 *
 *  <h2>What it does (every goal is cheap: a scan at most every 20 ticks, inside a box of its reach)</h2>
 *  <ul>
 *  <li>DAWN AND DUSK ({@link #active(float,boolean)}); by day, and in the deep night, it rests curled at a kept DEN
 *      ({@link SableGoals.Den}): a log lying on the ground or the root base of a big trunk.</li>
 *  <li>ALARMED within {@link SableGoals.Tree#ALARM} blocks it runs to the nearest standing trunk and UP it, watches from 4 to 8
 *      blocks up and comes down head first once nothing it fears is within {@link SableGoals.Tree#SAFE} ({@link SableGoals.Tree}).</li>
 *  <li>STANDS up on its hind legs for 40-80 ticks every 400-1200 ticks while roaming ({@link SableGoals.Stand}); the first stand
 *      after a rest is announced with {@link #chuckleSound()}.</li>
 *  <li>HUNTS the mod's squirrel at most once per {@link SableGoals.Hunt#EVERY} ticks ({@link SableGoals.Hunt}, wrapping the shared
 *      {@code StalkGoal}); the kill is eaten at the foot of the tree.</li>
 *  <li>STRIPS sweet berries in late summer and autumn ({@code StripBerriesGoal}).</li>
 *  <li>TRUST: raw chicken, raw rabbit or sweet berries held out by a player standing still raise that player's trust; at
 *      {@link #TRUST_FULL} it no longer flees that player and follows for a while ({@link SableGoals.FollowTrusted}); raw chicken
 *      then breeds it (a kit, scale .5, which follows its mother with {@code FollowMotherGoal}).</li>
 *  </ul>
 *  Bird-egg raiding is cut (design 2.20 cut 5: no egg hook is verified).
 *
 *  <h2>The render contract (2.20)</h2>
 *  Public client-eased fields: {@code stand}, {@code climb}, {@code curl} (0..1), {@code run} (a gait phase, 0..1 repeating),
 *  {@code tailPuff} (0..1) and {@code flee} (0..1); {@link #isBaby()} is {@code kit}; {@link #individual()} (2.3) and the
 *  {@link #climbingNow()} / {@link #headDownNow()} flags. Sounds are HOOK methods (2.0.7) that return vanilla events until SF-22. */
public final class Sable extends Animal implements Mind.Holder,MobBehaviour.Busy,MobBehaviour.Keeps,MobBehaviour.Alarmable,
        MobBehaviour.Activity,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(Sable.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(Sable.class,EntityDataSerializers.FLOAT);
    /** Climbing, head down, standing, curled, alarmed and scenting a larder. */
    private static final EntityDataAccessor<Byte> FLAGS=SynchedEntityData.defineId(Sable.class,EntityDataSerializers.BYTE);
    private static final int CLIMBING=1,HEAD_DOWN=2,STANDING=4,CURLED=8,ALARMED=16,SCENTING=32;

    // ---------------------------------------------------------------- the numbers

    /** No other sable within this many blocks of a spawn (the reindeer's registration pattern, one animal and its range). */
    public static final int APART=48;
    /** Dawn and dusk as a share of the day (0 sunrise; {@code RiverOtter.daylit} puts the light at .96 to .58): active in these. */
    public static final float DAWN_FROM=.93F,DAWN_TO=.10F,DUSK_FROM=.47F,DUSK_TO=.62F;
    /** By day in winter it is out as well: daylight is from {@link #DAWN_FROM} round to {@link #DUSK_TO}. */
    public static final float WINTER_WINTER=.5F;
    /** Trust: fed this many times by one player it is full (it stops fleeing that player and follows). Faces kept at most. */
    public static final int TRUST_FULL=4,TRUST_FACES=8;
    /** After a feed a full-trust sable follows that player for this many ticks; the least between two accepted feeds. */
    public static final int FOLLOWS_FOR=1200,FEED_GAP=40;
    /** Ticks between two hisses. */
    public static final int HISS_GAP=60;
    /** A kit's body is this much of an adult's. */
    public static final float KIT_SCALE=.5F;
    private static final EntityDimensions KIT=EntityDimensions.scalable(.5F*KIT_SCALE,.45F*KIT_SCALE).withEyeHeight(.38F*KIT_SCALE);

    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SABLE,random);return mind;}
    /** Player id to feeds, oldest forgotten first, bounded at {@link #TRUST_FACES}. */
    private final LinkedHashMap<UUID,Integer> trust=new LinkedHashMap<>();
    private BlockPos den;
    UUID motherId;
    private Sable mother;
    private int motherLook;
    /** Game time the last hunt began (or {@code -EVERY}: never), the end of the follow-me spell, the last feed and the last hiss. */
    long lastHunt=-SableGoals.Hunt.EVERY;
    long followUntil,lastFeed=-FEED_GAP,lastHiss=-HISS_GAP;
    UUID followed;
    /** Ticks the alarm lasts after it is raised; the ticks a rest is refused after a disturbance; the next stand's countdown. */
    int alarm,denCool;
    /** Whether the first stand since the last rest has been announced. */
    boolean chuckled;

    /** Client only, eased (the render contract). */
    public float stand,standO,climb,climbO,curl,curlO,run,runO,tailPuff,tailPuffO,flee,fleeO;
    /** Client only, eased (SF-32): head first down a trunk, flat out after prey or from danger, crouched over food. */
    public float down,downO,chase,chaseO,eat,eatO;
    public float scent,scentO;

    public Sable(EntityType<? extends Sable> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.LEAVES,0);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,10.0)
                .add(Attributes.MOVEMENT_SPEED,.28)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.ATTACK_DAMAGE,3.0)
                .add(Attributes.STEP_HEIGHT,1.0)
                .add(Attributes.SAFE_FALL_DISTANCE,10.0);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        WildCompanions.register(this,goalSelector);
        // A nearby owner can request a greeting or a scent cue without an AI walk.
        goalSelector.addGoal(-2,new SableGoals.FollowTrusted(this,true));
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new SableGoals.Tree(this));
        // Alarmed with no tree to run to: it simply runs.
        goalSelector.addGoal(2,new AvoidEntityGoal<>(this,LivingEntity.class,(float)SableGoals.Tree.ALARM,1.2,1.6,this::afraidOf));
        // A quiet offer can draw an untrusted sable close enough for the first feed.
        // Once trust is earned, FollowTrusted handles greetings and larder searches.
        goalSelector.addGoal(2,new TemptGoal(this,1.1,Sable::likes,false) {
            @Override public boolean canUse() {
                return !WildCompanions.bonded(Sable.this)&&!isInLove()&&!isBaby()
                        &&super.canUse()&&player!=null&&trustOf(player)<TRUST_FULL;
            }
        });
        goalSelector.addGoal(3,new SableGoals.Den(this));
        goalSelector.addGoal(4,new SableGoals.Hunt(this));
        goalSelector.addGoal(5,new StripBerriesGoal(this,this,1.0,this::wantsBerries,age->mind().ate(blockPosition(),.2F)));
        goalSelector.addGoal(6,new SableGoals.FollowTrusted(this));
        goalSelector.addGoal(7,new BreedGoal(this,1.0));
        goalSelector.addGoal(8,new FollowMotherGoal(this,this::motherNow,6,2.5,1.1,1.5));
        goalSelector.addGoal(9,new SableGoals.Stand(this));
        goalSelector.addGoal(10,new WaterAvoidingRandomStrollGoal(this,.85,.6F));
        goalSelector.addGoal(11,new LookAtPlayerGoal(this,Player.class,7));
        goalSelector.addGoal(12,new RandomLookAroundGoal(this));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
        data.define(FLAGS,(byte)0);
    }

    // ---------------------------------------------------------------- the hours

    /** Crepuscular: dawn and dusk; by day too in winter. Pure, on the share of the day (0 sunrise). */
    public static boolean active(float withinDay,boolean winter) {
        boolean dawn=withinDay>=DAWN_FROM||withinDay<DAWN_TO,dusk=withinDay>=DUSK_FROM&&withinDay<DUSK_TO;
        if(dawn||dusk) return true;
        // Winter daylight, from before dawn round to the end of dusk, is all awake.
        return winter&&(withinDay>=DAWN_FROM||withinDay<DUSK_TO);
    }
    public boolean active() {
        float winter=Year.winter(Seasons.localPhase(level(),blockPosition()));
        return active(Year.withinDay(level().getDefaultClockTime()),winter>WINTER_WINTER);
    }
    /** Late summer and autumn, for berries (the bear's own window). */
    public boolean berrySeason() {return berryWindow(Seasons.localPhase(level(),blockPosition()));}
    /** The window itself, pure on the local year phase: late summer and autumn, from {@link #LATE_SUMMER} to the turn of winter. */
    public static boolean berryWindow(float phase) {return phase>=LATE_SUMMER&&phase<WINTER_FROM;}
    /** The local year phase (0 the turn of spring) berries start at, and where winter begins (the year is eighths: spring .125, summer
     *  .375, autumn .625, winter .875 at their middles). */
    public static final float LATE_SUMMER=.42F,WINTER_FROM=.75F;
    private boolean wantsBerries() {
        return !WildCompanions.bonded(this)&&active()&&!isBaby()&&alarm<=0&&berrySeason()&&mind().hunger()>.3F;
    }

    // ---------------------------------------------------------------- what it fears, and whom it trusts

    /** A player it does not trust fully, or one of the animals that take a marten ({@link Minds#SMALL_HUNTERS}). A creative or
     *  spectating player is no threat, the reindeer's rule. */
    public boolean afraidOf(Entity entity) {
        if(WildCompanions.bonded(this)||WildCompanions.eating(this)) return false;
        if(entity instanceof Player player) return !player.isSpectator()&&!player.isCreative()&&trustOf(player)<TRUST_FULL
                &&(player.isSprinting()||!likes(player.getMainHandItem())&&!likes(player.getOffhandItem()));
        return Minds.SMALL_HUNTERS.test(entity);
    }
    /** How near a feared thing has to be before it is alarmed: {@link SableGoals.Tree#ALARM}, halved for a sneaking player. */
    public double alarmRadius(Entity entity) {
        return entity instanceof Player player&&player.isShiftKeyDown()?SableGoals.Tree.ALARM*.5:SableGoals.Tree.ALARM;
    }
    public int trustOf(Player player) {return trustOf(player.getUUID());}
    public int trustOf(UUID id) {
        // A kit born to companions inherits the owner even without a hand-feeding history.
        return id!=null&&id.equals(WildCompanions.ownerId(this))?TRUST_FULL:trust.getOrDefault(id,0);
    }
    /** One accepted feed from {@code id}: the player's trust grows by one (full at {@link #TRUST_FULL}); the oldest face is forgotten
     *  past {@link #TRUST_FACES}. */
    void trusted(UUID id,long now) {
        rememberTrust(id,Math.min(TRUST_FULL,trustOf(id)+1),now);
        if(trustOf(id)>=TRUST_FULL) {followed=id;followUntil=now+FOLLOWS_FOR;}
    }
    private void rememberTrust(UUID id,int feeds,long now) {
        trust.remove(id);
        trust.put(id,feeds);
        while(trust.size()>TRUST_FACES) trust.remove(trust.keySet().iterator().next());
        lastFeed=now;
    }
    /** The permanent bond supersedes a brief visit to a previous feeder. */
    public void trustOwner(Player player) {
        rememberTrust(player.getUUID(),TRUST_FULL,level().getGameTime());
        followed=null;
        followUntil=0;
        setAlarm(false);
    }
    public int faces() {return trust.size();}
    public static boolean likes(ItemStack stack) {return stack.is(Items.CHICKEN)||stack.is(Items.RABBIT)||stack.is(Items.SWEET_BERRIES);}
    /** Only raw chicken breeds it. */
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.CHICKEN);}

    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if(isBaby()||!likes(held)||WildCompanions.bonded(this)) return super.mobInteract(player,hand);
        // Trusted and offered chicken: that is the breeding offer, vanilla's.
        if(held.is(Items.CHICKEN)&&trustOf(player)>=TRUST_FULL) return super.mobInteract(player,hand);
        if(level().isClientSide()) return InteractionResult.SUCCESS;
        // The offering has to be made quietly: it is not taken from a body running past.
        if(player.getDeltaMovement().horizontalDistanceSqr()>.01) return InteractionResult.PASS;
        long now=level().getGameTime();
        if(now-lastFeed<FEED_GAP) return InteractionResult.PASS;
        held.consume(1,player);
        trusted(player.getUUID(),now);
        mind().fedBy(this,player);
        heal(2F);
        alarm=0;
        if(level() instanceof ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,getX(),getY()+.4,getZ(),
                    trustOf(player)>=TRUST_FULL?5:1,.2,.2,.2,0);
        }
        getLookControl().setLookAt(player,60,60);
        return InteractionResult.SUCCESS;
    }

    // ---------------------------------------------------------------- what the goals set and the model reads

    private boolean flag(int bit) {return (entityData.get(FLAGS)&bit)!=0;}
    private void setFlag(int bit,boolean on) {
        byte was=entityData.get(FLAGS);
        byte now=(byte)(on?was|bit:was&~bit);
        if(now!=was) entityData.set(FLAGS,now);
    }
    public void climbing(boolean on) {setFlag(CLIMBING,on);}
    public void headDown(boolean on) {setFlag(HEAD_DOWN,on);}
    public void standing(boolean on) {setFlag(STANDING,on);}
    void scenting(boolean on) {setFlag(SCENTING,on);}
    public void curled(boolean on) {
        setFlag(CURLED,on);
        if(on) chuckled=false;
    }
    public boolean climbingNow() {return flag(CLIMBING);}
    public boolean headDownNow() {return flag(HEAD_DOWN);}
    public boolean standingNow() {return flag(STANDING);}
    public boolean curledNow() {return flag(CURLED);}
    /** Per-animal asymmetry in 0..1 (the common render field, 2.3). */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}

    @Override public void setAlarm(boolean alarmed) {
        if(alarmed) alarm=Math.max(alarm,80); else alarm=0;
        setFlag(ALARMED,alarm>0);
    }
    @Override public boolean alarmed() {return level().isClientSide()?flag(ALARMED):alarm>0;}
    public int alarmTicks() {return alarm;}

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
    @Override public BlockPos kept() {return den;}
    @Override public void keep(BlockPos pos) {den=pos;if(pos!=null) mind().shelterAt(pos);}
    @Override public String activity() {
        if(curledNow()) return "den";
        if(climbingNow()) return headDownNow()?"descend":"climb";
        if(standingNow()) return "stand";
        return switch(doing()) {
            case CHASE->"hunt";case SCAVENGE->"eat";case BROWSE->"berries";case SLEEP->"den";default->null;
        };
    }

    // ---------------------------------------------------------------- climbing

    /** On bark it is ON the bark (a ladder to the vanilla movement code); the flag is set by the goal that decided to climb. */
    @Override public boolean onClimbable() {
        if(flag(CLIMBING)) return true;
        return super.onClimbable();
    }

    // ---------------------------------------------------------------- the tick

    @Override public boolean isPickable() {return !CompanionShoulder.riding(this)&&super.isPickable();}
    @Override public boolean canBeLeashed() {return !CompanionShoulder.riding(this)&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean passengers) {
        return !CompanionShoulder.riding(this)&&super.canUsePortal(passengers);
    }
    @Override public boolean isPushable() {return !CompanionShoulder.riding(this)&&super.isPushable();}

    @Override public void aiStep() {
        if(CompanionShoulder.tick(this))return;
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverTick();
    }
    /** The server's own counters, one tick: the alarm and the refused rest run down; a kit looks for its mother every 40 ticks. */
    void serverTick() {
        if(alarm>0) {alarm--;if(alarm==0) setFlag(ALARMED,false);}
        if(denCool>0) denCool--;
        if(isBaby()&&--motherLook<=0) {motherLook=40;findMother();}
    }
    void ease() {
        standO=stand;climbO=climb;curlO=curl;tailPuffO=tailPuff;fleeO=flee;runO=run;
        stand=approach(stand,flag(STANDING)?1:0,.08F);
        scentO=scent;
        scent=approach(scent,flag(SCENTING)?1:0,.2F);
        climb=approach(climb,flag(CLIMBING)?1:0,.15F);
        curl=approach(curl,flag(CURLED)?1:0,.05F);
        tailPuff=approach(tailPuff,flag(ALARMED)?1:0,.10F);
        double speed=Math.sqrt(getDeltaMovement().horizontalDistanceSqr());
        flee=approach(flee,flag(ALARMED)&&speed>.12?1:0,.12F);
        run=(run+(float)(speed*(flag(CLIMBING)?.9:1.6)))%1F;
        downO=down;chaseO=chase;eatO=eat;
        var d=doing();
        down=approach(down,flag(CLIMBING)&&flag(HEAD_DOWN)?1:0,.15F);
        chase=approach(chase,(flag(ALARMED)&&speed>.12)||d==MobBehaviour.Doing.CHASE?1:0,.12F);
        eat=approach(eat,d==MobBehaviour.Doing.SCAVENGE||d==MobBehaviour.Doing.BROWSE?1:0,.10F);
    }
    private static float approach(float value,float target,float rate) {return value+Math.clamp(target-value,-rate,rate);}

    // ---------------------------------------------------------------- the kit and its mother

    /** The mother a kit follows: the sable it was born to (remembered by its UUID across a save), else the nearest adult within 16. */
    void findMother() {
        if(mother!=null&&mother.isAlive()&&!mother.isBaby()&&distanceToSqr(mother)<48*48) return;
        mother=null;
        AABB box=getBoundingBox().inflate(24,8,24);
        double best=Double.MAX_VALUE;
        for(Sable s:level().getEntitiesOfClass(Sable.class,box,s->s!=this&&s.isAlive()&&!s.isBaby())) {
            boolean hers=motherId!=null&&motherId.equals(s.getUUID());
            double d=hers?-1:distanceToSqr(s);
            if(hers||d<16*16&&d<best) {best=d;mother=s;if(hers) break;}
        }
    }
    LivingEntity motherNow() {return isBaby()?mother:null;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var kit=SmallFaunaContent.SABLE.create(level,EntitySpawnReason.BREEDING);
        if(kit!=null) kit.motherId=getUUID();
        return kit;
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?KIT:super.getDefaultDimensions(pose);}

    // ---------------------------------------------------------------- hurting, voices

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {
            setAlarm(true);
            long now=level.getGameTime();
            // Cornered or struck it hisses, with the tail puffed (the flag rides the alarm).
            if(now-lastHiss>=HISS_GAP) {lastHiss=now;playSound(hissSound(),.7F,.95F+random.nextFloat()*.16F);}
        }
        return hurt;
    }
    /** VOICES (2.0.7): {@code AtmosphereContent.voice("sable",part)}. */
    public SoundEvent chuckleSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("sable","chuckle");}
    public SoundEvent hissSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("sable","hiss");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return org.realisticworldgen.fabric.AtmosphereContent.voice("sable","hurt");}
    @Override protected SoundEvent getDeathSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("sable","death");}
    /** Silent at ease: its only unprompted voice is the chuckle of a stand (2.0.7). */
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected float getSoundVolume() {return .6F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}

    // ---------------------------------------------------------------- where it lives

    /** The spawn rule on its parts, pure: the planet model's {@code sableColumn}, a standing trunk near, no other sable close. */
    public static boolean spawnAllowed(boolean sableColumn,boolean trunkNear,boolean sableNear) {
        return sableColumn&&trunkNear&&!sableNear;
    }
    public static boolean checkSpawnRules(EntityType<Sable> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.SPAWNER) return true;
        var planet=MobSpawns.planet(level);
        if(planet==null||!MobSpawns.sableColumn(planet,pos.getX(),pos.getZ())) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolid()) return false;
        // At chunk generation the spawn step may read only its own chunk; in play, the whole ring (the glider's rule).
        boolean trunk=Trees.trunkNear(level,pos,8,6,level instanceof net.minecraft.server.level.WorldGenRegion)!=null;
        boolean near=!(level instanceof net.minecraft.server.level.WorldGenRegion)
                &&!level.getEntitiesOfClass(Sable.class,new AABB(pos).inflate(APART)).isEmpty();
        return spawnAllowed(true,trunk,near);
    }

    // ---------------------------------------------------------------- saving

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        output.putLong("LastHunt",lastHunt);
        output.putLong("LastFeed",lastFeed);
        if(followed!=null&&followUntil>level().getGameTime()&&trustOf(followed)>=TRUST_FULL) {
            output.putString("Followed",followed.toString());
            output.putLong("FollowUntil",followUntil);
        }
        if(den!=null) {output.putInt("DenX",den.getX());output.putInt("DenY",den.getY());output.putInt("DenZ",den.getZ());}
        if(motherId!=null) output.putString("Mother",motherId.toString());
        var list=output.childrenList("Trust");
        for(Map.Entry<UUID,Integer> e:trust.entrySet()) {
            var child=list.addChild();
            child.putString("Face",e.getKey().toString());
            child.putInt("Feeds",e.getValue());
        }
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        // A saved sable without a coat tag still owns its original UUID result.
        freshCoat=false;
        super.readAdditionalSaveData(input);
        mind().load(input);
        lastHunt=input.getLongOr("LastHunt",-SableGoals.Hunt.EVERY);
        den=input.getInt("DenY").isPresent()?new BlockPos(input.getIntOr("DenX",0),input.getIntOr("DenY",0),input.getIntOr("DenZ",0)):null;
        try {motherId=input.getString("Mother").map(UUID::fromString).orElse(null);}
        catch(IllegalArgumentException malformed) {motherId=null;}
        trust.clear();
        for(var child:input.childrenListOrEmpty("Trust")) {
            try {trust.put(UUID.fromString(child.getStringOr("Face","")),Math.clamp(child.getIntOr("Feeds",0),0,TRUST_FULL));}
            catch(IllegalArgumentException malformed) {/* a face that cannot be read is a face forgotten */}
        }
        while(trust.size()>TRUST_FACES) trust.remove(trust.keySet().iterator().next());
        long now=level().getGameTime();
        lastFeed=Math.min(now,input.getLongOr("LastFeed",-FEED_GAP));
        followed=null;
        followUntil=Math.min(now+FOLLOWS_FOR,input.getLongOr("FollowUntil",0));
        if(followUntil>now) {
            try {
                var id=UUID.fromString(input.getStringOr("Followed",""));
                if(trustOf(id)>=TRUST_FULL)followed=id;
            } catch(IllegalArgumentException ignored) {}
        }
        alarm=0;setFlag(ALARMED,false);
    }

    /** Test seam: the trust table as a list of ids, oldest first. */
    List<UUID> faceIds() {return List.copyOf(trust.keySet());}
}
