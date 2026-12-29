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
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.fauna.AntlerYear.Stage;
import org.realisticworldgen.fabric.mob.CallGoal;
import org.realisticworldgen.fabric.mob.ClashGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GrazeGoal;
import org.realisticworldgen.fabric.mob.HeldSaltGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.season.Seasons;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** MORE FAUNA MF-B1 (red_deer.md 5, 6, 9). THE RED DEER: a loose herd of hinds and spotted calves in the temperate wood, and a stag
 *  whose head follows the year.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>THE ANTLER YEAR ({@link AntlerYear}): a stag's rack is HARD, HALF, CAST, BUD or VELVET by the LOCAL year phase and its own
 *      UUID day. Each antler it loses is cast as the bear den's {@code antler_shed} on the floor ({@link AntlerShed}: through
 *      {@code NaturalSite}, capped, reverted after 64 days) or, when that is refused, dropped as the item. A reload never casts
 *      twice (the saved {@link AntlerYear.Tracker}).</li>
 *  <li>THE RUT: a HARD stag in .55 to .67 roars ({@link CallGoal}) and clashes ({@link ClashGoal}) with another; a hind or a calf
 *      never does, and a stag out of hard antler does not.</li>
 *  <li>THE HERD: hinds and calves follow a lead hind ({@link FollowLeaderGoal}), a calf its mother ({@link FollowMotherGoal}); it
 *      grazes ({@link GrazeGoal}); a wolf pack tests the herd and the herd scatters ({@link Herd}, answer SCATTER), the pack taking
 *      the weakest by {@link #stand}.</li>
 *  <li>IT NEVER ATTACKS: it flees at its wary distance ({@link Minds#RED_DEER}) on any difficulty.</li>
 *  </ul>
 *  Nine goals of its own plus a stroll, within the cap of ten; the floor {@code Minds.wire} adds to every Mind animal is not counted
 *  (RUN1.md rule G).
 *
 *  <p>The render contract is {@link #work()}, {@link #rack()}, {@link #castsLeftFirst()}, {@link #male()}, {@link #winter()},
 *  {@link #clashBeat()}, {@link #phase()} and {@link #individual()}; the client reads them in {@code RedDeerRenderState}. */
public final class RedDeer extends Animal implements Mind.Holder,Herd,MobBehaviour.Alarmable,MobBehaviour.Busy,
        ClashGoal.ClashPartner,FollowLeaderGoal.Follower,ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;
    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** Every state the server decides (walk, trot and gallop are read from the speed on the client). */
    public enum Work {IDLE,GRAZE,ALERT,LIE,ROAR,CLASH,CAST,SWIM,LICK}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(RedDeer.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> STAGE=SynchedEntityData.defineId(RedDeer.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> BEAT=SynchedEntityData.defineId(RedDeer.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(RedDeer.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(RedDeer.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WINTER=SynchedEntityData.defineId(RedDeer.class,EntityDataSerializers.BOOLEAN);

    /** Hitbox (red_deer.md 3): .9 wide, 1.7 tall; a calf is half; a hind is the same rig at {@link #HIND_SCALE}. */
    public static final float WIDE=.9F,TALL=1.7F,EYES=1.55F,CALF_WIDE=.45F,CALF_TALL=.85F,CALF_EYES=.77F;
    public static final float HIND_SCALE=.88F;
    /** Health and speed. */
    public static final double HEALTH=22,SPEED=.26;
    /** {@link Herd#stand} for a calf, a hind, a stag out of hard antler and a stag in hard antler (red_deer.md 6, inference: only
     *  their order is asserted). */
    public static final double CALF_STAND=.6,HIND_STAND=1.5,SOFT_STAG_STAND=2.0,HARD_STAG_STAND=3.0;
    /** {@link Herd#gallop} grown and as a calf, in the units a pack's speed is measured in. */
    public static final double GROWN_GALLOP=.50,CALF_GALLOP=.34;
    /** The share of grown deer that are stags (decided at spawn) and of groups that spawn with a calf. */
    public static final double STAGS=.4,CALF_GROUPS=1.0/3.0;
    /** The ticks of a cast (a head toss) and the tick of it on which the antler leaves; the roar's length and its cool-down. */
    public static final int CAST_TICKS=20,CAST_PEAK=10,ROAR_TICKS=50,ROAR_COOL=400,ROAR_CHANCE=6;
    /** How far a follower looks for its lead hind, and how close it keeps. */
    public static final double FOLLOW=22,KEEP_BEHIND=3.2;

    private Mind mind;
    private AntlerYear.Tracker tracker=new AntlerYear.Tracker();
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private ClashGoal clash;
    private FollowLeaderGoal follow;
    private RedDeerSalt stroll;
    private ClashGoal.Beat beat;
    private float roar=-1F;
    private int alarm,castTimer,yearCheck;
    private Stage castTo;
    private boolean rutNow;
    private UUID motherId;
    private LivingEntity mother;
    private int motherCheck;
    private boolean lyingLow;

    public RedDeer(EntityType<? extends RedDeer> type,Level level) {
        super(type,level);
        // staggered by the UUID (the entity id is not assigned yet in a constructor)
        yearCheck=1+(getUUID().hashCode()&15);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,24)
                .add(Attributes.STEP_HEIGHT,1.0)
                .add(Attributes.SCALE,1.0);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.RED_DEER,random);return mind;}

    /** Nine goals of its own (the float, the fright, a calf after its mother, the rut's clash and roar, the graze, the herd's lead
     *  hind, the rest, the breed) and a stroll. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(1,1.5,null);
        clash=new ClashGoal(this,1.2,()->rutNow,RedDeer::weight,this::showing,FaunaVoice.of("red_deer","clash"));
        goalSelector.addGoal(2,clash);
        goalSelector.addGoal(3,new CallGoal(this,()->rutNow&&!isBaby()&&beat==null,ROAR_TICKS,ROAR_COOL,ROAR_CHANCE,FaunaVoice.of("red_deer","roar"),1F,
                phase->roar=phase).singleCall());
        goalSelector.addGoal(3,new BreedGoal(this,1.0));
        goalSelector.addGoal(4,new CalfGoal());
        HeldSaltGoal.install(goalSelector,4,this,()->!alarmed()&&!rutNow&&castTimer==0&&beat==null&&roar<0
                &&doing==MobBehaviour.Doing.IDLE&&mind().fear()<.3F&&!mind().wants(Mind.Need.SAFETY));
        goalSelector.addGoal(5,new GrazeGoal(this,this,.7,()->mind().hunger()>.35F&&!isBaby(),GrazeGoal::forage,
                worth->mind().ate(null,Math.min(.4F,worth*.1F))).claim(LooseSpots.GRAZE,LooseSpots.GRAZE_CAPACITY));
        follow=new FollowLeaderGoal(this,1.05,FOLLOW,KEEP_BEHIND,220) {
            // A stag in the rut holds its ground near the hinds; it is not a follower.
            @Override public boolean canUse() {return !rutNow&&super.canUse();}
        }.steady();
        goalSelector.addGoal(6,follow);
        wiring.rest(6);
        stroll=new RedDeerSalt(this,()->SaigaRoute.Sites.registered(level()));
        goalSelector.addGoal(7,stroll);
    }
    private void showing(ClashGoal.Beat beat) {this.beat=beat;}
    /** How hard one pushes in the rut: its size from the UUID (.9 to 1.1) and its condition. */
    static double weight(LivingEntity animal) {
        double size=.9+.2*AntlerYear.individual(animal.getUUID());
        return size*(.6+animal.getHealth()/Math.max(1,animal.getMaxHealth())*.4);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(STAGE,(byte)Stage.HARD.ordinal());
        data.define(BEAT,(byte)0);
        data.define(PHASE,(byte)0);
        data.define(MALE,false);
        data.define(WINTER,false);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** The rack stage a stag shows (never read for a hind or a calf). */
    public Stage rack() {
        int i=entityData.get(STAGE);
        return Stage.values()[Math.clamp(i,0,Stage.values().length-1)];
    }
    /** In HALF the antler that has fallen is on this side (true: the left); the other is still on. */
    public boolean castsLeftFirst() {return AntlerYear.leftCastFirst(getUUID());}
    public boolean male() {return entityData.get(MALE);}
    public boolean winter() {return entityData.get(WINTER);}
    /** The beat of a clash in progress (BACKING, REARING, CHARGING, STRUCK), or null. */
    public ClashGoal.Beat clashBeat() {
        int i=entityData.get(BEAT);
        return i<=0||i>ClashGoal.Beat.values().length?null:ClashGoal.Beat.values()[i-1];
    }
    /** 0 to 1 through the piece of work that has a phase (the graze's bite, the roar), or the salt layers divided by four. */
    public float phase() {return entityData.get(PHASE)/100F;}
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next deer. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    /** The unique id's individual, for a test that wants it without a level. */
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- behaviour seams

    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {this.doingPhase=phase;}
    @Override public boolean clashing() {return clash!=null&&clash.clashing();}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}

    /** Sets the sex and the body with it: a hind is the same rig at {@link #HIND_SCALE}. */
    public void setMale(boolean male) {
        entityData.set(MALE,male);
        var scale=getAttribute(Attributes.SCALE);
        if(scale!=null) scale.setBaseValue(male?1.0:HIND_SCALE);
        refreshDimensions();
    }
    public void setMother(RedDeer hind) {
        motherId=hind==null?null:hind.getUUID();
        mother=hind;
    }
    /** The animal a calf keeps up with: its mother if she is near, otherwise the nearest grown hind within 24 (found now and then). */
    private LivingEntity mother() {
        if(!isBaby()||level().isClientSide()) return null;
        if(mother!=null&&mother.isAlive()&&distanceToSqr(mother)<48*48) return mother;
        if(--motherCheck>0) return null;
        motherCheck=40;
        mother=null;
        List<RedDeer> hinds=level().getEntitiesOfClass(RedDeer.class,getBoundingBox().inflate(24),
                d->d!=this&&d.isAlive()&&!d.isBaby()&&!d.male());
        double best=Double.MAX_VALUE;
        for(var h:hinds) {
            double d=distanceToSqr(h);
            if(motherId!=null&&h.getUUID().equals(motherId)) {mother=h;break;}
            if(d<best) {best=d;mother=h;}
        }
        if(mother instanceof RedDeer m) motherId=m.getUUID();
        return mother;
    }

    private static boolean softCover(BlockState cover) {
        return cover.isAir()||cover.is(Blocks.SHORT_GRASS)||cover.is(Blocks.TALL_GRASS)
                ||cover.is(Blocks.FERN)||cover.is(Blocks.LARGE_FERN)||cover.is(Blocks.LEAF_LITTER);
    }

    private boolean bedding() {
        var here=blockPosition();
        if(!level().hasChunkAt(here)||!softCover(level().getBlockState(here))) return false;
        var floor=level().getBlockState(here.below());
        if(!floor.is(Blocks.GRASS_BLOCK)&&!floor.is(Blocks.MOSS_BLOCK)&&!floor.is(Blocks.PODZOL)&&!floor.is(Blocks.ROOTED_DIRT)) return false;
        // The lowered muzzle reaches nearly fourteen model pixels forward, beyond the calf's hitbox.
        double yaw=Math.toRadians(yBodyRot);
        var nose=BlockPos.containing(getX()-.875*Math.sin(yaw),getY(),getZ()+.875*Math.cos(yaw));
        return nose.equals(here)||level().hasChunkAt(nose)&&softCover(level().getBlockState(nose));
    }

    private boolean undisturbed() {
        return isAlive()&&!isNoAi()&&onGround()&&!isInWater()&&!isOnFire()&&!isInLava()&&!isInPowderSnow
                &&!isLeashed()&&!isPassenger()&&!isVehicle()&&!isInLove()&&hurtTime==0&&getTarget()==null
                &&!alarmed()&&mind().fear()<.3F;
    }

    boolean freeForSalt() {
        // The wish for company rises even on an empty meadow. A deer with
        // nobody to follow can still taste salt within a short step.
        return !isBaby()&&undisturbed()&&!rutNow&&castTimer==0&&beat==null&&roar<0
                &&doing==MobBehaviour.Doing.IDLE&&(mind().need()==Mind.Need.NONE
                    ||mind().wants(Mind.Need.COMPANY)&&leader()==null)
                &&Math.abs(getScale()-(male()?1F:HIND_SCALE))<.001F;
    }

    /** A hider settles where it stands while its hind grazes. No search for a bed or a second parent. */
    final class CalfGoal extends Goal {
        private final FollowMotherGoal keepUp=new FollowMotherGoal(RedDeer.this,RedDeer.this::mother,8,3,1.0,1.3);
        private RedDeer hind;
        private int until,retry;

        CalfGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}

        private boolean sheltered(RedDeer dam) {
            if(dam!=mother||dam.level()!=level()||dam.isBaby()||dam.male()||dam.doing!=MobBehaviour.Doing.GRAZE
                    ||!dam.undisturbed()||!undisturbed()||doing!=MobBehaviour.Doing.IDLE
                    ||getDeltaMovement().horizontalDistanceSqr()>.02*.02) return false;
            double gap=distanceToSqr(dam);
            return gap>=1&&gap<=16*16&&Math.abs(getY()-dam.getY())<=3&&bedding();
        }

        @Override public boolean canUse() {
            if(!isBaby()||level().isClientSide()) return false;
            // Keep the existing follow goal's staggered lookup and reuse its resolved hind.
            boolean followNow=keepUp.canUse();
            hind=null;
            if(tickCount>=retry&&mother instanceof RedDeer dam&&dam.doing==MobBehaviour.Doing.GRAZE) {
                retry=tickCount+10;
                if(sheltered(dam)&&level().hasChunksAt(blockPosition(),dam.blockPosition())&&hasLineOfSight(dam)) hind=dam;
            }
            return hind!=null||followNow;
        }
        @Override public void start() {
            if(hind==null) {keepUp.start();return;}
            until=tickCount+2*GrazeGoal.BITE_TICKS;
            lyingLow=true;
            getNavigation().stop();
        }
        @Override public boolean canContinueToUse() {
            return isBaby()&&(hind==null?keepUp.canContinueToUse():tickCount<until&&sheltered(hind));
        }
        @Override public void tick() {
            if(hind==null) keepUp.tick();
        }
        @Override public void stop() {
            if(hind!=null) retry=tickCount+200;
            lyingLow=false;
            hind=null;
            keepUp.stop();
        }
    }

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    /** How hard it is to pull down: a calf under a hind under a stag out of hard antler under a stag in hard antler. Pure. */
    public static double stand(boolean baby,boolean male,Stage stage) {
        if(baby) return CALF_STAND;
        if(!male) return HIND_STAND;
        return stage==Stage.HARD?HARD_STAG_STAND:SOFT_STAG_STAND;
    }
    @Override public double stand() {return stand(isBaby(),male(),rack());}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    /** A deer never holds a ring. */
    @Override public boolean holding() {return false;}
    /** Told the pack is on the herd: the alarm goes up and the mind learns where the wolf is, so the whole herd breaks as the first
     *  animal sees the pack. */
    @Override public void tested(Entity by) {
        setAlarm(true);
        alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);
        if(by!=null) mind().told(by,by.position());
    }
    @Override public void setAlarm(boolean alarmed) {
        if(!alarmed) return;
        startAlarm();
        alarm=Math.max(alarm,60);
    }
    /** MF-V1: a hind barks once as the alarm arrives (the 0 to above 0 edge), never again while it stays up; a stag and a calf stay silent here. */
    private void startAlarm() {
        if(alarm<=0&&!isBaby()&&!male()) FaunaVoice.say(this,"red_deer","bark",1F);
    }
    @Override public boolean alarmed() {return alarm>0;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(alarm>0) alarm--;
        if(--yearCheck<=0) {
            yearCheck=MobBehaviour.SEARCH_EVERY;
            readYear();
        }
        if(castTimer>0) {
            castTimer--;
            if(castTimer==CAST_TICKS-CAST_PEAK) cast();
        }
        sync();
    }
    /** The calendar, read every 20 ticks: one phase read and no world read. */
    private void readYear() {
        float phase=Seasons.localPhase(level(),blockPosition());
        entityData.set(WINTER,AntlerYear.winter(phase,AntlerYear.coatOffset(getUUID())));
        if(!male()||isBaby()) {rutNow=false;return;}
        var now=AntlerYear.stageAt(phase,AntlerYear.individual(getUUID()));
        rutNow=AntlerYear.rutting(true,now,phase);
        if(castTimer>0) return;
        if(tracker.pending(now)>0) {
            // an antler is about to fall: the toss, and on its peak tick the antler leaves
            castTo=now;
            castTimer=CAST_TICKS;
            getNavigation().stop();
        } else {
            tracker.step(now);
            entityData.set(STAGE,(byte)now.ordinal());
        }
    }
    /** The peak of the toss: the antlers the step casts leave the head, each placed or dropped. */
    private void cast() {
        if(castTo==null) return;
        int n=tracker.step(castTo);
        entityData.set(STAGE,(byte)castTo.ordinal());
        castTo=null;
        if(!(level() instanceof ServerLevel server)) return;
        BlockPos first=null;
        for(int i=0;i<n;i++) first=AntlerShed.cast(server,blockPosition(),first,random,stack->spawnAtLocation(server,stack));
    }
    private void sync() {
        Work work=Work.IDLE;
        float phase=0;
        if(castTimer>0) work=Work.CAST;
        else if(beat!=null) work=Work.CLASH;
        else if(roar>=0) {work=Work.ROAR;phase=roar;}
        else if(isInWater()) work=Work.SWIM;
        else if(alarm>0) work=Work.ALERT;
        else if(lyingLow&&isBaby()&&onGround()) work=Work.LIE;
        else if(stroll!=null&&stroll.layers()>=0&&freeForSalt()) {work=Work.LICK;phase=stroll.layers()*.25F;}
        else switch(doing) {
            case SLEEP->work=Work.LIE;
            case GRAZE->{work=Work.GRAZE;phase=doingPhase;}
            default->{}
        }
        entityData.set(WORK,(byte)work.ordinal());
        entityData.set(BEAT,(byte)(beat==null?0:beat.ordinal()+1));
        entityData.set(PHASE,(byte)Math.clamp((int)(phase*100),0,100));
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** The column rule ({@link RedDeerContent#redDeerColumn}) at the spot, with room to stand. */
    public static boolean checkSpawnRules(EntityType<RedDeer> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return RedDeerContent.inDeerWood(level,pos);
    }
    /** What one natural group shares: whether it carries a calf, and the first hind (the calf's mother). Vanilla's own baby chance
     *  is off (the group decides). */
    static final class Group extends AgeableMob.AgeableMobGroupData {
        final boolean calf;
        boolean calfMade;
        UUID hind;
        Group(boolean calf) {super(false);this.calf=calf;}
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        if(data==null) data=new Group(random.nextDouble()<CALF_GROUPS);
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        if(reason==EntitySpawnReason.LOAD||reason==EntitySpawnReason.CONVERSION) return out;
        if(data instanceof Group group) {
            // The third deer of a group with a calf is the calf (a mother is already there); the rest are grown.
            if(group.calf&&!group.calfMade&&group.getGroupSize()>=2&&group.hind!=null) {
                group.calfMade=true;
                setBaby(true);
                setMale(random.nextBoolean());
                motherId=group.hind;
                return out;
            }
            boolean stag=random.nextDouble()<STAGS;
            setMale(stag);
            if(!stag&&group.hind==null) group.hind=getUUID();
        } else setMale(random.nextDouble()<STAGS);
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.APPLE);}
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=RedDeerContent.RED_DEER.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) {
            child.setMale(random.nextBoolean());
            child.setMother(this.male()&&other instanceof RedDeer o?o:this);
        }
        LandStock.inherit(this,other,child);
        return child;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Stag",male());
        output.putInt("LastStage",tracker.save());
        if(motherId!=null) output.putString("Mother",motherId.toString());
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        if(stroll!=null)stroll.quitSalt();
        super.readAdditionalSaveData(input);
        boolean stag=input.getBooleanOr("Stag",false);
        entityData.set(MALE,stag);
        tracker=AntlerYear.Tracker.load(input.getIntOr("LastStage",-1));
        if(tracker.last()!=null) entityData.set(STAGE,(byte)tracker.last().ordinal());
        input.getString("Mother").ifPresent(s->{try {motherId=UUID.fromString(s);} catch(IllegalArgumentException ignored) {}});
        alarm=0;
        castTimer=0;
        castTo=null;
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    /** MF-V1 voices (red_deer.md 8). A calf bleats now and then (its own event, never a pitch-up); a hind's alarm and any hurt is the bark; the roar and the clash are played by {@code CallGoal} and {@code ClashGoal}. */
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {return isBaby()?FaunaVoice.of("red_deer","calf.bleat"):null;}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {return FaunaVoice.of("red_deer",isBaby()?"calf.bleat":"bark");}
    private static final EntityDimensions CALF=EntityDimensions.scalable(CALF_WIDE,CALF_TALL).withEyeHeight(CALF_EYES);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.ALL;}
    /** A deer is not a mount. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}

    /** The tracker, for a test. */
    AntlerYear.Tracker tracker() {return tracker;}
}
