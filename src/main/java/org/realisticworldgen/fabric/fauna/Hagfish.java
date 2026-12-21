package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.realisticworldgen.fabric.BeaverForestry;
import org.realisticworldgen.fabric.mob.BedRefugeGoal;
import org.realisticworldgen.fabric.mob.CarcassGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;
import org.realisticworldgen.fabric.mob.StrikeBurst;

import java.util.EnumSet;
import java.util.function.Predicate;

/** MORE FAUNA MF-B14 (design/more-fauna/hagfish.md 4 to 9). THE HAGFISH: a pencil-thin, blind, jawless fish of the cold soft floor of the
 *  deep sea (.3 x .2 box, 6 health). It never attacks.
 *
 *  <ul>
 *  <li><b>Buries by day.</b> {@link BedRefugeGoal}: out of its hours (it is a night animal), or sated, it digs into the soft bed with only
 *      its snout showing.</li>
 *  <li><b>Crowds the dead.</b> {@link CarcassGoal}: a whale fall first, dropped food second, whatever the hour; the crowd spreads over claimed
 *      cells (no cell by more than 2); each mouthful heals 1, and after {@link HagfishRules#MEALS} it is sated for
 *      {@link HagfishRules#SATED_FOR} ticks. At a fall every 40th bite steps one flesh block on, at most 32 a day per fall, never with
 *      mobGriefing off ({@link HagfishRules#step}).</li>
 *  <li><b>Slimes when struck.</b> A strike with an attacker bursts slime ({@link StrikeBurst}, cooldown {@link HagfishRules#SLIME_COOLDOWN}):
 *      a cloud for the client, one slimeball from the loot table {@code gameplay/hagfish_slime}, a ten-tick shudder, a 40-tick knot, then
 *      {@link PanicGoal} and a bury. While the body is coated ({@link HagfishRules#FRESH_FOR}) a blow slips, halved.</li>
 *  <li><b>Wanders.</b> Short swims to a loose cell of the bed within 3 blocks.</li>
 *  </ul>
 *  Eaten by nothing ({@code FoodWeb.prey(HAGFISH,.20F,0F)}, no hunter lists it). Cheap: one gather scan every 20 ticks while it is not at
 *  food, no entity query of its own otherwise, particles on the client near a player only.
 *
 *  <h2>Render contract (hagfish.md 9)</h2>
 *  {@link #pose()} (one synced byte), {@link #buried()} (0..1, eased over 40 ticks), {@link #knot()} (0..1, the crossing's travel; feeding
 *  holds .6 to .8 as the brace), {@link #bite()} (0..1 from the gather goal's phase), {@link #wave()} (radians) and {@link #individual()}. */
public final class Hagfish extends AbstractFish implements Mind.Holder,SmallFauna,MobBehaviour.Busy,BedRefugeGoal.Hider,CarcassGoal.Feeder {
    /** What a model draws: lying on the bed in a loose S, buried to the snout, swimming, feeding at food, the shudder of a burst, tying
     *  the knot, fleeing, or flopping out of water. */
    public enum Pose {LIE,BURIED,SWIM,FEED,SLIME,KNOT,FLEE,FLOP}

    public static final double MAX_HEALTH=6D,MOVEMENT_SPEED=.5D;
    /** The speeds goals ask: gathering, wandering, running after the knot. */
    public static final double GATHER=1.0D,WANDER=.6D,RUN=1.6D;
    /** Ticks it is buried to the snout over (the model's ease). */
    public static final int BURY_TICKS=40;
    /** The wander's reach in blocks and its pause range in ticks. */
    public static final int WANDER_LOOK=3,WANDER_MIN=60,WANDER_MAX=160;

    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(Hagfish.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(Hagfish.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(Hagfish.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BURROW=SynchedEntityData.defineId(Hagfish.class,EntityDataSerializers.FLOAT);

    private boolean stocked;
    private Mind mind;
    private BlockPos kept;
    private BedRefugeGoal.Hiding hiding=BedRefugeGoal.Hiding.NONE;
    private final StrikeBurst burst=new StrikeBurst(HagfishRules.SLIME_COOLDOWN);
    private final HagfishRules.Meals meals=new HagfishRules.Meals();
    /** The game time of the last burst (never: {@link Long#MIN_VALUE}). */
    private long slimedAt=Long.MIN_VALUE;
    /** Client only, eased: buried 0..1, the knot's travel, the wave's phase, and each with last tick's value. */
    public float buried,buriedO,knot,knotO,wave,waveO;

    public Hagfish(EntityType<? extends Hagfish> type,Level level) {
        super(type,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return AbstractFish.createAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.HAGFISH,random);return mind;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    /** MISC removes beyond 128 blocks; a stocked body goes behind the player like a fish. */
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override public int getMaxSpawnClusterSize() {return 4;}

    // ---------------------------------------------------------------- goals

    /** Panic after the knot, not before: it ties its knot where it was struck. */
    private final class RunGoal extends PanicGoal {
        RunGoal() {super(Hagfish.this,RUN);}
        @Override public boolean canUse() {return !tying()&&super.canUse();}
    }
    /** Short swims to a loose cell of the bed (the base wander would pick any water). */
    private final class BedSwimGoal extends Goal {
        private BlockPos to;
        private int pause=WANDER_MIN+random.nextInt(WANDER_MAX-WANDER_MIN),give;
        BedSwimGoal() {setFlags(EnumSet.of(Flag.MOVE));}
        @Override public boolean canUse() {
            if(--pause>0||!isInWater()||tying()) return false;
            pause=WANDER_MIN+random.nextInt(WANDER_MAX-WANDER_MIN);
            var level=level();
            to=LooseSpots.bed(blockPosition(),WANDER_LOOK,random,col->bedCell(level,col),Spots.Claims.of(level),getUUID(),level.getGameTime());
            return to!=null;
        }
        @Override public boolean canContinueToUse() {return to!=null&&!getNavigation().isDone()&&give>0&&!tying();}
        @Override public void start() {
            give=200;
            getNavigation().moveTo(to.getX()+.5,to.getY()+.2,to.getZ()+.5,WANDER);
        }
        @Override public boolean requiresUpdateEveryTick() {return false;}
        @Override public void tick() {give--;}
        @Override public void stop() {to=null;getNavigation().stop();}
    }
    /** The bed cell of a column near {@code col}: water on a solid block, scanned a few cells either way from the fish's height. */
    static BlockPos bedCell(net.minecraft.world.level.LevelReader level,BlockPos col) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int dy=3;dy>=-6;dy--) {
            cursor.set(col.getX(),col.getY()+dy,col.getZ());
            if(BedRefugeGoal.bedCell(level,cursor)) return cursor.immutable();
        }
        return null;
    }
    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new RunGoal());
        goalSelector.addGoal(2,new CarcassGoal(this,this,GATHER));
        goalSelector.addGoal(3,new BedRefugeGoal(this,WANDER,8,40));
        goalSelector.addGoal(5,new BedSwimGoal());
    }

    /** Its goals (a test counts them and finds the gather and the burial). */
    public java.util.Set<net.minecraft.world.entity.ai.goal.WrappedGoal> goals() {return goalSelector.getAvailableGoals();}

    // ---------------------------------------------------------------- CarcassGoal.Feeder

    @Override public boolean hungry() {
        long now=level().getGameTime();
        return hurtTime==0&&!tying()&&!fleeing(now)&&!meals.sated(now);
    }
    private boolean fleeing(long now) {
        return getLastHurtByMob()!=null&&HagfishRules.since(slimedAt,now)<HagfishRules.BURST_TICKS+HagfishRules.KNOT_TICKS+160;
    }
    /** One mouthful: heal 1, count the meal, and at a fall maybe step a flesh block on. */
    @Override public void ate(ServerLevel level,BlockPos fall) {
        heal(1F);
        meals.eat(level.getGameTime());
        if(fall!=null) HagfishRules.step(level,fall,BeaverForestry.griefing(level),HagfishRules.capOf(level),level.getGameTime()/HagfishRules.DAY);
    }
    /** For a test and the render state: the meals eaten and the satiety clock. */
    public HagfishRules.Meals meals() {return meals;}

    // ---------------------------------------------------------------- BedRefugeGoal.Hider

    /** Its hours: awake at night and not sated. Food wakes it at any hour (the carcass goal does not ask). */
    @Override public boolean upAndAbout() {return hungry()&&mind().awake(this)>.5;}
    @Override public void setHiding(BedRefugeGoal.Hiding hiding) {this.hiding=hiding;}
    /** No block makes a refuge for it: it digs. */
    @Override public Predicate<BlockState> refuge() {return state->false;}
    @Override public void setBurrowing(float amount) {if(amount!=burrowed()) entityData.set(BURROW,amount);}
    @Override public float burrowed() {return entityData.get(BURROW);}
    @Override public boolean canBurrowInto(BlockState state) {return HagfishContent.soft(state);}
    @Override public BlockPos kept() {return kept;}
    @Override public void keep(BlockPos pos) {kept=pos;}

    // ---------------------------------------------------------------- MobBehaviour.Busy

    @Override public void setDoing(MobBehaviour.Doing doing) {if(doing()!=doing) entityData.set(DOING,(byte)doing.ordinal());}
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),(byte)0,(byte)(MobBehaviour.Doing.values().length-1))];
    }
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,phase);}

    // ---------------------------------------------------------------- the strike

    /** Pure: what a strike comes to. The blow is {@link HagfishRules#blow} of the slime as it stood BEFORE this strike; {@code burst} is
     *  whether this strike spends the cloud (an attacker, and the slime ready). */
    public record Strike(float damage,boolean burst) {}
    /** Decides a strike at {@code now} against the burst clock and the last burst; fires the clock if it spends the cloud. */
    public static Strike strike(StrikeBurst clock,long slimedAt,long now,boolean hasAttacker,float amount) {
        float damage=HagfishRules.blow(slimedAt,now,amount);
        return new Strike(damage,clock.fireOn(now,hasAttacker));
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        long now=level.getGameTime();
        var strike=strike(burst,slimedAt,now,source.getEntity()!=null,amount);
        if(!super.hurtServer(level,source,strike.damage())) {
            if(strike.burst()) burst.restore(Long.MIN_VALUE);   // the blow was refused: the cloud is not spent
            return false;
        }
        if(strike.burst()) {
            slimedAt=now;
            StrikeBurst.broadcast(this);
            playSound(WildlifeSounds.HAGFISH_SLIME,.5F,1.3F);
            rollSlime(level,source);
            getNavigation().stop();
        }
        return true;
    }
    /** The slimeball: one roll of {@code gameplay/hagfish_slime}. */
    private void rollSlime(ServerLevel level,DamageSource source) {
        var table=level.getServer().reloadableRegistries().getLootTable(HagfishContent.SLIME_LOOT);
        var params=new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY,this)
                .withParameter(LootContextParams.ORIGIN,position())
                .withParameter(LootContextParams.DAMAGE_SOURCE,source)
                .create(LootContextParamSets.ENTITY);
        for(ItemStack stack:table.getRandomItems(params)) spawnAtLocation(level,stack);
    }
    /** Whether it is still in the burst or the knot (it holds still; the run comes after). */
    boolean tying() {return HagfishRules.tying(slimedAt,level().getGameTime());}
    /** The game time of the last burst. */
    public long slimedAt() {return slimedAt;}
    public StrikeBurst slime() {return burst;}

    @Override public void handleEntityEvent(byte event) {
        if(StrikeBurst.onEvent(this,event,ParticleTypes.ITEM_SLIME,14)) return;
        super.handleEntityEvent(event);
    }

    // ---------------------------------------------------------------- the pose (server) and the render contract

    /** Pure: the pose from the state. */
    public static Pose poseOf(boolean inWater,long sinceBurst,boolean fleeing,boolean hidden,boolean feeding,boolean moving) {
        if(!inWater) return Pose.FLOP;
        if(sinceBurst<HagfishRules.BURST_TICKS) return Pose.SLIME;
        if(sinceBurst<HagfishRules.BURST_TICKS+HagfishRules.KNOT_TICKS) return Pose.KNOT;
        if(fleeing) return Pose.FLEE;
        if(hidden) return Pose.BURIED;
        if(feeding) return Pose.FEED;
        return moving?Pose.SWIM:Pose.LIE;
    }
    /** Pure: the knot's travel, tail (0) to head (1), from the ticks since the burst; feeding braces at .7. */
    public static float knotOf(long sinceBurst,boolean feeding) {
        long into=sinceBurst-HagfishRules.BURST_TICKS;
        if(into>=0&&into<HagfishRules.KNOT_TICKS) return into/(float)HagfishRules.KNOT_TICKS;
        return feeding?.7F:0F;
    }
    public Pose pose() {return Pose.values()[Math.clamp(entityData.get(POSE),(byte)0,(byte)(Pose.values().length-1))];}
    private void setPose(Pose pose) {if(pose()!=pose) entityData.set(POSE,(byte)pose.ordinal());}
    /** 0..1 from the UUID. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public float buried() {return buried;}
    public float buried(float partial) {return Mth.lerp(partial,buriedO,buried);}
    public float knot() {return knot;}
    public float knot(float partial) {return Mth.lerp(partial,knotO,knot);}
    public float bite() {return entityData.get(PHASE);}
    public float wave() {return wave;}
    public float wave(float partial) {return Mth.lerp(partial,waveO,wave);}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(POSE,(byte)Pose.LIE.ordinal());
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
        data.define(BURROW,0F);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        long now=level().getGameTime();
        // Burst and knot: it holds where it was struck.
        if(tying()) {
            getNavigation().stop();
            setDeltaMovement(getDeltaMovement().multiply(.1,.5,.1));
        }
        boolean feeding=doing()==MobBehaviour.Doing.SCAVENGE&&entityData.get(PHASE)>0;
        boolean hidden=hiding==BedRefugeGoal.Hiding.HIDE||burrowed()>=BedRefugeGoal.DIG_DEPTH*.5F;
        boolean fleeing=fleeing(now);
        boolean moving=getDeltaMovement().horizontalDistanceSqr()>2.5e-5;
        setPose(poseOf(isInWater(),HagfishRules.since(slimedAt,now),fleeing,hidden,feeding,moving));
    }
    /** The client eases the bury over {@link #BURY_TICKS} and the knot over its own timer, and runs the wave. */
    private void ease() {
        buriedO=buried;knotO=knot;waveO=wave;
        var pose=pose();
        float wantBuried=pose==Pose.BURIED?1F:0F;
        buried=Math.clamp(buried+Math.clamp(wantBuried-buried,-1F/BURY_TICKS,1F/BURY_TICKS),0F,1F);
        float wantKnot=pose==Pose.KNOT?1F:pose==Pose.FEED?.7F:0F;
        knot=Math.clamp(knot+Math.clamp(wantKnot-knot,-1F/HagfishRules.KNOT_TICKS,1F/HagfishRules.KNOT_TICKS*2),0F,1F);
        float rate=switch(pose) {case FLEE->.5F;case SWIM->.22F;case SLIME->.9F;case FLOP->.6F;case BURIED->.03F;default->.08F;};
        wave+=rate;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putLong("SlimeReadyAt",burst.readyAt());
        output.putLong("SlimedAt",slimedAt);
        output.putInt("Meals",meals.count());
        output.putLong("SatedUntil",meals.satedUntil());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        burst.restore(input.getLongOr("SlimeReadyAt",Long.MIN_VALUE));
        slimedAt=input.getLongOr("SlimedAt",Long.MIN_VALUE);
        meals.restore(input.getIntOr("Meals",0),input.getLongOr("SatedUntil",Long.MIN_VALUE));
    }

    // ---------------------------------------------------------------- sounds, bucket, placement

    @Override protected SoundEvent getFlopSound() {return WildlifeSounds.HAGFISH_FLOP;}
    @Override protected SoundEvent getSwimSound() {return WildlifeSounds.HAGFISH_SWIM;}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.HAGFISH_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.HAGFISH_DEATH;}
    @Override public ItemStack getBucketItemStack() {return new ItemStack(HagfishContent.BUCKET_OF_HAGFISH);}

    // Keep the same game-time deadlines as an unloaded fish. A bucket must neither refill nor restart the slime reward.
    @Override public void saveToBucketTag(ItemStack stack) {
        super.saveToBucketTag(stack);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,stack,tag->{
            tag.putLong("SlimeReadyAt",burst.readyAt());
            tag.putLong("SlimedAt",slimedAt);
            tag.putInt("Meals",meals.count());
            tag.putLong("SatedUntil",meals.satedUntil());
        });
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        long now=level().getGameTime();
        long last=tag.getLongOr("SlimedAt",Long.MIN_VALUE);
        // A future strike time would leave a fish stuck tying its knot.
        slimedAt=last>=0&&last<=now?last:Long.MIN_VALUE;
        burst.restore(Math.min(tag.getLongOr("SlimeReadyAt",Long.MIN_VALUE),now+HagfishRules.SLIME_COOLDOWN));
        meals.restore(Math.clamp(tag.getIntOr("Meals",0),0,HagfishRules.MEALS-1),
                Math.min(tag.getLongOr("SatedUntil",Long.MIN_VALUE),now+HagfishRules.SATED_FOR));
    }

    /** The stock counts the occupied bed cell toward the minimum depth. Use the same depth on vanilla terrain. */
    @Override public boolean checkSpawnRules(LevelAccessor level,EntitySpawnReason reason) {
        if(!super.checkSpawnRules(level,reason))return false;
        if(!(level instanceof ServerLevel server)||!SchoolingWater.vanilla(server,reason))return true;
        BlockPos pos=blockPosition();
        return SchoolingWater.band(server,pos,HagfishContent.WATER_OVER-1,0)&&server.getBlockState(pos.below()).isSolid();
    }

    /** Where a hagfish may be PLACED outside the stock: an egg, a command, a bucket anywhere in water. */
    public static boolean checkSpawnRules(EntityType<Hagfish> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }
}
