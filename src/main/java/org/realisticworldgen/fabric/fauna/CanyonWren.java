package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBehaviour;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdLife;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdRoutine;
import org.realisticworldgen.fabric.bird.Brood;
import org.realisticworldgen.fabric.bird.Courtship;
import org.realisticworldgen.fabric.bird.NestSites;
import org.realisticworldgen.fabric.bird.Territory;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.UUID;

/** SMALL FAUNA 2.12 (SF2-17, BIRD NESTS A5 and A7). THE CANYON WREN: a small rufous bird with a white throat that lives on canyon walls,
 *  hops and creeps over the rock with its body against the face, probes the cracks with its long bill, bobs, and sings the cascade of
 *  clear notes that falls down the scale, on {@link PerchBird} (whose wall mode finds a face and holds the bird on it).
 *
 *  <ul>
 *  <li>WALL WORK ({@link WorkGoal}, the pure rules in {@link WallHop}): in bouts of {@link WallHop#BOUT_LEAST} to
 *      {@link WallHop#BOUT_MOST} hops of {@link WallHop#HOP_LEAST} to {@link WallHop#HOP_MOST} blocks along the plane of the face, each to a
 *      block chosen with {@link Spots} (a soft pick, claimed, a jittered point of its face, never the middle), the body held against the
 *      rock ({@link #cling()} 1); a PROBE every 40 to 120 ticks of work: the bill goes into a crack and 4 block particles of the face come
 *      out ({@link #probe}); nothing is taken and no block changes. Between bouts it is {@link PerchBird}'s: a bob, a preen, then another
 *      face.</li>
 *  <li>SONG ({@link #SONG_LEAST} to {@link #SONG_MOST} ticks apart, by day, louder at dawn): from a ledge (a rock top), to which it moves
 *      when the song is due. On a rainy ledge it preens once and postpones the solo. The song is also the call of its territory
 *      ({@link Territory.ChaseGoal} cries it, {@link Courtship} SINGS it).</li>
 *  <li>FLUSH at {@link #FLUSH} blocks, to another face: {@link PerchBird#flushFrom} (14 away, then a face of its own choosing).</li>
 *  <li>THE NEST (BIRD NESTS A5): a {@code bird_nest} LEDGE on a block that juts from the wall, an overhang preferred
 *      ({@link NestSites#ledge}), four freckled white eggs, altricial chicks pinned on the nest until they fly. A STOCKED wren never
 *      nests (the stock tag, ABUNDANCE 2.3): the nests are those of wrens hatched from clutches and spawn eggs.</li></ul>
 *  Eats: nothing in the mod (probing is cosmetic). Eaten by: see {@link FoodWeb#CANYON_WREN}. Drops: nothing.
 *
 *  THE RENDER CONTRACT (2.3, 2.12): the inherited {@code flight}, {@code perched}, {@code perchAct}, {@code beg}, {@code crouch},
 *  {@code baby}, {@code wallFace}, plus {@link #cling()}, {@link #probe}, {@link #hop}, {@link #bob} and {@link #sing()}. */
public final class CanyonWren extends PerchBird implements SmallFauna {
    private static final EntityDataAccessor<Byte> HOP=SynchedEntityData.defineId(CanyonWren.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PROBE=SynchedEntityData.defineId(CanyonWren.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of section 2.12
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.2;
    /** A player within this many blocks (half when sneaking) flushes it to another face. */
    public static final double FLUSH=6;
    /** The song comes every 1200 to 2400 ticks by day. */
    public static final int SONG_LEAST=1200,SONG_MOST=2400;
    /** A song that is due and has found no ledge in this many ticks is sung from the wall. */
    public static final int SONG_WAITS=600;
    /** A territory of 14 blocks round the nest. */
    public static final double TERRITORY=14;
    /** A stocked wren that nobody is near goes at once, beyond this many blocks. */
    public static final double FAR=64;

    /** BIRD NESTS A5 and 2.2: a LEDGE on a block that juts from the wall (an overhang preferred), alone, FOUR freckled white eggs, a
     *  territory of 14 held by song, altricial chicks. The routine weights (A7) are its idle day: it looks about and hops a great deal,
     *  preens, suns on a ledge, dozes at noon and swaps faces; it never dust-bathes (there is no dust on a wall) and bathes only
     *  at a seep, so rarely. */
    public static final BirdBehaviour.Kind NESTING=new BirdBehaviour.Kind(
            BirdNestBlock.Kind.LEDGE,BirdBehaviour.ALONE,4,4,220,4200,6600,4,6,BirdEggs.Species.CANYON_WREN,false,false,
            NestSites.Finder.LEDGE)
            .lived(new BirdRoutine.Routine(2.5,1,1,4,5,1.5,.3,0,1.5,1,2),Courtship.Display.SING,TERRITORY,BirdBehaviour.Young.ALTRICIAL);

    private boolean stocked;
    private final BirdLife life=new BirdLife(getUUID());
    private int restUntil,songAt,songDueSince=-1;
    private final RainPause rainPause=new RainPause();
    private BlockPos held;
    private int sprays;
    private WallHop.Spray lastSpray;
    private Direction forced;

    public CanyonWren(EntityType<? extends CanyonWren> type,Level level) {
        super(type,level,1.5,.12,.07);
        songAt=200+random.nextInt(SONG_LEAST);
    }

    public static AttributeSupplier.Builder createAttributes() {return PerchBird.createAttributes(MAX_HEALTH,MOVEMENT_SPEED);}

    /** The stock puts it down on a canyon wall by day; an egg, a command or a hatch may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<CanyonWren> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }

    // ---------------------------------------------------------------- what the perching bird asks of a species

    @Override protected Mind.Profile profile() {return Minds.CANYON_WREN;}
    /** A face of rock to cling to, or the top of a rock (a ledge) to sing from. */
    @Override protected EnumSet<PerchFinder.Kind> perchKinds() {return EnumSet.of(PerchFinder.Kind.WALL,PerchFinder.Kind.ROCK_TOP);}
    @Override protected double flushDistance() {return FLUSH;}
    /** It bobs a great deal, preens and stretches; it never pecks the ground, dusts, drinks or sings on a whim (the song is scheduled). */
    @Override protected int actWeight(Act act) {
        return switch(act) {case BOB->3;case PREEN->2;case STRETCH->1;default->0;};
    }
    /** A face by default; a ledge when the song is due. */
    @Override protected double perchWeight(PerchFinder.Perch perch) {
        boolean ledge=perch.kind()==PerchFinder.Kind.ROCK_TOP;
        if(songDue()) return ledge?1.6:-.3;
        return ledge?-.2:.6;
    }
    /** Long on a face (it works it), short when the song is due. */
    @Override protected int dwellTicks() {
        if(songDue()) return 20+random.nextInt(40);
        return onWall()?160+random.nextInt(240):100+random.nextInt(200);
    }
    /** Taking off lets go of the block it hopped to. */
    @Override protected void tookOff() {releaseHeld();}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** Dawn (day time 22500 to 1800), the hours its song carries farthest. */
    public static boolean dawn(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=22500||t<1800;
    }
    /** The song is sung by day, dawn included (day time 22500 to 12300). */
    public static boolean songHours(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=22500||t<12300;
    }
    /** How loud the song is: full at dawn, three quarters through the rest of the day. */
    public static float songVolume(long dayTime) {return dawn(dayTime)?1F:.7F;}
    /** Ticks to the next song: 1200 to 2400. */
    public static int songIn(RandomSource random) {return SONG_LEAST+random.nextInt(SONG_MOST-SONG_LEAST+1);}

    // One preen per delayed solo, even in a long shower. On a vertical face
    // the bird needs both feet for the hold and simply waits. A dry ledge
    // under an overhang is enough to resume the normal song schedule.
    static final class RainPause {
        private boolean preened;

        Act choose(boolean ledge,boolean wet) {
            if(!wet) {preened=false;return Act.SING;}
            if(!ledge||preened) return Act.NONE;
            preened=true;
            return Act.PREEN;
        }

        static int retry(RandomSource random) {return 100+random.nextInt(101);}
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(HOP,(byte)0);
        data.define(PROBE,(byte)0);
    }
    private static byte pct(float v) {return (byte)Math.clamp(Math.round(v*100F),0,100);}
    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=pct(value);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }
    /** 1 while the body is held against a rock face (on the wall), else 0. */
    public float cling() {return onWall()||forced!=null?1F:0F;}
    /** 0..1: how far the bill is in a crack. */
    public float probe(float partial) {return entityData.get(PROBE)/100F;}
    /** 0..1: how far through a hop (0 when it is not hopping). */
    public float hop(float partial) {return entityData.get(HOP)/100F;}
    /** 0..1: a bob on a perch (the perch bird's BOB act). */
    public float bob(float partial) {
        return perchAct()==Act.BOB?Math.clamp((actTicks()+partial)/Act.BOB.ticks,0F,1F):0F;
    }
    /** 0..1: singing (the bill open, the throat up): the song or a courtship display. */
    public float sing() {return perchAct()==Act.SING||display()>0F?1F:0F;}
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- goals

    @Override protected void registerBirdGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(0,new Brood.NestlingGoal(this));
        // a chase or a courtship outranks the wall work (a goal replaces another only with a LOWER number)
        goalSelector.addGoal(1,new Territory.ChaseGoal(this,this,v->goTo(BlockPos.containing(v)),CanyonWren::songSound));
        goalSelector.addGoal(1,new Courtship.CourtshipGoal(this,this,this::flyBeside));
        goalSelector.addGoal(2,new WorkGoal());
        goalSelector.addGoal(5,new FledglingGoal());
    }
    /** How it gets beside its partner: on foot or on the wing by {@link #goTo}, then the last of it steered. */
    private Spots.Approach flyBeside(Vec3 point) {
        return Spots.approach(new Spots.Mover() {
            @Override public Vec3 position() {return CanyonWren.this.position();}
            @Override public boolean navigationDone() {return !flying()&&getNavigation().isDone();}
            @Override public void pathTo(BlockPos block,double speed) {goTo(block);}
            @Override public void stopPath() {getNavigation().stop();}
            @Override public void steerTo(Vec3 p,double speed) {getMoveControl().setWantedPosition(p.x,p.y,p.z,speed);}
        },point,1.0);
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    int priorityOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getPriority();
        return -1;
    }

    // ---------------------------------------------------------------- the wall

    /** The face of the rock it clings to looks this way (out into the air): the opposite of the way the bird looks into the wall. */
    Direction openFace() {
        if(forced!=null) return forced;
        var in=wallFace();
        return in==null?null:in.getOpposite();
    }
    private Vec3 body() {return position().add(0,getBbHeight()*.5,0);}
    private boolean clinging() {
        return openFace()!=null&&!flying()&&!isBaby()&&!nestBusy()&&!hovering()&&mind().fear()<.5F;
    }
    /** A level read as a wall. */
    record LevelWall(LevelReader level) implements WallHop.Wall {
        @Override public boolean rock(BlockPos pos) {return PerchFinder.LevelSite.rock(level.getBlockState(pos));}
        @Override public boolean open(BlockPos pos) {
            var s=level.getBlockState(pos);
            return s.getCollisionShape(level,pos).isEmpty()&&s.getFluidState().isEmpty();
        }
    }
    private void releaseHeld() {
        if(held!=null&&level()!=null&&!level().isClientSide()) Spots.Claims.of(level()).release(held,WallHop.CLAIM,getUUID());
        held=null;
    }
    /** The last probe's spray (the tests read it; the server sends it). */
    WallHop.Spray lastSprayForTest() {return lastSpray;}
    int spraysForTest() {return sprays;}
    BlockPos heldForTest() {return held;}
    /** Treats the bird as clinging to a wall that looks {@code open} (the real hold is {@link PerchBird}'s and private). */
    void clingForTest(Direction open) {forced=open;}

    /** One bout of work on the wall: hops, with a probe whenever one is due, then it lets the perch goal have the bird. */
    final class WorkGoal extends Goal {
        private enum Mode {WAIT,HOP,PROBE}
        private Mode mode=Mode.WAIT;
        private int wait,hopsLeft,into,length,probeLeft=-1;
        private Vec3 from,to;
        private boolean over;
        WorkGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}

        @Override public boolean canUse() {
            return !level().isClientSide()&&tickCount>=restUntil&&clinging();
        }
        @Override public boolean canContinueToUse() {return !over&&clinging();}
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {
            over=false;mode=Mode.WAIT;
            hopsLeft=WallHop.bout(random);
            wait=WallHop.pause(random)/2;
            if(probeLeft<0) probeLeft=WallHop.probeIn(random);
            var face=openFace();
            // the block it clings to is its own while it works, so another wren does not hop onto it
            var here=WallHop.supportOf(body(),face);
            if(held==null||!held.equals(here)) {
                releaseHeld();
                if(Spots.Claims.of(level()).claim(here,WallHop.CLAIM,getUUID(),1,level().getGameTime())) held=here;
            }
        }
        @Override public void tick() {
            var face=openFace();
            if(face==null) {over=true;return;}
            long now=level().getGameTime();
            if(held!=null&&tickCount%20==0) Spots.Claims.of(level()).refresh(held,WallHop.CLAIM,getUUID(),now);
            switch(mode) {
                case HOP->hopTick(face);
                case PROBE->probeTick(face);
                default->{
                    getLookControl().setLookAt(getX()-face.getStepX(),getEyeY(),getZ()-face.getStepZ());
                    if(probeLeft>0) probeLeft--;
                    if(probeLeft<=0) {mode=Mode.PROBE;into=0;}
                    else if(--wait<=0) {
                        if(hopsLeft<=0) {over=true;return;}
                        startHop(face,now);
                    }
                }
            }
        }
        private void startHop(Direction face,long now) {
            var hop=WallHop.choose(new LevelWall(level()),Spots.Claims.of(level()),getUUID(),body(),face,random,now);
            if(hop==null) {hopsLeft=0;wait=0;return;}
            var old=held;
            held=hop.support();
            if(old!=null&&!old.equals(held)) Spots.Claims.of(level()).release(old,WallHop.CLAIM,getUUID());
            from=body();to=hop.point();length=hop.ticks();into=0;mode=Mode.HOP;
        }
        private void hopTick(Direction face) {
            into++;
            var p=WallHop.along(from,to,face,(float)into/length);
            setPos(p.x,p.y-getBbHeight()*.5,p.z);
            setDeltaMovement(Vec3.ZERO);
            sync(HOP,(float)into/length);
            if(into>=length) {
                setPos(to.x,to.y-getBbHeight()*.5,to.z);
                sync(HOP,0F);
                hopsLeft--;mode=Mode.WAIT;wait=WallHop.pause(random);
            }
        }
        private void probeTick(Direction face) {
            sync(PROBE,WallHop.billAt(into));
            if(into==Math.round(WallHop.PROBE_TICKS/3F)) spray(face);
            if(++into>=WallHop.PROBE_TICKS) {
                sync(PROBE,0F);
                probeLeft=WallHop.probeIn(random);
                mode=Mode.WAIT;wait=Math.max(wait,WallHop.pause(random)/2);
            }
        }
        @Override public void stop() {
            mode=Mode.WAIT;into=0;
            sync(HOP,0F);sync(PROBE,0F);
            // a bout ends with a rest on the perch goal's clock; a bout cut short (a flush, a chase) rests briefly
            restUntil=tickCount+(over?WallHop.rest(random):10);
        }
    }

    /** Four block particles of the face the bill is in: a state is READ for them and nothing is written. */
    private void spray(Direction face) {
        var spray=WallHop.spray(body(),face);
        lastSpray=spray;sprays++;
        if(level() instanceof ServerLevel server) {
            var state=server.getBlockState(spray.block());
            if(!state.isAir()) {
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),spray.at().x,spray.at().y,spray.at().z,
                        spray.count(),.04,.04,.04,.02);
            }
        }
    }

    /** A chick free of its nest but not yet grown walks about, close to the ground. */
    private final class FledglingGoal extends WaterAvoidingRandomStrollGoal {
        FledglingGoal() {super(CanyonWren.this,.7);}
        @Override public boolean canUse() {return isBaby()&&pinPoint()==null&&super.canUse();}
        @Override public boolean canContinueToUse() {return isBaby()&&pinPoint()==null&&super.canContinueToUse();}
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        setDisplay(life.displaying()?1F:0F);
        if(onWall()&&held!=null&&tickCount%20==0) Spots.Claims.of(level()).refresh(held,WallHop.CLAIM,getUUID(),level().getGameTime());
        long clock=level().getDefaultClockTime();
        if(perchAct()==Act.SING&&actTicks()==2) song(clock);
        boolean due=tickCount>=songAt&&songHours(clock)&&!isBaby()&&!nestBusy()&&!flying();
        if(!due) {songDueSince=-1;return;}
        if(songDueSince<0) songDueSince=tickCount;
        // it sings from a ledge; a song that has found none in SONG_WAITS ticks is sung from the wall
        boolean ledge=perched()&&!onWall(),waited=tickCount-songDueSince>=SONG_WAITS&&perched();
        if((ledge||waited)&&perchAct()==Act.NONE&&mind().fear()<.2F) {
            if(life.displaying()||crouching()||carryingFood()||isPassenger()||isInWater()
                    ||!isAlive()||isNoAi()||hurtTime>0||isOnFire()) return;
            var here=blockPosition();
            if(!level().hasChunkAt(here)) return;
            Act choice=rainPause.choose(ledge,level().isRainingAt(here));
            if(choice!=Act.NONE) setAct(choice);
            songAt=tickCount+(choice==Act.SING?songIn(random):RainPause.retry(random));
            songDueSince=-1;
        }
    }
    /** Whether the song is due now (the perch weights take it to a ledge). */
    public boolean songDue() {return tickCount>=songAt&&songHours(level().getDefaultClockTime())&&!isBaby();}
    void setSongAtForTest(int at) {songAt=at;}
    int songAtForTest() {return songAt;}

    // ---------------------------------------------------------------- the nest (a ledge on the wall)

    @Override public BirdBehaviour.Kind kind() {return NESTING;}
    @Override public AgeableMob chick() {return FaunaTwoContent.CANYON_WREN.create(level(),EntitySpawnReason.BREEDING);}
    @Override public boolean needsMate() {return true;}
    @Override public UUID mate() {return life.mate();}
    @Override public void setMate(UUID mate) {life.setMate(mate);}
    @Override public boolean male() {return life.male();}
    @Override public void setMale(boolean male) {life.setMale(male);}
    @Override public byte act() {return life.act();}
    @Override public void setAct(byte act,int ticks) {life.setAct(act,ticks);}
    @Override public SoundEvent callSound() {return songSound();}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        var out=super.finalizeSpawn(level,difficulty,reason,group);
        life.spawned(this,level,reason);
        return out;
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    /** A stocked wren carries the stock tag too: {@code NestingGoal} then lays no nest (a stocked animal writes no block, ABUNDANCE 2.3)
     *  and its young inherit the tag. */
    @Override public void setStocked(boolean stocked) {
        this.stocked=stocked;
        if(stocked) addTag(LandStock.TAG);
    }
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&stocked&&!SmallFaunaStock.persistent(this)&&server.getNearestPlayer(this,FAR)==null) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public void remove(Entity.RemovalReason reason) {
        releaseHeld();
        super.remove(reason);
    }

    // ---------------------------------------------------------------- the voices (2.0.6): the song is SF2-41b-ii's; hurt and death stay vanilla

    /** HOOK ({@code canyon_wren.song}): the descending cascade, the mod's own {@code mob.canyon_wren.song}. */
    static SoundEvent songSound() {return org.realisticworldgen.fabric.AtmosphereContent.voice("canyon_wren","song");}
    private void song(long clock) {
        if(!level().isClientSide()) playSound(songSound(),songVolume(clock),.97F+random.nextFloat()*.06F);
    }
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.CANYON_WREN_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.CANYON_WREN_DEATH;}
    @Override protected float getSoundVolume() {return .5F;}
    @Override public float getVoicePitch() {return isBaby()?1.13F:.97F+random.nextFloat()*.08F;}

    // ---------------------------------------------------------------- saved

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        life.save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        life.load(input);
    }
}
