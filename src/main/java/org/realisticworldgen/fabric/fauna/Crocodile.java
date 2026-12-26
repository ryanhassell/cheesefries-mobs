package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.AmbushGoal;
import org.realisticworldgen.fabric.mob.BreathGoal;
import org.realisticworldgen.fabric.mob.DiveRhythm;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.LieStillGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.ScavengeGoal;
import org.realisticworldgen.fabric.mob.SwimControl;
import org.realisticworldgen.fabric.mob.TakeToWaterGoal;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.UUID;

/** BIG FAUNA BF-B8 (1.9). THE CROCODILE: an olive log on a sandbar that basks with its jaws open, slides into the water as a person comes near,
 *  lies in the shallows with only its eyes out, and takes an animal that comes to drink or a person who wades, after a tell it always shows.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>BASKS ({@link CrocodileBankGoal}): by day on a sand, gravel or mud bank by water, one crocodile to a cell; the jaws open after a minute.
 *      A person within 6 sends it back into the water at a run (SLIDE).</li>
 *  <li>LIES IN WAIT: in the water it holds the surface with its eyes out and nothing else ({@link #travelInWater}); {@link LieStillGoal} keeps
 *      it still for stretches.</li>
 *  <li>AMBUSHES ({@link AmbushGoal}): 20 ticks of tell (STALK: eyes-only, turned, a bubble V-wake, a hiss), then a 6-tick lunge of at most 3
 *      blocks. Never on Peaceful, at a boat, over a block onto land, at a tamed, named or leashed animal or a villager ({@code WildPrey}), or
 *      at a hatchling's say; it is sated for a day after a meal ({@link #SATED_FOR}); after a miss it goes deep.</li>
 *  <li>SCAVENGES: the meat a kill drops is its meal ({@code ScavengeGoal}).</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #tellSync()}, {@link #individual()} and the hatchling flag; the client reads them in
 *  {@code CrocodileRenderState}. */
public final class Crocodile extends Animal implements Mind.Holder,MobBehaviour.Busy,BreathGoal.Diver,AmbushGoal.Ambusher,CrocodileBankGoal.Basker {
    /** Every state the server decides (the crawl, the high walk and the swim stroke are read from the speed and the water on the client). */
    public enum Work {IDLE,SWIM,SUBMERGE,BASK,GAPE,SLIDE,STALK,LUNGE,EAT,STAND}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Crocodile.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> TELL=SynchedEntityData.defineId(Crocodile.class,EntityDataSerializers.INT);

    /** Hitbox (1.0): 1.45 x .45 (the Z3 low body: back .36 + .09); a hatchling is .2 of it. */
    public static final float WIDE=1.45F,TALL=.45F,EYES=.38F,HATCHLING=.2F;
    public static final double HEALTH=40,SPEED=.16,SWIM_TOP=.2,KNOCKBACK=.6,DAMAGE=6;
    /** A day of 24000 ticks: how long a meal sates it. */
    public static final long SATED_FOR=24000L;
    /** The widest and tallest animal it takes (a deer, a pig, a cow, a wolf; not a horse, a moose or a bear). */
    public static final float PREY_WIDE=1.1F,PREY_TALL=1.6F;
    /** The air it carries (a long dive) and refills, and the ticks a miss sends it deep and a slide shows. */
    public static final int MAX_AIR=6000,AIR_REFILL=40,DEEP_AFTER_MISS=60,SLIDE_SHOWN=50;

    private Mind mind;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private CrocodileBankGoal bank;
    private AmbushGoal ambush;
    private boolean diving,breathing,lunging;
    private int underSince,diveBudget,deep,slide;
    /** Game time of its last meal, or -1 (saved). */
    private long lastMeal=-1;

    public Crocodile(EntityType<? extends Crocodile> type,Level level) {
        super(type,level);
        moveControl=SwimControl.amphibious(this,85,12,SwimControl.factor(SWIM_TOP,SPEED));
        lookControl=new SwimControl.Look(this,10);
        setPathfindingMalus(PathType.WATER,0F);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK,.6)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.STEP_HEIGHT,1.0);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new AmphibiousPathNavigation(this,level);}

    /** The goal of this type the animal runs, or null (a seam for tests; the selector itself is protected). */
    @SuppressWarnings("unchecked")
    public <G extends Goal> G goal(Class<G> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return (G)wrapped.getGoal();
        return null;
    }
    /** How many goals it runs (a test holds the card's ceiling: ten of its own, and the three the mind wires). */
    public int goalCount() {return goalSelector.getAvailableGoals().size();}

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.CROCODILE,random);return mind;}

    /** Seven goals of its own: the breath, the ambush, the meat, the bank, the way back to the water, the lying still, a swim and a look round. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new BreathGoal(this,this,1.0));
        Minds.wire(this,mind(),goalSelector);
        ambush=new AmbushGoal(this,this,Crocodile::takes);
        goalSelector.addGoal(1,new GuardHatchlings());
        goalSelector.addGoal(2,ambush);
        goalSelector.addGoal(2,new ScavengeGoal(this,1.0,32,false,
                ()->!isBaby()&&!sated(level().getGameTime()),()->{lastMeal=level().getGameTime();mind().ate(blockPosition(),.4F);}));
        bank=new CrocodileBankGoal(this,this,.9);
        goalSelector.addGoal(3,bank);
        goalSelector.addGoal(4,new TakeToWaterGoal(this,1.5,()->!isInWater()&&!bank.lying()));
        goalSelector.addGoal(5,new LieStillGoal(this,200,600,this::restless));
        goalSelector.addGoal(6,new RandomSwimmingGoal(this,.7,80) {
            @Override public boolean canUse() {return isInWater()&&super.canUse();}
        });
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    /** It lies still in the water for about three ticks in five of every minute, and never while out of it. */
    private boolean restless() {
        return !isInWater()||ambush!=null&&ambush.core().phase()!=AmbushGoal.Core.Phase.IDLE||Math.floorMod(tickCount+(int)(individual()*1200),1200)>=720;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(TELL,0);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** The synced tell number ({@link Tell#sync}): 0, or 1 plus the ticks the wind-up has run. */
    public int tellSync() {return entityData.get(TELL);}
    @Override public boolean hatchling() {return isBaby();}
    /** 0 to 1 from the UUID: puts the blink, the tail sway and the jaw gape out of step with the next one. */
    public float individual() {return individual(getUUID());}
    /** The tick (of {@link #tickCount}) the lunge state reached this side: the render's clock for the strike and the recovery, which the synced work byte alone cannot give. */
    private int lungeFrom=-1000;
    /** 0 to 1 through the {@link AmbushGoal#LUNGE_TICKS} of the lunge (the partial tick eased in); 1 (the recovery's rest) once they have run, so a work byte that outlasts the clock holds rest and never the tell. */
    public float lungeProgress(float partialTicks) {return LungeClock.progress(tickCount,lungeFrom,partialTicks);}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if(WORK.equals(accessor)&&work()==Work.LUNGE) lungeFrom=tickCount;
    }
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- pure rules

    /** Whether a meal at {@code lastMeal} (game time, -1 for none) still sates it at {@code now}. */
    public static boolean sated(long now,long lastMeal) {return lastMeal>=0&&now-lastMeal<SATED_FOR;}
    /** Whether an animal of this size is a size it takes. */
    public static boolean takes(float width,float height) {return width<=PREY_WIDE&&height<=PREY_TALL;}
    /** LF2-G0. The big animals the crocodile REFUSES when they are grown: the lion, the tiger, the gorilla and the komodo dragon (each is under
     *  its size gate, and none is prey to a river ambusher). A cub or any young of them may be taken. */
    public static final java.util.Set<String> ADULT_REFUSED=java.util.Set.of(FoodWeb.LION,FoodWeb.TIGER,FoodWeb.GORILLA,FoodWeb.KOMODO_DRAGON);
    /** Whether the crocodile refuses an animal of this type id: one of {@link #ADULT_REFUSED} that is not young. */
    public static boolean refuses(String typeId,boolean young) {return !young&&ADULT_REFUSED.contains(typeId);}
    private static boolean takes(LivingEntity e) {
        return !(e instanceof Crocodile)&&!refuses(FoodWeb.id(e),e.isBaby())&&takes(e.getBbWidth(),e.getBbHeight());
    }

    // ---------------------------------------------------------------- the Ambusher and Basker seams

    private boolean guarding;

    /** There is no parent or sex record for this species. Adults protect the
     * nearby brood by holding ground, without acquiring an attack target. */
    private final class GuardHatchlings extends Goal {
        private Crocodile young;
        private net.minecraft.world.entity.player.Player visitor;
        private long nextCheck;
        GuardHatchlings() {setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK));}

        @Override public boolean canUse() {
            if(isBaby()||level().getGameTime()<nextCheck)return false;
            nextCheck=level().getGameTime()+10;
            for(var c:level().getEntitiesOfClass(Crocodile.class,getBoundingBox().inflate(6),
                    e->e.isAlive()&&e.isBaby()&&distanceToSqr(e)<=36)) {
                var player=level().getNearestPlayer(getX(),getY(),getZ(),6,
                        e->e instanceof net.minecraft.world.entity.player.Player p&&p.isAlive()
                                &&!p.isCreative()&&!p.isSpectator()&&c.distanceToSqr(p)<=36&&hasLineOfSight(p));
                if(player==null)continue;
                young=c;
                visitor=player;
                return true;
            }
            return false;
        }
        @Override public boolean canContinueToUse() {
            return !isBaby()&&young.isAlive()&&young.isBaby()&&visitor.isAlive()
                    &&!visitor.isSpectator()&&!visitor.isCreative()&&distanceToSqr(young)<=49
                    &&distanceToSqr(visitor)<=49&&young.distanceToSqr(visitor)<=49&&hasLineOfSight(visitor);
        }
        @Override public void start() {
            getNavigation().stop();
            guarding=true;
            slide=0;
            hiss();
        }
        @Override public void tick() {
            getLookControl().setLookAt(visitor,30,30);
            turnTo(visitor);
        }
        @Override public void stop() {guarding=false;young=null;visitor=null;}
    }

    private void turnTo(LivingEntity target) {
        double dx=target.getX()-getX(),dz=target.getZ()-getZ();
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(),yaw,20));
        setYBodyRot(getYRot());
    }
    private long nextHiss;
    private void hiss() {
        long now=level().getGameTime();
        if(now<nextHiss)return;
        nextHiss=now+20;
        BigFaunaCall.CROCODILE_HISS.say(this);
    }
    @Override public void warning(LivingEntity target,boolean start) {
        if(start)hiss();
        turnTo(target);
    }

    @Override public void tellNow(Tell tell) {entityData.set(TELL,tell==null?0:tell.sync());}
    @Override public void lunging(boolean on) {
        if(on&&!lunging)BigFaunaCall.CROCODILE_SNAP.say(this);
        lunging=on;
    }
    @Override public void missed() {deep=DEEP_AFTER_MISS;}
    @Override public boolean sated(long now) {return sated(now,lastMeal);}
    @Override public void bank(boolean lying,boolean gaping) {}
    @Override public boolean busy() {return ambush!=null&&ambush.core().phase()!=AmbushGoal.Core.Phase.IDLE;}
    @Override public void slide() {slide=SLIDE_SHOWN;}
    public long lastMeal() {return lastMeal;}
    public void ateAt(long gameTime) {lastMeal=gameTime;}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}

    // ---------------------------------------------------------------- the swim and the breath

    @Override public int underSince() {return diving?underSince:-1;}
    @Override public int diveBudget() {return diveBudget;}
    @Override public boolean hunting() {return false;}
    @Override public void holdSurface(boolean hold) {breathing=hold;}
    @Override public int getMaxAirSupply() {return MAX_AIR;}
    @Override protected int increaseAirSupply(int air) {return Math.min(getMaxAirSupply(),air+AIR_REFILL);}
    @Override public boolean canBreatheUnderwater() {return false;}
    /** In the water it HOLDS THE SURFACE with the eyes {@link RiverOtter#EYE_OUT} out (eyes only), unless a miss sent it deep. */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        SwimControl.swimUnderRoof(this,input,0);
        if(deep>0&&!breathing) {
            var v=getDeltaMovement();
            if(v.y>-.05) setDeltaMovement(v.x,-.05,v.z);
            return;
        }
        double top=SwimControl.surfaceAbove(this,RiverOtter.SURFACE_REACH);
        if(Double.isNaN(top)) return;
        var v=getDeltaMovement();
        double target=RiverOtter.holdTarget(top,getEyeHeight());
        // Holding only the eyes above water pins a swimmer against a flush bank.
        // Let the same vertical controller lift the belly for the last step onto its basking spot.
        if(bank!=null&&horizontalCollision&&!breathing&&deep==0&&bank.haulingOut(top)) target=bank.point().y;
        setDeltaMovement(v.x,RiverOtter.holdVelocity(v.y,getY(),target),v.z);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(deep>0) deep--;
        if(slide>0) slide--;
        if(isUnderWater()) {
            if(!diving) {diving=true;underSince=tickCount;diveBudget=DiveRhythm.budget(random);}
        } else diving=false;
        entityData.set(WORK,(byte)decide().ordinal());
    }
    /** The state the model draws, decided in one place so two can never both be true. */
    private Work decide() {
        if(guarding)return Work.STAND;
        if(Tell.winding(entityData.get(TELL))) return Work.STALK;
        if(lunging) return Work.LUNGE;
        if(slide>0) return Work.SLIDE;
        if(doing==MobBehaviour.Doing.SCAVENGE) return Work.EAT;
        if(bank!=null&&bank.lying()) return bank.lyingTicks()>=CrocodileBankGoal.GAPE_AFTER?Work.GAPE:Work.BASK;
        if(isUnderWater()) return Work.SUBMERGE;
        if(isInWater()) return Work.SWIM;
        return Work.IDLE;
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The river rule ({@link CrocodileContent#crocRiverColumn}): a hot river or lake with a bank and deep water. */
    public static boolean checkSpawnRules(EntityType<Crocodile> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return CrocodileContent.onCrocRiver(level,pos);
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.CHICKEN)||stack.is(Items.COD);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=CrocodileContent.CROCODILE.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putLong("LastMeal",lastMeal);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        lastMeal=input.getLongOr("LastMeal",-1L);
        mind().load(input);
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    private static final EntityDimensions HATCHLING_BOX=EntityDimensions.scalable(WIDE*HATCHLING,TALL*HATCHLING).withEyeHeight(EYES*HATCHLING);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?HATCHLING_BOX:super.getDefaultDimensions(pose);}
}
