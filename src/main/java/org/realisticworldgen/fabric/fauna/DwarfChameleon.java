package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.EricaBlock;
import org.realisticworldgen.fabric.FynbosPlantBlock;
import org.realisticworldgen.fabric.ProteaBlock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.function.Predicate;

/** SMALL FAUNA 2.31 (SF2-38). The CAPE DWARF CHAMELEON of the fynbos: a small chameleon that climbs slowly through restios and heaths,
 *  rocking back and forth as it walks like a leaf in the wind, and whose colour follows its mood.
 *
 *  <ul>
 *  <li>PERCH ({@link PerchAboutGoal}): it picks a loose spot within {@link #SPOT_R} ({@link Spots}: a scan with a random start, a
 *      softmax pick and a claim of one, so they never all go to one block) on top of a {@link FynbosPlantBlock} or on a leaf block,
 *      WALKS to it slowly ({@link #MOVEMENT_SPEED}) over the ground or the leaves, CLIMBS to the top of the plant ({@link #CLIMB_RATE}
 *      a tick; the plant has no collision, so the climb is its own, with gravity off while it is up), holds the perch
 *      {@link #HOLD_MIN} to {@link #HOLD_MAX} ticks, climbs down and rests before the next.</li>
 *  <li>ROCK: the gait phase {@link #rock()} advances with the distance moved ({@link #ROCK_STRIDE} blocks a cycle); {@link #rockSway}
 *      is two steps forward and a sway back, and the same phase drifts slowly on a perch (a leaf in the wind).</li>
 *  <li>TONGUE: every {@link #TONGUE_MIN} to {@link #TONGUE_MAX} ticks, at an erica or king protea, or a nearby garden bloom within
 *      {@link #TONGUE_REACH} of its mouth, out in 3 ticks, back in 4 ({@link #tongueAt}). NOTHING IS TAKEN: practice, like the
 *      archerfish's leaf; no block changes, no entity is touched, never an insect.</li>
 *  <li>DISPLAY: another chameleon within {@link #DISPLAY_RANGE}: skin DISPLAY and the body flattened sideways ({@link #puff()}).</li>
 *  <li>STRESS: a player within {@link #STRESS_RANGE}, or a hurt: skin DARK, a hiss ({@link #hissVoice}), and on a perch it moves to the
 *      far side of the plant from the threat ({@link #hide()}) and does not leave the perch while it lasts.</li>
 *  <li>NIGHT ({@link SleepGoal}): asleep on the HIGHEST perch within {@link #SLEEP_R}, skin PALE, until day or a stress.</li>
 *  </ul>
 *  The four colour states are the {@link Skin} byte ({@link SkinStates}): one whole-skin swap on the tick it changes, nothing in
 *  between. Eats: nothing in the mod. Eaten by: nothing ({@link FoodWeb#CHAMELEON}). Drops: none.
 *
 *  THE RENDER CONTRACT (2.3 and 2.31): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()}, {@link #skin()},
 *  {@link #rock()}, {@link #tongue()} (0..1), {@link #perch()} (0 on the ground, 1 on the top), {@link #puff()} (0..1),
 *  {@link #hide()} (0..1). */
public final class DwarfChameleon extends PathfinderMob implements Mind.Holder,SmallFauna {
    /** The four colour states (2.31): each a solid family of 2 to 3 tones, never a pattern. */
    public enum Skin {CALM,DISPLAY,DARK,PALE}

    private static final EntityDataAccessor<Byte> SKIN=SkinStates.define(DwarfChameleon.class);
    private static final EntityDataAccessor<Byte> PERCH=SynchedEntityData.defineId(DwarfChameleon.class,EntityDataSerializers.BYTE),
            PUFF=SynchedEntityData.defineId(DwarfChameleon.class,EntityDataSerializers.BYTE),
            HIDE=SynchedEntityData.defineId(DwarfChameleon.class,EntityDataSerializers.BYTE),
            TONGUE=SynchedEntityData.defineId(DwarfChameleon.class,EntityDataSerializers.BYTE),
            REACH=SynchedEntityData.defineId(DwarfChameleon.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers of section 2.31
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.08;
    /** The top of a fynbos plant above its cell's floor: its shape is 14 of 16 high. */
    public static final double PLANT_TOP=14.0/16.0;
    /** Blocks a tick it climbs a plant, and the ticks a climb takes. */
    public static final double CLIMB_RATE=.025;
    /** A perch is looked for within this many blocks and this many up or down; sleeping looks within {@link #SLEEP_R}. */
    public static final int SPOT_R=4,SPOT_DY=2,SLEEP_R=4,SLEEP_DY=3,TRIP_GIVE_UP=400;
    /** Ticks it holds a perch, and the rest between trips. */
    public static final int HOLD_MIN=200,HOLD_MAX=600,REST_MIN=40,REST_MAX=160;
    /** The trip is at least this far (blocks). */
    public static final double[] TRIP_LEAST={1.5,2.5};
    /** The gait: blocks of walking a full rock cycle (two steps forward, a sway back) takes; and the idle drift of the phase a tick on a perch. */
    public static final double ROCK_STRIDE=.3,ROCK_IDLE=.004;
    /** The tongue: ticks between strikes, the reach from the mouth, ticks out and back (so the strike is 7 ticks). */
    public static final int TONGUE_MIN=300,TONGUE_MAX=900,TONGUE_OUT=3,TONGUE_BACK=4,TONGUE_RETRY=100;
    public static final double TONGUE_REACH=1.5;
    /** Another chameleon this near makes it DISPLAY; a player this near stresses it; ticks a stress lasts after its cause; ticks a rise or fall in puff and hide take. */
    public static final double DISPLAY_RANGE=3,STRESS_RANGE=2;
    public static final int STRESS_HOLD=60,SENSE_EVERY=10,EASE_TICKS=10,HISS_EVERY=100;
    /** How far from the middle of its plant it goes to keep the plant between itself and the threat. */
    public static final double HIDE_OFFSET=.2;
    /** Claim kind on {@link Spots.Claims} (its own; a perch holds one chameleon). */
    public static final byte CLAIM_PERCH=95;
    /** What stresses it: a player who is not a spectator. */
    public static final Predicate<Entity> STRESSORS=e->e instanceof Player p&&!p.isSpectator();

    private enum Stage {GROUND,CLIMBING,PERCHED,DESCENDING}

    private boolean stocked;
    private Mind mind;
    private Stage stage=Stage.GROUND;
    private BlockPos perchCell;
    private boolean perchPlant;
    private Vec3 perchPoint=Vec3.ZERO,threatAt=Vec3.ZERO;
    private boolean asleep,displaying;
    private int hisses;
    private int stressUntil=Integer.MIN_VALUE,lastHiss=Integer.MIN_VALUE / 2,nextTongue,tongueT;
    private float puffAmount,hideAmount,rockPhase,rockPhaseO,walk,walkO,lastHealth;
    private Vec3 tonguePoint;
    private Bloom practice;

    // A restored animal may still have no stored coat. Never give it a fresh roll.
    private boolean freshCoat = true;

    boolean claimFreshCoat() {
        boolean fresh = freshCoat;
        freshCoat = false;
        return fresh;
    }

    public DwarfChameleon(EntityType<? extends DwarfChameleon> type,Level level) {
        super(type,level);
        nextTongue=rollTongue(random);
        lastHealth=getHealth();
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE,8);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.DWARF_CHAMELEON,random);return mind;}
    @Override public boolean canBreatheUnderwater() {return false;}

    // ---------------------------------------------------------------- the pure rules (the tests read these)

    /** The colour state for a mood: stress wins (DARK), then sleep (PALE), then the display (brighter), else CALM. */
    public static Skin skinFor(boolean stressed,boolean displaying,boolean asleep) {
        if(stressed) return Skin.DARK;
        if(asleep) return Skin.PALE;
        return displaying?Skin.DISPLAY:Skin.CALM;
    }
    /** The sway of the gait at {@code phase} (cycles; any real): two steps forward (the two positive lobes) and one half-size sway back
     *  (the negative lobe), in [-1, 1], zero at each third of the cycle. */
    public static float rockSway(float phase) {
        float p=phase-(float)Math.floor(phase);
        float third=p*3F;
        int lobe=(int)third;
        float s=(float)Math.sin(Math.PI*(third-lobe));
        return lobe<2?s:-.5F*s;
    }
    /** The tongue 0..1 at strike tick {@code t}: 0 before (and after), out to 1 in {@link #TONGUE_OUT} ticks, back in {@link #TONGUE_BACK}. */
    public static float tongueAt(int t) {
        if(t<=0||t>TONGUE_OUT+TONGUE_BACK) return 0F;
        if(t<=TONGUE_OUT) return t/(float)TONGUE_OUT;
        return 1F-(t-TONGUE_OUT)/(float)(TONGUE_BACK);
    }
    public static int rollTongue(RandomSource random) {return TONGUE_MIN+random.nextInt(TONGUE_MAX-TONGUE_MIN+1);}
    public static int rollHold(RandomSource random) {return HOLD_MIN+random.nextInt(HOLD_MAX-HOLD_MIN+1);}
    public static int rollRest(RandomSource random) {return REST_MIN+random.nextInt(REST_MAX-REST_MIN+1);}
    /** Whether a player at {@code distance} (across the ground) stresses it (inclusive at the edge), and whether another chameleon does the display. */
    public static boolean stressedBy(double distance) {return distance<=STRESS_RANGE;}
    public static boolean displayAt(double distance) {return distance<=DISPLAY_RANGE;}
    /** The offset from the middle of the plant that keeps the plant between the chameleon and a threat at {@code (awayX, awayZ)} from it (the
     *  direction pointing AWAY from the threat; need not be unit). Zero when there is no direction. */
    public static Vec3 hideOffset(double awayX,double awayZ) {
        double len=Math.sqrt(awayX*awayX+awayZ*awayZ);
        return len<1e-9?Vec3.ZERO:new Vec3(awayX/len*HIDE_OFFSET,0,awayZ/len*HIDE_OFFSET);
    }
    /** A stocked chameleon that nobody is near goes at once, beyond 64 blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}

    /** The y a chameleon stands at on the perch in {@code cell}: the top of a fynbos plant there (its shape is 14 of 16 high), or the
     *  top of the leaf block below an empty cell; NaN when the cell is no perch. Headroom (a free cell above) is needed either way. */
    public static double perchTop(LevelReader level,BlockPos cell) {
        var state=level.getBlockState(cell);
        if(state.getBlock() instanceof FynbosPlantBlock) {
            if(!level.getFluidState(cell).isEmpty()||!level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty()) return Double.NaN;
            return cell.getY()+PLANT_TOP;
        }
        if(state.getCollisionShape(level,cell).isEmpty()&&level.getFluidState(cell).isEmpty()&&level.getBlockState(cell.below()).is(BlockTags.LEAVES)
                &&level.getBlockState(cell.above()).getCollisionShape(level,cell.above()).isEmpty()) return cell.getY();
        return Double.NaN;
    }
    public static boolean isPerch(LevelReader level,BlockPos cell) {return !Double.isNaN(perchTop(level,cell));}
    public static boolean isPlantPerch(LevelReader level,BlockPos cell) {return level.getBlockState(cell).getBlock() instanceof FynbosPlantBlock;}
    /** Whether the block at {@code cell} has a flower head: an erica (it flowers all over), or the head of a king protea. */
    public static boolean flowerHead(LevelReader level,BlockPos cell) {
        var state=level.getBlockState(cell);
        if(state.getBlock() instanceof EricaBlock) return true;
        return state.getBlock() instanceof ProteaBlock&&state.getValue(ProteaBlock.PART)==ProteaBlock.Part.HEAD;
    }
    /** The flower head nearest to {@code (x, y, z)} within {@code reach} (the middle of its cell), or null. Looks at the cells within reach only. */
    public static Vec3 flowerHeadNear(LevelReader level,double x,double y,double z,double reach) {
        int r=(int)Math.ceil(reach);
        var base=BlockPos.containing(x,y,z);
        Vec3 best=null;double bestD=reach*reach+1e-9;
        var cell=new BlockPos.MutableBlockPos();
        for(int dx=-r;dx<=r;dx++) for(int dy=-r;dy<=r;dy++) for(int dz=-r;dz<=r;dz++) {
            cell.set(base.getX()+dx,base.getY()+dy,base.getZ()+dz);
            double cx=cell.getX()+.5,cy=cell.getY()+.5,cz=cell.getZ()+.5;
            double d=(cx-x)*(cx-x)+(cy-y)*(cy-y)+(cz-z)*(cz-z);
            if(d<=bestD&&level.hasChunkAt(cell)&&flowerHead(level,cell)) {bestD=d;best=new Vec3(cx,cy,cz);}
        }
        return best;
    }
    /** The HIGHEST perch within {@code r} blocks across and {@code dy} up or down of {@code from}, to sleep on: the greatest {@link #perchTop};
     *  ties go to the nearest, then to the lowest position (so it is the same answer every time). Null when there is none. */
    public static BlockPos highestPerch(LevelReader level,BlockPos from,int r,int dy) {
        BlockPos best=null;double bestTop=Double.NEGATIVE_INFINITY,bestD=0;
        var cell=new BlockPos.MutableBlockPos();
        for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) for(int y=-dy;y<=dy;y++) {
            cell.set(from.getX()+dx,from.getY()+y,from.getZ()+dz);
            if(!level.hasChunkAt(cell)) continue;
            double top=perchTop(level,cell);
            if(Double.isNaN(top)) continue;
            double d=cell.distSqr(from);
            if(best==null||top>bestTop+1e-9||(Math.abs(top-bestTop)<=1e-9&&(d<bestD||(d==bestD&&cell.asLong()<best.asLong())))) {
                best=cell.immutable();bestTop=top;bestD=d;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- synced state and the render contract

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        SkinStates.init(data,SKIN);
        data.define(PERCH,(byte)0);data.define(PUFF,(byte)0);data.define(HIDE,(byte)0);data.define(TONGUE,(byte)0);data.define(REACH,(byte)0);
    }
    /** 0..1 from the UUID, for asymmetry. */
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: how fast it is moving now (a slow walk). */
    public float swim() {return walk;}
    /** 1 while it is stressed (the colour is dark and it keeps still). */
    public float flee() {return stressed()?1F:0F;}
    public Skin skin() {return SkinStates.get(entityData,SKIN,Skin.values());}
    boolean setSkin(Skin skin) {return SkinStates.set(entityData,SKIN,skin,Skin.values());}
    /** The gait phase in cycles (see {@link #rockSway}); the client smooths it with {@link #rockO()}. */
    public float rock() {return rockPhase;}
    public float rockO() {return rockPhaseO;}
    /** 0..1: the tongue out of the mouth now. {@link #tongueReach()} is how far it goes (blocks). */
    public float tongue() {return tongueAt(entityData.get(TONGUE));}
    public float tongueReach() {return entityData.get(REACH)/10F;}
    /** 0..1: 0 on the ground, 1 at the top of its perch (tail curled down round it). */
    public float perch() {return entityData.get(PERCH)/100F;}
    /** 0..1: the body flattened sideways for the display. */
    public float puff() {return entityData.get(PUFF)/100F;}
    /** 0..1: how far round to the far side of its plant it has gone. */
    public float hide() {return entityData.get(HIDE)/100F;}
    public float walk() {return walk;}
    public boolean asleep() {return asleep;}
    public boolean displaying() {return displaying;}
    public boolean stressed() {return tickCount<stressUntil;}
    /** How many times it has hissed (a test reads this; the sound itself is {@link #hissVoice}). */
    public int hisses() {return hisses;}
    public boolean perched() {return stage==Stage.PERCHED;}
    public boolean climbing() {return stage==Stage.CLIMBING||stage==Stage.DESCENDING;}
    public BlockPos perchCell() {return perchCell;}
    public int tongueTick() {return entityData.get(TONGUE);}
    public Vec3 tonguePoint() {return tonguePoint;}

    // ---------------------------------------------------------------- what it senses

    /** Something stressing it is near (the senses call this; a test or a hurt may too). Remembered for {@link #STRESS_HOLD} ticks. */
    public void stressFrom(Vec3 where) {
        boolean wasStressed=stressed();
        threatAt=where==null?position():where;
        stressUntil=tickCount+STRESS_HOLD;
        asleep=false;
        if(!wasStressed&&tickCount-lastHiss>=HISS_EVERY) {
            lastHiss=tickCount;hisses++;
            level().playSound(null,getX(),getY(),getZ(),hissVoice(),SoundSource.NEUTRAL,.4F,1.0F+random.nextFloat()*.1F);
        }
    }
    /** The nearest entity the predicate accepts within {@code range} blocks ACROSS the ground (and two up or down): a chameleon on top of a plant
     *  stands about a block above a player's feet, and that must not push a player at 1.8 blocks out of the stress range of 2. */
    private Entity nearestAcross(double range,Predicate<Entity> accepts) {
        Entity best=null;double closest=range*range;
        for(var e:level().getEntities(this,getBoundingBox().inflate(range,2,range),accepts::test)) {
            double dx=e.getX()-getX(),dz=e.getZ()-getZ(),d=dx*dx+dz*dz;
            if(d<=closest) {closest=d;best=e;}
        }
        return best;
    }
    private void sense() {
        var player=nearestAcross(STRESS_RANGE,STRESSORS);
        if(player!=null) stressFrom(player.position());
        displaying=nearestAcross(DISPLAY_RANGE,e->e instanceof DwarfChameleon c&&c!=this&&c.isAlive())!=null;
    }
    boolean night() {return SmallFaunaStock.Rules.night(level().getDefaultClockTime());}
    private Spots.Env env() {return new Spots.LevelEnv(level());}

    // ---------------------------------------------------------------- goals

    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new SleepGoal());
        goalSelector.addGoal(2,new PerchAboutGoal());
        goalSelector.addGoal(3,new RandomLookAroundGoal(this));
    }
    /** Mob's constructor builds goals only on a ServerLevel; the tests' plain level is not one, so they ask for the goals here. */
    void buildGoalsForTest() {registerGoals();}
    java.util.List<String> goalNames() {
        var out=new java.util.ArrayList<String>();
        for(var wrapped:goalSelector.getAvailableGoals()) {
            var type=wrapped.getGoal().getClass();
            out.add((type.isAnonymousClass()?type.getSuperclass():type).getSimpleName());
        }
        return out;
    }
    Goal goalOf(Class<?> type) {
        for(var wrapped:goalSelector.getAvailableGoals()) if(type.isInstance(wrapped.getGoal())) return wrapped.getGoal();
        return null;
    }
    int targetGoalCount() {return targetSelector.getAvailableGoals().size();}

    /** A walk to a perch and a hold on it. Phases: WALK (an approach to a jittered point), CLIMB (the plant's, own movement), HOLD (200 to
     *  600 ticks, and for as long as it is stressed), then it climbs down and rests. */
    public class PerchAboutGoal extends Goal {
        private int next=20,trip,hold;
        private BlockPos cell;
        private Vec3 point;
        private Spots.Approach approach;
        private boolean up;
        public PerchAboutGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
        @Override public boolean canUse() {
            if(tickCount<next||isPassenger()||asleep||stage!=Stage.GROUND||!onGround()||isInWater()) return false;
            next=tickCount+rollRest(random);
            var from=blockPosition();
            for(double least:TRIP_LEAST) {
                cell=Spots.choose(env(),Spots.Claims.of(level()),CLAIM_PERCH,1,getUUID(),from,SPOT_R,SPOT_DY,random,
                        c->isPerch(level(),c)&&c.distSqr(from)>=least*least,c->flowerHeadNear(level(),c.getX()+.5,c.getY()+.5,c.getZ()+.5,TONGUE_REACH)!=null?1.0:0.0,
                        1.5,level().getGameTime());
                if(cell!=null) break;
            }
            if(cell==null) return false;
            point=Spots.jitter(env(),cell,random,.25);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(DwarfChameleon.this,point,1.0);
            trip=0;hold=rollHold(random);up=false;
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(cell==null||asleep||!isPerch(level(),cell)) return false;
            if(!up) return trip<TRIP_GIVE_UP&&approach.state()!=Spots.State.GAVE_UP;
            return hold>0||stressed();
        }
        @Override public void tick() {
            if(!up) {
                trip++;
                var state=approach.state()==Spots.State.MOVING?approach.tick():approach.state();
                if(state==Spots.State.ARRIVED) {
                    up=true;
                    getNavigation().stop();
                    beginPerch(cell,point);
                }
                return;
            }
            Spots.Claims.of(level()).refresh(cell,CLAIM_PERCH,getUUID(),level().getGameTime());
            if(stage==Stage.PERCHED&&!stressed()) hold--;
        }
        @Override public void stop() {
            approach=null;point=null;
            getNavigation().stop();
            leavePerch();
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_PERCH,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
        public Vec3 point() {return point;}
    }

    /** NIGHT: asleep on the highest perch within {@link #SLEEP_R}, skin PALE, until day or a stress. */
    public class SleepGoal extends Goal {
        private BlockPos cell;
        private Vec3 point;
        private Spots.Approach approach;
        private int trip;
        private boolean up;
        public SleepGoal() {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        @Override public boolean canUse() {
            if(!night()||stressed()||isPassenger()||isInWater()||stage==Stage.DESCENDING||(stage==Stage.GROUND&&!onGround())) return false;
            if(stage==Stage.PERCHED) {cell=perchCell;point=perchPoint;up=true;return true;}
            cell=highestPerch(level(),blockPosition(),SLEEP_R,SLEEP_DY);
            if(cell==null) return false;
            if(!Spots.Claims.of(level()).claim(cell,CLAIM_PERCH,getUUID(),1,level().getGameTime())) {cell=null;return false;}
            point=Spots.jitter(env(),cell,random,.2);
            if(point==null) point=Vec3.atBottomCenterOf(cell);
            approach=Spots.approach(DwarfChameleon.this,point,1.0);
            trip=0;up=false;
            return true;
        }
        @Override public boolean canContinueToUse() {
            if(!night()||stressed()||cell==null||!isPerch(level(),cell)) return false;
            return up||(trip<TRIP_GIVE_UP&&approach.state()!=Spots.State.GAVE_UP);
        }
        @Override public void tick() {
            if(!up) {
                trip++;
                var state=approach.state()==Spots.State.MOVING?approach.tick():approach.state();
                if(state==Spots.State.ARRIVED) {up=true;getNavigation().stop();beginPerch(cell,point);}
                return;
            }
            asleep=stage==Stage.PERCHED;
            Spots.Claims.of(level()).refresh(cell,CLAIM_PERCH,getUUID(),level().getGameTime());
        }
        @Override public void stop() {
            asleep=false;
            approach=null;point=null;
            getNavigation().stop();
            leavePerch();
            if(cell!=null) {Spots.Claims.of(level()).release(cell,CLAIM_PERCH,getUUID());cell=null;}
        }
        public BlockPos cell() {return cell;}
    }

    // ---------------------------------------------------------------- the perch

    /** Starts the perch at {@code cell}, at the horizontal position of {@code at}. A plant is CLIMBED (gravity off, up at {@link #CLIMB_RATE}); a leaf block
     *  is stood on (the cell is above it). */
    public void beginPerch(BlockPos cell,Vec3 at) {
        perchCell=cell;
        perchPlant=isPlantPerch(level(),cell);
        perchPoint=new Vec3(at.x,cell.getY(),at.z);
        if(perchPlant) {
            stage=Stage.CLIMBING;
            setNoGravity(true);
            setDeltaMovement(Vec3.ZERO);
            setPos(perchPoint.x,Math.max(getY(),cell.getY()),perchPoint.z);
        } else {
            stage=Stage.PERCHED;
        }
    }
    /** Ends the perch: down the plant if it is up one, else just off it. */
    public void leavePerch() {
        if(stage==Stage.GROUND) return;
        if(perchPlant&&perchCell!=null) {stage=Stage.DESCENDING;return;}
        release();
    }
    private void release() {
        stage=Stage.GROUND;
        setNoGravity(false);
        perchCell=null;
    }
    /** The plant top (or leaf top) y of the current perch. */
    public double perchY() {return perchCell==null?getY():perchCell.getY()+(perchPlant?PLANT_TOP:0);}

    /** One tick of the perch (server): the climb, the hold (with the hide), the descent. */
    void perchStep() {
        if(stage==Stage.GROUND) {
            // the stage is not saved but NoGravity is: a plant perch unloaded mid-climb comes back GROUND with gravity still off
            if(isNoGravity()) setNoGravity(false);
            setPerchAmount(0F);return;
        }
        if(perchCell!=null&&(tickCount+getId())%5==0&&Double.isNaN(perchTop(level(),perchCell))) {
            // the plant it sat on was broken (or the leaves): it lets go
            release();setPerchAmount(0F);return;
        }
        double floorY=perchCell.getY(),top=perchY();
        switch(stage) {
            case CLIMBING->{
                double y=Math.min(top,getY()+CLIMB_RATE);
                setPos(perchPoint.x,y,perchPoint.z);
                setDeltaMovement(Vec3.ZERO);
                if(y>=top-1e-9) stage=Stage.PERCHED;
            }
            case DESCENDING->{
                double y=Math.max(floorY,getY()-CLIMB_RATE);
                setPos(getX(),y,getZ());
                setDeltaMovement(Vec3.ZERO);
                if(y<=floorY+1e-9) release();
            }
            case PERCHED->{
                // the hide: round to the far side of the plant from the threat while it lasts
                float target=stressed()?1F:0F;
                hideAmount=target>hideAmount?Math.min(target,hideAmount+1F/EASE_TICKS):Math.max(target,hideAmount-1F/EASE_TICKS);
                var away=hideOffset(getX()-threatAt.x,getZ()-threatAt.z);
                if(target>0F&&away.equals(Vec3.ZERO)) away=hideOffset(perchPoint.x-threatAt.x,perchPoint.z-threatAt.z);
                if(perchPlant) {
                    double hx=perchCell.getX()+.5+away.x,hz=perchCell.getZ()+.5+away.z;
                    double px=Mth.lerp(hideAmount,perchPoint.x,hx),pz=Mth.lerp(hideAmount,perchPoint.z,hz);
                    setPos(px,top,pz);
                    setDeltaMovement(Vec3.ZERO);
                }
                if(hideAmount>0F&&stressed()) {
                    float yaw=(float)(Math.toDegrees(Math.atan2(threatAt.z-getZ(),threatAt.x-getX()))+90.0);
                    setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
                }
            }
            default->{}
        }
        if(stage!=Stage.PERCHED&&hideAmount>0F) hideAmount=Math.max(0F,hideAmount-1F/EASE_TICKS);
        setPerchAmount(stage==Stage.PERCHED?1F:perchPlant?(float)Math.clamp((getY()-floorY)/PLANT_TOP,0,1):0F);
    }
    private void setPerchAmount(float amount) {
        byte b=(byte)Math.clamp(Math.round(amount*100F),0,100);
        if(entityData.get(PERCH)!=b) entityData.set(PERCH,b);
    }
    private void easeByte(EntityDataAccessor<Byte> accessor,float value) {
        byte b=(byte)Math.clamp(Math.round(value*100F),0,100);
        if(entityData.get(accessor)!=b) entityData.set(accessor,b);
    }

    // ---------------------------------------------------------------- the tongue

    /** A fallback for vanilla gardens. Only face neighbours at mouth height, never through a corner. */
    record Bloom(BlockPos cell,BlockState state) {
        static Bloom nearest(LevelReader level,Vec3 mouth) {
            var here=BlockPos.containing(mouth);
            Bloom best=null;
            double distance=TONGUE_REACH*TONGUE_REACH;
            for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var cell=here.relative(side);
                double d=cell.distToCenterSqr(mouth);
                if(d>distance||!level.hasChunkAt(cell)) continue;
                var state=level.getBlockState(cell);
                if(state.is(Blocks.DANDELION)||state.is(Blocks.POPPY)||state.is(Blocks.CORNFLOWER)||state.is(Blocks.OXEYE_DAISY)) {
                    best=new Bloom(cell,state);
                    distance=d;
                }
            }
            return best;
        }
        boolean reachable(LevelReader level,Vec3 mouth) {
            var here=BlockPos.containing(mouth);
            return here.getY()==cell.getY()&&here.distManhattan(cell)==1&&cell.distToCenterSqr(mouth)<=TONGUE_REACH*TONGUE_REACH
                    &&level.hasChunkAt(cell)&&level.getBlockState(cell)==state;
        }
    }
    private boolean canPractice() {
        return isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&getLeashData()==null&&!isInWater()&&!isOnFire()
                &&!asleep&&!stressed()&&!displaying&&hurtTime==0&&(perched()||stage==Stage.GROUND&&onGround());
    }

    /** Starts a strike at {@code flower}: it turns to it and the tongue goes out (nothing is taken). */
    public void strike(Vec3 flower) {
        if(tongueT>0||flower==null) return;
        tonguePoint=flower;
        double dx=flower.x-getX(),dz=flower.z-getZ();
        float yaw=(float)(Math.toDegrees(Math.atan2(dz,dx))-90.0);
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        double reach=new Vec3(getX(),getY()+getEyeHeight(),getZ()).distanceTo(flower);
        entityData.set(REACH,(byte)Math.clamp(Math.round(reach*10.0),0,15));
        tongueT=1;
        entityData.set(TONGUE,(byte)1);
    }
    private void tongueStep() {
        if(tongueT>0) {
            tongueT++;
            if(tongueT>TONGUE_OUT+TONGUE_BACK||practice!=null&&(!canPractice()||!practice.reachable(level(),getEyePosition()))) {
                tongueT=0;tonguePoint=null;practice=null;
                entityData.set(TONGUE,(byte)0);entityData.set(REACH,(byte)0);
                nextTongue=tickCount+rollTongue(random);
            } else entityData.set(TONGUE,(byte)tongueT);
            return;
        }
        if(tickCount<nextTongue) return;
        boolean calm=!asleep&&!stressed()&&(stage==Stage.GROUND||stage==Stage.PERCHED);
        var flower=calm?flowerHeadNear(level(),getX(),getY()+getEyeHeight(),getZ(),TONGUE_REACH):null;
        if(flower==null&&canPractice()) {
            practice=Bloom.nearest(level(),getEyePosition());
            if(practice!=null) flower=Vec3.atCenterOf(practice.cell());
        }
        if(flower==null) {nextTongue=tickCount+TONGUE_RETRY;return;}
        strike(flower);
    }

    // ---------------------------------------------------------------- one tick of its own

    @Override public void aiStep() {
        super.aiStep();
        stepMotion();
        if(level().isClientSide()) return;
        tickOwn();
    }
    /** The gait follows how far it moved this tick, the same on both sides, so it is not synced; on a perch it drifts a little (a leaf in the wind). */
    public void stepMotion() {
        rockPhaseO=rockPhase;walkO=walk;
        double moved=Math.sqrt((getX()-xo)*(getX()-xo)+(getZ()-zo)*(getZ()-zo));
        walk=Math.clamp((float)(moved/.07),0F,1F);
        rockPhase+=moved>1e-4?(float)(moved/ROCK_STRIDE):(float)ROCK_IDLE;
        if(rockPhase>1000F) {rockPhase-=1000F;rockPhaseO-=1000F;}
    }
    /** The server half of a tick, public so the tests (which have no ServerLevel to run vanilla's {@code aiStep} in) drive it. */
    public void tickOwn() {
        if(getHealth()<lastHealth-1e-6F) {
            var source=getLastHurtByMob();
            stressFrom(source!=null?source.position():position());
        }
        lastHealth=getHealth();
        if((tickCount+getId())%SENSE_EVERY==0) sense();
        boolean awake=!asleep;
        boolean showing=displaying&&awake&&!stressed();
        setSkin(skinFor(stressed(),showing,asleep));
        float target=showing?1F:0F;
        puffAmount=target>puffAmount?Math.min(target,puffAmount+1F/EASE_TICKS):Math.max(target,puffAmount-1F/EASE_TICKS);
        easeByte(PUFF,puffAmount);
        perchStep();
        easeByte(HIDE,hideAmount);
        tongueStep();
    }

    // ---------------------------------------------------------------- where it lives

    /** The stock puts it down in the fynbos; an egg or a command may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<DwarfChameleon> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        return true;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData group) {
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    /** Whatever removes it, the perch it held is let go. */
    @Override public void remove(Entity.RemovalReason reason) {
        if(level() instanceof ServerLevel) Spots.Claims.of(level()).releaseAll(getUUID());
        super.remove(reason);
    }

    // ---------------------------------------------------------------- the voices (2.0.6): the hiss is SF2-41b-i's

    /** HOOK ({@code chameleon.hiss}): the stress hiss, a small gaped mouth and a puff of air. */
    protected SoundEvent hissVoice() {return org.realisticworldgen.fabric.AtmosphereContent.voice("chameleon","hiss");}
    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.DWARF_CHAMELEON_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.DWARF_CHAMELEON_DEATH;}
    @Override protected float getSoundVolume() {return .3F;}

    // ---------------------------------------------------------------- saved

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        freshCoat = false;
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
