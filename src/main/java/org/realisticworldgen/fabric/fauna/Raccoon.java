package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.CrayfishContent;
import org.realisticworldgen.fabric.mob.DabbleGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.HomeRestGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.OtterPrey;
import org.realisticworldgen.fabric.mob.StrikeGoal;
import org.realisticworldgen.fabric.mob.TradeRatGoal;
import org.realisticworldgen.fabric.mob.WildPrey;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** MORE FAUNA MF-B4 (raccoon.md 5 to 9). THE RACCOON: a night animal of the wooded bank, cat-sized (.3 x .4, hunch and ringed tail).
 *  It FEELS in one-block-deep water at a bank lip while it looks away, GRABS a crayfish that becomes the real {@code raw_crayfish}
 *  in its hands, DOUSES it and EATS it sitting up ({@link DabbleGoal}); it takes ONE dropped piece of FOOD (never a named stack,
 *  never a tool) the same way ({@link TradeRatGoal}); a sleeper by day wakes for food within {@link #WAKE_RADIUS} blocks.
 *
 *  <ul>
 *  <li>Float, wary, follow-mother (kits), {@link BankStrike}, {@link DabbleGoal}, food pickup, rest at the den by day,
 *      {@link RaccoonClimb}, stroll, look at a player and look around.</li>
 *  <li>SATED: three meals (a crayfish, an earthworm, a pond snail, any dropped piece each count one) and no pickup, strike or feel for
 *      {@link DabbleGoal#SATED_TICKS} (6000) ticks.</li>
 *  <li>It NEVER attacks. Hit, it hisses (back arched, 15 ticks) and runs.</li>
 *  <li>Kits: a stocked group is one in three a mother with up to two kits ({@link KitGroup}); a kit is .5 scale, follows her, never
 *      strikes, and grows up after {@link #KIT_TICKS}.</li>
 *  </ul>
 *  Block changes: none.
 *
 *  <h2>The render contract</h2>
 *  {@link #pose()} (the {@link Pose} enum, one name for each state of {@code RaccoonRenderState.State}), {@link #strike()} (0 rest,
 *  .5 the aim, 1 the grab), {@link #individual()}, {@link #isKit()}, and the hand item (vanilla equipment sync). */
public final class Raccoon extends PathfinderMob implements Mind.Holder,TradeRatGoal.Trader,DabbleGoal.Dabbler {
    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(Raccoon.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> STRIKE=SynchedEntityData.defineId(Raccoon.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> KIT=SynchedEntityData.defineId(Raccoon.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> TREE=SynchedEntityData.defineId(Raccoon.class,EntityDataSerializers.LONG);

    /** Every state the model draws; the client's {@code RaccoonRenderState.State} has the same names. */
    public enum Pose {IDLE,WALK,RUN,SWIM,SNIFF,FEEL,STRIKE,DOUSE,EAT,ALERT,HISS,SLEEP}

    /** The hitbox (rule Z: a low body, rump .375 + .025). */
    public static final float WIDTH=.3F,HEIGHT=.4F;
    public static final double MAX_HEALTH=10,MOVEMENT_SPEED=.24;
    /** A sleeper wakes for wanted food this near and no nearer than this to be left asleep; looked for every {@link #WAKE_EVERY} ticks. */
    public static final double WAKE_RADIUS=4;
    public static final int WAKE_EVERY=40,AWAKE_FOR=200;
    /** The hiss lasts this many ticks; a kit grows up after this many (two days). */
    public static final int HISS_TICKS=15,KIT_TICKS=48000;
    /** The chance a stocked group of two or more is a mother with kits (one in three), and the most kits she has. */
    public static final float MOTHER_CHANCE=1F/3F;
    public static final int MOST_KITS=2;
    /** The thermal line under which a raccoon does not live (the boreal bank). */
    public static final double THERMAL_MIN=MobSpawns.BOREAL_GONE;

    /** The food a raccoon takes, besides the item tag {@code realistic_worldgen:raccoon_food} and every raw fish the otter carries: the
     *  tag's own vanilla entries, so the pickup also works where tags are not loaded (a unit test). A test pins this to the tag file. */
    public static final Set<Item> FOOD=Set.of(Items.APPLE,Items.SWEET_BERRIES,Items.GLOW_BERRIES,Items.MELON_SLICE,Items.CARROT,
            Items.POTATO,Items.BEETROOT,Items.BREAD,Items.COOKIE,Items.EGG,Items.COD,Items.SALMON,Items.COOKED_COD,Items.COOKED_SALMON,
            Items.CHICKEN,Items.RABBIT,Items.BEEF,Items.PORKCHOP,Items.MUTTON);

    private Mind mind;
    private RaccoonClimb tree;
    private final DabbleGoal.Meals meals=new DabbleGoal.Meals();
    private DabbleGoal.Mode mode=DabbleGoal.Mode.NONE;
    private float strike;
    private long hissUntil,wokenUntil;
    private int wakeLook,kitAge,sniffLeft,sniffIn=60;
    private UUID mother;

    public Raccoon(EntityType<? extends Raccoon> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.LAVA,-1);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.FIRE,-1);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,16).add(Attributes.STEP_HEIGHT,1.0);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.RACCOON,random);return mind;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** What it takes off the ground: food only. Never a named stack, never a tool or a pufferfish; an item of the tag, one of
     *  {@link #FOOD}, or a raw fish or crayfish the otter would carry. */
    public static boolean wantsFood(ItemStack stack) {
        if(stack.isEmpty()||stack.has(DataComponents.CUSTOM_NAME)) return false;
        return stack.is(RaccoonContent.RACCOON_FOOD)||FOOD.contains(stack.getItem())||stack.is(CrayfishContent.COOKED_CRAYFISH)
                ||OtterPrey.isMeal(stack);
    }
    /** Whether a sleeper wakes: a wanted item lies within {@link #WAKE_RADIUS} of it. */
    public static boolean wakesFor(Vec3 from,List<TradeRatGoal.Candidate> items) {
        return TradeRatGoal.pick(from,items,WAKE_RADIUS,Raccoon::wantsFood)>=0;
    }
    /** The footing of the grab: the hunter on land, at a lip, not swimming; the prey within reach of a lunge, on land (a block up or
     *  down) or in water one deep whose bed lies one block under the hunter's feet. */
    public static boolean bankFooting(boolean hunterSwimming,boolean atLip,boolean preyInWater,int preyBelowFeet,int preyWaterDepth,
                                      double distance) {
        if(hunterSwimming||!atLip||distance>BankStrike.GRAB_REACH) return false;
        if(preyInWater) return preyWaterDepth==1&&preyBelowFeet==1;
        return Math.abs(preyBelowFeet)<=1;
    }
    /** Whether a thermal value is warm enough for a raccoon's bank. */
    public static boolean raccoonBank(boolean otterBank,double thermal) {return otterBank&&thermal>THERMAL_MIN;}
    /** The pose from what the animal is doing. First match wins. */
    public static Pose poseOf(boolean hissing,boolean asleep,DabbleGoal.Mode mode,float strike,boolean swimming,boolean alert,
                              double speed,boolean fleeing,boolean sniffing) {
        if(hissing) return Pose.HISS;
        if(asleep) return Pose.SLEEP;
        if(mode==DabbleGoal.Mode.EAT) return Pose.EAT;
        if(mode==DabbleGoal.Mode.DOUSE) return Pose.DOUSE;
        if(strike>0F) return Pose.STRIKE;
        if(mode==DabbleGoal.Mode.FEEL) return Pose.FEEL;
        if(swimming) return Pose.SWIM;
        if(speed>.03) return fleeing?Pose.RUN:sniffing?Pose.SNIFF:Pose.WALK;
        return alert?Pose.ALERT:Pose.IDLE;
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,(byte)Pose.IDLE.ordinal());
        data.define(STRIKE,(byte)0);
        data.define(KIT,false);
        data.define(TREE,-1L);
    }
    public Pose pose() {return Pose.values()[Math.clamp(entityData.get(POSE),0,Pose.values().length-1)];}
    /** 0 rest, .5 the aim, 1 the grab. */
    public float strike() {return entityData.get(STRIKE)/100F;}
    public boolean isKit() {return entityData.get(KIT);}
    /** Start tick and horizontal direction in the low two bits. The visit is transient. */
    public long treeVisit() {return entityData.get(TREE);}
    void treeVisit(long stamp) {entityData.set(TREE,stamp);}
    boolean freeToClimb() {
        return !isKit()&&isAlive()&&!isNoAi()&&!mayBeLeashed()&&!isPassenger()&&!isVehicle()&&!isInWater()
                &&hasPose(net.minecraft.world.entity.Pose.STANDING)&&!isSleeping()
                &&!isInLava()&&!isOnFire()&&hurtTime==0&&tickCount>=hissUntil&&getTarget()==null
                &&held().isEmpty()&&mode==DabbleGoal.Mode.NONE&&strike==0&&mind().fear()<.2F&&nightActive();
    }
    @Override public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    private double individualD() {return individual();}
    public DabbleGoal.Meals meals() {return meals;}
    public UUID mother() {return mother;}

    public void setKit(boolean kit) {
        entityData.set(KIT,kit);
        var scale=getAttribute(Attributes.SCALE);
        if(scale!=null) scale.setBaseValue(kit?.5:1.0);
    }
    /** The kits of a stocked group: the first member is the mother, the next up to {@link #MOST_KITS} her kits. A group of one never has a
     *  kit. */
    public static final class KitGroup implements SpawnGroupData {
        public final boolean withKits;
        public UUID mother;
        public int kits;
        public KitGroup(boolean withKits) {this.withKits=withKits;}
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        KitGroup kitGroup=group instanceof KitGroup g?g:new KitGroup(random.nextFloat()<MOTHER_CHANCE);
        if(kitGroup.withKits&&kitGroup.mother!=null&&kitGroup.kits<MOST_KITS) {
            kitGroup.kits++;
            mother=kitGroup.mother;
            setKit(true);
        } else {
            if(kitGroup.mother==null) kitGroup.mother=getUUID();
            setKit(false);
        }
        super.finalizeSpawn(level,difficulty,reason,kitGroup);
        return kitGroup;
    }

    // ---------------------------------------------------------------- the Dabbler, the Trader

    @Override public ItemStack held() {return getItemBySlot(EquipmentSlot.MAINHAND);}
    @Override public boolean acceptsFood(ItemStack stack) {return wantsFood(stack);}
    @Override public ItemStack carried() {return held();}
    @Override public void carry(ItemStack stack) {setItemSlot(EquipmentSlot.MAINHAND,stack);}
    /** The item in the hands is finished: it is gone, and it counts as a meal. */
    @Override public void eaten(ItemStack item) {
        if(item!=held()||!wantsFood(item)) return;
        carry(item.getCount()==1?ItemStack.EMPTY:item.copyWithCount(item.getCount()-1));
        meal(OtterPrey.isMeal(item)?.5F:.3F);
    }
    /** One meal: it feeds the mind, and the third is the last for a quarter of a day. */
    void meal(float share) {
        meals.meal(level().getGameTime());
        mind().ate(blockPosition(),share);
    }
    @Override public boolean sated(long now) {return meals.sated(now);}
    @Override public boolean hungry() {return hungerOverride!=null?hungerOverride:mind().hunger()>=.25F;}
    private Boolean hungerOverride;
    /** Test seam: pins hungry or not hungry (the mind's hunger is random at birth). */
    void hungerForTest(Boolean hungry) {hungerOverride=hungry;}
    @Override public void mode(DabbleGoal.Mode mode) {this.mode=mode;}
    @Override public BlockPos home() {return null;}

    /** The Mind's own hours: out at night. */
    public boolean nightActive() {return mind().awake(this)>=.99;}
    /** Awake: out at night, or woken by food near it. */
    @Override public boolean awake() {return nightActive()||level().getGameTime()<wokenUntil;}
    /** The sleeper's own check, every {@link #WAKE_EVERY} ticks and only asleep, in one box of {@link #WAKE_RADIUS}. */
    private void wakeCheck() {
        if(--wakeLook>0||nightActive()||!held().isEmpty()||meals.sated(level().getGameTime())) return;
        wakeLook=WAKE_EVERY;
        var items=level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,getBoundingBox().inflate(WAKE_RADIUS),
                net.minecraft.world.entity.item.ItemEntity::isAlive);
        var seen=items.stream().map(e->new TradeRatGoal.Candidate(e.position(),e.getItem(),e.isAlive(),false)).toList();
        if(wakesFor(position(),seen)) wokenUntil=level().getGameTime()+AWAKE_FOR;
    }
    public boolean sated() {return meals.sated(level().getGameTime());}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        // The Mind floor (Thinking, Surface, Choke), then the species goals. Priority 1 is the mind's fright: it stands up
        // (the ALERT pose) and then runs, simply away.
        Minds.wire(this,mind(),goalSelector).wary(1,1.4,null);
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new FollowMotherGoal(this,this::motherEntity,6,2.5,1.0,1.3));
        goalSelector.addGoal(3,new BankStrike(this));
        goalSelector.addGoal(4,new DabbleGoal(this,this,.9));
        goalSelector.addGoal(5,new TradeRatGoal(this,this,stack->held().isEmpty()&&!sated()&&!isKit()&&wantsFood(stack),1.0));
        goalSelector.addGoal(6,new HomeRestGoal(this,this::den,()->!awake(),this::individualD,.9));
        goalSelector.addGoal(7,tree=new RaccoonClimb(this));
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.8));
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,6));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }
    private BlockPos denPos;
    /** Its den spot: where it first stood (a claimed trunk foot is the stock's refinement; the spot is its own offset round it). */
    private BlockPos den() {return denPos;}
    public void setDen(BlockPos pos) {denPos=pos;}
    private LivingEntity motherEntity() {
        if(!isKit()||mother==null||!(level() instanceof ServerLevel server)) return null;
        return server.getEntity(mother) instanceof LivingEntity living&&living.isAlive()?living:null;
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    @SuppressWarnings("unchecked")
    <T extends net.minecraft.world.entity.ai.goal.Goal> T goalOf(Class<T> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return (T)wrapped.getGoal();
        return null;
    }
    List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) out.add(wrapped.getGoal().getClass().getSimpleName());
        return out;
    }

    /** The grab. Whether it may strike now: awake, hands empty, not sated, not a kit. */
    boolean canStrike() {
        return awake()&&held().isEmpty()&&!isKit()&&!meals.sated(level().getGameTime());
    }
    /** Fair prey: a wild animal (or a flat picture, which is no animal of anyone's). */
    boolean fairPrey(Entity prey) {return !(prey instanceof LivingEntity living)||WildPrey.ok(living);}

    /** THE GRAB. {@link StrikeGoal} with the two seams moved to the bank: it strikes from a lip at prey on land or in water one block
     *  deep, and what it takes goes into the hands, where {@link DabbleGoal} douses and eats it. */
    public static final class BankStrike extends StrikeGoal {
        /** How far a prey may be and still be in a lunge's reach (the lunge .8 plus the reach .45, a hitbox of .3 each). */
        public static final double GRAB_REACH=1.7;
        private final Raccoon raccoon;
        public BankStrike(Raccoon raccoon) {
            super(raccoon,raccoon::setStrike,raccoon::fairPrey);
            this.raccoon=raccoon;
        }
        @Override public boolean canUse() {return raccoon.canStrike()&&super.canUse();}
        @Override protected boolean footing(Entity target) {
            var level=mob.level();
            boolean atLip=DabbleGoal.isLip(level,mob.blockPosition());
            int depth=target.isInWater()?DabbleGoal.waterDepth(level,target.blockPosition()):0;
            return bankFooting(mob.isInWater(),atLip,target.isInWater(),mob.blockPosition().getY()-target.blockPosition().getY(),depth,
                    mob.distanceTo(target));
        }
        @Override protected void take(Entity target) {
            // A reload can fill the paws during a lunge. Recheck before removing prey or awarding a catch.
            if(!raccoon.isAlive()||target.level()!=raccoon.level()||!raccoon.canStrike()||!raccoon.fairPrey(target)) return;
            net.minecraft.world.item.ItemStack item=target instanceof LivingEntity living?OtterPrey.item(living):ItemStack.EMPTY;
            super.take(target);
            // A crayfish (or a raw fish) becomes its real item in the hands; a worm or a snail has none and is eaten whole.
            if(item.isEmpty()) raccoon.meal(.1F);
            else raccoon.carry(item);
        }
    }
    void setStrike(float amount) {
        strike=amount;
        byte b=(byte)Math.clamp(Math.round(amount*100F),0,100);
        if(entityData.get(STRIKE)!=b) entityData.set(STRIKE,b);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        serverTick();
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void serverTick() {
        if(tree!=null&&isNoAi()) tree.stop();
        if(denPos==null) denPos=blockPosition();
        wakeCheck();
        if(isKit()&&++kitAge>=KIT_TICKS) setKit(false);
        if(--sniffIn<=0) {
            sniffLeft=sniffLeft>0?0:30;
            sniffIn=sniffLeft>0?30:60+random.nextInt(120);
        } else if(sniffLeft>0) sniffLeft--;
        double speed=getDeltaMovement().horizontalDistance();
        boolean fleeing=mind().fear()>.5F;
        boolean alert=mind().fear()>.25F;
        var next=poseOf(tickCount<hissUntil,!awake()&&speed<.03&&mode==DabbleGoal.Mode.NONE,mode,strike,isInWater(),alert,speed,
                fleeing,sniffLeft>0);
        if(entityData.get(POSE)!=(byte)next.ordinal()) {
            // MF-V1: it chitters at food, on the take and while it douses.
            if(next==Pose.DOUSE||next==Pose.EAT) FaunaVoice.say(this,"raccoon","chitter",1F);
            entityData.set(POSE,(byte)next.ordinal());
        }
    }
    /** Test seam: the pose as the last tick wrote it. */
    public void setHissUntil(long tick) {hissUntil=tick;}
    public DabbleGoal.Mode mode() {return mode;}

    // ---------------------------------------------------------------- hurt, voices, death

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt) {
            hissUntil=tickCount+HISS_TICKS;
        }
        return hurt;
    }
    /** The mod's {@code mob.raccoon.<part>} sound, or {@code fallback} while MF-V1 has not registered it. */
    static SoundEvent voice(String part,SoundEvent fallback) {
        try {return org.realisticworldgen.fabric.AtmosphereContent.voice("raccoon",part);}
        catch(IllegalArgumentException notYet) {return fallback;}
    }
    /** MF-V1: a kit twitters, a mother churrs when a kit is near. */
    @Override protected SoundEvent getAmbientSound() {
        if(isKit()) return voice("kit.twitter",null);
        boolean kitNear=!level().getEntitiesOfClass(Raccoon.class,getBoundingBox().inflate(8),r->r!=this&&r.isKit()).isEmpty();
        return kitNear?voice("churr",null):null;
    }
    @Override protected SoundEvent getHurtSound(DamageSource source) {if(source.getEntity() instanceof net.minecraft.world.entity.player.Player) return voice("growl",SoundEvents.FOX_HURT);
        return voice(random.nextBoolean()?"hurt":"hiss",SoundEvents.FOX_HURT);}
    @Override protected SoundEvent getDeathSound() {return voice("death",SoundEvents.FOX_DEATH);}
    @Override protected float getSoundVolume() {return .4F;}
    /** What it carries falls where it dies, as a real item. */
    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean killedByPlayer) {
        super.dropCustomDeathLoot(level,source,killedByPlayer);
        if(!held().isEmpty()) {spawnAtLocation(level,held().copy());setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);}
    }

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down on a wooded bank in the temperate band; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Raccoon> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.SPAWNER) return true;
        return MobSpawns.onOtterBank(level,pos)&&warmEnough(level,pos);
    }
    private static boolean warmEnough(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&MobSpawns.thermal(planet,pos.getX(),pos.getZ())>THERMAL_MIN;
    }

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        output.putBoolean("Kit",isKit());
        output.putInt("KitAge",kitAge);
        output.putInt("Meals",meals.count());
        output.putLong("SatedUntil",meals.satedUntil()==Long.MIN_VALUE?-1L:meals.satedUntil());
        if(mother!=null) output.putString("Mother",mother.toString());
        if(denPos!=null) {output.putInt("DenX",denPos.getX());output.putInt("DenY",denPos.getY());output.putInt("DenZ",denPos.getZ());}
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
        entityData.set(KIT,input.getBooleanOr("Kit",false));
        kitAge=input.getIntOr("KitAge",0);
        long until=input.getLongOr("SatedUntil",-1L);
        meals.restore(input.getIntOr("Meals",0),until<0?Long.MIN_VALUE:until);
        var uuid=input.getStringOr("Mother","");
        try {mother=uuid.isEmpty()?null:UUID.fromString(uuid);} catch(IllegalArgumentException bad) {mother=null;}
        denPos=input.getInt("DenY").isPresent()?new BlockPos(input.getIntOr("DenX",0),input.getIntOr("DenY",0),input.getIntOr("DenZ",0)):null;
    }
}
