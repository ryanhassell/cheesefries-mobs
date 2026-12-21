package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.RiverLee;
import org.realisticworldgen.fabric.SalmonRun;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;
import org.realisticworldgen.fabric.fauna.SturgeonRules;
import org.realisticworldgen.fabric.fauna.SturgeonRules.Stage;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** MORE FAUNA MF-B17 (design/more-fauna/sturgeon.md 5). THE SPRING RUN: push upstream, hold and roll, drop back. One journey in
 *  one goal, the salmon's reasoning (never two goals disagreeing), on the salmon's own pure pieces ({@link SalmonSwim.Brain},
 *  {@link RiverFlow#velocity}, {@link RiverLee}, {@code SalmonRun.onRunReach}) and none of its leaping, redd or death:
 *  <ol>
 *  <li><b>Gate, cheapest first:</b> server, in water, one tick in {@link SturgeonRules#RECHECK}, the local spring open
 *      ({@link Seasons#localPhase}, never the global phase), and only then {@code SalmonRun.onRunReach}.</li>
 *  <li><b>PUSH</b> against the flow at {@link SturgeonRules#CRUISE}, resting in a lee when tired. A step ahead (a surface 1 higher or
 *      a ledge within 2 blocks) or the river's progress at {@link SturgeonRules#ARRIVE_PROGRESS} ends it. It never leaps.</li>
 *  <li><b>HOLD</b> in a fast-water cell claimed through {@link LurkGoal.Lurk} (kind STEP, 3 to a cell: they gather, never on one
 *      block) for {@link SturgeonRules#SPAWN_TICKS}, rolling at the surface now and then.</li>
 *  <li><b>DROP</b> downstream to the first deep water; the flag {@code spawnedThisYear} is set when the hold ends and clears when
 *      the spring has gone.</li>
 *  </ol>
 *  The decisions are {@link SturgeonRules.Run}'s; this is the shell that gives it the world. */
public final class SturgeonRunGoal extends Goal {
    private final AbstractFish fish;
    private final SturgeonRules.Run run;
    private final BooleanSupplier fleeing;
    private final Consumer<Float> onRoll;
    private final SalmonSwim.Brain brain=new SalmonSwim.Brain();
    private LurkGoal.Lurk lurk;
    private double upX,upZ,flowSpeed,cEff,lee,lastD;
    private boolean flowKnown;
    private int flowAge,stepAge,dropTicks;
    private boolean wasRolling,resumeHold;
    private Vec3 last;

    /** @param onRoll told the roll share 0..1 each tick of a roll (0 when it ends), for the pose */
    public SturgeonRunGoal(AbstractFish fish,SturgeonRules.Run run,BooleanSupplier fleeing,Consumer<Float> onRoll) {
        this.fish=fish;this.run=run;this.fleeing=fleeing;this.onRoll=onRoll;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    public SturgeonRules.Run run() {return run;}

    // ---------------------------------------------------------------- gate

    @Override public boolean canUse() {
        if(run.stage()!=Stage.IDLE||!(fish.level() instanceof ServerLevel level)||!fish.isInWater()) return false;
        if((fish.tickCount+fish.getId())%SturgeonRules.RECHECK!=0) return false;
        var at=fish.blockPosition();
        float phase=Seasons.localPhase(level,at);
        run.season(phase);
        if(!SturgeonRules.springOpen(phase)||run.spawnedThisYear()) return false;
        return run.begin(phase,SalmonRun.onRunReach(level,at));
    }
    @Override public boolean canContinueToUse() {return run.stage()!=Stage.IDLE&&fish.isInWater();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {last=fish.position();flowAge=0;stepAge=0;dropTicks=0;lurk=null;}
    /** Give up the old station while airborne. The run clock and annual flag stay intact. */
    public void pauseForBreach() {
        if(lurk!=null) lurk.release();
        lurk=null;
        fish.getNavigation().stop();
        resumeHold=true;
    }
    @Override public void stop() {
        resumeHold=false;
        if(lurk!=null) lurk.release();
        lurk=null;
        if(run.stage()==Stage.DROP) run.dropped(); else run.abort();
        onRoll.accept(0F);
        wasRolling=false;
    }

    // ---------------------------------------------------------------- the journey

    @Override public void tick() {
        if(!(fish.level() instanceof ServerLevel level)) return;
        if(resumeHold) {
            if(!fish.isInWater()||fleeing.getAsBoolean())return;
            resumeHold=false;
            // Reclaim a station at the landing site. Never brake against the jump displacement.
            last=fish.position();
            flowAge=0;
            wasRolling=false;
            beginHold(level);
        }
        var now=fish.position();
        lastD=last==null?0:(now.x-last.x)*upX+(now.z-last.z)*upZ;
        last=now;
        if(fleeing.getAsBoolean()) return;
        readFlow(level);
        switch(run.stage()) {
            case PUSH -> push(level);
            case HOLD -> hold(level);
            case DROP -> drop(level);
            default -> {}
        }
    }

    /** The river at the fish every 4 ticks: the free stream, the unit upstream heading from minus the flow, and the lee. */
    private void readFlow(ServerLevel level) {
        if(--flowAge>0) return;
        flowAge=4;
        Vec3 u=RiverFlow.velocity(level,fish.blockPosition());
        double speed=u==null?0:Math.hypot(u.x,u.z);
        var up=SturgeonRules.upstream(u==null?0:u.x,u==null?0:u.z);
        if(up==null) {flowKnown=false;flowSpeed=0;cEff=0;lee=0;return;}
        flowKnown=true;upX=up[0];upZ=up[1];
        flowSpeed=speed*RiverFlow.strength(level);
        lee=flowSpeed>=RiverLee.MIN_CURRENT?RiverLee.factor(level,fish.getX(),fish.getY(),fish.getZ(),-upX,-upZ):0;
        cEff=SalmonSwim.effective(flowSpeed,lee);
    }

    /** Thrust by hand, {@code S (1 - f)} along the horizontal unit (hx, hz) with a vertical share {@code vy}. */
    private void swim(double s,double hx,double hz,double vy) {
        double a=SalmonSwim.thrust(s);
        if(a<=0) return;
        var v=fish.getDeltaMovement();
        fish.setDeltaMovement(v.x+hx*a,v.y+vy*a,v.z+hz*a);
        face(hx,hz);
    }
    private void face(double hx,double hz) {
        float yaw=(float)(Mth.atan2(hz,hx)*Mth.RAD_TO_DEG)-90;
        fish.setYRot(yaw);fish.yBodyRot=yaw;fish.yHeadRot=yaw;
    }
    private static final double SPEED=SturgeonRules.CRUISE/SalmonSwim.CRUISE;

    private void push(ServerLevel level) {
        if((fish.tickCount+fish.getId())%SturgeonRules.RECHECK==0&&!SalmonRun.onRunReach(level,fish.blockPosition())) {run.abort();return;}
        if(!flowKnown) {
            // A lake or a flat reach: nothing to push against. The run is over where the river model has no flow.
            run.arriveCheck(true,1);
            beginHold(level);
            return;
        }
        if(--stepAge<=0) {
            stepAge=5;
            double progress=SalmonRun.progress(level,fish.blockPosition());
            if(run.arriveCheck(stepAhead(level),progress)) {beginHold(level);return;}
        }
        double s=brain.step(flowSpeed,cEff,lee,lastD)*SPEED;
        swim(s,upX,upZ,SturgeonRules.climb(floorY(level)+.5-fish.getY()));
        fish.setXRot(-8);
    }

    /** A step: the water surface within 2 blocks upstream at least 1 higher than here, or a ledge above the surface. */
    private boolean stepAhead(ServerLevel level) {
        int here=surfaceY(level,fish.getBlockX(),fish.getBlockY(),fish.getBlockZ());
        var ahead=new int[2];var solid=new int[2];
        for(int i=0;i<2;i++) {
            int x=Mth.floor(fish.getX()+upX*(i+1)),z=Mth.floor(fish.getZ()+upZ*(i+1));
            ahead[i]=surfaceY(level,x,fish.getBlockY(),z);
            solid[i]=solidTop(level,x,here,z);
        }
        return SturgeonRules.stepAhead(here,ahead,solid);
    }
    /** The y of the top water cell in a column, climbing from {@code y} within 4 blocks, or NONE. */
    private static int surfaceY(LevelReader level,int x,int y,int z) {
        var m=new BlockPos.MutableBlockPos(x,y,z);
        if(!level.getFluidState(m).is(FluidTags.WATER)) {
            m.setY(y+1);
            if(!level.getFluidState(m).is(FluidTags.WATER)) return SturgeonRules.NONE;
        }
        int top=m.getY();
        for(int i=0;i<6&&level.getFluidState(m.setY(top+1)).is(FluidTags.WATER);i++) top++;
        return top;
    }
    /** The y of the top of a solid block standing in the column just above {@code surface}: a ledge, or NONE. */
    private static int solidTop(LevelReader level,int x,int surface,int z) {
        var m=new BlockPos.MutableBlockPos(x,surface+1,z);
        var state=level.getBlockState(m);
        return !state.getCollisionShape(level,m).isEmpty()&&state.getFluidState().isEmpty()?surface+1:SturgeonRules.NONE;
    }
    /** The top of the first collidable block under the fish within 6, or its own y minus 1. */
    private double floorY(ServerLevel level) {
        var m=fish.blockPosition().mutable();
        for(int i=0;i<6;i++) {
            var state=level.getBlockState(m);
            if(!state.getCollisionShape(level,m).isEmpty()) return m.getY()+1;
            m.move(0,-1,0);
        }
        return fish.getY()-1;
    }

    private void beginHold(ServerLevel level) {
        var env=new Spots.LevelEnv(level);
        lurk=new LurkGoal.Lurk(SturgeonRules.stepHold(),env,Spots.Claims.of(level),fish.getUUID(),Spots.Mover.of(fish),fish.getRandom(),
                c->fastWater(level,c),c->level.hasChunkAt(c)&&level.getFluidState(c).is(FluidTags.WATER));
        lurk.pick(fish.blockPosition(),level.getGameTime());
        brain.vigour(1);
    }
    /** A water cell 1 to 6 deep with a current of RUN or faster: a riffle or a rapid. */
    private static boolean fastWater(LevelReader level,BlockPos cell) {
        return level.hasChunkAt(cell)&&level.getFluidState(cell).is(FluidTags.WATER)&&SmallFaunaStock.Rules.depthIn(level,cell,1,6)
                &&!SmallFaunaStock.Rules.flowBelow(level,cell,SpeedClass.RUN);
    }

    private void hold(ServerLevel level) {
        run.tickHold(fish.getRandom());
        boolean rolling=run.rolling();
        if(rolling&&!wasRolling) startRoll(level);
        wasRolling=rolling;
        onRoll.accept(run.rollShare());
        if(lurk!=null) lurk.tick(level.getGameTime());
        boolean going=lurk!=null&&lurk.phase()==LurkGoal.Lurk.Phase.GO;
        if(!going&&flowKnown) {
            // Station in the current: as hard as the water pushes back, plus a brake on the drift, never over a burst.
            double s=Math.max(0,Math.min(SalmonSwim.BURST,cEff-SalmonSwim.F/(1-SalmonSwim.F)*lastD));
            double vy=0;
            if(rolling) {
                double surface=surfaceY(level,fish.getBlockX(),fish.getBlockY(),fish.getBlockZ())+1-fish.getBbHeight()*.5;
                vy=SturgeonRules.climb(surface-fish.getY());
            }
            swim(s,upX,upZ,vy);
        }
        if(lurk!=null&&lurk.phase()==LurkGoal.Lurk.Phase.DONE) lurk=null;
    }
    /** A roll opens: a splash near a player is vanilla's quiet one, and one box query asks the fish within 4 to roll with it. */
    private void startRoll(ServerLevel level) {
        if(level.getNearestPlayer(fish,24)!=null) {
            level.sendParticles(ParticleTypes.SPLASH,fish.getX(),fish.getY()+fish.getBbHeight(),fish.getZ(),8,.3,.05,.3,.1);
            level.playSound(null,fish.blockPosition(),SoundEvents.PLAYER_SPLASH,SoundSource.NEUTRAL,.25F,.8F+fish.getRandom().nextFloat()*.2F);
        }
        for(var other:level.getEntitiesOfClass(fish.getClass(),fish.getBoundingBox().inflate(4),e->e!=fish&&e.isAlive()))
            if(other instanceof RollPartner partner) partner.rollWith();
    }
    /** What a fish that can be asked to roll implements: the goal reaches it through the entity, never through a goal map. */
    public interface RollPartner {void rollWith();}

    private void drop(ServerLevel level) {
        if(lurk!=null) {lurk.release();lurk=null;}
        onRoll.accept(0F);
        wasRolling=false;
        var u=SturgeonRules.downstream(flowKnown?-upX*flowSpeed:0,flowKnown?-upZ*flowSpeed:0);
        if(u!=null) swim(SturgeonRules.CRUISE,u[0],u[1],SturgeonRules.climb(floorY(level)+.5-fish.getY()));
        int depth=0;
        var m=fish.blockPosition().mutable();
        while(depth<SturgeonRules.DROP_DEPTH+1&&level.getFluidState(m).is(FluidTags.WATER)) {depth++;m.move(0,-1,0);}
        if(depth>=SturgeonRules.DROP_DEPTH||++dropTicks>600||u==null) run.dropped();
    }
}
