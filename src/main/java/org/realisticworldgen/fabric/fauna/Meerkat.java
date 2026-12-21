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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.mob.BaskGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.GroomGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.PlayFightGoal;
import org.realisticworldgen.fabric.mob.RoamGoal;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.SettGoal;

import java.util.ArrayList;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** MORE FAUNA MF-B8 (design/more-fauna/meerkat.md). THE MEERKAT, Suricata suricatta: a slender buff-grey mongoose of thornveld and scrub that
 *  lives in a colony round a WARREN of four to six ground holes, forages by digging, and keeps ONE SENTINEL standing on the highest ground
 *  near the holes who calls when something comes.
 *
 *  <h2>What it does (ten goals of its own, the Mind's two besides)</h2>
 *  <ul>
 *  <li>THE WARREN ({@link Sett}, drawn holes, no block changed): a group put down together makes ONE warren ({@link Founding}: a look
 *      every 100 ticks in a box of 24 for a meerkat-owned hole to join, else it founds one after 0 to 40 ticks).</li>
 *  <li>THE POST ({@link SentinelGoal}): one fed adult by day stands on the highest top within 6 of the warren, with a longer look than a
 *      forager's, and on a threat calls: its kin hear it ({@code Mind.alarm}) and go under.</li>
 *  <li>THE GO-UNDER ({@link SettGoal}): at night, in rain, on fear .6 or on the kin's call it sinks into a hole (two to a hole), stays at
 *      least 100 ticks and until fear is under .25, PEEKs, and comes up.</li>
 *  <li>FORAGE ({@link MeerkatForageGoal}): a lizard's tail, a tailless lizard, a surfaced worm, else a cosmetic dig. THE MORNING ROW
 *      ({@link BaskGoal}), a groom, a pups' play, a pup following an adult, a roam round the warren, a midday rest.</li>
 *  </ul>
 *  Never attacks. Eaten by nothing on main ({@code FoodWeb} has a prey row for a later hunter). Drops none. Hurt, it bolts for a hole.
 *
 *  <p>THE RENDER CONTRACT (9): {@link #state()} (the server-decided {@link State}; the client adds WALK and RUN from the speed),
 *  {@link #sink()}, {@link #scan()}, {@link #guarded()}, {@link #isBaby()}, {@link #individual()}; the five voices are
 *  {@code MeerkatRenderState.Voice}, filled by MF-V2. */
public final class Meerkat extends Animal implements Mind.Holder,MobBehaviour.Burrower,MobBehaviour.Busy,MobBehaviour.Alarmable,
        MobBehaviour.Activity,BaskGoal.Basker,SentinelGoal.Sentry,SettGoal.Home {
    /** The states the server decides (the client adds WALK and RUN). */
    public enum State {IDLE,FORAGE,EAT,SENTRY,ALARM,PEEK,BASK,SPRAWL,GROOM,PLAY}
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Meerkat.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SINK=SynchedEntityData.defineId(Meerkat.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SCAN=SynchedEntityData.defineId(Meerkat.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> GUARDED=SynchedEntityData.defineId(Meerkat.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> PECK_START=SynchedEntityData.defineId(Meerkat.class,EntityDataSerializers.LONG);

    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.3;
    /** A sentinel is "guarding" every kin within this many blocks (a render flag: the foragers look up half as often). */
    public static final double GUARD_RADIUS=12;
    /** The warren's mouths are looked after once in this many ticks per member, and the box a join looks in. */
    public static final int KEEP_EVERY=200,JOIN_BOX=24;
    /** The ticks the bark pose lasts after a call ({@code SentinelGoal.Rules.alarmTicks}). */
    public static final int BARK_POSE=24;

    private Mind mind;
    private Sett.Site sett;
    private UUID warrenOwner;
    private Founding founding;
    private SentinelGoal sentinel;
    private SettGoal under;
    private MeerkatForageGoal forage;
    private boolean basking,alarmPose,groomed;
    private int alarmTicks,keepIn;
    private long satedUntil;
    private float sinkAmount;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private Animal adult;
    private int adultLook;
    static final int WATCH_DIG=8,COPY_DIG=24;
    private int lessonStart,nextLesson,teacherId=-1;

    public Meerkat(EntityType<? extends Meerkat> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,16);
    }
    /** Made on first asking: the goals that read it are built inside the {@code Mob} constructor, before this class's fields. */
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MEERKAT,random);return mind;}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        var wiring=Minds.wire(this,mind(),goalSelector).wary(2,1.4,null);
        under=new SettGoal(this,MeerkatContent.settRules(),null);
        goalSelector.addGoal(1,under);
        sentinel=new SentinelGoal(this,MeerkatContent.sentinelRules(),.9,this);
        goalSelector.addGoal(3,sentinel);
        forage=new MeerkatForageGoal(this);
        goalSelector.addGoal(4,forage);
        goalSelector.addGoal(5,new BaskGoal(this,this,MeerkatContent.baskRules()));
        goalSelector.addGoal(6,new GroomGoal(this,this,60,120,400,()->!isBaby()&&sink()<.05F&&mind().fear()<.2F&&mind().awake(this)>=.5));
        goalSelector.addGoal(7,new PlayFightGoal(this,this,1.2,this::isBaby));
        goalSelector.addGoal(8,new FollowMotherGoal(this,this::nearestAdult,6,2.5,1.1,1.5));
        goalSelector.addGoal(9,new RoamGoal(this,.8,4,10,12,this::warrenCentre,200,
                ()->sink()<.05F&&mind().awake(this)>=.5&&mind().fear()<.3F));
        wiring.rest(10);
    }
    /** For a pup: the nearest grown meerkat within 16, looked for once in 40 ticks. */
    private LivingEntity nearestAdult() {
        if(!isBaby()) return null;
        if(adult==null||!adult.isAlive()||--adultLook<=0) {
            adultLook=40;
            adult=null;double best=16*16;
            for(var other:level().getEntitiesOfClass(Meerkat.class,getBoundingBox().inflate(16),m->m!=this&&!m.isBaby()&&m.isAlive())) {
                double d=distanceToSqr(other);
                if(d<best) {best=d;adult=other;}
            }
        }
        return adult;
    }
    java.util.List<String> goalNames() {
        var out=new ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) {
            var type=wrapped.getGoal().getClass();
            out.add((type.isAnonymousClass()?type.getSuperclass():type).getSimpleName());
        }
        return out;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STATE,(byte)0);
        data.define(SINK,(byte)0);
        data.define(SCAN,(byte)0);
        data.define(GUARDED,false);
        data.define(PECK_START,-1L);
    }

    // ---------------------------------------------------------------- the render contract

    public State state() {return State.values()[Math.clamp(entityData.get(STATE),0,State.values().length-1)];}
    /** 0 up to 1 fully under (PEEK holds {@code .6}). */
    @Override public float burrowed() {return sink();}
    public float sink() {return level().isClientSide()?entityData.get(SINK)/100F:sinkAmount;}
    /** -1 to 1: where the sentinel's head is turned (steps of a slow sweep). */
    public float scan() {return entityData.get(SCAN)/100F;}
    /** A sentinel is up within {@value #GUARD_RADIUS} blocks. */
    public boolean guarded() {return entityData.get(GUARDED);}
    /** 0 to 1 from the UUID: puts its blink and its tail twitch out of step with the next meerkat. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public static float individual(UUID id) {return (id.hashCode()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- the shared goals' hooks

    @Override public void setBurrowing(float amount) {sinkAmount=Math.clamp(amount,0F,1F);}
    @Override public boolean canBurrowInto(BlockState state) {return MeerkatContent.WARREN_GROUND.test(state);}
    @Override public Sett.Site sett() {return sett;}
    @Override public void setSett(Sett.Site site) {
        if(site==null||!site.equals(sett))warrenOwner=null;
        sett=site;
    }
    @Override public void bask(boolean on) {basking=on;}
    @Override public void alarm(boolean on) {alarmPose=on;if(on) alarmTicks=BARK_POSE;}
    /** MF-V2: the sentinel's call, two sharp barks (the sound carries both, at ticks 3 and 15). */
    @Override public void voice() {FaunaVoice.say(this,"meerkat","alarm",1F);}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarmTicks=Math.max(alarmTicks,MobBehaviour.SEARCH_EVERY*3);}
    @Override public boolean alarmed() {return alarmTicks>0;}
    @Override public String activity() {return state().name().toLowerCase(java.util.Locale.ROOT);}
    /** The warren's centre cell: the colony's one anchor (the post's claim, the roam's home). Null before it has a warren. */
    public BlockPos warrenCentre() {return sett==null?null:sett.centre();}
    public UUID warrenOwner() {return warrenOwner;}
    public long satedUntil() {return satedUntil;}
    public void sated(long until) {satedUntil=until;}
    /** Sits up on its haunches with its prey in its forepaws (a render hint the forage goal sets). */
    public void sit(boolean up) {
        if(up!=(entityData.get(PECK_START)>=0))entityData.set(PECK_START,up?level().getGameTime():-1L);
    }
    /** Time since first contact with a willing prey. A dig find and the final chew have no peck clock. */
    public float peckTicks(float partial) {
        long start=entityData.get(PECK_START);
        return start<0?-1F:Math.max(0F,level().getGameTime()-start+partial);
    }

    /** Who may stand watch (5.1 item 1): a grown meerkat, up and about by day, not under, fed (hunger under .35), with a warren. */
    public boolean mayStandWatch() {
        return !isBaby()&&sett!=null&&sink()<.05F&&mind().awake(this)>=.5&&mind().hunger()<.35F;
    }
    /** A cell a sentinel can stand on: open to stand in and above, a full block under it. */
    public static boolean standable(Mob mob,BlockPos cell) {
        var level=mob.level();
        return level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()&&level.getFluidState(cell).isEmpty()
                &&level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty()
                &&level.getBlockState(cell.below()).isFaceSturdy(level,cell.below(),Direction.UP);
    }
    /** A cell it may dig at: open, warren ground under it, air above. */
    public static boolean digCell(Level level,BlockPos cell) {
        return level.hasChunkAt(cell)&&level.getBlockState(cell).getCollisionShape(level,cell).isEmpty()&&level.getFluidState(cell).isEmpty()
                &&MeerkatContent.WARREN_GROUND.test(level.getBlockState(cell.below()))
                &&level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty();
    }

    // ---------------------------------------------------------------- the warren: join or found

    /** The join-or-found clock of a meerkat with no warren. Pure over the time and the join look's answer, so a test runs six at once. */
    public static final class Founding {
        public enum Move {NONE,JOIN,FOUND}
        /** A look for a meerkat-owned hole every this many ticks; a founder waits 0 to {@value #WAIT_MAX} ticks first; a search that finds no site waits {@value #RETRY}. */
        public static final int LOOK_EVERY=100,WAIT_MAX=40,RETRY=600;
        private final RandomSource random;
        private long nextLook,foundAt=-1;
        public Founding(RandomSource random,int stagger) {this.random=random;this.nextLook=stagger;}
        /** What to do now. {@code joinFound} is the join look (asked only when a look is due): true when a meerkat-owned hole is in reach.
         *  DROP the join look and every member of a group founds its own warren. */
        public Move step(long now,BooleanSupplier joinFound) {
            if(now<nextLook) return Move.NONE;
            if(joinFound.getAsBoolean()) {foundAt=-1;nextLook=now+LOOK_EVERY;return Move.JOIN;}
            if(foundAt<0) {
                foundAt=now+random.nextInt(WAIT_MAX+1);
                nextLook=foundAt;
                if(foundAt>now) return Move.NONE;
            }
            foundAt=-1;nextLook=now+LOOK_EVERY;
            return Move.FOUND;
        }
        /** The founding found no site: try again much later. */
        public void failed(long now) {nextLook=now+RETRY;}
    }
    private Founding founding() {
        if(founding==null) founding=new Founding(random,Math.floorMod(getId(),Founding.LOOK_EVERY));
        return founding;
    }

    /** A living founder can change warrens while an earlier entrance is still loaded. */
    boolean ownsEntrance(BurrowMouth hole) {
        if(sett==null||!getUUID().equals(warrenOwner))return false;
        for(var mouth:sett.mouths())if(hole.distanceToSqr(mouth.point())<.01)return true;
        return false;
    }
    private boolean currentOwner(ServerLevel level,UUID id) {
        return id!=null&&level.getEntity(id) instanceof Meerkat owner&&owner.isAlive()
                &&sett.equals(owner.sett)&&id.equals(owner.warrenOwner);
    }
    /** A meerkat-owned hole within {@value #JOIN_BOX} blocks: its warren, or null. One box query. */
    private Sett.Site joinLook(ServerLevel level) {
        for(var hole:level.getEntitiesOfClass(BurrowMouth.class,getBoundingBox().inflate(JOIN_BOX),h->!h.isRemoved()&&h.owner()!=null)) {
            if(level.getEntity(hole.owner()) instanceof Meerkat other&&other!=this&&other.isAlive()&&other.ownsEntrance(hole)) {
                warrenOwner=hole.owner();
                return other.sett;
            }
        }
        return null;
    }
    private void warren(ServerLevel level,long now) {
        if(sett==null) {
            Sett.Site[] joined=new Sett.Site[1];
            switch(founding().step(now,()->{joined[0]=joinLook(level);return joined[0]!=null;})) {
                case JOIN -> sett=joined[0];
                case FOUND -> {
                    var ground=new Sett.LevelGround(level,MeerkatContent.WARREN_GROUND);
                    var site=MeerkatContent.warrenSite(ground,blockPosition(),random);
                    if(site==null) founding().failed(now);
                    else {
                        sett=site;warrenOwner=getUUID();
                        Sett.ensureMouths(level,warrenOwner,site);
                    }
                }
                default -> {}
            }
            return;
        }
        if(--keepIn>0) return;
        keepIn=KEEP_EVERY;
        keepMouths(level);
    }
    /** Makes sure every hole of the warren has its decal, bound to the warren's owner (the founder, or the first member to find it gone). */
    void keepMouths(ServerLevel level) {
        if(sett==null) return;
        if(currentOwner(level,warrenOwner)) {
            Sett.ensureMouths(level,warrenOwner,sett);
            return;
        }
        UUID adopt=null;
        for(var mouth:sett.mouths()) {
            var at=mouth.point();
            for(var decal:level.getEntitiesOfClass(BurrowMouth.class,new AABB(at,at).inflate(.25)))
                if(!decal.isRemoved()&&currentOwner(level,decal.owner()))adopt=decal.owner();
        }
        warrenOwner=adopt!=null?adopt:getUUID();
        Sett.ensureMouths(level,warrenOwner,sett);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()||!(level() instanceof ServerLevel server)) return;
        long now=server.getGameTime();
        if(alarmTicks>0) alarmTicks--;
        if(alarmTicks==0) alarmPose=false;
        warren(server,now);
        syncPose();
        if(sinkAmount>0F&&!getNavigation().isDone()) getNavigation().stop();
        boolean watching=sentinel!=null&&sentinel.watch().holds()&&state()==State.SENTRY;
        if(watching) {
            // MF-V2: the watchman's song, a soft peep every 40 to 80 ticks on post.
            if(--peepIn<=0) {
                peepIn=peepGap(random.nextInt(PEEP_MAX-PEEP_MIN+1));
                FaunaVoice.say(this,"meerkat","watch",1F);
            }
            // A slow sweep of the head, in steps: -1 to 1 and back over about 240 ticks, each meerkat on its own phase.
            float sweep=Mth.sin((now+individual()*240F)/38F);
            byte scan=(byte)(Math.round(sweep*4F)*25);
            if(entityData.get(SCAN)!=scan) entityData.set(SCAN,scan);
        } else {
            peepIn=peepGap(random.nextInt(PEEP_MAX-PEEP_MIN+1));
            if(entityData.get(SCAN)!=0) entityData.set(SCAN,(byte)0);
        }
        if(Math.floorMod(now+getId(),20)==0) {
            boolean guarded=false;
            if(!watching) for(var other:level().getEntitiesOfClass(Meerkat.class,getBoundingBox().inflate(GUARD_RADIUS),m->m!=this&&m.state()==State.SENTRY)) {guarded=true;break;}
            if(entityData.get(GUARDED)!=guarded) entityData.set(GUARDED,guarded);
        }
    }
    /** The ticks between two peeps of a watchman: 40 to 80. Pure on the roll (0 to 40). */
    public static final int PEEP_MIN=40,PEEP_MAX=80;
    public static int peepGap(int roll) {return PEEP_MIN+Math.clamp(roll,0,PEEP_MAX-PEEP_MIN);}
    private int peepIn=PEEP_MIN;

    /** MF-V2 voices (meerkat.md 8): a pup begs with its own trill; a grown meerkat murmurs a contact chatter with kin within 8 while it forages; hurt (and death)
     *  is the spitting growl. The alarm and the watchman's peep are played where they happen ({@link #voice}, {@link #aiStep}). */
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        if(isBaby()) return FaunaVoice.of("meerkat","pup.beg");
        var now=state();
        if(now!=State.FORAGE&&now!=State.IDLE&&now!=State.EAT) return null;
        boolean kin=!level().getEntitiesOfClass(Meerkat.class,getBoundingBox().inflate(8),m->m!=this&&m.isAlive()).isEmpty();
        return kin?FaunaVoice.of("meerkat","chatter"):null;
    }
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return FaunaVoice.of("meerkat","hurt");}
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return FaunaVoice.of("meerkat","hurt");}

    private boolean settledForLesson() {
        return isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!isInWater()&&!isOnFire()
                &&onGround()&&hurtTime==0&&!alarmed()&&sink()<.05F&&mind().fear()<.2F
                &&getNavigation().isDone()&&getDeltaMovement().horizontalDistanceSqr()<=.04*.04;
    }

    static boolean withinLessonRange(double gapSquared,double heightDifference) {
        return gapSquared>=1&&gapSquared<=16&&Math.abs(heightDifference)<=1;
    }

    private boolean canWatch(Meerkat teacher,int elapsed) {
        if(teacher.level()!=level()||teacher.isBaby()||teacher.isInvisible()||teacher.forage==null
                ||teacher.forage.digPose()<=0||teacher.entityData.get(STATE)!=State.FORAGE.ordinal()
                ||sett==null||!sett.centre().equals(teacher.warrenCentre())
                ||warrenOwner!=null&&teacher.warrenOwner!=null&&!warrenOwner.equals(teacher.warrenOwner)
                ||!withinLessonRange(distanceToSqr(teacher),getY()-teacher.getY())
                ||!settledForLesson()||!teacher.settledForLesson())return false;
        var here=blockPosition();
        var there=teacher.blockPosition();
        if(!level().hasChunkAt(here)||!level().hasChunkAt(there))return false;
        // Check footing and sight at the start, before copying, and every fourth tick.
        // The short sight line can cross two other chunks at a corner.
        return elapsed%4!=0||level().hasChunk(here.getX()>>4,there.getZ()>>4)
                &&level().hasChunk(there.getX()>>4,here.getZ()>>4)&&digCell(level(),here)&&hasLineOfSight(teacher);
    }

    // MF-B8. Copy the adult already picked by FollowMotherGoal. A pup only rehearses
    // the motion, so it takes no claim, makes no particles and earns no meal.
    private State lesson(State normal) {
        boolean active=teacherId>=0;
        if(!active&&(!isBaby()||tickCount<nextLesson||tickCount%8!=0))return normal;
        int elapsed=active?tickCount-lessonStart:0;
        if(!isBaby()||normal!=State.IDLE||doing!=MobBehaviour.Doing.IDLE||elapsed>=WATCH_DIG+COPY_DIG
                ||!(adult instanceof Meerkat teacher)||active&&teacherId!=teacher.getId()
                ||!canWatch(teacher,elapsed)) {
            teacherId=-1;
            return normal;
        }
        if(!active) {
            teacherId=teacher.getId();
            lessonStart=tickCount;
            nextLesson=tickCount+MeerkatForageGoal.DIG_MAX;
        }
        if(elapsed>=WATCH_DIG)return State.FORAGE;
        float yaw=(float)(Mth.atan2(teacher.getZ()-getZ(),teacher.getX()-getX())*Mth.RAD_TO_DEG)-90;
        float turn=Mth.approachDegrees(getYRot(),yaw,24);
        setYRot(turn);
        setYBodyRot(turn);
        setYHeadRot(turn);
        return normal;
    }

    void syncPose() {
        byte sinkByte=(byte)Math.clamp(Math.round(sinkAmount*100F),0,100);
        if(entityData.get(SINK)!=sinkByte) entityData.set(SINK,sinkByte);
        byte b=(byte)lesson(stateNow()).ordinal();
        if(entityData.get(STATE)!=b) entityData.set(STATE,b);
    }
    /** The state this tick, by the priority of the render contract: the bark, a peek, the post, the sun row, a meal, a dig, then the doing. */
    State stateNow() {
        if(alarmPose) return State.ALARM;
        if(under!=null&&under.core().phase()==SettGoal.Phase.PEEK) return State.PEEK;
        if(sinkAmount>=.5F) return State.IDLE;
        if(sentinel!=null&&sentinel.watch().holds()&&getNavigation().isDone()) return State.SENTRY;
        if(basking) return State.BASK;
        return switch(doing) {
            case GROOM -> State.GROOM;
            case PLAY -> State.PLAY;
            case SLEEP -> State.SPRAWL;
            case GRAZE -> forage==null?State.IDLE:forage.pose();
            default -> State.IDLE;
        };
    }

    /** Hidden: over half sunk it is not pushed, fully under only a creative player hurts it (the crab's rules, {@code SettGoal}'s pure helpers). */
    @Override public boolean isPushable() {return SettGoal.pushable(sink())&&super.isPushable();}
    @Override public boolean isInvulnerableTo(ServerLevel level,DamageSource source) {
        return SettGoal.invulnerable(sinkAmount,source.isCreativePlayer())||super.isInvulnerableTo(level,source);
    }

    // ---------------------------------------------------------------- where it comes from

    /** The land stock puts it on thornveld or scrub ground ({@link MeerkatContent#inMeerkatCountry}); an egg or a command puts it anywhere. */
    public static boolean checkSpawnRules(EntityType<Meerkat> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        return MeerkatContent.inMeerkatCountry(level,pos);
    }

    /** The group a land-stock placement hands from one member to the next (vanilla's pack pattern): one group in three carries 1 to 3 pups,
     *  and the first member is never one. */
    public static final class Group implements SpawnGroupData {
        public static final int ONE_IN=3,MOST_PUPS=3;
        private int pups,members;
        public Group(RandomSource random) {pups=random.nextInt(ONE_IN)==0?1+random.nextInt(MOST_PUPS):0;}
        /** Whether the next member put down is a pup. */
        public boolean nextIsPup() {
            boolean pup=members>0&&pups>0;
            if(pup) pups--;
            members++;
            return pup;
        }
        public int pupsLeft() {return pups;}
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        // Vanilla's own baby roll is switched off; the group decides.
        super.finalizeSpawn(level,difficulty,reason,new AgeableMob.AgeableMobGroupData(false));
        var group=data instanceof Group g?g:new Group(random);
        if(reason==EntitySpawnReason.NATURAL&&group.nextIsPup()) setBaby(true);
        return group;
    }

    @Override public boolean isFood(ItemStack stack) {return false;}
    @Override public Meerkat getBreedOffspring(ServerLevel level,AgeableMob partner) {
        var child=MeerkatContent.MEERKAT.create(level,EntitySpawnReason.BREEDING);
        org.realisticworldgen.fabric.mob.LandStock.inherit(this,partner,child);
        return child;
    }
    @Override public boolean canBeLeashed() {return false;}

    // ---------------------------------------------------------------- saved

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
        output.putLong("SatedUntil",satedUntil);
        if(sett!=null) {
            var out=output.child("Warren");
            out.putLong("Centre",sett.centre().asLong());
            out.putInt("N",sett.mouths().size());
            for(int i=0;i<sett.mouths().size();i++) {
                var m=sett.mouths().get(i);
                out.putLong("S"+i,m.solid().asLong());
                out.putInt("F"+i,m.face().get3DDataValue());
            }
            if(warrenOwner!=null) out.putString("Owner",warrenOwner.toString());
        }
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
        satedUntil=input.getLongOr("SatedUntil",0);
        adult=null;
        teacherId=-1;
        nextLesson=0;
        setSett(null);
        input.child("Warren").ifPresent(in->{
            int n=in.getIntOr("N",0);
            var mouths=new ArrayList<Sett.Mouth>();
            for(int i=0;i<n&&i<Sett.MAX_MOUTHS;i++) {
                mouths.add(new Sett.Mouth(BlockPos.of(in.getLongOr("S"+i,0L)),Direction.from3DDataValue(in.getIntOr("F"+i,1))));
            }
            if(mouths.isEmpty())return;
            sett=new Sett.Site(BlockPos.of(in.getLongOr("Centre",0L)),mouths,true);
            var owner=in.getStringOr("Owner","");
            if(!owner.isEmpty()) try {warrenOwner=UUID.fromString(owner);} catch(IllegalArgumentException ignored) {}
        });
    }
}
