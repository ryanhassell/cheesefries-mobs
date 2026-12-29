package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.MuskOxSalt;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.HerdRingGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** R298. The musk ox of the patterned ground and the tundra.
 *
 *  ONE BEHAVIOUR IS THE WHOLE ANIMAL, and it is the ring. R298: "Threatened by a wolf or a player, the herd forms a
 *  defensive ring with its calves inside and its horns out, AND HOLDS IT RATHER THAN FLEEING." Every other decision
 *  here is made to serve that sentence:
 *
 *  <ul>
 *  <li>It does not flee. There is no panic goal on this animal at all -- not a slow one, not a short one. An animal
 *      with a flee goal flees, whatever else it has, because fleeing always wins a fright; taking the goal away is the
 *      only way to write "holds it rather than fleeing" and mean it.</li>
 *  <li>It STANDS at {@link #STAND} health and {@link #KNOCKBACK} knockback resistance, because a ring that can be
 *      shoved apart is not a ring. A wolf pushing on a grown musk ox moves nothing.</li>
 *  <li>It CHARGES what comes inside the ring. The ring is a threat and the threat is real: something that closes to
 *      {@link #HORNS} blocks of a displaying musk ox is put on the horns, through vanilla's own melee goal. Without
 *      this the ring is a pose and a pack presses it for ever; with it, a pack that presses too hard is hurt and
 *      leaves, which is R312's "gives up and leaves" with a reason behind it.</li>
 *  <li>Its calves are INSIDE, which is {@link HerdRingGoal}'s own arithmetic: the middle the ring is built round is the
 *      middle of the CALVES when something is coming, and the adults take stations on a circle round that facing
 *      outward. A herd with no calves rings on itself.</li>
 *  </ul>
 *
 *  What it gives a player (R302): coarse wool, which is the only wool in a country that has no sheep in it, and the
 *  ring itself -- a thing to walk up to, watch form, and think better of.
 *
 *  The pack reads it through {@link Herd}: {@link Herd.Answer#RING}, a {@link #stand()} of {@link #GROWN_STAND} that no
 *  pack of wolves will commit to, and a {@link #holding()} that tells a pack its calves are out of reach. */
public final class MuskOx extends Animal implements Herd,MobBehaviour.Displays,MobBehaviour.Alarmable {
    /** Sent to the client so the ring is drawn as a ring: the head drops, the horns come round, and the animal plants
     *  itself. One byte, because it is one number. */
    private static final EntityDataAccessor<Byte> RING=SynchedEntityData.defineId(MuskOx.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> GRAZE=SynchedEntityData.defineId(MuskOx.class,EntityDataSerializers.BYTE);
    /** Whether it is on the horns, sent because the model draws the charge -- head down, braced, the heavy trot -- and a
     *  client cannot see the countdown that decides it. Unsent, no client ever drew a charge. */
    private static final EntityDataAccessor<Boolean> CHARGE=SynchedEntityData.defineId(MuskOx.class,EntityDataSerializers.BOOLEAN);

    /** What a grown one has and how hard it is to move. A bull musk ox is a wall and the numbers say so. */
    public static final double STAND=30,KNOCKBACK=.85,SPEED=.19,HORNS_DAMAGE=6;
    /** {@link Herd#stand} for a grown one and for a calf. 4.2 is past five wolves and a long way past the three or four
     *  a pack usually is, which is why {@link org.realisticworldgen.fabric.mob.PackHunt#commits} refuses a grown musk
     *  ox and why the calf is the only thing a pack ever wants here. */
    public static final double GROWN_STAND=4.2,CALF_STAND=.8;
    /** How fast it gets over the ground when it does move, in the units {@link org.realisticworldgen.fabric.mob.PackHunt}
     *  compares against a pack's. A musk ox does not outrun anything and is not meant to. */
    public static final double GROWN_GALLOP=.27,CALF_GALLOP=.23;
    /** How far out the ring stands from the calves, how close the herd counts its own, and how close a threat has to be
     *  before the ring closes. */
    public static final double RING_RADIUS=3.4,HERD_LOOK=17,PERSONAL=2.9,FRIGHTENED=15;
    /** How close something gets before a musk ox in the ring puts it on its horns. */
    public static final double HORNS=3.4;
    /** How long it stays on the horns once it has decided, so a charge is a charge and not a flinch, and how far it
     *  will follow before it gives the thing up and goes back to its station. */
    public static final int CHARGE_FOR=90;
    public static final double CHARGE_REACH=6.5;
    /** How long a graze lasts and how long it is between them. */
    public static final int GRAZE_TICKS=90,GRAZE_EVERY=340;

    private boolean freshCoat=true;
    /** A move or reload cannot earn the local coat, even if the first draw left no attachment. */
    public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    private int charging,grazing,grazeIn,alarm,powder;
    private MuskOxSalt salt;
    private static final byte BROWSE=-1;
    private BlockPos shrub;
    public float browse,browseO;
    public float lick,lickO;
    public int saltLayers;
    /** Client only, eased: how far the ring is closed and how far the head is down in the grass. */
    public float ring,ringO,graze,grazeO,rush,rushO;

    public MuskOx(EntityType<? extends MuskOx> type,Level level) {
        super(type,level);
        grazeIn=random.nextInt(GRAZE_EVERY);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,HORNS_DAMAGE)
                .add(Attributes.FOLLOW_RANGE,24);
    }

    /** NO PANIC GOAL. That absence is the requirement, and it is written here rather than left to be noticed.
     *
     *  {@link HerdRingGoal} carries both halves of R298's herd -- the drift and graze at rest, the ring when something
     *  comes -- because they are one behaviour at two distances, and the goal was built in the shared package for
     *  exactly this animal. The melee goal below it is vanilla's own and only ever has a target when this animal has
     *  put something on its horns. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1.5,true));
        goalSelector.addGoal(2,new HerdRingGoal(this,1.0,HERD_LOOK,PERSONAL,RING_RADIUS,FRIGHTENED,MuskOx::afraidOf));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.7,120));
        goalSelector.addGoal(7,new LookAtPlayerGoal(this,Player.class,9));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }
    /** R298 names two things by name: "threatened by a wolf or a player". Nothing else closes the ring -- a herd that
     *  rings at a passing chicken is a herd that is always ringing, and the ring has to mean something. */
    public static boolean afraidOf(Entity entity) {
        if(entity instanceof Wolf wolf) return !wolf.isTame();
        return entity instanceof Player player&&!player.isSpectator()&&!player.isCreative();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(RING,(byte)0);
        data.define(GRAZE,(byte)0);
        data.define(CHARGE,false);
    }

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.RING;}
    @Override public double stand() {return isBaby()?CALF_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*health);
    }
    @Override public boolean holding() {return displaying();}
    /** A pack testing the herd is exactly the threat R298 names, so being told is the same as seeing a wolf: the alarm
     *  goes up and the ring goal, which is already reading for wolves, closes it. */
    @Override public void tested(Entity by) {
        setAlarm(true);
        alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);
    }

    @Override public void setDisplaying(boolean displaying) {
        if(displaying){endSalt();endBrowse();}
        boolean was=entityData.get(RING)!=0;
        entityData.set(RING,(byte)(displaying?1:0));
        // R378. THE POWDER. A musk ox dropping its horns into the snow throws it, and that is how a player on the far
        // side of a valley can tell a ring has closed without being able to see the animals' facing.
        if(displaying&&!was) powder=1;
    }
    @Override public boolean displaying() {return entityData.get(RING)!=0;}
    /** R398. The snort is said HERE and not on a timer, because the alarm going up is the moment the animal makes
     *  it: a herd that snorted at random would be a herd of animals with a cough. It is said once as the alarm
     *  arrives and never while it is being held, which is what {@code alarm<=0} tests. */
    @Override public void setAlarm(boolean alarmed) {
        if(!alarmed) return;
        endSalt();
        endBrowse();
        if(alarm<=0&&!level().isClientSide()) playSound(AtmosphereContent.voice("muskox","snort"),.9F,.92F+random.nextFloat()*.16F);
        alarm=Math.max(alarm,40);
    }
    @Override public boolean alarmed() {return alarm>0;}
    /** How far the head is down in the forage, for the model. */
    public boolean grazingNow() {return entityData.get(GRAZE)==1;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(alarm>0) alarm--;
        // THE CHARGE IS A LUNGE, NOT A PURSUIT. Vanilla's melee goal will follow a target across the tundra, and a
        // musk ox that chases a wolf out of its own ring has left the ring -- which is the one thing R298 says it does
        // not do. So the charge is dropped the moment the thing is further off than the ring is wide, as well as when
        // it times out: the animal lunges a couple of blocks, the wolf gives ground, and the animal is back on its
        // station facing out.
        if(charging>0) {
            var at=getTarget();
            if(at!=null&&at.distanceToSqr(this)>CHARGE_REACH*CHARGE_REACH) {setTarget(null);charging=0;}
            else if(--charging==0&&at!=null&&!(at instanceof Player)) setTarget(null);
        }
        // THE HORNS. Something inside the ring is put on them, and only while the ring is actually closed: a musk ox
        // that is not displaying is a grazing animal and will not start anything.
        if(displaying()&&charging<=0&&tickCount%10==0) {
            var inside=MobBehaviour.nearest(this,HORNS,MuskOx::afraidOf);
            if(inside instanceof LivingEntity living&&!(inside instanceof Player player&&player.isCreative())) {
                setTarget(living);charging=CHARGE_FOR;
                playSound(AtmosphereContent.voice("muskox","snort"),1F,.82F+random.nextFloat()*.12F);
            }
        }
        grazeStep();
        entityData.set(CHARGE,charging>0);
        if(powder>0&&level() instanceof ServerLevel server) {
            powder=0;
            var under=blockPosition().below();
            if(server.getBlockState(under).is(net.minecraft.tags.BlockTags.SNOW)
                    ||org.realisticworldgen.fabric.mob.CraterSnowGoal.isSnowLayer(server.getBlockState(blockPosition())))
                server.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+.15,getZ(),14,.5,.1,.5,.04);
        }
    }
    // MB-80. A calm adult can spend a graze at salt. The herd keeps control of movement.
    // Keep the existing byte. Older clients treat -1 as idle, 2 and 3 are reserved for salt.
    private void grazeStep() {
        if(displaying()||getTarget()!=null) {
            endSalt();
            shrub=null;
            grazing=0;
            entityData.set(GRAZE,(byte)0);
        } else if(salt!=null) {
            if(!salt.tick(this))endSalt();
            else if(salt.licking())entityData.set(GRAZE,(byte)(2+salt.layers()));
        } else if(shrub!=null) {
            if(--grazing==0||!shrub.equals(browseAtMuzzle()))endBrowse();
        } else if(grazing>0) {
            if(--grazing==0)entityData.set(GRAZE,(byte)0);
        } else if(--grazeIn<=0) {
            grazeIn=GRAZE_EVERY+random.nextInt(GRAZE_EVERY);
            salt=MuskOxSalt.find(this);
            if(salt==null) {
                grazing=GRAZE_TICKS;
                shrub=browseAtMuzzle();
                entityData.set(GRAZE,shrub==null?(byte)1:BROWSE);
            }
        }
    }

    // Tundra dwarf shrubs grow in the fine centres of patterned ground. Sample just the
    // bite in front of the animal. The herd keeps its course and the plant stays intact.
    private BlockPos browseAtMuzzle() {
        if(!isAlive()||!onGround()||isNoAi()||isInWater()||isInLava()||isOnFire()||isInPowderSnow
                ||isPassenger()||isVehicle()||isLeashed()||isInLove()||hurtTime>0||alarmed()||charging>0
                ||!getNavigation().isDone()||getMoveControl().hasWanted()||getDeltaMovement().horizontalDistanceSqr()>.0004)return null;
        return shrubAt(level(),position(),yBodyRot,getScale(),isBaby());
    }
    static BlockPos shrubAt(LevelReader level,Vec3 feet,float yaw,float scale,boolean calf) {
        if(Math.abs(feet.y-Math.rint(feet.y))>.05||scale!=1)return null;
        // A side-to-side pull stays over the plant if the lip starts in its central ten pixels.
        double reach=(calf?14:25)/16.0;
        double dx=-Mth.sin(yaw*Mth.DEG_TO_RAD)*reach,dz=Mth.cos(yaw*Mth.DEG_TO_RAD)*reach;
        var plant=BlockPos.containing(feet.x+dx,feet.y+.1,feet.z+dz);
        if(Math.abs(feet.x+dx-plant.getX()-.5)>5/16.0||Math.abs(feet.z+dz-plant.getZ()-.5)>5/16.0)return null;
        if(!level.hasChunkAt(plant)||!level.getBlockState(plant).is(Blocks.BUSH)
                ||!level.getBlockState(plant.above()).isAir())return null;
        var floor=plant.below();
        var ground=level.getBlockState(floor);
        if(!ground.getFluidState().isEmpty()||!ground.isFaceSturdy(level,floor,Direction.UP))return null;
        var mid=BlockPos.containing(feet.x+dx*.5,feet.y+.1,feet.z+dz*.5);
        if(!mid.equals(plant)&&(!level.hasChunkAt(mid)||!level.getBlockState(mid).isAir()
                ||!level.getBlockState(mid.above()).isAir()))return null;
        return plant;
    }
    private void endBrowse() {
        if(shrub==null)return;
        shrub=null;
        grazing=0;
        entityData.set(GRAZE,(byte)0);
    }

    private void endSalt() {
        if(salt==null)return;
        salt.release(this);
        salt=null;
        entityData.set(GRAZE,(byte)0);
    }

    /** The client eases the ring and the graze, so the head comes down rather than snapping down. */
    private void ease() {
        ringO=ring;grazeO=graze;
        int code=entityData.get(GRAZE);
        // Client pose only. The synced charge, targeting and timing stay immediate.
        rushO=rush;
        rush=Mth.approach(rush,charging()?1F:0F,.25F);
        boolean danger=displaying()||charging();
        float release=danger?.25F:.10F;
        browseO=browse;
        browse=Mth.approach(browse,code==BROWSE&&!danger?1:0,release);
        boolean dip=code>=2&&!isBaby()&&!danger;
        if(dip)saltLayers=code-2;
        lickO=lick;
        lick=Math.clamp(lick+(dip?.06F:-release),0,1);
        ring=Math.clamp(ring+Math.clamp((displaying()?1:0)-ring,-.045F,.045F),0,1);
        graze=Math.clamp(graze+Math.clamp((grazingNow()?1:0)-graze,-.035F,.035F),0,1);
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202, R298. The shared tundra rule ({@link MobSpawns#tundraColumn}): R223's own frozen, wet, open, low country,
     *  asked of the planet model at the column rather than of a biome, because vanilla's snowy plains is every cold
     *  flat there is and a musk ox lives on one kind of it. */
    public static boolean checkSpawnRules(EntityType<MuskOx> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.onTundra(level,pos);
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=HerdContent.MUSK_OX.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }

    /* THE CARCASS HOOK (R311) that was here -- "every death of this animal offers a body, with what killed it" -- is
     * gone with the carcass, which was judged too uncanny from play on 2026-09-23. R311 is DROPPED MEAT now: a musk ox
     * that falls off a cliff drops its beef exactly as vanilla drops it, and everything that eats carrion comes to that
     * ITEM (org.realisticworldgen.fabric.mob.Meat). Nothing here has to remember to ask, which was the point. */
    /** Being hurt closes the ring, whatever hurt it: the herd does not need to see the wolf to know it is there. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) {
            setAlarm(true);
            if(source.getEntity() instanceof LivingEntity living&&afraidOf(living)&&charging<=0) {
                setTarget(living);charging=CHARGE_FOR;
            }
        }
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("GrazeIn",grazeIn);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        endSalt();
        endBrowse();
        super.readAdditionalSaveData(input);
        grazeIn=input.getIntOr("GrazeIn",GRAZE_EVERY);
        charging=0;alarm=0;
    }

    /** R312. THE BOSSES MEETING, on the tick the charge actually connects. A musk ox's charge is a lunge onto the
     *  horns and the sound of it is the horns, not the animal -- so it is played from the hit and not from the
     *  decision to charge, which are eight or ten ticks apart and read completely differently. */
    @Override public boolean doHurtTarget(ServerLevel level,Entity target) {
        boolean hit=super.doHurtTarget(level,target);
        if(hit) playSound(AtmosphereContent.voice("muskox","clash"),1.1F,.94F+random.nextFloat()*.12F);
        return hit;
    }
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("muskox","grunt");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("muskox","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("muskox","death");}
    @Override protected void playStepSound(BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {
        playSound(AtmosphereContent.voice("muskox","step"),.30F,.9F+random.nextFloat()*.2F);
    }
    @Override protected float getSoundVolume() {return .6F;}
    /** R398. The voice is this animal's own now, written at its own pitch, so nothing is transposed: a calf is lifted
     *  because a smaller resonator rings higher, and that is the only reason left to touch the pitch at all. */
    @Override public float getVoicePitch() {return (isBaby()?1.4F:1F)*(.94F+random.nextFloat()*.12F);}
    @Override public int getAmbientSoundInterval() {return 260;}
    /** An animal holding a ring is holding a POSITION. Nothing shoves it out of place, which is what a ring means. */
    @Override public boolean isPushable() {return !displaying();}
    @Override protected void doPush(Entity entity) {if(!displaying()) super.doPush(entity);}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    /** A CALF IS HALF THE ANIMAL, and that is not decoration: the ring is built round the calves and an animal the
     *  same size as the ones standing round it would not read as being inside anything. Done through the dimensions
     *  rather than through a scale, because a living entity's scale is the game's own and is no longer overridable. */
    private static final net.minecraft.world.entity.EntityDimensions CALF=
            net.minecraft.world.entity.EntityDimensions.scalable(.74F,.82F).withEyeHeight(.72F);
    @Override public net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        return isBaby()?CALF:super.getDefaultDimensions(pose);
    }
    /** Whether this animal has a wolf on it right now, for the model to lower the head at the thing rather than at the
     *  middle of nowhere. */
    public LivingEntity facing() {return getTarget();}
    /** Whether it is on the horns, which the model draws as a lowered head and a braced stance. */
    public boolean charging() {return level().isClientSide()?entityData.get(CHARGE):charging>0;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}
    /** A musk ox is not a mount and nothing rides one. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
    /** Keeps vanilla's own mob attack behaviour: this is only reachable because the melee goal was given a target by
     *  the ring, and it is the horns. */
    public static boolean isMuskOx(Mob mob) {return mob instanceof MuskOx;}
}
