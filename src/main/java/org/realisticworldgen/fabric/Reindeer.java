package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.CraterSnowGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.HeldSaltGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.HerdRingGoal;
import org.realisticworldgen.fabric.mob.MigrateRouteGoal;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.ScatterGoal;

/** R300. The reindeer of the tundra, the bog and the boreal north.
 *
 *  THREE THINGS, and the requirement is all three or it is a deer:
 *
 *  <ol>
 *  <li>THE ROUTE. "They move in loose herds along the same routes between the same wintering and summering grounds, so
 *      a player who finds a route meets them again." That is {@link MigrateRouteGoal}, and the reason it is worth
 *      reading is that the route is not remembered, it is COMPUTED from the seed and the ground -- so it is the same
 *      route for every reindeer of that country, on every visit, for ever. There is no date in it: the herd is always
 *      somewhere on its route going one way or the other, because a route that is only walked in one month is a route a
 *      player cannot find.</li>
 *  <li>THE CRATER. "They dig through snow to feed, which shows as cratered snow where a herd has passed." That is
 *      {@link CraterSnowGoal}, and the crater is left in vanilla's own snow layers as a real dish with a rim, so a line
 *      of them across a white slope is a track a player can follow to the herd that made it.</li>
 *  <li>THE SCATTER. R312 hands the wolf pack two different herds and this is the second answer:
 *      {@link ScatterGoal}, which runs the animal from the wolf AND from the middle of its own herd, so the herd comes
 *      apart rather than streaming away in a line. A pack takes a reindeer because the herd has just handed it one.</li>
 *  </ol>
 *
 *  A grown reindeer in health OUTRUNS A WOLF PACK and is meant to -- see
 *  {@link org.realisticworldgen.fabric.mob.PackHunt#TIRES}. What a pack takes is a calf or a hurt animal, which is
 *  R312's "singles out the weak or the young" made true by arithmetic rather than by a dice roll. */
public final class Reindeer extends Animal implements Herd,FollowLeaderGoal.Follower,MobBehaviour.Alarmable,
        ShinyCharm.FreshFieldHost {
    /** Sent to the client: whether it is running, and how far through a dig it is. */
    private static final EntityDataAccessor<Byte> RUNNING=SynchedEntityData.defineId(Reindeer.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DIG=SynchedEntityData.defineId(Reindeer.class,EntityDataSerializers.BYTE);
    /** Whether this one carries antlers. Both sexes of reindeer do, which is why the animal is worth drawing -- but not
     *  every one carries a full head, and a herd where every animal has the same rack reads as a row of copies. */
    private static final EntityDataAccessor<Byte> ANTLERS=SynchedEntityData.defineId(Reindeer.class,EntityDataSerializers.BYTE);
    /** Whether it is on the alert, sent because the client raises the head and stills the look-about from it, and cannot
     *  see the countdown that decides it: unsent, the client's alarm was always nought and no client drew an alert herd. */
    private static final EntityDataAccessor<Boolean> ALERT=SynchedEntityData.defineId(Reindeer.class,EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Boolean> LICK=SynchedEntityData.defineId(Reindeer.class,EntityDataSerializers.BOOLEAN);

    public static final double STAND=14,SPEED=.26,FOLLOW=22;
    /** {@link Herd#stand} grown and as a calf: a grown reindeer is inside what three wolves will commit to, which is
     *  why a pack tests the herd at all, and a calf is inside what two will. */
    public static final double GROWN_STAND=1.4,CALF_STAND=.5;
    /** {@link Herd#gallop} grown and as a calf, in the units a pack's speed is measured in. .52 against a pack's .39 is
     *  a grown animal that gets away; .36 is a calf that never does. */
    public static final double GROWN_GALLOP=.52,CALF_GALLOP=.36;
    /** How far it counts its herd, how close it crowds, how far a wolf has to be before it runs, and how long it runs
     *  on after losing sight of one. */
    public static final double HERD_LOOK=22,PERSONAL=2.4,FRIGHTENED=17;
    public static final int RUNS_ON=170;
    /** How many of them carry a full head of antlers. */
    public static final double ANTLERED=.72;

    private ScatterGoal scatter;
    private CraterSnowGoal crater;
    private ReindeerSnowPaw snowPaw;
    private ReindeerSaltGoal salt;
    private MigrateRouteGoal route;
    private FollowLeaderGoal follow;
    private int alarm;
    /** Client only, eased: the run, the head down in the snow, the alarm. */
    public float run,runO,dig,digO,alert,alertO,lick,lickO;

    private transient boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean first=freshCoat;
        freshCoat=false;
        return first;
    }

    public Reindeer(EntityType<? extends Reindeer> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,24)
                .add(Attributes.SAFE_FALL_DISTANCE,5);
    }

    /** THE SCATTER IS FIRST, above everything, because an animal that finishes its dig while a wolf arrives is an
     *  animal that gets eaten -- and because R312 wants the herd's answer to be instant and visible.
     *
     *  {@link HerdRingGoal} is used here with a predicate that fears NOTHING, which looks odd and is deliberate: that
     *  goal carries two behaviours, the loose herd at rest and the ring under threat, and a reindeer wants the first
     *  and must never have the second. Passing "nothing is frightening" is how an animal takes the herding half alone,
     *  and it is cheaper and truer than a second goal that would be the same arithmetic with one branch deleted. */
    @Override protected void registerGoals() {
        scatter=new ScatterGoal(this,1.75,FRIGHTENED,RUNS_ON,
                e->afraidOf(e)&&!(e instanceof Player p&&HeldSaltGoal.offered(this,p)));
        crater=new CraterSnowGoal(this);
        route=new MigrateRouteGoal(this,.95);
        follow=new FollowLeaderGoal(this,1.05,FOLLOW,3.2,220);
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,scatter);
        HeldSaltGoal.install(goalSelector,2,this,()->!alarmed()&&!scatter.running());
        goalSelector.addGoal(3,crater);
        snowPaw=new ReindeerSnowPaw(this);
        goalSelector.addGoal(3,snowPaw);
        goalSelector.addGoal(4,new HerdRingGoal(this,1.0,HERD_LOOK,PERSONAL,4.0,FRIGHTENED,e->false));
        goalSelector.addGoal(5,follow);
        goalSelector.addGoal(6,route);
        salt=new ReindeerSaltGoal(this);
        goalSelector.addGoal(7,salt);
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,8));
        goalSelector.addGoal(9,new RandomLookAroundGoal(this));
    }
    /** What a reindeer runs from: a wolf that is not somebody's, and a player who is close. R312 names the wolf; R300
     *  does not name a player, but an animal that ignores one is not a wild animal. */
    public static boolean afraidOf(Entity entity) {
        if(entity instanceof Wolf wolf) return !wolf.isTame();
        return entity instanceof Player player&&!player.isSpectator()&&!player.isCreative();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(RUNNING,(byte)0);
        data.define(DIG,(byte)0);
        data.define(ANTLERS,(byte)1);
        data.define(ALERT,false);
        data.define(LICK,false);
    }

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return isBaby()?CALF_STAND:GROWN_STAND;}
    /** How fast it can ACTUALLY get away, which is its own speed scaled by its health: a hurt reindeer is a slow one,
     *  and that is the whole of why "singles out the weak" works without a special case for it anywhere. */
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    /** A reindeer never holds anything. */
    @Override public boolean holding() {return false;}
    /** Told the pack is on the herd: the alarm goes up, which is what the scatter goal is watching for and what makes
     *  the whole herd break the instant the first animal sees the wolves rather than one at a time. */
    @Override public void tested(Entity by) {
        setAlarm(true);
        alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);
    }
    /** R398. The snort, said as the alarm ARRIVES and not while it is held: a herd that snorted every second of a
     *  scatter would be a herd of animals with a cough, and the whole point of this one is that it is the first
     *  thing the animals behind hear. */
    @Override public void setAlarm(boolean alarmed) {
        if(!alarmed) return;
        if(alarm<=0&&!level().isClientSide()) playSound(AtmosphereContent.voice("reindeer","snort"),.8F,.95F+random.nextFloat()*.16F);
        alarm=Math.max(alarm,60);
    }
    @Override public boolean alarmed() {return level().isClientSide()?entityData.get(ALERT):alarm>0;}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}

    public boolean runningNow() {return entityData.get(RUNNING)!=0;}
    public boolean lickingNow() {return entityData.get(LICK);}
    public float diggingNow() {return ReindeerSnowPaw.strength(entityData.get(DIG));}
    /** Whether this one carries a full head, which the model reads to draw the antler planes or leave them off. */
    public boolean antlered() {return entityData.get(ANTLERS)!=0;}
    /** Where this animal's route runs, for a command, a test or a report that wants to draw one. */
    public BlockPos ground(boolean second) {return route==null?blockPosition():route.ground(second);}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(alarm>0) alarm--;
        entityData.set(ALERT,alarm>0);
        entityData.set(LICK,salt!=null&&salt.tasting());
        entityData.set(RUNNING,(byte)(scatter!=null&&scatter.running()?1:0));
        byte phase=snowPaw==null?0:snowPaw.phase();
        entityData.set(DIG,phase<0?phase:(byte)(crater==null?0:Math.clamp((int)(crater.digging()*100),0,100)));
    }
    private void ease() {
        runO=run;digO=dig;alertO=alert;lickO=lick;
        lick=Math.clamp(lick+(lickingNow()?.07F:-.12F),0,1);
        run=Math.clamp(run+Math.clamp((runningNow()?1:0)-run,-.10F,.10F),0,1);
        // Follow every active scrape exactly. Only the reset lacks a lifting phase.
        float live=diggingNow();
        dig=ReindeerSnowPaw.recover(digO,live);
        if(live>0)digO=dig;
        ReindeerSnowPaw.powder(this,entityData.get(DIG));
        alert=Math.clamp(alert+Math.clamp((alarmed()?1:0)-alert,-.05F,.05F),0,1);
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202, R300. The shared cold-range rule ({@link MobSpawns#coldRangeColumn}): tundra, bog and boreal country, read
     *  from the planet model's own thermal and aridity fields at the column. Wider than the musk ox's tundra by one
     *  thermal band, and it lets a bog through the dryness gate, because R300 names the bog. */
    public static boolean checkSpawnRules(EntityType<Reindeer> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.inColdRange(level,pos);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        // Not every animal carries a full head. A herd of identical racks reads as a row of copies, which is the fault
        // R334 names first, and it is as true of a herd as it is of one model's two sides.
        entityData.set(ANTLERS,(byte)(random.nextDouble()<ANTLERED?1:0));
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT)||stack.is(Items.MOSS_CARPET);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=HerdContent.REINDEER.create(level,EntitySpawnReason.BREEDING);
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

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Antlers",antlered());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false; // A resident without a saved choice must keep its original appearance.
        super.readAdditionalSaveData(input);
        entityData.set(ANTLERS,(byte)(input.getBooleanOr("Antlers",true)?1:0));
        alarm=0;
    }

    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("reindeer","grunt");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("reindeer","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("reindeer","death");}
    /** R398. THE ANKLE CLICK, and it is the reason this animal's step is its own rather than the block's. The tendon
     *  snaps over a bone in the foot at every stride whatever the animal is walking on, so it is played at full
     *  weight here rather than mixed under the ground's own sound -- which is also what makes a herd crossing a
     *  slope audible from further than it is visible. */
    @Override protected void playStepSound(BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {
        playSound(AtmosphereContent.voice("reindeer","step"),.22F,.95F+random.nextFloat()*.2F);
    }
    @Override protected float getSoundVolume() {return .5F;}
    /** R398. Its own voice now, written at its own pitch; a calf is lifted because a smaller resonator rings higher. */
    @Override public float getVoicePitch() {return (isBaby()?1.35F:1F)*(.95F+random.nextFloat()*.12F);}
    @Override public int getAmbientSoundInterval() {return 200;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    /** A calf is half the animal, and carries no antlers whatever its parent did -- which is most of why it is half
     *  the animal, because a reindeer's height is mostly antler. Through the dimensions, because a living entity's
     *  scale is the game's own and is no longer overridable. */
    private static final net.minecraft.world.entity.EntityDimensions CALF=
            net.minecraft.world.entity.EntityDimensions.scalable(.52F,.92F).withEyeHeight(.82F);
    @Override public net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        return isBaby()?CALF:super.getDefaultDimensions(pose);
    }
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}
}
