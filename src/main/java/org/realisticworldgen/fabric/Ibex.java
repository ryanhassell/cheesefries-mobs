package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.ShinyCharm;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** R331. The ibex of the crags above the treeline.
 *
 *  THE ANIMAL IS A BARGAIN, and R331 states both sides of it in one sentence: it "stands where a player cannot
 *  follow, on ledges a block wide ... coming down to the mineral licks of R287 to work the salty rock with its
 *  tongue -- WHICH IS WHERE IT IS REACHABLE." An animal that only ever went up would be a texture on a cliff; an
 *  animal that wandered the valley would be a goat. What makes it worth having is that it is unreachable MOST of the
 *  time and reachable for a reason, on ground a player can get to, and that the player can bring the reason about.
 *
 *  <h2>Up is a behaviour, not a statistic</h2>
 *  {@link HighGroundGoal} is the animal at rest: it samples a ring of columns, walks to the highest standable block
 *  it can find, and holds there. Frightened, it runs the same search at once, accepts a smaller gain and pays for it
 *  with speed -- so a player climbing a scree slope watches an ibex climb AWAY, which is what R331 promises and what
 *  a panic goal gets wrong every time, because a panic goal runs along the contour.
 *
 *  <h2>Sure-footed BY RIGHT</h2>
 *  R331's own words, and they are taken literally, because the alternative is an animal that falls off the thing it
 *  is defined by. It is NARROW -- {@link #WIDE} of a block -- which is what lets vanilla's own walk evaluator path it
 *  onto a shelf one block across. It carries {@link Attributes#STEP_HEIGHT} of a block and a bit, so it walks up a
 *  stair of rock instead of jumping at it, which is what stops the hop-and-clatter a goat does on broken ground. And
 *  it takes NO FALL DAMAGE: not reduced, none. An animal whose requirement is "it walks the cliff without falling"
 *  must not be killed by the one time the pathfinder is wrong about a ledge.
 *
 *  <h2>The lick</h2>
 *  {@link LickGoal} through {@link org.realisticworldgen.fabric.mob.MineralLicks}, which is R287's hook and says so.
 *  R287's licks are not built; what answers today is the salt this mod already has, INCLUDING A SALT PILE A PLAYER
 *  PUTS DOWN. That is the whole interaction working now: an ibex is out of reach on a ledge, a player lays salt at
 *  the bottom of the crag, and within a few minutes the animal comes down to it and stays for
 *  {@link LickGoal#STAY} ticks -- which is long on purpose, because a lick an animal touches and bolts from would
 *  not have made it reachable at all.
 *
 *  <h2>The clash</h2>
 *  R331: "in season the males rear and clash horns with a crack that carries." {@link ClashGoal} is that rhythm --
 *  apart, rear, charge, CRACK -- and the crack is played at several times a mob sound's usual range, because
 *  carrying across a valley is the part a player who is not watching actually meets. The season is the planet's own
 *  year, read through {@link BirdSeason}: that class is where the year landed first and the year belongs to the
 *  planet rather than to the birds, so the rut is a window in it like any other, half a year out of step across the
 *  equator, in the AUTUMN rather than the spring a bird breeds in.
 *
 *  <h2>What a player gets</h2>
 *  The horn (R302), which is the requirement's last line, and which is a tool rather than a trophy: an ibex horn
 *  works salt off rock the way the animal's own tongue does ({@link IbexHornItem}). */
public final class Ibex extends CliffGrazer implements MobBehaviour.Busy, ShinyCharm.FreshFieldHost {
    private boolean freshCoat = true;

    @Override public boolean claimFreshCoat() {
        boolean first = freshCoat;
        freshCoat = false;
        return first;
    }

    private static final EntityDataAccessor<Long> SIP_START=SynchedEntityData.defineId(Ibex.class,EntityDataSerializers.LONG);
    public static final int SIP_TICKS=60;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private Vec3 arrival;
    private boolean tried;

    public Ibex(EntityType<? extends Ibex> type,Level level) {super(type,level);}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SIP_START,-1L);
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    @Override public void setDoing(MobBehaviour.Doing activity) {
        doing=activity;
        // Drink and Forage both report BROWSE on arrival, after looking at their chosen block.
        if(activity==MobBehaviour.Doing.BROWSE)arrival=getLookControl().getWantedPosition();
        else {
            arrival=null;
            tried=false;
            endSip();
        }
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        // Loaded ibex, including kids with no saved decision, never re-enter the birth draw.
        freshCoat = false;
        super.readAdditionalSaveData(input);
        setDoing(MobBehaviour.Doing.IDLE);
    }
    public float sipTicks(float partial) {
        long start=entityData.get(SIP_START);
        if(start<0)return -1;
        float elapsed=level().getGameTime()-start+partial;
        return elapsed>=SIP_TICKS?-1:Math.max(0,elapsed);
    }
    private void endSip() {
        if(entityData.get(SIP_START)>=0)entityData.set(SIP_START,-1L);
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide())easeClimb();
        else checkSip();
    }

    // Only the pose eases. The server changes work immediately at either end of the escape.
    public float climbO=-1,climb=-1;
    private void easeClimb() {
        Work work=working();
        boolean climbing=work==Work.CLIMB;
        // Seed an already climbing animal on first sight. Keep the separate clash beats immediate.
        boolean clash=work==Work.BACK||work==Work.REAR||work==Work.CHARGE||work==Work.STRUCK;
        if(climb<0||clash) {
            climbO=climb=climbing?1:0;
            return;
        }
        climbO=climb;
        climb=Math.clamp(climb+(climbing?.25F:-.25F),0,1);
    }
    void checkSip() {
        var target=arrival;
        arrival=null;
        if(target==null) {
            if(tried)endSip();
            return;
        }
        if(tried&&entityData.get(SIP_START)<0)return;
        if(Math.abs(target.y+.5-getY())>.05||working()!=Work.STAND||alarmed()||clashing()||licking()
                ||!isAlive()||isNoAi()||!onGround()||isInWater()||isOnFire()||hurtTime>0||isInLove()
                ||isPassenger()||isVehicle()||mind().fear()>=.3F||!getNavigation().isDone()
                ||!atPool(level(),BlockPos.containing(target),position(),yBodyRot,getScale(),isBaby())) {
            endSip();
        } else if(!tried) {
            tried=true;
            entityData.set(SIP_START,level().getGameTime());
        }
    }

    // Test the near edge of the dipped muzzle. A high bank or a waterlogged block can satisfy
    // the shared thirst goal, but neither lets this animal put its mouth on the surface.
    static boolean atPool(LevelReader level,BlockPos water,Vec3 feet,float yaw,float scale,boolean kid) {
        if(Math.abs(feet.y-water.getY()-1)>.05)return false;
        double reach=(kid?4:8.4)*scale/16;
        double dx=-Mth.sin(yaw*Mth.DEG_TO_RAD)*reach,dz=Mth.cos(yaw*Mth.DEG_TO_RAD)*reach;
        if(!water.equals(BlockPos.containing(feet.x+dx,feet.y-.5,feet.z+dz))||!level.hasChunkAt(water))return false;
        var state=level.getBlockState(water);
        if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
        var air=water.above();
        if(!level.getBlockState(air).isAir()||!level.getBlockState(air.above()).isAir())return false;
        var mid=BlockPos.containing(feet.x+dx*.5,feet.y+.1,feet.z+dz*.5);
        return mid.equals(air)||(level.hasChunkAt(mid)&&level.getBlockState(mid).isAir()&&level.getBlockState(mid.above()).isAir());
    }

    /** R202, R331. The crag above the treeline ({@link MobSpawns#onCrag}), asked of the planet model rather than of
     *  a biome: vanilla has no "above the treeline" and this planet computes a real one. */
    public static boolean checkSpawnRules(EntityType<Ibex> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.onCrag(level,pos);
    }
}
