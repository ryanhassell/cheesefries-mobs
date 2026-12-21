package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.CallGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RoamGoal;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.WildPrey;
import org.realisticworldgen.planet.Year;

import java.util.List;

/** MORE FAUNA MF-B9. THE ROCK HYRAX: the tailless, rabbit-sized, grizzled loaf of the warm rock, that lives in colonies on its
 *  outcrop (design/more-fauna/rock_hyrax.md).
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>BASKS in a loose row on the sunny rock top in the morning ({@link BaskGoal}, {@link RockHyraxContent#BASK}).</li>
 *  <li>At midday it can tuck under a stone lip and watch the sunny edge from the shade.</li>
 *  <li>ONE KEEPS WATCH ({@link SentinelGoal}, {@link RockHyraxContent#SENTINEL}): one hyrax of the colony sits up on the highest rock
 *      for a shift of 600 to 1200 ticks, calls when its fear reaches .8 (the Mind's alarm tells the colony), and rests 2400 ticks
 *      before it may stand again.</li>
 *  <li>RUNS TO A CRACK ({@link RockHyraxContent#toCrevice}): the dash into its home crevice or a refuge, and peeks out. In its crack
 *      it is {@link #SHELTER_STAND} to a pack of wolves: they never commit to it.</li>
 *  <li>GRAZES within {@link #LEASH} blocks of its home rock, rests at home at night and in rain, and the male sings at dawn and
 *      dusk ({@link CallGoal}).</li>
 *  </ul>
 *  Ten goals of its own: float, wary, sentinel, call, bask, graze, follow-mother, home-rest, a leashed roam and a look round
 *  ({@code Minds.wire}'s floor is not counted). It never attacks, so there is no tell and no Peaceful rule.
 *
 *  <h2>The render contract</h2>
 *  {@link #work()} (every state the server decides), {@link #flare()} (0 to 1, the bristling dorsal hair), {@link #male()} and
 *  {@link #individual()}; the walk, the scurry and the hop are read from the speed on the client ({@code RockHyraxRenderState}). */
public final class RockHyrax extends Animal implements Mind.Holder,Herd,MobBehaviour.Alarmable,MobBehaviour.Busy,BaskGoal.Basker,
        SentinelGoal.Sentry {
    /** The walk, scurry and hop come from the speed on the client. */
    public enum Work {IDLE,FEED,BASK,SENTRY,ALARM,SHELTER,SLEEP,SING,SHADE}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(RockHyrax.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> FLARE=SynchedEntityData.defineId(RockHyrax.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(RockHyrax.class,EntityDataSerializers.BOOLEAN);

    /** Hitbox (design 3): .28 wide, .3 tall, eyes at .22; the young is half by the game's age scale. */
    public static final float WIDE=.28F,TALL=.3F,EYES=.22F;
    public static final double HEALTH=6,SPEED=.28,STEP=1.0;
    /** {@link Herd#stand}: .5 in the open (two wolves commit to it), a young one under that, and out of any pack's reach in a crack or
     *  when it is somebody's. */
    public static final double GROWN_STAND=.5,YOUNG_STAND=.3,SHELTER_STAND=1e6;
    /** {@link Herd#gallop}, below a wolf's: a straggler in the open can be run down. */
    public static final double GROWN_GALLOP=.30,YOUNG_GALLOP=.22;
    /** It grazes only within this many blocks of its home rock. */
    public static final double LEASH=12;
    /** One young in this many spawned (a group of five has one or two in a third of cases). */
    public static final int YOUNG_ONE_IN=12;

    private Mind mind;
    private BlockPos home;
    private SentinelGoal sentinel;
    private RockHyraxRest rest;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private boolean basking,sentryAlarm,singing,sheltered,resting;
    private int alarm,look;
    private Vec3 refuge;
    private long refugeAt=Long.MIN_VALUE/2;

    public RockHyrax(EntityType<? extends RockHyrax> type,Level level) {super(type,level);}

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,16)
                // It steps up rock without a hop; a two-block rise is a hop (the vanilla jump).
                .add(Attributes.STEP_HEIGHT,STEP);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.ROCK_HYRAX,random);return mind;}

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,1.6,RockHyraxContent::toCrevice);

        goalSelector.addGoal(3,new SongGoal());
        goalSelector.addGoal(4,new BaskGoal(this,this,RockHyraxContent.BASK));
        goalSelector.addGoal(5,new GrazeGoal(this,this,.8,this::hungryAtHome,GrazeGoal::forage,worth->mind().ate(null,Math.min(.4F,worth*.1F))));
        goalSelector.addGoal(5,new FollowMotherGoal(this,this::mother,5,2.5,1.0,1.4));
        goalSelector.addGoal(6,rest=new RockHyraxRest(this,RockHyraxContent.ROCK));
        goalSelector.addGoal(7,new RoamGoal(this,.8,3,8,LEASH,this::home,160,this::awake));
        goalSelector.addGoal(8,new RandomLookAroundGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(FLARE,(byte)0);
        data.define(MALE,false);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** 0 to 1: the dorsal hair raised (part raised on watch, full in the call). */
    public float flare() {return entityData.get(FLARE)/100F;}
    public boolean male() {return entityData.get(MALE);}
    /** 0 to 1 from the UUID: puts its breath, ear flicks and glances out of step with the next hyrax. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- what the goals ask

    /** Its home crevice (kept in its save), null until its first tick. */
    public BlockPos home() {return home;}
    public void setHome(BlockPos pos) {home=pos;}

    /** Whether the day is out: daylight and no rain on it. */
    public boolean dayOut() {
        return RiverOtter.daylit(Year.withinDay(level().getDefaultClockTime()))&&!level().isRainingAt(blockPosition());
    }
    public boolean awake() {return dayOut();}
    /** In its rest: at home at night and in the rain. */
    public boolean resting() {return !dayOut();}
    /** A grown hyrax out of its rest and out of its crack may stand watch. */
    public boolean canWatch() {return !isBaby()&&dayOut()&&!sheltered;}
    /** Hungry, and not too far from its rock. */
    private boolean hungryAtHome() {
        return mind().hunger()>.3F&&dayOut()&&(home==null||home.distSqr(blockPosition())<=LEASH*LEASH);
    }
    private boolean readyToSing() {
        return male()&&!isBaby()&&isAlive()&&onGround()&&!isInWater()&&!isPassenger()&&!isVehicle()
                &&getLeashData()==null&&hurtTime==0&&!sheltered&&!sentryAlarm&&alarm<=0&&mind().fear()<.3F
                &&level().hasChunkAt(blockPosition())&&dayOut();
    }

    // A lip is high relative to the ground beside it. Face the drop, preferring the current heading.
    static Direction songEdge(RockHyraxContent.Ground ground,BlockPos at,Direction facing) {
        if(openEdge(ground,at,facing)) return facing;
        for(var side:Direction.Plane.HORIZONTAL) if(side!=facing&&openEdge(ground,at,side)) return side;
        return null;
    }
    private static boolean openEdge(RockHyraxContent.Ground ground,BlockPos at,Direction side) {
        int x=at.getX()+side.getStepX(),z=at.getZ()+side.getStepZ();
        return ground.open(x,at.getY()-1,z)&&ground.open(x,at.getY(),z);
    }

    /** MF-B9: sing out over an exposed rock edge. The existing call owns the roll, length and cooldown. */
    private final class SongGoal extends Goal {
        private BlockPos perch;
        private Direction out;
        private final CallGoal call=new CallGoal(RockHyrax.this,
                ()->RockHyraxContent.singing(Year.withinDay(level().getDefaultClockTime()))&&readyToSing(),
                RockHyraxContent.SONG_LENGTH,RockHyraxContent.SONG_EVERY,8,null,.6F,phase->{
                    if(!singing&&phase>=0) FaunaVoice.say(RockHyrax.this,"rock_hyrax","song",1F);
                    singing=phase>=0;
                });
        SongGoal() {setFlags(call.getFlags());}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public boolean canUse() {
            if(!call.canUse()) return false;
            perch=blockPosition();
            var ground=new RockHyraxContent.LevelGround(level());
            if(!RockHyraxContent.standable(ground,level()::canSeeSky,perch)) return false;
            out=songEdge(ground,perch,getDirection());
            return out!=null;
        }
        @Override public void start() {call.start();}
        @Override public boolean canContinueToUse() {return out!=null&&call.canContinueToUse();}
        @Override public void tick() {
            if(out==null) return;
            if(!perch.equals(blockPosition())||!readyToSing()||((!singing||tickCount%10==0)&&!stillOpen())) {
                singing=false;
                out=null;
                return;
            }
            setYRot(Mth.approachDegrees(getYRot(),out.toYRot(),12F));
            setYBodyRot(getYRot());
            getLookControl().setLookAt(getX()+out.getStepX()*4,getEyeY(),getZ()+out.getStepZ()*4);
            call.tick();
        }
        private boolean stillOpen() {
            var ground=new RockHyraxContent.LevelGround(level());
            return RockHyraxContent.standable(ground,level()::canSeeSky,perch)&&openEdge(ground,perch,out);
        }
        @Override public void stop() {call.stop();out=null;perch=null;}
    }
    /** The nearest grown hyrax within 12 for a young one to follow; null for an adult, and looked for once a second. */
    private LivingEntity mother() {
        if(!isBaby()) return null;
        if(--look>0) return null;
        look=20;
        RockHyrax best=null;double bestD=Double.MAX_VALUE;
        List<RockHyrax> near=level().getEntitiesOfClass(RockHyrax.class,getBoundingBox().inflate(12),h->h!=this&&!h.isBaby()&&h.isAlive());
        for(var h:near) {double d=distanceToSqr(h);if(d<bestD) {bestD=d;best=h;}}
        return best;
    }
    /** The last refuge it ran to, while it is fresh, so a long flight is not searched again every second. */
    Vec3 keptRefuge(long now,Vec3 threat) {
        return refuge!=null&&now-refugeAt<RockHyraxContent.REFUGE_KEEP?refuge:null;
    }
    void keepRefuge(Vec3 point,long now) {refuge=point;refugeAt=now;}

    // ---------------------------------------------------------------- the interfaces the shared goals use

    @Override public void bask(boolean on) {basking=on;}
    @Override public boolean disturbed() {return mind().fear()>=.4F||alarm>0||sentryAlarm;}
    @Override public void alarm(boolean on) {sentryAlarm=on;}
    /** MF-V2: the sentinel's call, a sharp bark-scream, at most once per {@link #CALL_GAP} ticks per animal (the mind's alarm cooldown). */
    public static final int CALL_GAP=60;
    private long calledAt=-CALL_GAP;
    /** Whether the call may sound: {@link #CALL_GAP} ticks since the last. Pure. */
    public static boolean callDue(long now,long last) {return now-last>=CALL_GAP;}
    @Override public void voice() {
        if(!callDue(tickCount,calledAt)) return;
        calledAt=tickCount;
        FaunaVoice.say(this,"rock_hyrax","alarm",1F);
    }
    /** MF-V2 voices (rock_hyrax.md 8): the young squeak with their own event; a grown hyrax twitters softly when kin are within 8 and it is out; hurt (and death)
     *  is the cry. The song is played where it starts ({@code registerGoals}). */
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        if(isBaby()) return FaunaVoice.of("rock_hyrax","young.squeak");
        if(!dayOut()||singing||sentryAlarm) return null;
        boolean kin=!level().getEntitiesOfClass(RockHyrax.class,getBoundingBox().inflate(8),h->h!=this&&h.isAlive()).isEmpty();
        return kin?FaunaVoice.of("rock_hyrax","twitter"):null;
    }
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return FaunaVoice.of("rock_hyrax","hurt");}
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return FaunaVoice.of("rock_hyrax","hurt");}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,60);}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}

    // ---------------------------------------------------------------- what a pack sees

    /** How hard it is to pull down, pure: .5 grown and .3 young in the open; out of any pack's reach in a crack or when somebody's
     *  ({@link WildPrey}: named, tamed, owned or leashed). */
    public static double stand(boolean baby,boolean sheltered,boolean wild) {
        if(sheltered||!wild) return SHELTER_STAND;
        return baby?YOUNG_STAND:GROWN_STAND;
    }
    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return stand(isBaby(),sheltered,WildPrey.ok(this));}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?YOUNG_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    @Override public boolean holding() {return false;}
    /** A pack is testing the colony: it knows, and runs for a crack. */
    @Override public void tested(Entity by) {
        if(by!=null) mind().told(by,by.position());
        setAlarm(true);
    }
    /** In a crack right now (a cell of the crevice classifier that is not NO). */
    public boolean sheltered() {return sheltered;}

    // ---------------------------------------------------------------- the tick

    /** Puts the colony's watch goal on the selector, once, after the animal has its entity id (see {@link #registerGoals}). */
    public void addWatchGoal() {
        if(sentinel!=null) return;
        sentinel=new SentinelGoal(this,RockHyraxContent.SENTINEL,.9,this);
        goalSelector.addGoal(2,sentinel);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        addWatchGoal();
        if(alarm>0) alarm--;
        if(home==null&&tickCount>10) home=findHome();
        // One look at the crack a second (six block reads), not a scan.
        if(tickCount%10==3) {
            var at=blockPosition();
            sheltered=RockHyraxContent.crevice(new RockHyraxContent.LevelGround(level()),at.getX(),at.getY(),at.getZ())!=LooseSpots.NO;
        }
        updateWork();
    }
    void updateWork() {
        boolean still=getDeltaMovement().horizontalDistanceSqr()<4e-4;
        resting=!dayOut()&&still;
        Work work=Work.IDLE;
        if(singing) work=Work.SING;
        else if(sentryAlarm) work=Work.ALARM;
        else if(sentinel!=null&&sentinel.watch().holds()&&still) work=Work.SENTRY;
        else if(sheltered&&(alarm>0||mind().fear()>=.3F)) work=Work.SHELTER;
        else if(basking) work=Work.BASK;
        else if(resting) work=Work.SLEEP;
        else if(doing==MobBehaviour.Doing.GRAZE) work=Work.FEED;
        else if(still&&rest!=null&&rest.cooling()) work=Work.SHADE;
        entityData.set(WORK,(byte)work.ordinal());
        float target=work==Work.ALARM||work==Work.SING?1F:work==Work.SENTRY?.4F:0F;
        int next=Math.clamp(Math.round((flare()+Math.clamp(target-flare(),-.1F,.1F))*100),0,100);
        if(next!=entityData.get(FLARE)) entityData.set(FLARE,(byte)next);
    }
    /** Its home crevice: the best crack of a small box about where it stands, else where it stands. Once, at its first tick. */
    private BlockPos findHome() {
        var ground=new RockHyraxContent.LevelGround(level());
        var cell=LooseSpots.refuge(blockPosition(),6,2,3,2,random,RockHyraxContent.creviceOf(ground),
                position(),position(),null,getUUID(),level().getGameTime());
        return cell!=null?cell:blockPosition();
    }

    // ---------------------------------------------------------------- spawning, dying

    /** R202. Rock under foot with an outcrop near, on the column rule ({@link RockHyraxContent#hyraxRockColumn}). */
    public static boolean checkSpawnRules(EntityType<RockHyrax> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.SPAWNER) return true;
        return RockHyraxContent.onHyraxRock(level,pos);
    }
    /** Whether a spawned one is a young one, pure on a roll in [0,{@link #YOUNG_ONE_IN}). */
    public static boolean young(int roll) {return roll==0;}
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        // No vanilla baby roll: the colony's young are rolled below, one in YOUNG_ONE_IN, and never from an egg or a command.
        var out=super.finalizeSpawn(level,difficulty,reason,data==null?new AgeableMob.AgeableMobGroupData(false):data);
        entityData.set(MALE,random.nextBoolean());
        boolean wild=reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION||reason==EntitySpawnReason.STRUCTURE;
        if(wild&&young(random.nextInt(YOUNG_ONE_IN))) setAge(AgeableMob.BABY_START_AGE);
        return out;
    }
    /** Wild only: no breeding item, so the colony keeps its numbers by spawns. */
    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=RockHyraxContent.ROCK_HYRAX.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,other,child);
        return child;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }
    @Override public boolean removeWhenFarAway(double distance) {return false;}

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        mind().save(output);
        if(home!=null) {output.putInt("HomeX",home.getX());output.putInt("HomeY",home.getY());output.putInt("HomeZ",home.getZ());}
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        mind().load(input);
        home=input.getInt("HomeY").isPresent()?new BlockPos(input.getIntOr("HomeX",0),input.getIntOr("HomeY",0),input.getIntOr("HomeZ",0)):null;
        alarm=0;
    }
}
