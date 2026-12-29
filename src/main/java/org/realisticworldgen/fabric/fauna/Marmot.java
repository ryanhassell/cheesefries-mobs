package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.fabric.mob.RoamGoal;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.SettGoal;
import org.realisticworldgen.fabric.season.FaunaClimate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntBinaryOperator;

/** PF-D1c (design/prospecting-fauna/marmot.md). THE MARMOT: the golden, colonial burrower of the montane meadow, that stands up on its haunches to whistle at a
 *  predator and bolts to the nearest of its colony's mouths. NO NEW GOALS: {@link SentinelGoal} (the upright sentinel and the whistle), {@link SettGoal}
 *  (the bolt to the nearest mouth, under, then a peek), the shared graze, follow-mother, roam and look goals, and {@link Dormancy} (it goes under and stays
 *  in the cold, {@link #stay}).
 *
 *  <p>The colony is the PLAN ({@link MarmotColonies}, laid at chunk generation): a marmot adopts the plan's mouths as its {@link Sett.Site}
 *  ({@link #join}), and the drawn burrow mouths ({@code BurrowMouth} decals) are bound to it as the meerkat's are. NO GOAL READS {@code Deposits}: the animal
 *  does not know where the gold is; only the fan beside the mouth shows it.
 *
 *  <p>THE RENDER CONTRACT: {@link #work()} (IDLE, GRAZE, SENTRY, WHISTLE: the server decides), {@link #sink()} (0 to 1, under the ground) and
 *  {@link #individual()}; the walk and the bolt are read from the speed on the client. */
public final class Marmot extends Animal implements Mind.Holder,MobBehaviour.Burrower,MobBehaviour.Busy,MobBehaviour.Alarmable,
        SentinelGoal.Sentry,SettGoal.Home,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    public enum Work {IDLE,GRAZE,SENTRY,WHISTLE}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Marmot.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SINK=SynchedEntityData.defineId(Marmot.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=8,MOVEMENT_SPEED=.25;
    /** It grazes within this many blocks of the colony's centre. */
    public static final double LEASH=14;
    /** The upright pose after a whistle, ticks ({@code SentinelGoal.Rules.alarmTicks}). */
    public static final int WHISTLE_POSE=30;
    public static final int LISTEN_TICKS=14;
    private static final int LISTEN_REST=60;
    public static final int DUST_TICKS=16;
    private static final int DUST_REST=200;
    /** One young in this many spawned wild. */
    public static final int YOUNG_ONE_IN=6;
    /** The old fixed bar, degrees C: now only the fallback on a level with no planet behind it (no site year to cut a bar from). Under a planet the bar is the colony's own ({@link #WAKE_WEEKS}). */
    public static final double ACTIVE_FROM=3.0;
    /** PF-MARMOT-WAKE: a colony is about in the warmest this-many of the 52 weeks of ITS OWN year (a hibernator's brief summer, wherever it lives). */
    public static final int WAKE_WEEKS=10;
    /** It goes under when the week falls below the bar of the warmest this-many weeks: two weeks wider than {@link #WAKE_WEEKS}, the dead band in the site's own weeks (a band in degrees swallowed a flat year and kept 60 colonies out all year). */
    public static final int SLEEP_WEEKS=WAKE_WEEKS+2;
    /** The mouths are looked after once in this many ticks per member. */
    public static final int KEEP_EVERY=200;

    private Mind mind;
    private Sett.Site sett;
    private UUID owner;
    private SentinelGoal sentinel;
    private SettGoal under;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private boolean whistling,cold;
    private int whistleTicks,look;
    private int lastWarning=-LISTEN_REST;
    private int lastDust=-DUST_REST;
    private float sinkAmount;
    private LivingEntity mother;

    public Marmot(EntityType<? extends Marmot> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,16);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MARMOT,random);return mind;}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        var wiring=Minds.wire(this,mind(),goalSelector).wary(2,1.4,null);
        under=new SettGoal(this,MarmotContent.settRules(),new SettGoal.Hooks() {
            @Override public boolean stay(PathfinderMob mob) {return cold;}
            @Override public void emerged(PathfinderMob mob) {dustOff(under.mouth());}
            @Override public Sett.Site join(PathfinderMob mob) {return mob instanceof Marmot m?m.join():null;}
        });
        goalSelector.addGoal(1,under);
        sentinel=new SentinelGoal(this,MarmotContent.sentinelRules(),.9,this);
        goalSelector.addGoal(3,sentinel);
        goalSelector.addGoal(5,new GrazeGoal(this,this,.8,this::hungryOut,GrazeGoal::forage,worth->mind().ate(null,Math.min(.4F,worth*.1F))));
        goalSelector.addGoal(6,new FollowMotherGoal(this,this::mother,5,2.5,1.0,1.4));
        goalSelector.addGoal(6,new MarmotShowingGoal(this));
        goalSelector.addGoal(7,new RoamGoal(this,.8,3,8,LEASH,this::colonyCentre,160,()->sink()<.05F&&mind().awake(this)>=.5&&mind().fear()<.3F&&!cold));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
        wiring.rest(10);
    }
    private boolean hungryOut() {return mind().hunger()>.3F&&sink()<.05F&&!cold;}
    /** For a pup: the nearest grown marmot within 12, looked for once a second. */
    private LivingEntity mother() {
        if(!isBaby()) return null;
        if(--look>0) return mother;
        look=20;mother=null;
        double best=Double.MAX_VALUE;
        for(var m:level().getEntitiesOfClass(Marmot.class,getBoundingBox().inflate(12),o->o!=this&&!o.isBaby()&&o.isAlive())) {
            double d=distanceToSqr(m);
            if(d<best) {best=d;mother=m;}
        }
        return mother;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(SINK,(byte)0);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),0,Work.values().length-1)];}
    /** 0 (out) to 1 (under the ground). */
    public float sink() {return entityData.get(SINK)/100F;}
    /** 0 to 1 from the UUID: puts its breath, ear flick and glance out of step with the next marmot. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- the colony

    @Override public void setBurrowing(float amount) {sinkAmount=Math.clamp(amount,0F,1F);}
    @Override public float burrowed() {return sinkAmount;}
    @Override public boolean canBurrowInto(net.minecraft.world.level.block.state.BlockState state) {return MarmotColonies.bareable(state)||state.is(Blocks.GRAVEL);}
    @Override public Sett.Site sett() {return sett;}
    @Override public void setSett(Sett.Site site) {this.sett=site;}
    /** The colony's centre cell: the post's claim and the roam's home. Null before it has a colony. */
    public BlockPos colonyCentre() {return sett==null?null:sett.centre();}

    /** The mouths of a colony as a sett, pure over the surface: each mouth is the top block of its column, its decal on the UP face. */
    public static Sett.Site siteOf(MarmotColonies.Colony colony,IntBinaryOperator topY) {
        var mouths=new ArrayList<Sett.Mouth>();
        for(var m:colony.mouths()) mouths.add(new Sett.Mouth(new BlockPos(m.x(),topY.applyAsInt(m.x(),m.z()),m.z()),Direction.UP));
        return new Sett.Site(new BlockPos(colony.x(),topY.applyAsInt(colony.x(),colony.z())+1,colony.z()),mouths,true);
    }
    /** THE JOIN: the nearest planned colony within 24 blocks, as a sett; null when none (an egg far from any, a world not from this planet). */
    private Sett.Site join() {
        if(!(level() instanceof ServerLevel server)) return null;
        var planet=MobSpawns.planet(server);
        if(planet==null) return null;
        MarmotColonies.Colony best=null;double bestD=Double.MAX_VALUE;
        for(var c:MarmotColonies.of(planet).near(getBlockX(),getBlockZ(),24)) {
            double d=(c.x()-getX())*(c.x()-getX())+(c.z()-getZ())*(c.z()-getZ());
            if(d<bestD) {bestD=d;best=c;}
        }
        if(best==null) return null;
        for(var m:best.mouths()) if(!server.hasChunkAt(new BlockPos(m.x(),0,m.z()))) return null;
        var site=siteOf(best,(x,z)->Heights.top(server,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z));
        owner=adoptOwner(server,site);
        return site;
    }
    /** The owner of the colony's decals: a marmot's whose decal already sits at a mouth, else this one. */
    private UUID adoptOwner(ServerLevel level,Sett.Site site) {
        for(var mouth:site.mouths()) {
            var at=mouth.point();
            for(var hole:level.getEntitiesOfClass(org.realisticworldgen.fabric.fauna.BurrowMouth.class,new AABB(at,at).inflate(.25)))
                if(!hole.isRemoved()&&hole.owner()!=null) return hole.owner();
        }
        return getUUID();
    }
    private void keepMouths(ServerLevel level) {
        if(sett==null) return;
        if(owner==null||!(level.getEntity(owner) instanceof Marmot o&&o.isAlive())) owner=getUUID();
        Sett.ensureMouths(level,owner,sett);
    }

    // ---------------------------------------------------------------- the shared goals' hooks

    @Override public void alarm(boolean on) {whistling=on;if(on) whistleTicks=WHISTLE_POSE;}
    /** The sentinel's call: a high whistle (a stand-in voice from the game's own events until the voice card). */
    @Override public void voice() {playSound(WildlifeSounds.MARMOT_ALARM,.57F,1F);}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    private int alarmTicks;
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarmTicks=Math.max(alarmTicks,MobBehaviour.SEARCH_EVERY*3);}
    @Override public boolean alarmed() {return alarmTicks>0;}

    /** Mind.told is the colony warning. An overheard call from a different species
     *  does not set it. Consume it even under cover so emerging cannot replay it. */
    void listenForWarning() {
        if(mind==null||!mind.toldWithin(2)||tickCount-lastWarning<LISTEN_REST) return;
        lastWarning=tickCount;
        if(whistling||whistleTicks>0||cold||sinkAmount>0||!onGround()||isNoAi()
                ||sentinel!=null&&sentinel.watch().holds()||!canListen()) return;
        level().broadcastEntityEvent(this,EntityEvent.SHAKE);
    }

    private boolean canListen() {
        return isAlive()&&!isPassenger()&&!isVehicle()&&!isInWater()&&!isInLava()&&!isOnFire()&&hurtTime==0;
    }

    /** Once on a completed rise, flick loose grit from the lip. No effects on the spoil or its loot. */
    private void dustOff(Sett.Mouth mouth) {
        if(!(level() instanceof ServerLevel server)) return;
        var grit=emergedAt(mouth);
        if(grit==null) return;
        server.broadcastEntityEvent(this,EntityEvent.SHAKE_WETNESS);
        var edge=Vec3.atCenterOf(mouth.solid()).lerp(Vec3.atCenterOf(grit.at()),.65);
        server.sendParticles(grit.gilded()?ParticleTypes.WAX_ON:new BlockParticleOption(ParticleTypes.BLOCK,Blocks.GRAVEL.defaultBlockState()),
                edge.x,edge.y+.59,edge.z,3,.08,.035,.08,.025);
    }

    MarmotSpoil emergedAt(Sett.Mouth mouth) {
        if(mouth==null||mouth.face()!=Direction.UP||sett==null||!sett.mouths().contains(mouth)
                ||!mouth.cell().equals(blockPosition())||Math.abs(getY()-mouth.solid().getY()-1)>.01
                ||!calmForDust()) return null;
        var grit=MarmotSpoil.find(level(),mouth.solid());
        if(grit!=null) lastDust=tickCount;
        return grit;
    }

    boolean calmForDust() {
        return tickCount-lastDust>=DUST_REST&&!isBaby()&&onGround()&&!isNoAi()&&canListen()
                &&!cold&&sinkAmount<=0&&!alarmed()&&!whistling&&whistleTicks<=0
                &&doing==MobBehaviour.Doing.IDLE&&(sentinel==null||!sentinel.watch().holds())
                &&mind().fear()<.25F&&!mind().toldWithin(40);
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==EntityEvent.SHAKE_WETNESS) lastDust=tickCount;
        else if(event==EntityEvent.SHAKE) {lastWarning=tickCount;lastDust=-DUST_REST;}
        else super.handleEntityEvent(event);
    }

    public float dustAge(float ageInTicks) {
        float elapsed=ageInTicks-lastDust;
        return elapsed>0&&elapsed<DUST_TICKS&&canListen()?elapsed:0;
    }

    public float warningAge(float ageInTicks) {
        float elapsed=ageInTicks-lastWarning;
        return elapsed>0&&elapsed<LISTEN_TICKS&&canListen()?elapsed:0;
    }

    /** Who may stand watch: a grown marmot, up and about by day, not under, not in its winter, fed (hunger under .5), with a colony. */
    public boolean mayStandWatch() {
        return !isBaby()&&sett!=null&&sink()<.05F&&!cold&&mind().awake(this)>=.5&&mind().hunger()<.5F;
    }
    /** A cell a sentinel can stand on: open to stand in and above, a full block under it. */
    public static boolean standable(Mob mob,BlockPos cell) {
        var level=mob.level();
        return level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()&&level.getFluidState(cell).isEmpty()
                &&level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty()
                &&level.getBlockState(cell.below()).isFaceSturdy(level,cell.below(),Direction.UP);
    }
    /** Whether the cold season holds it under (the dead band of {@link Dormancy}) against the fixed fallback bar; the hook {@code SettGoal} reads. */
    public static boolean stay(double tWeek,boolean wasCold) {return stay(tWeek,wasCold,ACTIVE_FROM,ACTIVE_FROM-Dormancy.BAND_C);}
    /** Whether the cold season holds it under, against a colony's two bars ({@link Wake}): under it comes out at {@code wakeBar}, out it goes under below {@code sleepBar} (at or under {@code wakeBar}). */
    public static boolean stay(double tWeek,boolean wasCold,double wakeBar,double sleepBar) {
        return wasCold?!Dormancy.active(tWeek,wakeBar):tWeek<sleepBar;
    }

    /** A week temperature and the colony's bars, all at the anchor's height, degrees C: {@code bar} wakes it, {@code sleepBar} sends it under. */
    public record Wake(double tWeek,double bar,double sleepBar) {
        public boolean awake() {return Dormancy.active(tWeek,bar);}
        public boolean stays(boolean wasCold) {return stay(tWeek,wasCold,bar,sleepBar);}
    }
    /** The block the season is read at: the centre of the planned colony within 24 blocks (so every marmot of a colony, and a spawn near it, reads ONE year), else the block itself. Pure. */
    public static BlockPos anchor(PlanetModel planet,BlockPos pos) {
        MarmotColonies.Colony best=null;double bestD=Double.MAX_VALUE;
        for(var c:MarmotColonies.of(planet).near(pos.getX(),pos.getZ(),24)) {
            double d=(double)(c.x()-pos.getX())*(c.x()-pos.getX())+(double)(c.z()-pos.getZ())*(c.z()-pos.getZ());
            if(d<bestD) {bestD=d;best=c;}
        }
        return best==null?pos:new BlockPos(best.x(),pos.getY(),best.z());
    }
    /** THE ONE PLACE (spawn rule, the {@link #cold} flag and so the sentinel and the roam all read it): the week now at the colony's anchor and the bar from that site's own year. Without a planet: the fixed fallback. */
    public static Wake wake(ServerLevel server,BlockPos pos) {
        var planet=MobSpawns.planet(server);
        if(planet==null) return new Wake(FaunaClimate.at(server,pos).tWeek(),ACTIVE_FROM,ACTIVE_FROM-Dormancy.BAND_C);
        var at=anchor(planet,pos);
        return new Wake(FaunaClimate.at(server,at).tWeek(),FaunaClimate.warmWeekBar(server,planet,at,WAKE_WEEKS),FaunaClimate.warmWeekBar(server,planet,at,SLEEP_WEEKS));
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()||!(level() instanceof ServerLevel server)) return;
        long now=server.getGameTime();
        if(alarmTicks>0) alarmTicks--;
        if(whistleTicks>0&&--whistleTicks==0) whistling=false;
        if((tickCount+getId())%200==0) cold=wake(server,blockPosition()).stays(cold);
        listenForWarning();
        if(sett!=null&&Math.floorMod(now+getId(),KEEP_EVERY)==0) keepMouths(server);
        else if(sett==null&&owner!=null) owner=null;
        Work work=whistling?Work.WHISTLE:sentinel!=null&&sentinel.watch().holds()&&getNavigation().isDone()?Work.SENTRY
                :doing==MobBehaviour.Doing.GRAZE?Work.GRAZE:Work.IDLE;
        if(sinkAmount>=.5F) work=Work.IDLE;
        byte w=(byte)work.ordinal();
        if(entityData.get(WORK)!=w) entityData.set(WORK,w);
        if(sinkAmount>0F&&!getNavigation().isDone()) getNavigation().stop();
        byte sink=(byte)Math.clamp(Math.round(sinkAmount*100F),0,100);
        if(entityData.get(SINK)!=sink) entityData.set(SINK,sink);
    }

    /** Hidden: over half sunk it is not pushed, fully under only a creative player hurts it. */
    @Override public boolean isPushable() {return SettGoal.pushable(sinkAmount)&&super.isPushable();}
    @Override public boolean isInvulnerableTo(ServerLevel level,DamageSource source) {
        return SettGoal.invulnerable(sinkAmount,source.isCreativePlayer())||super.isInvulnerableTo(level,source);
    }
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.MARMOT_HURT;}
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return WildlifeSounds.MARMOT_DEATH;}

    // ---------------------------------------------------------------- where it comes from

    /** The land stock puts it on a colony column ({@link MarmotContent#colonyColumn}: meadow, windswept gravelly hills or patterned ground) in a week that is not the colony's cold season ({@link #wake}); an egg or a command puts it anywhere. */
    public static boolean checkSpawnRules(EntityType<Marmot> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.SPAWNER) return true;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
        if(!MarmotColonies.bareable(level.getBlockState(pos.below()))) return false;
        if(level instanceof ServerLevel server&&!wake(server,pos).awake()) return false;
        var planet=MobSpawns.planet(level);
        return planet!=null&&MarmotContent.colonyColumn(planet,pos.getX(),pos.getZ());
    }
    /** Whether a spawned one is a pup, pure on a roll in [0,{@link #YOUNG_ONE_IN}). */
    public static boolean young(int roll) {return roll==0;}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data) {
        var out=super.finalizeSpawn(level,difficulty,reason,data==null?new AgeableMob.AgeableMobGroupData(false):data);
        boolean wild=reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION||reason==EntitySpawnReason.STRUCTURE;
        if(wild&&young(random.nextInt(YOUNG_ONE_IN))) setAge(AgeableMob.BABY_START_AGE);
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=MarmotContent.MARMOT.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public boolean canBeLeashed() {return false;}

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        if(owner!=null) output.putString("Owner",owner.toString());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        mind().load(input);
        var text=input.getStringOr("Owner","");
        if(!text.isEmpty()) try {owner=UUID.fromString(text);} catch(IllegalArgumentException ignored) {}
    }
}
