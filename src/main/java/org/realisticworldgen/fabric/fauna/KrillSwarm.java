package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/** SMALL FAUNA 2.16 (SF2-22). The KRILL SWARM: Antarctic and northern krill, finger-length shrimp in swarms so dense the sea turns
 *  pink, sinking by day and rising toward the surface at night; the food of whales and penguins. ONE server entity with ONE
 *  hitbox of {@link #WIDTH} x {@link #HEIGHT} stands for {@link #COUNT_MIN} to {@link #COUNT_MAX} krill; the client draws up to
 *  {@link #DRAW_CAP} of them ({@code SwarmDraw.volume}) from the entity's seed, its age and its flee alone. A {@link SwarmEntity} of
 *  shape {@link SwarmEntity.Shape.Volume}.
 *
 *  <ul>
 *  <li><b>Diel bands.</b> By day the cloud holds {@code 8-20} blocks below the surface (or {@link #BED_CLEARANCE} above the bed where the
 *      water is shallower), by night {@code 0-4} below it, rising and sinking at {@link #RISE} a tick ({@link #targetCentreY}).</li>
 *  <li><b>Drift.</b> A slow circulation of radius {@link #DRIFT_RADIUS} round its own point ({@link #steer}); a wall turns it round.</li>
 *  <li><b>Scatter only from a strike.</b> A person swimming by does not send it off (the base's alarm is turned off); a penguin's
 *      strike, a whale's lunge or any damage does: the drawing spreads x1.6 and regathers over {@link #SCATTER_TICKS} ticks, and the cloud
 *      bolts a few blocks.</li>
 *  <li><b>Taken.</b> A penguin strike removes {@link #STRIKE_MIN}-{@link #STRIKE_MAX}; a whale lunge takes the whole swarm
 *      ({@link #takenAll}); it is discarded at none ({@link #taken(PathfinderMob)} reads the hunter).</li>
 *  <li><b>Patch.</b> A new swarm within {@link #JOIN_RADIUS} of another joins its patch (3 to {@link #PATCH_MAX} swarms: {@code Swarms.patch}).</li>
 *  <li><b>No bucket, no drops.</b> Stocked, not persistent, never saved unless a name tag asked it to stay.</li>
 *  </ul>
 *  Render contract (2.3 and 2.16): {@link #count}, {@link #flee}, {@link #swarmSeed}; the night is the client's own clock. {@link #band}
 *  (0 day .. 1 night height) is the server's. */
public final class KrillSwarm extends SwarmEntity {
    /** 2.16: thirty to sixty krill, the client draws at most 48. */
    public static final int COUNT_MIN=30,COUNT_MAX=60,DRAW_CAP=48;
    /** The hitbox, the 2.1 size: a cloud 2.0 wide and 1.0 high. */
    public static final float WIDTH=2.0F,HEIGHT=1.0F;
    /** Day 8-20 blocks below the surface, night 0-4 (2.16); the members sit on an ellipsoid of half the box ({@link KrillShape}, which the
     *  client model and the studio read without starting this entity). */
    public static final Shape.Volume SHAPE=KrillShape.VOLUME;
    /** Blocks a tick it rises or sinks between the bands (2.16: ".02 a tick"). */
    public static final double RISE=.02;
    /** The least it keeps above the bed where the water is shallower than the day band (2.16: "the bed + 2"). */
    public static final double BED_CLEARANCE=2;
    /** The circulation round its home point: radius (blocks), a lap in ticks, and the quickest it closes on its circle (blocks a tick). */
    public static final double DRIFT_RADIUS=3,DRIFT_PERIOD=1200,DRIFT_SPEED=.04;
    /** The bolt of a scatter (blocks a tick). */
    public static final double SCATTER_SPEED=.12;
    /** A swarm put down within this many blocks of another joins its patch, which holds at most {@link #PATCH_MAX} swarms. */
    public static final double JOIN_RADIUS=12;
    public static final int PATCH_MAX=6;
    /** A penguin strike removes this many krill. */
    public static final int STRIKE_MIN=4,STRIKE_MAX=8;
    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.1;
    /** How far the column is looked at (blocks up and down) and the ticks between looks (staggered by the UUID). */
    public static final int PROBE_RANGE=40;
    /** The shallowest the middle of the cloud rides: half the cloud under the surface, so it never breaks it. */
    public static final double MIN_CENTRE_DEPTH=HEIGHT/2.0+.1;

    /** The surface and the bed of the column it is in, last looked at; NaN before the first look. */
    private double surfaceY=Double.NaN,bedY=Double.NaN;
    private boolean night;
    /** TEST ONLY: {@link #setColumn} fixes the column and the clock, and the server's own look leaves them alone. */
    private boolean locked;
    /** 1 or -1: the way it circulates; turned by a wall. */
    private int spin=1;
    private final KrillIceEdge grazing=new KrillIceEdge();
    private double phase0;
    /** Server side only: how far it has risen, 0 at the day band's middle to 1 at the night band's (for a test and the census). */
    private float band;

    public KrillSwarm(EntityType<? extends KrillSwarm> type,Level level) {
        super(type,level);
        setNoGravity(true);
        spin=(getUUID().getLeastSignificantBits()&1L)==0?1:-1;
        phase0=((getUUID().getMostSignificantBits()>>>8)&0xFFFF)/65536.0*Mth.TWO_PI;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    @Override public Shape shape() {return SHAPE;}
    @Override public int maxCount() {return COUNT_MAX;}
    @Override public String foodId() {return FoodWeb.KRILL;}
    /** A krill is a snack: the food web's .08. */
    @Override public float worth() {return .08F;}
    @Override public boolean isPushable() {return false;}

    // ---------------------------------------------------------------- the render contract

    /** 0 when the cloud is at its day depth, 1 at its night depth (how far it has risen), from where it is now. */
    public float band() {return band;}
    /** How many members the client draws for this cloud: all of them, never more than {@link #DRAW_CAP}. */
    public int drawn() {return drawnOf(count());}
    public static int drawnOf(int count) {return Math.clamp(count,0,DRAW_CAP);}

    // ---------------------------------------------------------------- the bands (pure)

    /** Pure: the band the cloud really keeps to in a column {@code columnDepth} blocks deep (surface minus bed): the volume's day or
     *  night band, cut so that its deepest depth leaves {@link #BED_CLEARANCE} above the bed ("or the bed + 2 where shallower"). */
    public static Band effectiveBand(Shape.Volume volume,boolean night,double columnDepth) {
        Band wanted=volume.band(night);
        double floor=Math.max(0,columnDepth-BED_CLEARANCE);
        double bottom=Math.min(wanted.bottom(),floor);
        double top=Math.min(wanted.top(),bottom);
        return new Band(top,bottom);
    }
    /** Pure: the height the middle of the cloud heads for. A cloud already inside its band is left where it is; one outside is sent
     *  to the nearest edge of it; never nearer the surface than {@link #MIN_CENTRE_DEPTH}. */
    public static double targetCentreY(Shape.Volume volume,boolean night,double surfaceY,double bedY,double centreY) {
        var band=effectiveBand(volume,night,surfaceY-bedY);
        double depth=Math.max(MIN_CENTRE_DEPTH,band.nearest(surfaceY-centreY));
        return surfaceY-depth;
    }
    /** Pure: 0 at the day band's middle to 1 at the night band's middle, by where the middle of the cloud is. */
    public static float bandOf(Shape.Volume volume,double surfaceY,double centreY) {
        double day=volume.day().centre(),nightDepth=volume.night().centre();
        return (float)Math.clamp((day-(surfaceY-centreY))/(day-nightDepth),0,1);
    }

    // ---------------------------------------------------------------- the steering

    /** Pure: the velocity of a cloud whose middle is at (x, centreY, z): round its circle ({@code DRIFT_RADIUS} about home) at lap
     *  fraction {@code lap}, and up or down toward {@code targetCentreY} at most {@link #RISE} a tick. */
    public static Vec3 drift(double x,double centreY,double z,double homeX,double homeZ,double lap,int spin,double phase0,double targetCentreY) {
        double angle=spin*lap*Mth.TWO_PI+phase0;
        double wx=homeX+Math.cos(angle)*DRIFT_RADIUS-x,wz=homeZ+Math.sin(angle)*DRIFT_RADIUS-z;
        double len=Math.hypot(wx,wz);
        double pull=Math.min(len,DRIFT_SPEED);
        double vx=len<1e-9?0:wx/len*pull,vz=len<1e-9?0:wz/len*pull;
        double vy=Math.clamp(targetCentreY-centreY,-RISE,RISE);
        return new Vec3(vx,vy,vz);
    }
    /** The circle point's lap: ticks over {@link #DRIFT_PERIOD}. */
    public static double lap(long tick) {return tick/DRIFT_PERIOD;}

    /** Test seam and the server's own look: tell it where the column is (surface and bed heights) and whether it is night. */
    public void setColumn(double surfaceY,double bedY,boolean night) {
        this.surfaceY=surfaceY;this.bedY=bedY;this.night=night;
        locked=true;
    }
    public double surfaceY() {return surfaceY;}
    public double bedY() {return bedY;}
    public boolean night() {return night;}
    public int spin() {return spin;}
    /** The height of the middle of the cloud. */
    public double centreY() {return getY()+HEIGHT/2.0;}

    /** One server tick: the base's clocks and (scatter) look, then a look at the column every {@link #THINK_EVERY} ticks and the
     *  velocity for this tick. Public so a test drives it without a server. */
    @Override public void serverStep() {
        super.serverStep();
        if(!locked&&(((tickCount+Math.floorMod(getUUID().hashCode(),THINK_EVERY))%THINK_EVERY)==0||Double.isNaN(surfaceY))) look();
        steer();
    }
    private void look() {
        var l=level();
        night=SmallFaunaStock.Rules.night(l.getDefaultClockTime());
        var cell=BlockPos.containing(getX(),centreY(),getZ());
        if(!l.getFluidState(cell).is(FluidTags.WATER)) return;   // out of the water: keep the last column
        var top=cell;
        for(int i=0;i<PROBE_RANGE&&l.getFluidState(top.above()).is(FluidTags.WATER);i++) top=top.above();
        var bottom=cell;
        for(int i=0;i<PROBE_RANGE&&l.getFluidState(bottom.below()).is(FluidTags.WATER);i++) bottom=bottom.below();
        surfaceY=top.getY()+l.getFluidState(top).getHeight(l,top);
        bedY=bottom.getY();
    }
    /** Sets this tick's velocity: the scatter's bolt, else the circulation and the rise or sink between the bands. */
    public void steer() {
        if(home==null) home=blockPosition();
        if(Double.isNaN(surfaceY)) return;
        if(run>0&&runTo!=null) {
            grazing.stop();
            var to=runTo.subtract(getX(),centreY(),getZ());
            double len=to.length();
            setDeltaMovement(len<.05?Vec3.ZERO:to.scale(Math.min(SCATTER_SPEED,len)/len));
            band=bandOf(SHAPE,surfaceY,centreY());
            return;
        }
        if(horizontalCollision) spin=-spin;
        if(Math.hypot(getX()-home.getX()-.5,getZ()-home.getZ()-.5)>DRIFT_RADIUS+RUN_MAX+2) home=blockPosition();
        double target=targetCentreY(SHAPE,night,surfaceY,bedY,centreY());
        var cruise=drift(getX(),centreY(),getZ(),home.getX()+.5,home.getZ()+.5,lap(tickCount),spin,phase0,target);
        if(!locked&&grazing.due(tickCount,getId())) {
            boolean free=night&&isAlive()&&isInWater()&&!isNoAi()&&!isLeashed()&&!isPassenger()&&!isVehicle()
                    &&!horizontalCollision&&!verticalCollision&&hurtTime==0&&run==0&&count()>0
                    &&getBbWidth()==WIDTH&&getBbHeight()==HEIGHT&&SmallFaunaStock.Rules.night(level().getDefaultClockTime());
            cruise=grazing.step(level(),tickCount,position(),surfaceY,cruise,
                    KrillIceEdge.mayGraze(free,scatter,hasCustomName(),SmallFaunaStock.persistent(this)));
        }
        setDeltaMovement(cruise);
        band=bandOf(SHAPE,surfaceY,centreY());
    }
    /** The cloud swims on its own velocity, no drag and no gravity (the steering set it). */
    @Override protected void travelInWater(Vec3 input,double gravity,boolean falling,double oldY) {
        var v=getDeltaMovement();
        move(MoverType.SELF,v);
        setDeltaMovement(v);
    }

    // ---------------------------------------------------------------- scatter only from a strike

    /** Nothing swimming by sends it off, a player included (2.16: "SCATTER only from a strike"): a strike, a lunge or damage does. */
    @Override public boolean scares(net.minecraft.world.entity.LivingEntity e) {return false;}

    // ---------------------------------------------------------------- taken

    /** Pure: how many krill a penguin's strike removes: {@link #STRIKE_MIN} to {@link #STRIKE_MAX} (roll in [0,1)), never more than are there. */
    public static int strikeLoss(int count,float roll) {
        int loss=STRIKE_MIN+(int)(Math.clamp(roll,0F,.999999F)*(STRIKE_MAX-STRIKE_MIN+1));
        return Math.max(0,Math.min(loss,count));
    }
    /** Pure: whether this hunter lunges (takes whole swarms) rather than strikes. */
    public static boolean lunges(String hunterId) {return "realistic_worldgen:whale".equals(hunterId);}
    /** A meal: a whale takes the whole swarm, a penguin 4 to 8, anything else the food web's share. */
    @Override public void taken(PathfinderMob hunter) {
        String id=FoodWeb.id(hunter);
        if(lunges(id)) takenAll(hunter);
        else if(FoodWeb.ADELIE.equals(id)||FoodWeb.EMPEROR.equals(id)) taken(hunter,strikeLoss(count(),random.nextFloat()));
        else super.taken(hunter);
    }
    /** A whale's lunge: the whole swarm, all at once; it is discarded. */
    public void takenAll(PathfinderMob hunter) {taken(hunter,count());}

    // ---------------------------------------------------------------- where it comes from

    /** Thirty to sixty, evenly. */
    public static int rollCount(RandomSource random) {return COUNT_MIN+random.nextInt(COUNT_MAX-COUNT_MIN+1);}
    /** Pure: whether a swarm may join a patch that already holds {@code patchSize} swarms (the neighbour counted). */
    public static boolean mayJoin(int patchSize) {return patchSize>=1&&patchSize<PATCH_MAX;}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                   SpawnGroupData group) {
        setCount(rollCount(random));
        home=blockPosition();
        if(reason==EntitySpawnReason.NATURAL&&level.getLevel()!=null) joinPatch(level.getLevel());
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    /** Moves a new swarm next to a swarm of its kind within {@link #JOIN_RADIUS} (one box query), if that patch has room: a patch
     *  is two stock looks that landed near each other. */
    public void joinPatch(Level level) {
        var near=Swarms.patch(level,this,JOIN_RADIUS);
        if(near.isEmpty()||!mayJoin(1+Swarms.patch(level,near.get(0),SwarmEntity.PATCH_RADIUS).size())) return;
        var mate=near.get(0);
        for(int tries=0;tries<6;tries++) {
            double x=mate.getX()+(random.nextDouble()*2-1)*2.5,z=mate.getZ()+(random.nextDouble()*2-1)*2.5;
            var cell=BlockPos.containing(x,mate.getY()+HEIGHT/2.0,z);
            if(!level.getFluidState(cell).is(FluidTags.WATER)||!level.getFluidState(cell.above()).is(FluidTags.WATER)) continue;
            setPos(x,mate.getY(),z);
            home=blockPosition();
            return;
        }
    }

    /** The stock places it; a spawn egg and a command may put it in any water. */
    public static boolean checkSpawnRules(EntityType<KrillSwarm> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND) return true;
        if(!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        // a patch holds at most six: no seventh within the patch radius (one box query)
        var box=new net.minecraft.world.phys.AABB(pos).inflate(SwarmEntity.PATCH_RADIUS);
        return level.getEntitiesOfClass(KrillSwarm.class,box,KrillSwarm::isAlive).size()<PATCH_MAX;
    }

    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return WildlifeSounds.KRILL_SWARM_HURT;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return WildlifeSounds.KRILL_SWARM_DEATH;}
}
