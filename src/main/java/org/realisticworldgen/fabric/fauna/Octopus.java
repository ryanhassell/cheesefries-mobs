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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Crab;
import org.realisticworldgen.fabric.HermitCrab;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** SMALL FAUNA 2.23 (SF2-29). The octopus: a rock-den animal that sits in its hole by day with only its eyes and arm tips out,
 *  walks the bed on its arms at night and drops its web over a crab, flashes white and jets off behind a cloud of ink when
 *  frightened, and reaches an arm toward a diver who keeps still.
 *
 *  <ul>
 *  <li><b>DEN.</b> {@link OctopusDens}: a scan every {@link OctopusDens#SCAN_EVERY} ticks in a 12 x 6 x 12 box until it has one,
 *      claimed in {@link OctopusSpots} so no two share a den. By day it walks {@link #WALK_SPEED} to it and sits ({@link Mode#DEN},
 *      render {@code den} 1). At night it leaves after a wake delay of its own (0 to {@link #WAKE_MAX} ticks, so a bay's octopuses
 *      do not all come out on one tick).</li>
 *  <li><b>HUNT</b> ({@link DenHuntGoal}, at night, not satiated): a crab or hermit crab within {@link #HUNT_RANGE} on the bed in
 *      water that the food web allows (never one with a custom name or persistence required) and that no other octopus is
 *      stalking: skin DARK, walk to it, {@link Mode#POUNCE} for {@link #POUNCE_TICKS} (the web over it), the prey discarded and
 *      four BLOCK particles of the bed thrown, then {@link #SATIATED_TICKS} of no hunting, and back to the den.</li>
 *  <li><b>FRIGHT.</b> A player within {@link #FRIGHT_RADIUS} moving fast (or sprinting), any hurt, or a sea otter within
 *      {@link #OTTER_RADIUS}: skin PALE for {@link #FRIGHT_TICKS}, then {@link Mode#JET}: backwards at {@link #JET_SPEED} for
 *      {@link #JET_TICKS}, {@link #INK} vanilla {@code SQUID_INK} particles and the vanilla squid squirt, then to the den.</li>
 *  <li><b>CURIOUS.</b> A player within {@link #CURIOUS_RADIUS} who has been still (not sprinting) for {@link #CURIOUS_STILL} ticks:
 *      it reaches an arm toward them over {@link #REACH_TICKS} ({@code reach} 0..1..0) and retreats.</li>
 *  <li><b>SKIN</b> ({@link SkinStates}): CALM red-brown, PALE white, DARK deep red, SANDY on sand at rest; one whole-skin swap on
 *      the tick a state changes.</li>
 *  </ul>
 *
 *  <h2>Loose by construction</h2>
 *  Nothing here paths: every mover is arithmetic on its own velocity. Each octopus has its own heading wobble, its own wake delay
 *  and its own den (claimed), its own prey (claimed), so a crowd on one bed spreads rather than converging on one block.
 *
 *  <h2>Render contract</h2>
 *  {@link #individual()}, {@link #inWater()}, {@link #skin()}, {@link #den(float)} 0..1, {@link #crawl(float)} the arm gait phase,
 *  {@link #pounce(float)}, {@link #jet(float)}, {@link #reach(float)}. The server synchronises only the mode and the skin byte; the
 *  client derives the rest from the mode and the ticks it has been in it. */
public final class Octopus extends WaterAnimal implements Mind.Holder, SmallFauna {
    public enum Mode {REST,HOME,DEN,HUNT,POUNCE,FRIGHT,JET,REACH}
    /** The four colour states, in the order of the skin byte. */
    public enum Skin {CALM,PALE,DARK,SANDY}
    static final EntityDataAccessor<Byte> SKIN=SkinStates.define(Octopus.class);
    static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Octopus.class,EntityDataSerializers.BYTE);

    /** Walking the bed on its arms (blocks a tick), idling about (the same, slower), and the jet. */
    public static final double WALK_SPEED=.08D,WANDER_SPEED=.04D,JET_SPEED=.6D;
    /** Arm gait cycles the render contract's {@code crawl} advances per block walked (the renderer turns them into model ground). */
    public static final float CRAWL_PER_BLOCK=6F;
    /** How far (blocks) from its den or its first spot it idles at night. */
    public static final double LEASH=10D;
    /** The hunt: a crab within this many blocks (a scan every {@link #HUNT_SCAN} ticks), the web closes within this reach, takes
     *  {@link #POUNCE_TICKS}, and the meal keeps it off the hunt for {@link #SATIATED_TICKS}. */
    public static final double HUNT_RANGE=6D,POUNCE_REACH=1.0D,MISS_REACH=.92D;
    public static final int HUNT_SCAN=20,POUNCE_TICKS=10,SATIATED_TICKS=2400,PARTICLES=4;
    /** The fright: a player this close moving this fast (blocks a tick) startles it; a sea otter this close too. White for
     *  {@link #FRIGHT_TICKS}, then {@link #JET_TICKS} of jet, {@link #INK} ink particles, then {@link #FRIGHT_COOLDOWN} before it
     *  may be startled again. */
    public static final double FRIGHT_RADIUS=3D,FAST=.15D,OTTER_RADIUS=6D;
    public static final int FRIGHT_TICKS=6,JET_TICKS=12,INK=20,FRIGHT_COOLDOWN=100,LOOK_EVERY=5;
    /** Curiosity: a still player this close for this many ticks; the reach takes this long; then it does not try again for a while. */
    public static final double CURIOUS_RADIUS=4D;
    public static final int CURIOUS_STILL=60,REACH_TICKS=60,CURIOUS_COOLDOWN=1200;
    /** The longest wake delay (ticks) after dusk before it leaves its den. */
    public static final int WAKE_MAX=600;

    private boolean stocked;
    Mode lastMode=Mode.REST;
    int modeAge;
    private boolean sitting;
    private int nextScan;
    private int satiated,cooldown,curiousCooldown,awake,wakeDelay,wanderLeft;
    private OctopusDens.Site den;
    private final OctopusMidden midden=new OctopusMidden();
    private int brushStart=-1,brushStop=-1,brushSide;
    private BlockPos spot;
    private double headingX=1,headingZ;
    private Vec3 fearAt;
    private Map<UUID,OctopusVisitor> visitors;
    private UUID guest;
    private Vec3 guestAt;
    private Mode backTo=Mode.REST;
    /** Whether the hunt goal is driving it (nothing else moves it then). */
    boolean hunting;
    private LivingEntity prey;
    private OctopusPounce pounce;
    private int lastLook=Integer.MIN_VALUE;
    /** Test hook: null means the level's own clock; otherwise whether it is night. */
    Boolean nightOverride;
    /** Counters a test reads. */
    public int meals,jets,dens;
    /** Client only: the contract, now and last tick. */
    private float denV,denO,crawl,crawlO,pounceV,pounceO,jetV,jetO,reachV,reachO;
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.OCTOPUS,random);return mind;}

    public Octopus(EntityType<? extends Octopus> type,Level level) {
        super(type,level);
        double angle=random.nextDouble()*Math.PI*2;
        headingX=Math.cos(angle);headingZ=Math.sin(angle);
        wakeDelay=random.nextInt(WAKE_MAX+1);
        nextScan=random.nextInt(40);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10D);
    }

    @Override protected void registerGoals() {goalSelector.addGoal(2,new DenHuntGoal(this));}

    // ---------------------------------------------------------------- pure rules (the tests read these)

    /** Vanilla's night: ticks 13000 to 23000 of the day. */
    public static boolean isNight(long dayTime) {
        long t=Math.floorMod(dayTime,24000L);
        return t>=13000&&t<23000;
    }
    /** The colour state a mode and a bed make. The fright is white from the start of the flash to the end of the jet; the hunt
     *  is deep red; resting out on sand is sand-coloured; anything else is the calm red-brown. */
    public static Skin skinFor(Mode mode,boolean onSand) {
        return switch(mode) {
            case FRIGHT,JET->Skin.PALE;
            case HUNT,POUNCE->Skin.DARK;
            case REST->onSand?Skin.SANDY:Skin.CALM;
            default->Skin.CALM;
        };
    }
    /** Whether something startles it: a player close and fast (or sprinting), a sea otter close, or a hurt. */
    public static boolean frightens(double playerDistance,double playerSpeed,boolean sprinting,boolean otterNear,boolean hurt) {
        if(otterNear||hurt) return true;
        return playerDistance<=FRIGHT_RADIUS&&(playerSpeed>=FAST||sprinting);
    }
    /** Whether a player at this distance who has been still this long draws an arm out. */
    public static boolean curious(double playerDistance,int stillTicks) {
        return playerDistance<=CURIOUS_RADIUS&&stillTicks>=CURIOUS_STILL;
    }
    /** The reach through its {@link #REACH_TICKS}: out and back, 0 at both ends, 1 half way. */
    public static float reachAt(int age) {
        if(age<=0||age>=REACH_TICKS) return 0F;
        return (float)Math.sin(Math.PI*age/REACH_TICKS);
    }
    /** What it may take: a crab or a hermit crab. Whether it is allowed (a named or kept one is never) is the food web's. */
    public static boolean crabLike(net.minecraft.world.entity.Entity e) {return e instanceof Crab||e instanceof HermitCrab;}

    // ---------------------------------------------------------------- state

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        SkinStates.init(data,SKIN);
        data.define(MODE,(byte)Mode.REST.ordinal());
    }
    public Mode mode() {return Mode.values()[Math.clamp(entityData.get(MODE),(byte)0,(byte)(Mode.values().length-1))];}
    void setMode(Mode mode) {
        if(mode()==mode) return;
        entityData.set(MODE,(byte)mode.ordinal());
        modeAge=0;
        // the colour state follows the mode on the same tick (one whole-skin swap), whichever goal or step changed the mode
        setSkin(skinFor(mode,onSand()));
    }
    public Skin skin() {return SkinStates.get(entityData,SKIN,Skin.values());}
    /** Sets the colour state; true when it changed (one whole-skin swap goes out). */
    boolean setSkin(Skin skin) {return SkinStates.set(entityData,SKIN,skin,Skin.values());}
    public OctopusDens.Site den() {return den;}
    boolean satiated() {return satiated>0;}
    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public void checkDespawn() {if(!SmallFaunaStock.farGone(this)) super.checkDespawn();}
    @Override public boolean shouldBeSaved() {return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();}

    boolean night() {return nightOverride!=null?nightOverride:isNight(level().getDefaultClockTime());}

    // ---------------------------------------------------------------- the render contract

    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFFL)/65535F;}
    public boolean inWater() {return isInWater();}
    public float den(float partial) {return Mth.lerp(partial,denO,denV);}
    public float crawl(float partial) {return Mth.lerp(partial,crawlO,crawl);}
    public float pounce(float partial) {return Mth.lerp(partial,pounceO,pounceV);}
    public float jet(float partial) {return Mth.lerp(partial,jetO,jetV);}
    public float reach(float partial) {return Mth.lerp(partial,reachO,reachV);}

    // ---------------------------------------------------------------- items, sounds, spawning

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {return WildlifeSounds.OCTOPUS_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.OCTOPUS_DEATH;}
    @Override public int getMaxSpawnClusterSize() {return 1;}

    /** Water over a rock bed; an egg may put it anywhere. */
    public static boolean checkSpawnRules(EntityType<Octopus> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.BUCKET) return true;
        if(!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        var m=pos.mutable();
        for(int i=0;i<64&&level.getFluidState(m).is(FluidTags.WATER);i++) m.move(Direction.DOWN);
        return !Flounder.softBed(level.getBlockState(m));
    }

    @Override public void remove(RemovalReason reason) {
        if(!level().isClientSide()) releaseAll();
        super.remove(reason);
    }
    private void releaseAll() {
        if(den!=null) OctopusSpots.release(level(),den.pos().asLong(),getUUID());
        if(prey!=null) OctopusSpots.release(level(),prey.getUUID(),getUUID());
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        serverStep();
        if(level() instanceof ServerLevel server&&(midden.active()||den!=null&&midden.due(tickCount,getId()))) {
            boolean quiet=den!=null&&mode()==Mode.DEN&&modeAge>=24&&!night()&&isAlive()&&isInWater()
                    &&!isNoAi()&&!isPassenger()&&!isVehicle()&&!hunting&&hurtTime==0&&getTarget()==null
                    &&getScale()==1&&OctopusMidden.settled(den,position(),getDeltaMovement());
            byte cue=midden.step(tickCount,getId(),quiet?OctopusMidden.reachable(server,den):0);
            if(cue!=0)server.broadcastEntityEvent(this,cue);
        }
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==OctopusMidden.LEFT||event==OctopusMidden.RIGHT) {
            brushStart=tickCount;
            brushSide=event==OctopusMidden.LEFT?1:-1;
            brushStop=-1;
        } else if(event==OctopusMidden.STOP)brushStop=tickCount;
        else super.handleEntityEvent(event);
    }

    /** Signed extension of a front arm. Freeze and ease out if the shells vanish. */
    public float brush(float partial) {
        if(brushStart<0||tickCount-brushStart>=OctopusMidden.DURATION||mode()!=Mode.DEN||!isInWater())return 0;
        return brushSide*brush(tickCount-brushStart+partial,brushStop<0?0:tickCount-brushStop+partial);
    }

    public static float brush(float age,float release) {
        float t=Math.clamp(Math.min((age-release)/16,(OctopusMidden.DURATION-age)/18),0,1);
        return t*t*(3-2*t)*Math.clamp(1-release/5,0,1);
    }

    public float sweep(float partial) {
        return Math.clamp(((brushStop<0?tickCount+partial:brushStop)-brushStart-14)/16,0,1);
    }

    /** What an octopus does each server tick after vanilla's own step. Package-private so a test drives it on the plain test level,
     *  which cannot run {@code Mob.serverAiStep}. The hunt goal is driven separately (by the goal selector in the world). */
    void serverStep() {
        if(!isInWater()||isNoAi()||isPassenger()||isVehicle()||!isAlive()) {
            visitors=null;
            if(mode()==Mode.REACH)foldArm();
        }
        if(hunting&&(!isInWater()||isNoAi()||isPassenger()||!isAlive()))endHunt();
        if(!isInWater()) return;
        mind().tick(this);
        modeAge++;
        if(satiated>0) satiated--;
        if(cooldown>0) cooldown--;
        if(curiousCooldown>0) curiousCooldown--;
        long now=level().getGameTime();
        if(den!=null) {
            if((tickCount+getId())%OctopusDens.SCAN_EVERY==0) renewDen(now);
        } else if(tickCount>=nextScan) {
            // its first look for a den comes within 40 ticks of appearing (each its own tick, so a bay's octopuses do not scan
            // together); a miss is tried again every 200
            nextScan=tickCount+OctopusDens.SCAN_EVERY;
            scanDen(now);
        }
        if((tickCount+getId())%LOOK_EVERY==0) look();
        switch(mode()) {
            case FRIGHT->{stand();if(modeAge>=FRIGHT_TICKS) startJet();}
            case JET->jet();
            case REACH->reachOut();
            case HUNT,POUNCE->{if(!hunting) {setMode(den!=null?Mode.HOME:Mode.REST);}}
            case HOME->home();
            case DEN->inDen();
            case REST->rest();
        }
        setSkin(skinFor(mode(),onSand()));
    }

    // ---- the senses

    private void look() {
        if(lastLook==tickCount)return;
        lastLook=tickCount;
        var threat=mind().threat();
        boolean otter=threat!=null&&"realistic_worldgen:sea_otter".equals(FoodWeb.id(threat))&&distanceTo(threat)<=OTTER_RADIUS;
        boolean hurt=hurtTime>0;
        Mode mode=mode();
        boolean busy=mode==Mode.FRIGHT||mode==Mode.JET;
        boolean reaching=mode==Mode.REACH;
        boolean curious=curiousCooldown==0&&cooldown==0&&(mode==Mode.REST||mode==Mode.DEN||reaching)
                &&isAlive()&&!isNoAi()&&!isPassenger()&&!isVehicle()&&!hunting&&getTarget()==null;
        Player danger=null,visitor=null;
        double closest=Double.MAX_VALUE,nearest=Double.MAX_VALUE;
        for(var p:level().players()) {
            if(!p.isAlive()||!EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(p))continue;
            double d2=distanceToSqr(p);
            if(d2>OTTER_RADIUS*OTTER_RADIUS)continue;
            // Allow for the octopus's own backward step when checking the original visitor.
            boolean same=reaching&&p.getUUID().equals(guest);
            double radius=same&&modeAge>REACH_TICKS/2?CURIOUS_RADIUS+.8:CURIOUS_RADIUS;
            if(visitors==null)visitors=new HashMap<>();
            var observation=visitors.computeIfAbsent(p.getUUID(),id->new OctopusVisitor());
            boolean waiting=curious&&(same||!reaching)&&d2<=radius*radius&&!p.isSprinting()
                    &&!p.isInvisible()&&canSeeVisitor(p);
            double speed=observation.observe(tickCount,p.position(),p.getKnownMovement().length(),waiting);
            double distance=Math.sqrt(d2);
            if(d2<closest&&frightens(distance,speed,p.isSprinting(),false,false)) {
                closest=d2;danger=p;
            }
            if(d2<nearest&&(same?observation.quiet():observation.ready(distance))) {
                nearest=d2;visitor=p;
            }
        }
        if(visitors!=null) {
            visitors.values().removeIf(v->!v.seen(tickCount));
            if(visitors.isEmpty())visitors=null;
        }
        if(!busy&&cooldown==0&&(otter||hurt||danger!=null)) {
            fearAt=otter?threat.position():hurt&&getLastHurtByMob()!=null?getLastHurtByMob().position():danger!=null?danger.position():null;
            beginFright();
            return;
        }
        if(reaching&&visitor==null)foldArm();
        else if(visitor!=null) {
            if(!reaching) {
                backTo=mode;
                guest=visitor.getUUID();
                setMode(Mode.REACH);
            }
            guestAt=visitor.position();
            faceToward(guestAt.x-getX(),guestAt.z-getZ());
        }
    }

    private boolean canSeeVisitor(Player visitor) {
        var a=blockPosition();
        var b=visitor.blockPosition();
        return level().hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b))&&hasLineOfSight(visitor);
    }

    private void reachOut() {
        stand();
        if(modeAge>=REACH_TICKS||guestAt==null) {foldArm();return;}
        if(backTo==Mode.DEN||modeAge<=REACH_TICKS/2)return;
        var step=OctopusVisitor.retreat(level(),position(),getBoundingBox(),guestAt,modeAge);
        setDeltaMovement(step.x,getDeltaMovement().y,step.z);
    }

    private void foldArm() {
        curiousCooldown=CURIOUS_COOLDOWN;
        guest=null;guestAt=null;
        setMode(backTo);
    }

    void beginFright() {
        guest=null;guestAt=null;
        if(hunting) hunting=false;
        releasePrey();
        setMode(Mode.FRIGHT);
    }
    private void startJet() {
        setMode(Mode.JET);
        jets++;
        double ax=-headingX,az=-headingZ;
        if(fearAt!=null) {ax=getX()-fearAt.x;az=getZ()-fearAt.z;}
        // out of its den it can only go out of the open side
        if(den!=null&&Math.hypot(getX()-(den.pos().getX()+.5),getZ()-(den.pos().getZ()+.5))<1.2) {ax=den.face().getStepX();az=den.face().getStepZ();}
        double d=Math.sqrt(ax*ax+az*az);
        if(d<1e-3) {double a=random.nextDouble()*Math.PI*2;ax=Math.cos(a);az=Math.sin(a);d=1;}
        // a little off straight, so two startled by one thing do not jet down one line
        double a=Math.atan2(az,ax)+(random.nextDouble()-.5)*(den!=null&&Math.hypot(getX()-(den.pos().getX()+.5),getZ()-(den.pos().getZ()+.5))<1.2?0:.6);
        headingX=Math.cos(a);headingZ=Math.sin(a);
        faceToward(-headingX,-headingZ);
        playSound(WildlifeSounds.OCTOPUS_JET,.5F,1F);
        if(level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.SQUID_INK,getX(),getY()+.3,getZ(),INK,.3,.2,.3,.05);
    }
    private void jet() {
        setDeltaMovement(headingX*JET_SPEED,.02,headingZ*JET_SPEED);
        if(horizontalCollision||modeAge>=JET_TICKS) {
            setDeltaMovement(getDeltaMovement().scale(.2));
            cooldown=FRIGHT_COOLDOWN;
            setMode(den!=null?Mode.HOME:Mode.REST);
        }
    }

    // ---- the den

    private void scanDen(long now) {
        var found=OctopusDens.find(level(),blockPosition(),random,getUUID(),now);
        if(found!=null) {den=found;dens++;}
    }
    private void renewDen(long now) {
        if(!OctopusDens.still(level(),den)) {OctopusSpots.release(level(),den.pos().asLong(),getUUID());den=null;return;}
        OctopusSpots.claim(level(),den.pos().asLong(),getUUID(),now,OctopusSpots.DEN_TICKS);
    }
    private Vec3 denSpot() {
        var c=OctopusDens.centre(den);
        return new Vec3(c.x-den.face().getStepX()*.12,c.y,c.z-den.face().getStepZ()*.12);
    }

    /** Walks to the den: round to the front of it first (the den is open on one side only), then in. */
    private void home() {
        if(den==null) {setMode(Mode.REST);return;}
        var c=OctopusDens.centre(den);
        var f=den.face();
        double rx=getX()-c.x,rz=getZ()-c.z;
        double along=rx*f.getStepX()+rz*f.getStepZ(),lateral=-rx*f.getStepZ()+rz*f.getStepX();
        var at=denSpot();
        double dx=at.x-getX(),dz=at.z-getZ();
        if(dx*dx+dz*dz<.12) {setMode(Mode.DEN);awake=0;wakeDelay=random.nextInt(WAKE_MAX+1);return;}
        boolean lined=Math.abs(lateral)<.4&&along>-.3;
        if(!lined) {dx=c.x+f.getStepX()*1.6-getX();dz=c.z+f.getStepZ()*1.6-getZ();}
        walk(dx,dz,WALK_SPEED);
    }
    private void inDen() {
        if(den==null) {setMode(Mode.REST);return;}
        var at=denSpot();
        var v=getDeltaMovement();
        setDeltaMovement((at.x-getX())*.3,v.y*.5+hover(bedPos()),(at.z-getZ())*.3);
        faceToward(den.face().getStepX(),den.face().getStepZ());
        if(night()&&++awake>=wakeDelay) setMode(Mode.REST);
    }

    // ---- idling

    private void rest() {
        if(!night()&&den!=null) {setMode(Mode.HOME);return;}
        if(spot==null) spot=blockPosition();
        if(--wanderLeft<=0) {
            wanderLeft=40+random.nextInt(80);
            double a=random.nextDouble()*Math.PI*2;
            headingX=Math.cos(a);headingZ=Math.sin(a);
            // a third of the time it sits
            sitting=random.nextInt(3)==0;
        }
        var anchor=den!=null?OctopusDens.centre(den):Vec3.atCenterOf(spot);
        double ax=anchor.x-getX(),az=anchor.z-getZ();
        if(ax*ax+az*az>LEASH*LEASH) {
            double d=Math.sqrt(ax*ax+az*az);
            headingX=ax/d;headingZ=az/d;sitting=false;
        }
        if(sitting) stand(); else walk(headingX,headingZ,WANDER_SPEED);
    }
    private void stand() {
        var v=getDeltaMovement();
        setDeltaMovement(v.x*.5,v.y*.5+hover(bedPos()),v.z*.5);
    }

    // ---- the hunt (driven by DenHuntGoal)

    /** Whether the hunt goal may start: night, not fed lately, not frightened, and out of the den. */
    boolean canHunt() {
        var m=mode();
        return !hunting&&night()&&satiated==0&&cooldown==0&&(m==Mode.REST||m==Mode.HOME);
    }
    private boolean readyToHunt() {
        return night()&&satiated==0&&cooldown==0&&hurtTime==0&&isAlive()&&isInWater()
                &&!isPassenger()&&!isVehicle()&&!isNoAi()&&getTarget()==null
                &&!WildlifeCourtship.seeking(this,level().getGameTime());
    }
    private boolean available(LivingEntity crab) {
        return crab.isAlive()&&!crab.isRemoved()&&crab.level()==level()&&crab.isInWater()&&!crab.isPassenger()
                &&!crab.isVehicle()&&(!(crab instanceof Crab c)||c.burrowed()<.5F)&&FoodWeb.allows(this,crab);
    }
    /** The nearest free crab or hermit crab within reach, or null; jittered so two octopuses beside two crabs do not both take
     *  the nearer. Claims it for this octopus. */
    LivingEntity findPrey() {
        var box=getBoundingBox().inflate(HUNT_RANGE,2,HUNT_RANGE);
        LivingEntity best=null;double bestScore=Double.MAX_VALUE;
        long now=level().getGameTime();
        for(var e:level().getEntitiesOfClass(LivingEntity.class,box,Octopus::crabLike)) {
            if(e.distanceToSqr(this)>HUNT_RANGE*HUNT_RANGE||!available(e))continue;
            if(!OctopusSpots.free(level(),e.getUUID(),getUUID(),now)
                    ||!Double.isFinite(OctopusPounce.bed(level(),e.position())))continue;
            double score=e.distanceToSqr(this)+random.nextDouble()*4;
            if(score<bestScore) {bestScore=score;best=e;}
        }
        if(best!=null&&!OctopusSpots.claim(level(),best.getUUID(),getUUID(),now,OctopusSpots.PREY_TICKS)) return null;
        return best;
    }
    void beginHunt(LivingEntity target) {
        prey=target;hunting=true;
        setMode(Mode.HUNT);
    }
    /** Whether the target is still fair game. */
    boolean preyValid() {
        return hunting&&prey!=null&&readyToHunt()&&available(prey)
                &&distanceToSqr(prey)<=(HUNT_RANGE+2)*(HUNT_RANGE+2);
    }
    void huntStep() {
        // A selector can tick a running goal without checking continuation.
        // Recheck the prey and its claim even on the last frame.
        if(pounce!=null&&modeAge==POUNCE_TICKS)look();
        if(!preyValid()||!OctopusPounce.keep(level(),prey.getUUID(),getUUID(),level().getGameTime(),tickCount)) {
            endHunt();
            return;
        }
        double dx=prey.getX()-getX(),dz=prey.getZ()-getZ();
        if(mode()==Mode.HUNT) {
            if(distanceToSqr(prey)>POUNCE_REACH*POUNCE_REACH&&dx*dx+dz*dz>.25) {
                walk(dx,dz,WALK_SPEED);
                return;
            }
            pounce=OctopusPounce.aim(level(),position(),prey.position());
            if(pounce==null) {endHunt();return;}
            if(dx*dx+dz*dz>.001)faceToward(dx,dz);
            setMode(Mode.POUNCE);
        }
        if(mode()!=Mode.POUNCE||pounce==null) {endHunt();return;}
        var step=pounce.step(level(),modeAge,position(),prey.position(),getBbWidth(),getBbHeight());
        if(step==null) {endHunt();return;}
        setDeltaMovement(step.motion());
        if(step.caught())take();
    }
    private void take() {
        var target=prey;
        FoodWeb.ate(this,target);
        var bed=bedPos();
        var state=bed!=null?level().getBlockState(bed):Blocks.STONE.defaultBlockState();
        if(level() instanceof ServerLevel server)
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),target.getX(),target.getY()+.1,target.getZ(),PARTICLES,.2,.05,.2,.02);
        target.discard();
        meals++;
        satiated=SATIATED_TICKS;
        endHunt();
    }
    void endHunt() {
        hunting=false;
        releasePrey();
        if(mode()==Mode.HUNT||mode()==Mode.POUNCE)setMode(den!=null?Mode.HOME:Mode.REST);
    }
    private void releasePrey() {
        pounce=null;
        if(prey!=null) OctopusSpots.release(level(),prey.getUUID(),getUUID());
        prey=null;
    }

    // ---- moving on the bed

    /** One step toward (dx, dz) at {@code speed}, a little off straight and its own way (a wobble from its UUID), up a low ledge. */
    private void walk(double dx,double dz,double speed) {
        double d=Math.sqrt(dx*dx+dz*dz);
        if(d<1e-4) {stand();return;}
        double a=Math.atan2(dz,dx)+Math.sin((tickCount+getId()*7)*.1)*.25;
        double vy=hover(bedPos());
        if(horizontalCollision) vy=.12;
        setDeltaMovement(Math.cos(a)*speed,vy,Math.sin(a)*speed);
        faceToward(Math.cos(a),Math.sin(a));
        if(horizontalCollision&&mode()==Mode.REST) {
            // turn away from the wall it met
            double t=Math.atan2(headingZ,headingX)+(random.nextBoolean()?1:-1)*(Math.PI/2+random.nextDouble()*Math.PI/2);
            headingX=Math.cos(t);headingZ=Math.sin(t);
        }
    }
    private void faceToward(double dx,double dz) {
        float yaw=(float)(Mth.atan2(dz,dx)*(180/Math.PI))-90;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
    }
    /** The first collidable block under it within four, or null. */
    private BlockPos bedPos() {
        var m=blockPosition().mutable();
        for(int i=0;i<=4;i++) {
            var state=level().getBlockState(m);
            if(!state.getCollisionShape(level(),m).isEmpty()) return m.immutable();
            m.move(Direction.DOWN);
        }
        return null;
    }
    private double hover(BlockPos bed) {
        if(bed==null) return 0;
        double top=bed.getY()+level().getBlockState(bed).getCollisionShape(level(),bed).max(Direction.Axis.Y);
        return Math.clamp((top+.02-getY())*.35,-.06,.06);
    }
    private boolean onSand() {
        var bed=bedPos();
        if(bed==null) return false;
        BlockState s=level().getBlockState(bed);
        return s.is(net.minecraft.tags.BlockTags.SAND);
    }

    /** The client eases the contract, derived from the mode and the ticks it has been in it. */
    private void ease() {
        denO=denV;crawlO=crawl;pounceO=pounceV;jetO=jetV;reachO=reachV;
        var mode=mode();
        if(mode!=lastMode) {lastMode=mode;modeAge=0;}
        modeAge++;
        denV=Math.clamp(denV+Math.clamp((mode==Mode.DEN?1F:0F)-denV,-.08F,.08F),0,1);
        crawl+=(float)Math.hypot(getX()-xo,getZ()-zo)*CRAWL_PER_BLOCK;
        pounceV=mode==Mode.POUNCE?Math.min(1F,modeAge/(float)POUNCE_TICKS):0F;
        jetV=mode==Mode.JET?Math.min(1F,modeAge/(float)JET_TICKS):0F;
        reachV=mode==Mode.REACH?reachAt(modeAge):mode==Mode.DEN||mode==Mode.REST?Math.max(0,reachV-.2F):0F;
    }
}
