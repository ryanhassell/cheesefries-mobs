package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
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
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.Concealed;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.RabbitHunters;
import org.realisticworldgen.fabric.mob.RestGoal;
import org.realisticworldgen.fabric.mob.RoamGoal;
import org.realisticworldgen.fabric.mob.ScavengeGoal;
import org.realisticworldgen.fabric.season.SeasonRules;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.season.SeasonCoat;

import java.util.UUID;

/** MORE FAUNA MF-B5 (lynx.md). THE EURASIAN LYNX: the taiga's ambush hunter. It lies flat in claimed cover, a rabbit or a squirrel
 *  hops close, and it rushes out; the prey usually bolts, and the lynx gives up fast. When it does catch one it eats it where it
 *  fell, walks off, and leaves the hide on the forest floor.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>HUNTS ({@link LynxGoals.Hunt}): cover, the wait, the short rush, the meal; sated a day after a rabbit or a hare, half a day
 *      after a squirrel (counted from the KILL).</li>
 *  <li>HIDES FOR REAL: while it lies in cover it is {@link Concealed} (a mind-driven prey sees it only within 3 blocks), and a vanilla
 *      rabbit's sight of it is {@link RabbitHunters#seenAt} (moving 8, stalking 5, crouched 3).</li>
 *  <li>SCAVENGES meat when hungry, DRINKS, RESTS in a day bed, FLEES wolves and the bear, and is wary of a person.</li>
 *  <li>NEVER ATTACKS A PLAYER, on any difficulty. Hurt, it holds a HISS for {@link LynxGoals#HISS_TICKS} ticks, then runs. A raw
 *      rabbit in a hand makes a friend ({@code Mind.fedBy}); no taming, no breeding.</li>
 *  <li>THE COAT follows the LOCAL season ({@link #coatAt}): the winter coat from local phase {@link #WINTER_FROM} round to
 *      {@link #WINTER_UNTIL}, each lynx a little out of step, the far side of the equator half a year out, the summer coat when the
 *      seasons are off.</li>
 *  <li>A KITTEN follows its mother and lies down when she crouches. A vanilla biome pair is a mother and kitten.</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #winter()}, {@link #isBaby()} and {@link #individual()}; the client reads them in
 *  {@code LynxRenderState}. The animal is dark (no spawn, no stock, no egg in the tab) until its install lists it in
 *  {@code MoreFaunaContent.LIVE}. */
public final class Lynx extends Animal implements Mind.Holder,MobBehaviour.Busy,MobBehaviour.Keeps,MobBehaviour.Alarmable,Concealed,
        RabbitHunters.Stalker {
    /** Every state the model draws that the server decides (walk and trot are read from the speed on the client). */
    public enum Work {IDLE,STALK,CROUCH,RUSH,POUNCE,EAT,GROOM,REST,SLEEP,HISS,CALL}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Lynx.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> WINTER=SynchedEntityData.defineId(Lynx.class,EntityDataSerializers.BOOLEAN);

    /** Hitbox (design 3): .6 wide, .8 tall; a kitten is half. */
    public static final float WIDE=.6F,TALL=.8F,EYES=.62F,KITTEN_SCALE=.5F;
    public static final double HEALTH=14,SPEED=.30;
    /** No other adult lynx within this many blocks of a spawn (two keep one player box). */
    public static final int APART=32;
    /** The winter coat: local year phase from .70 round the new year to .12; each lynx shifted by up to {@link #COAT_JITTER}. */
    public static final double WINTER_FROM=.70,WINTER_UNTIL=.12,COAT_JITTER=.03;
    /** The rut call: local phase .85 to .99 (late winter), at dusk, rare. */
    public static final double CALL_FROM=.85,CALL_UNTIL=.99;
    /** One planet group in this many rolls a dependent. */
    public static final int KITTEN_ONE_IN=3;
    public static final int CALL_TICKS=40;

    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.LYNX,random);return mind;}
    private LynxGoals.Hunt hunt;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private BlockPos bed;
    private int alarm,hissLeft,callLeft,groomLeft,still,motherLook;
    private boolean crouched;
    private long lastKill=-1;
    private boolean lastKillSquirrel;
    private UUID motherId;
    private Lynx mother;

    public Lynx(EntityType<? extends Lynx> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.LEAVES,0);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.ATTACK_DAMAGE,3.0)
                .add(Attributes.FOLLOW_RANGE,24)
                .add(Attributes.STEP_HEIGHT,1.0)
                .add(Attributes.SAFE_FALL_DISTANCE,6.0);
    }

    /** Ten goals of its own beside the floor {@code Minds.wire} adds: the float, the wary flight, the hunt, the
     *  scavenge, the drink, the day bed, the kitten's follow and sidestep, a roam and a look round. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,1.4,null);
        hunt=new LynxGoals.Hunt(this);
        goalSelector.addGoal(2,hunt);
        goalSelector.addGoal(3,new ScavengeGoal(this,1.0,12,false,()->!isBaby()&&mind().wants(Mind.Need.HUNGER),null));
        wiring.drink(4,.9);
        goalSelector.addGoal(5,new RestGoal(this,this,this,.8,this::drowsy,this::disturbed,()->600+random.nextInt(1200),1200));
        goalSelector.addGoal(6,new FollowMotherGoal(this,this::motherNow,6,2.5,1.1,1.5)
                .recheckMother(adult->currentMother(adult)&&!mother.crouched));
        goalSelector.addGoal(6,new KittenStep());
        goalSelector.addGoal(7,new RoamGoal(this,.7,10,24,24.0,()->null,400,()->nearbyMother()==null));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    private boolean drowsy() {return !isBaby()&&mind().wants(Mind.Need.REST)&&(hunt==null||!hunt.running());}
    private boolean disturbed() {return getTarget()!=null||alarm>0||hissLeft>0||mind().fear()>.3F;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(WINTER,false);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** Whether it wears the winter coat now. */
    public boolean winter() {return entityData.get(WINTER);}
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next lynx. */
    public float individual() {return individual(getUUID());}
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- the coat

    /** The coat at a local year phase for a lynx with this offset (up to {@link #COAT_JITTER} either way); the summer coat when the
     *  seasons are off. Pure. */
    public static SeasonCoat.Coat coatAt(double localPhase,double offset,boolean seasons) {
        if(!seasons) return SeasonCoat.Coat.SUMMER;
        return SeasonCoat.inWindow(localPhase,offset,WINTER_FROM,WINTER_UNTIL)?SeasonCoat.Coat.WINTER:SeasonCoat.Coat.SUMMER;
    }
    /** The same at a season tick on one side of the equator: the south is half a year out. */
    public static SeasonCoat.Coat coatAtTick(long seasonTick,boolean southern,double offset,boolean seasons) {
        return coatAt(Seasons.localSeason(seasonTick,southern),offset,seasons);
    }
    /** This lynx's own offset, from its UUID: between minus and plus {@link #COAT_JITTER}. */
    public static double coatOffset(UUID id) {return (individual(id)-.5)*2*COAT_JITTER;}

    // ---------------------------------------------------------------- behaviour seams

    @Override public boolean concealed() {return crouched&&!isBaby();}
    /** Seen anyway from this close. */
    @Override public double seenWithin() {return RabbitHunters.CROUCHED_SEEN;}
    @Override public boolean stalking() {return hunt!=null&&hunt.stalking();}
    public void crouch(boolean on) {crouched=on;}
    public boolean hissing() {return hissLeft>0;}
    public long lastKill() {return lastKill;}
    public boolean lastKillSquirrel() {return lastKillSquirrel;}
    /** The raw rabbit drops during the killing hit. Leave earlier stacks and later player drops alone. */
    @Override public boolean doHurtTarget(ServerLevel level,Entity target) {
        if(!(target instanceof LivingEntity prey)||!LynxGoals.isPrey(this,prey))return false;
        var area=prey.getBoundingBox().inflate(.5);
        var before=level.getEntitiesOfClass(ItemEntity.class,area,i->LynxGoals.eaten(i.getItem().getItem()));
        boolean hit=super.doHurtTarget(level,target);
        if(hit&&!prey.isAlive()&&NaturalSite.griefing(level)) {
            for(var drop:level.getEntitiesOfClass(ItemEntity.class,area,i->LynxGoals.eaten(i.getItem().getItem()))) {
                if(before.contains(drop)||drop.getOwner()!=null||drop.getItem().getCount()!=1
                        ||!ItemStack.isSameItemSameComponents(drop.getItem(),Items.RABBIT.getDefaultInstance()))continue;
                drop.discard();
                break;
            }
        }
        return hit;
    }
    /** A kill: the sated clock starts now, for a day (a rabbit or a hare) or half of one (a squirrel). */
    public void killed(LivingEntity quarry) {
        lastKill=level().getGameTime();
        lastKillSquirrel=quarry!=null&&FoodWeb.SQUIRREL.equals(FoodWeb.id(quarry));
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,60);}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public BlockPos kept() {return bed;}
    @Override public void keep(BlockPos pos) {bed=pos;}

    // Use the family link already resolved by follow. No fresh search or path to keep after she springs.
    private boolean steppingBack;
    private final class KittenStep extends Goal {
        private Lynx adult;
        private int retryAt,left;
        KittenStep() {setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK));}

        private boolean ready(Lynx cat) {
            return cat!=null&&cat.crouched&&currentMother(cat)&&!cat.disturbed()
                    &&isAlive()&&!disturbed()&&!isNoAi()&&onGround()&&!isInWater()&&!isOnFire()
                    &&getLeashData()==null&&!isPassenger()&&!isVehicle()&&getNavigation().isDone();
        }
        @Override public boolean canUse() {
            if(tickCount<retryAt||!ready(mother)) return false;
            retryAt=tickCount+40;
            return LynxGoals.kittenStep(position(),mother.position(),mother.getYRot())!=null;
        }
        @Override public void start() {adult=mother;left=80;}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canContinueToUse() {return left>0&&ready(adult);}
        @Override public void tick() {
            if(!canContinueToUse()) {stop();return;}
            var next=LynxGoals.kittenStep(position(),adult.position(),adult.getYRot());
            if(next==null||!LynxGoals.clearStep(level(),position(),next,getBbWidth())) {stop();return;}
            left--;
            steppingBack=true;
            getMoveControl().setWantedPosition(next.x,next.y,next.z,.6);
        }
        @Override public void stop() {
            steppingBack=false;
            adult=null;
            left=0;
            retryAt=tickCount+80;
        }
    }

    /** A crouching mother keeps her kitten nearby but stops it walking up to her hiding place. */
    private Lynx motherNow() {
        var adult=nearbyMother();
        return adult!=null&&!adult.crouched?adult:null;
    }

    private boolean currentMother(LivingEntity adult) {
        if(!isBaby()||adult==null||adult!=mother||!adult.isAlive()||adult.isBaby()||adult.level()!=level()) return false;
        var known=motherId==null?null:level().getEntity(motherId);
        return known!=null?known==adult:level().getEntity(adult.getUUID())==adult;
    }

    private boolean lostMother(Entity adult) {
        if(adult==null) return false;
        var reason=adult.getRemovalReason();
        if(reason!=null) return reason.shouldDestroy();
        return adult.level()==level()&&(!(adult instanceof Lynx lynx)||lynx.isBaby()||!lynx.isAlive());
    }

    private Lynx nearbyMother() {
        if(!isBaby()||level().isClientSide()) {mother=null;return null;}
        if(motherId!=null) {
            // UUID lookup checks tracked entities only. A chunk boundary or transfer can hide a living parent.
            var known=level().getEntity(motherId);
            if(known instanceof Lynx adult&&adult.isAlive()&&!adult.isBaby()&&adult.level()==level()) {
                mother=adult;
                return getBoundingBox().inflate(24).intersects(adult.getBoundingBox())?adult:null;
            }
            boolean cached=mother!=null&&motherId.equals(mother.getUUID());
            if(motherId.equals(getUUID())||lostMother(known)||cached&&lostMother(mother)) {
                // A dead mother or invalid saved link allows permanent adoption.
                motherId=null;
                mother=null;
                motherLook=0;
            } else if(cached||motherLook==0) {
                mother=null;
                motherLook=tickCount+40;
            }
        }
        if(currentMother(mother)&&getBoundingBox().inflate(24).intersects(mother.getBoundingBox())) return mother;
        mother=null;
        if(tickCount<motherLook) return null;
        motherLook=tickCount+40;
        double best=Double.MAX_VALUE;
        for(var adult:level().getEntitiesOfClass(Lynx.class,getBoundingBox().inflate(24),l->!l.isBaby()&&l.isAlive())) {
            double d=adult.distanceToSqr(this);
            if(d<best) {best=d;mother=adult;}
        }
        // During a longer absence a nearby adult can help without replacing the saved mother.
        if(motherId==null&&mother!=null) motherId=mother.getUUID();
        return mother;
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(alarm>0) alarm--;
        mind().rest(doing==MobBehaviour.Doing.REST||doing==MobBehaviour.Doing.SLEEP);
        if(hissLeft>0) {
            hissLeft--;
            getNavigation().stop();
            setDeltaMovement(0,getDeltaMovement().y,0);
        }
        if(callLeft>0) callLeft--;
        if(tickCount%100==1) {
            boolean seasons=Seasons.serviceEnabled()&&level().getServer()!=null&&SeasonRules.effectsEnabled(level().getServer());
            var coat=coatAt(Seasons.localPhase(level(),blockPosition()),coatOffset(getUUID()),seasons);
            entityData.set(WINTER,coat==SeasonCoat.Coat.WINTER);
            // THE RUT CALL: late winter, at dusk, rare, a grown lynx that is not busy.
            if(!isBaby()&&callLeft==0&&hissLeft==0&&seasons&&(hunt==null||!hunt.running())) {
                double p=Seasons.localPhase(level(),blockPosition());
                float day=org.realisticworldgen.planet.Year.withinDay(level().getDefaultClockTime());
                if(p>=CALL_FROM&&p<CALL_UNTIL&&day>=.47F&&day<.62F&&random.nextInt(20)==0) {callLeft=CALL_TICKS;FaunaVoice.say(this,"lynx","call",1.6F);}
            }
        }
        // Idle life: after 200 still ticks it grooms for a spell.
        boolean moving=getDeltaMovement().horizontalDistanceSqr()>.0004;
        still=moving?0:still+1;
        if(groomLeft>0) groomLeft--;
        else if(still>200&&doing==MobBehaviour.Doing.IDLE&&(hunt==null||!hunt.running())) {groomLeft=60;still=0;}
        var work=workNow();
        entityData.set(WORK,(byte)work.ordinal());
        // MF-V1: over a kill it growls, low, when another animal comes within 4.
        if(work==Work.EAT&&tickCount%80==0&&!level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,getBoundingBox().inflate(4),
                e->e!=this&&e.isAlive()&&!(e instanceof Lynx)).isEmpty()) FaunaVoice.say(this,"lynx","growl",1F);
    }
    /** MF-V1 voices (lynx.md 8): the hurt sound is the hiss (the 10-tick tell), a kitten mews, a grown lynx is otherwise silent. */
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {return isBaby()?FaunaVoice.of("lynx","kitten.mew"):null;}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {return FaunaVoice.of("lynx","hiss");}

    private Work workNow() {
        if(hissLeft>0) return Work.HISS;
        if(mother!=null&&mother.crouched&&currentMother(mother)&&mother.distanceToSqr(this)<14*14&&!disturbed())
            return steppingBack?Work.IDLE:Work.CROUCH;
        if(crouched) return Work.CROUCH;
        if(hunt!=null&&hunt.running()&&hunt.phase()==LynxGoals.Hunt.Phase.CHASE) {
            var stage=hunt.stalk().stage();
            var quarry=hunt.stalk().quarry();
            if(stage==org.realisticworldgen.fabric.mob.StalkGoal.Stage.EAT) return Work.EAT;
            if(stage==org.realisticworldgen.fabric.mob.StalkGoal.Stage.RUSH)
                return quarry!=null&&quarry.distanceTo(this)<2.5?Work.POUNCE:Work.RUSH;
            if(stage==org.realisticworldgen.fabric.mob.StalkGoal.Stage.STALK) return Work.STALK;
        }
        if(callLeft>0) return Work.CALL;
        return switch(doing) {
            case REST->Work.REST;
            case SLEEP->Work.SLEEP;
            case GROOM->Work.GROOM;
            case SCAVENGE->Work.EAT;
            default->groomLeft>0?Work.GROOM:Work.IDLE;
        };
    }

    // ---------------------------------------------------------------- spawning, hurt, saving

    /** R202. The column rule ({@link LynxContent#lynxWoodColumn}), standing room, a standing trunk close by, and no other adult lynx
     *  within {@link #APART} (not read at chunk generation, where only the spawn's own chunk may be). */
    public static boolean checkSpawnRules(EntityType<Lynx> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.SPAWNER) return true;
        if(!LynxContent.onLynxGround(level,pos)) return false;
        if(level instanceof net.minecraft.server.level.WorldGenRegion) return true;
        return level.getEntitiesOfClass(Lynx.class,new net.minecraft.world.phys.AABB(pos).inflate(APART),l->!l.isBaby()).isEmpty();
    }
    /** The vanilla spawner places and counts each member. Suppress AgeableMob's independent baby roll. */
    private static final class WildFamily extends AgeableMobGroupData {
        final UUID motherId;
        WildFamily(UUID motherId) {super(false);this.motherId=motherId;}
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        boolean wild=reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION;
        if(wild&&!LandStock.stocked(this)&&MobSpawns.planet(level)==null) {
            if(data==null&&!isBaby()) data=new WildFamily(getUUID());
            var group=super.finalizeSpawn(level,difficulty,reason,data);
            if(group instanceof WildFamily family&&family.getGroupSize()==2&&!getUUID().equals(family.motherId)) {
                setBaby(true);
                motherId=family.motherId;
            }
            return group;
        }
        // Planet placements enforce adult separation. Custom stock also budgets dependents separately.
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        if(wild&&data==null&&!isBaby()&&kittenGroup(random)) {
            var kitten=LynxContent.LYNX.create(level.getLevel(),EntitySpawnReason.BREEDING);
            if(kitten!=null) {
                kitten.setBaby(true);
                kitten.snapTo(getX()+.6,getY(),getZ()+.6,random.nextFloat()*360F,0);
                kitten.motherId=getUUID();
                LandStock.inherit(this,this,kitten);
                if(!LandStock.deferYoung(this,kitten)&&YoungSite.place(level,reason,this,kitten,false))
                    level.addFreshEntityWithPassengers(kitten);
            }
        }
        return out;
    }
    /** One planet group in {@link #KITTEN_ONE_IN} requests a kitten. */
    public static boolean kittenGroup(RandomSource random) {return random.nextInt(KITTEN_ONE_IN)==0;}

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {setAlarm(true);hissLeft=LynxGoals.HISS_TICKS;}
        return hurt;
    }
    /** A raw rabbit in a hand makes a friend: it lets that player come closer. No taming, no breeding. */
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if(!held.is(Items.RABBIT)||isBaby()) return super.mobInteract(player,hand);
        if(level().isClientSide()) return InteractionResult.SUCCESS;
        held.consume(1,player);
        mind().fedBy(this,player);
        return InteractionResult.SUCCESS_SERVER;
    }
    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {return null;}

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        output.putLong("LastKill",lastKill);
        output.putBoolean("KillSquirrel",lastKillSquirrel);
        if(motherId!=null) output.putString("Mother",motherId.toString());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
        lastKill=input.getLongOr("LastKill",-1L);
        lastKillSquirrel=input.getBooleanOr("KillSquirrel",false);
        try {motherId=input.getString("Mother").map(UUID::fromString).orElse(null);}
        catch(IllegalArgumentException malformed) {motherId=null;}
        mother=null;motherLook=0;
        alarm=0;hissLeft=0;crouched=false;
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    private static final EntityDimensions KITTEN=EntityDimensions.scalable(WIDE*KITTEN_SCALE,TALL*KITTEN_SCALE).withEyeHeight(EYES*KITTEN_SCALE);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?KITTEN:super.getDefaultDimensions(pose);}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
}
