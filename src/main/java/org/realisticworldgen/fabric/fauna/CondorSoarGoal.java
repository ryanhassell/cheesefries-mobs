package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.Heights;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.Soar;

import java.util.EnumSet;

/** BIG FAUNA BF-B9 (1.10). The condor's day in the air: a bout of {@link #BOUT_LEAST} to {@link #BOUT_LEAST}+{@link #BOUT_SPREAD} ticks of
 *  {@link Soar}, begun from the ground by THREE HOPS or, beside a drop, by stepping off the LEDGE, and ended by coming down
 *  ({@link Condor#comeDown}) when the bout is out, the evening comes, or it has flapped for {@link #DRY_MAX} ticks without finding lift.
 *
 *  Every tick moves the bird by the velocity {@link Soar#step} returns; the world is read only through {@link Soar.Ground} and only when
 *  {@code Soar} asks (two heightmap reads in forty ticks). The goal asks whether to begin once in {@link #ASK_EVERY} ticks, by a countdown. */
public final class CondorSoarGoal extends Goal {
    public static final int ASK_EVERY=100,BOUT_LEAST=2400,BOUT_SPREAD=3600,DRY_MAX=500;
    /** Three hops, {@link #HOP_GAP} ticks apart, and the push each one has. */
    public static final int HOPS=3,HOP_GAP=9;
    public static final double HOP_UP=.40,HOP_FORWARD=.14,DROP_DIVE=-.11;
    private enum Stage {HOPS,DROP,AIR}

    private final Condor bird;
    private Soar soar;
    private Stage stage=Stage.HOPS;
    private int ask,hops,wait,bout,diving;
    private boolean done;
    private Vec3 home;

    public CondorSoarGoal(Condor bird) {
        this.bird=bird;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(bird.level().isClientSide()||bird.isBaby()||bird.soaring()||bird.flight().flying()) return false;
        if(--ask>0) return false;
        ask=ASK_EVERY+bird.getRandom().nextInt(ASK_EVERY);
        if(Condor.night(bird.level().getDefaultClockTime())||Soar.sun(bird.level().getDefaultClockTime())<=.15) return false;
        if(!bird.onGround()) return false;
        // Not every time it is asked: a condor sits a good while between flights.
        return bird.getRandom().nextInt(3)==0;
    }
    @Override public boolean canContinueToUse() {
        if(done||bird.level().isClientSide()) return false;
        if(stage==Stage.AIR&&(bout<=0||soar==null||soar.dry()>DRY_MAX)) return false;
        return !Condor.night(bird.level().getDefaultClockTime());
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        done=false;hops=0;wait=HOP_GAP;diving=0;
        bout=BOUT_LEAST+bird.getRandom().nextInt(BOUT_SPREAD);
        double heading=(bird.getYRot()+90)*Mth.DEG_TO_RAD;
        if(bird.perched()||bird.getRandom().nextBoolean()) heading=bird.getRandom().nextDouble()*Math.PI*2;
        soar=new Soar(bird.level() instanceof ServerLevel server?server.getSeed():0L,heading);
        home=bird.position();
        stage=ledgeAhead(heading)?Stage.DROP:Stage.HOPS;
        bird.setWork(Condor.Work.HOP);
        bird.getNavigation().stop();
    }

    @Override public void tick() {
        if(soar==null) return;
        if(!(bird.level() instanceof ServerLevel level)) return;
        switch(stage) {
            case HOPS->hop();
            case DROP->drop();
            case AIR->air(level);
        }
    }

    // ---------------------------------------------------------------- taking off

    private void hop() {
        if(!bird.onGround()) return;
        if(--wait>0) return;
        if(hops>=HOPS) {launch();return;}
        hops++;wait=HOP_GAP;
        var h=soar.heading();
        bird.setDeltaMovement(Math.cos(h)*HOP_FORWARD,HOP_UP,Math.sin(h)*HOP_FORWARD);
        face(new Vec3(Math.cos(h),0,Math.sin(h)));
        bird.setWork(Condor.Work.HOP);
    }
    /** Beside a drop: it steps off and falls away, forward, for a few ticks, then flies. */
    private void drop() {
        var h=soar.heading();
        var v=new Vec3(Math.cos(h)*.2,bird.onGround()?0:DROP_DIVE,Math.sin(h)*.2);
        bird.setWork(Condor.Work.TAKE_OFF);
        bird.setDeltaMovement(v);
        bird.move(MoverType.SELF,v);
        face(v);
        if(!bird.onGround()&&++diving>=14) launch();
    }
    private void launch() {
        soar.begin(soar.heading());
        stage=Stage.AIR;
        bird.setWork(Condor.Work.TAKE_OFF);
        bird.setDeltaMovement(bird.getDeltaMovement().add(0,.2,0));
    }

    /** Whether the cells two and four blocks ahead have nothing under them for five blocks: a ledge to step off. */
    private boolean ledgeAhead(double heading) {
        var level=bird.level();
        for(int ahead=2;ahead<=4;ahead+=2) {
            var base=BlockPos.containing(bird.getX()+Math.cos(heading)*ahead,bird.getY(),bird.getZ()+Math.sin(heading)*ahead);
            boolean clear=true;
            for(int d=1;d<=5&&clear;d++) {
                var cell=base.below(d);
                clear=level.getBlockState(cell).getCollisionShape(level,cell).isEmpty();
            }
            if(!clear) return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- in the air

    private long nextPass;

    private void air(ServerLevel level) {
        if(bird.tickCount%5==0&&level.getGameTime()>=nextPass) {
            var listener=level.getNearestPlayer(bird,12);
            if(listener!=null&&bird.getY()>listener.getEyeY()+1&&bird.getDeltaMovement().horizontalDistance()>.15) {
                BigFaunaCall.ANDEAN_CONDOR_WHOOSH.say(bird);
                nextPass=level.getGameTime()+120;
            }
        }
        bout--;
        var v=soar.step(new LevelGround(level),bird.position(),wind(level),level.getDefaultClockTime(),level.getGameTime(),home);
        bird.setDeltaMovement(v);
        bird.move(MoverType.SELF,v);
        face(v);
        bird.setBank(soar.bank());
        bird.setWork(switch(soar.mode()) {
            case FLAP->Condor.Work.FLAP;
            case RIDGE->Condor.Work.RIDGE;
            case THERMAL->Condor.Work.THERMAL;
            default->Condor.Work.GLIDE;
        });
        // Into a wall of rock or a tree: turn away and climb rather than slide along it.
        if(bird.horizontalCollision) soar.turnAway(soar.heading()+Math.PI*(.6+bird.getRandom().nextDouble()*.3));
        else if(bird.onGround()) done=true;
    }

    private void face(Vec3 v) {
        if(Math.hypot(v.x,v.z)<.01) return;
        float yaw=(float)(Mth.atan2(v.z,v.x)*Mth.RAD_TO_DEG)-90;
        bird.setYRot(yaw);bird.yBodyRot=yaw;bird.yHeadRot=yaw;
        bird.setXRot((float)Math.clamp(-v.y*90,-35,35));
    }

    /** The wind at the bird, read every {@link #WIND_EVERY} ticks (the weather sample is not free); calm when there is none. */
    private static final int WIND_EVERY=200;
    private Soar.Wind wind=Soar.Wind.CALM;
    private long windAt=Long.MIN_VALUE;
    static boolean sampleDue(long now,long last) {
        return last==Long.MIN_VALUE||now<last||now-last>=WIND_EVERY;
    }
    private Soar.Wind wind(ServerLevel level) {
        long now=level.getGameTime();
        if(sampleDue(now,windAt)) {
            windAt=now;
            var sample=org.realisticworldgen.fabric.RegionalWeatherService.sampleAt(level,bird.getX(),bird.getZ());
            wind=sample==null?Soar.Wind.CALM:new Soar.Wind(sample.windXMps(),sample.windZMps());
        }
        return wind;
    }

    @Override public void stop() {
        boolean inAir=!bird.onGround()&&(stage==Stage.AIR||stage==Stage.DROP);
        if(soar!=null) soar.end();
        bird.setWork(Condor.Work.IDLE);
        bird.setBank(0);
        stage=Stage.HOPS;
        // Up there when the bout ends: down to a ledge by the base's own flight (a bird left in the air would fall).
        if(inAir) bird.comeDown();
        else bird.perchAgain();
    }

    /** The live level as the soaring's {@link Soar.Ground}: the heightmap that counts leaves, none for a chunk that is not loaded. */
    record LevelGround(ServerLevel level) implements Soar.Ground {
        @Override public int groundY(int x,int z) {
            return level.hasChunk(x>>4,z>>4)?Heights.free(level,Heightmap.Types.MOTION_BLOCKING,x,z):Integer.MIN_VALUE;
        }
        @Override public boolean sunlit(int x,int z,int groundY) {
            return level.canSeeSky(new BlockPos(x,groundY,z));
        }
    }
}
