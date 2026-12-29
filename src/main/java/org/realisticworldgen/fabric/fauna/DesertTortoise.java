package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.NaturalSite;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.mob.TortoiseBurrow;
import org.realisticworldgen.fabric.mob.UseBurrowGoal;
import org.realisticworldgen.fabric.mob.WithdrawGoal;

import java.util.function.Predicate;

/** MORE FAUNA MF-B7 (design/more-fauna/desert_tortoise.md 4 to 6, 9). THE DESERT TORTOISE: a slow brown dome that plods between
 *  the wildflowers of warm dry scrub, digs a real burrow into a bank under a firm cap, goes into it for the night and the summer
 *  midday, brumates in it through a warm-band winter, and pulls its head and legs in when anything comes near.
 *
 *  <p>Its PURPOSE is what the burrow leaves behind: three roofed cells that are lizard cover by the lizard's own rule
 *  ({@code LizardMoves.isCover}), so a basking lizard that is frightened darts into a tortoise's hole. Nothing frozen is edited.
 *
 *  <p>Ten goals of its own ({@link #registerGoals}): float 0, withdraw 1 ({@link ShutGoal}: a player or a small hunter within 3, or
 *  any blow), use the burrow 2 ({@link UseBurrowGoal}), breed 3, tempt 4 (a cactus flower), dig a burrow 5
 *  ({@link DigBurrowGoal} with the TORTOISE shape and the world's gate), graze 6 (the ground left as it was; a patch held by one
 *  at a time), stroll 7, look at a player 8, look round 9.
 *
 *  <p>It never attacks. Nothing in the game eats it (the table has no line for it). Drops: none. The young is born at once from
 *  two fed adults (no eggs: a nest block is not needed).
 *
 *  <p>THE RENDER CONTRACT ({@link State}, {@link #state()}, {@link #phase()}, {@link #withdrawn()}, {@link #male()},
 *  {@link #individual()}): the install animates every state; {@code DesertTortoiseRenderState} carries them. */
public final class DesertTortoise extends Animal implements Mind.Holder,MobBehaviour.Withdraws,MobBehaviour.Keeps,MobBehaviour.Busy,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** Every state the model draws (design 9). */
    public enum State {IDLE,WALK,GRAZE,DIG,WITHDRAW,BURROW_REST,BRUMATE,SWIM}

    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(DesertTortoise.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(DesertTortoise.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> SHUT=SynchedEntityData.defineId(DesertTortoise.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(DesertTortoise.class,EntityDataSerializers.BOOLEAN);

    /** Hitbox (design 3): .28 wide, .25 tall; the juvenile is vanilla's age scale. */
    public static final float WIDE=.28F,TALL=.25F,EYES=.2F;
    /** Health, speed: a plod. */
    public static final double HEALTH=12,SPEED=.1;
    /** How near a player (not sneaking), a small hunter or anything it can see makes it shut, and how near a sneaking player. */
    public static final double SHY=3.0,SHY_SNEAKING=1.5;
    /** How long it stays shut once nothing is near, in the goal's own units (one tick of hold runs down by five): 100 to 200 ticks. */
    public static final int HOLD_MIN=500,HOLD_MAX=1000;
    /** The share of a blow that gets through the shell while it is shut (the pangolin's rule). */
    public static final float SHELL=.25F;
    /** The share of adults that are males (the gular horn). */
    public static final double MALES=.5;
    /** A juvenile: one group in three has one. */
    public static final int JUVENILE_ONE_IN=3;

    private Mind mind;
    private BlockPos burrow;
    private long lastDig=Long.MIN_VALUE;
    private ShutGoal shut;
    private int holdTicks;

    public DesertTortoise(EntityType<? extends DesertTortoise> type,Level level) {
        super(type,level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER,2F);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,HEALTH).add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.ARMOR,4.0).add(Attributes.FOLLOW_RANGE,10);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.DESERT_TORTOISE,random);return mind;}

    // ---------------------------------------------------------------- the goals

    /** The goals' priorities in one place, as the design lists them. */
    @Override protected void registerGoals() {
        holdTicks=HOLD_MIN+(int)(individual()*(HOLD_MAX-HOLD_MIN));
        shut=new ShutGoal(this,holdTicks);
        goalSelector.addGoal(0,new FloatGoal(this));
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,shut);
        goalSelector.addGoal(2,new UseBurrowGoal(this,this,this,.9,DesertTortoiseContent::reasonFor));
        goalSelector.addGoal(3,new BreedGoal(this,.8));
        goalSelector.addGoal(4,new TemptGoal(this,.9,this::isFood,false));
        goalSelector.addGoal(5,new DigBurrowGoal(this,this,this,.8,this::wantsToDig,DesertTortoiseContent::diggable,
                DigBurrowGoal.Shape.TORTOISE,site()));
        goalSelector.addGoal(6,new GrazeGoal(this,this,.6,this::hungry,DesertTortoiseContent::forage,this::grazed)
                .claim(LooseSpots.GRAZE,LooseSpots.GRAZE_CAPACITY));
        goalSelector.addGoal(7,new WaterAvoidingRandomStrollGoal(this,.6));
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,6));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }

    /** The shell: it shuts for a player within {@link #SHY} (a sneaking one within {@link #SHY_SNEAKING}), a small hunter within the
     *  same, and for any blow. */
    static final class ShutGoal extends WithdrawGoal {
        private boolean hit;
        ShutGoal(DesertTortoise tortoise,int hold) {
            super(tortoise,SHY,hold,tortoise::feared);
        }
        void hit() {hit=true;}
        @Override public boolean canUse() {
            if(hit) {hit=false;return true;}
            return super.canUse();
        }
    }
    /** What it shuts for: a player who is not a spectator (a sneaking one only close), or a small hunter of the ground. */
    boolean feared(Entity entity) {
        if(entity instanceof Player player) {
            if(player.isSpectator()) return false;
            return !player.isCrouching()||player.distanceToSqr(this)<=SHY_SNEAKING*SHY_SNEAKING;
        }
        return Minds.SMALL_HUNTERS.test(entity);
    }

    /** The world's say on a dig, once, with every cell: griefing, natural blocks, the chunk and day caps, one dig a day, and the
     *  book for the revert (design 5, "Block changes, all through NaturalSite"). */
    private DigBurrowGoal.Site site() {
        return new DigBurrowGoal.Site() {
        @Override public boolean begin(ServerLevel level,java.util.List<BlockPos> cells) {
            long now=level.getGameTime();
            if(lastDig!=Long.MIN_VALUE&&now-lastDig<TortoiseBurrow.DIG_EVERY) return false;
            var ledger=SiteLedger.of(level);
            var verdict=TortoiseBurrow.siteVerdict(NaturalSite.griefing(level),NaturalSite.loaded(level,cells.get(1)),
                    level::getBlockState,cells,ledger,now);
            if(!verdict.ok()) return false;
            TortoiseBurrow.count(ledger,cells.get(1),now);
            lastDig=now;
            return true;
        }
        @Override public void cut(ServerLevel level,BlockPos pos,net.minecraft.world.level.block.state.BlockState was) {
            TortoiseBurrow.book(SiteLedger.of(level),pos,was,level.getGameTime());
        }
        };
    }

    /** An adult that is neither stocked nor baby digs only with no burrow, only when it has no reason to be inside, and only after
     *  it has looked for an open one to adopt (design 5: "adopt before digging"). */
    private boolean wantsToDig() {
        return digsAfter(isBaby(),LandStock.stocked(this),burrow!=null,
                !isBaby()&&DesertTortoiseContent.reasonFor(this,false)!=null,
                ()->UseBurrowGoal.tryAdopt(this,this,UseBurrowGoal.ADOPT_RANGE));
    }
    /** PURE: whether it digs. Never a juvenile, a stocked body, one that keeps a burrow, or one with a reason to be inside; and only
     *  AFTER {@code adopts} (a look for an open burrow within reach, which keeps the one it finds) found none: adopt before digging. */
    public static boolean digsAfter(boolean baby,boolean stocked,boolean hasBurrow,boolean reasonToBeIn,java.util.function.BooleanSupplier adopts) {
        if(baby||stocked||hasBurrow||reasonToBeIn) return false;
        return !adopts.getAsBoolean();
    }
    private boolean hungry() {return mind().hunger()>.25F;}
    private void grazed(int worth) {
        mind().ate(null,Math.min(.4F,worth*.1F));
        FaunaVoice.say(this,"desert_tortoise","munch",1F);   // MF-V2: each graze bite is a dry crunch
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
        data.define(SHUT,false);
        data.define(MALE,false);
    }
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(entityData.get(DOING)!=(byte)doing.ordinal()) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),0,MobBehaviour.Doing.values().length-1)];
    }
    @Override public void setDoingPhase(float phase) {
        if(Math.abs(entityData.get(PHASE)-phase)>.01F) entityData.set(PHASE,phase);
    }
    /** 0 to 1 through the current piece of work. */
    public float phase() {return entityData.get(PHASE);}
    @Override public void setWithdrawn(boolean withdrawn) {
        if(entityData.get(SHUT)!=withdrawn) {
            // MF-V2: the air pushed out as the head goes in (the juvenile's is its own, smaller).
            if(withdrawn) FaunaVoice.say(this,"desert_tortoise",isBaby()?"young.hiss":"hiss",1F);
            entityData.set(SHUT,withdrawn);
        }
    }
    @Override public boolean withdrawn() {return entityData.get(SHUT);}
    /** The male carries the gular horn. */
    public boolean male() {return entityData.get(MALE);}
    /** 0 to 1 from the UUID: puts its breath, its look and its foreleg shift out of step with the next tortoise. */
    public float individual() {return individual(getUUID());}
    public static float individual(java.util.UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    @Override public BlockPos kept() {return burrow;}
    @Override public void keep(BlockPos pos) {burrow=pos;}

    /** The state the model draws, pure: shut first, then the winter sleep, the burrow rest, the dig, the bite, the water, the plod. */
    public static State stateOf(boolean withdrawn,MobBehaviour.Doing doing,boolean inWater,boolean moving) {
        if(withdrawn) return State.WITHDRAW;
        if(doing==MobBehaviour.Doing.SLEEP) return State.BRUMATE;
        if(doing==MobBehaviour.Doing.DEN) return State.BURROW_REST;
        if(doing==MobBehaviour.Doing.DIG) return State.DIG;
        if(doing==MobBehaviour.Doing.GRAZE) return State.GRAZE;
        if(inWater) return State.SWIM;
        return moving?State.WALK:State.IDLE;
    }
    public State state() {
        boolean moving=getDeltaMovement().horizontalDistanceSqr()>2.5e-5;
        return stateOf(withdrawn(),doing(),isInWater(),moving);
    }

    // ---------------------------------------------------------------- spawning, breeding, hurting

    /** R202. The column rule ({@link DesertTortoiseContent#scrubColumn}) and room to stand on dry ground. */
    public static boolean checkSpawnRules(EntityType<DesertTortoise> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return DesertTortoiseContent.inScrub(level,pos);
    }
    /** The group's data: whether one of its members is to be a juvenile (one group in three). */
    private static final class Group extends AgeableMob.AgeableMobGroupData {
        final boolean juvenile;
        boolean given;
        /** Vanilla's own random baby is off ({@code false}): the juvenile is this class's, one group in three. */
        Group(boolean juvenile) {super(false);this.juvenile=juvenile;}
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        Group group=data instanceof Group g?g:new Group(random.nextInt(JUVENILE_ONE_IN)==0);
        boolean natural=reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION;
        boolean first=!(data instanceof Group);
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        entityData.set(MALE,random.nextDouble()<MALES);
        // The second member of a group that is to have a juvenile is it.
        if(natural&&!first&&group.juvenile&&!group.given) {group.given=true;setBaby(true);}
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.CACTUS_FLOWER);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=DesertTortoiseContent.DESERT_TORTOISE.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) child.entityData.set(MALE,random.nextBoolean());
        LandStock.inherit(this,other,child);
        return child;
    }

    /** MF-V2 voices (desert_tortoise.md 8). The hiss is the withdrawal's and also its hurt sound: a blow on an open tortoise shuts it, and the
     *  shutting hisses ({@link #setWithdrawn}), so the hurt sound speaks only for a blow on one already shut (never two hisses for one blow). */
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {
        return withdrawn()?FaunaVoice.of("desert_tortoise",isBaby()?"young.hiss":"hiss"):null;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {
        return FaunaVoice.of("desert_tortoise",isBaby()?"young.hiss":"hiss");
    }
    /** The rare male grunt: a grown male in spring (local phase under a quarter of the year) with another grown male within 6, one roll in
     *  {@link #GRUNT_ROLLS}. No fight is built. Pure. */
    public static boolean gruntNow(boolean baby,boolean male,float localPhase,boolean rivalNear,int roll) {
        return !baby&&male&&rivalNear&&localPhase>=0F&&localPhase<.25F&&roll==0;
    }
    public static final int GRUNT_ROLLS=4;
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        if(isBaby()||!male()||level().isClientSide()) return null;
        boolean rival=!level().getEntitiesOfClass(DesertTortoise.class,getBoundingBox().inflate(6),
                t->t!=this&&t.isAlive()&&!t.isBaby()&&t.male()).isEmpty();
        return gruntNow(false,true,org.realisticworldgen.fabric.season.Seasons.localPhase(level(),blockPosition()),rival,random.nextInt(GRUNT_ROLLS))
                ?FaunaVoice.of("desert_tortoise","grunt"):null;
    }

    /** The shell takes a quarter of a blow while it is shut; any blow on an open one shuts it. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean wasShut=withdrawn();
        boolean hurt=super.hurtServer(level,source,wasShut&&!source.isCreativePlayer()?amount*SHELL:amount);
        if(hurt&&isAlive()&&!wasShut&&shut!=null) shut.hit();
        return hurt;
    }
    @Override public void aiStep() {
        super.aiStep();
        // Shut, it does not travel: the shove of anything walking into it does not roll it across the scrub.
        if(withdrawn()&&!level().isClientSide()) setDeltaMovement(getDeltaMovement().multiply(.3,1,.3));
    }
    @Override public boolean isPushable() {return !withdrawn()&&super.isPushable();}
    @Override public boolean canBeLeashed() {return true;}

    /** The block it is shut in front of and stocked bodies' revert are the ledger's; here only its own: the day of its last dig. */
    public long lastDig() {return lastDig;}
    public int holdTicks() {return holdTicks;}

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        output.putBoolean("Male",male());
        output.putLong("LastDig",lastDig);
        if(burrow!=null) {output.putInt("BurrowX",burrow.getX());output.putInt("BurrowY",burrow.getY());output.putInt("BurrowZ",burrow.getZ());}
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        // A resident without a saved draw keeps its original shell.
        freshCoat=false;
        super.readAdditionalSaveData(input);
        mind().load(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        lastDig=input.getLongOr("LastDig",Long.MIN_VALUE);
        burrow=input.getInt("BurrowY").isPresent()?new BlockPos(input.getIntOr("BurrowX",0),input.getIntOr("BurrowY",0),input.getIntOr("BurrowZ",0)):null;
    }
}
