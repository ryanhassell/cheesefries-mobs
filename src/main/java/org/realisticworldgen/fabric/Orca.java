package org.realisticworldgen.fabric;

import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.BaitBallGoal;
import org.realisticworldgen.fabric.mob.BlowGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.HarryGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.OrcaSealChaseGoal;
import org.realisticworldgen.fabric.mob.WashFloeGoal;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** R333. The orca pod: a family that hunts together and teaches its young.
 *
 *  <h2>Everything here is about the POD and not about the animal</h2>
 *  R333 names four behaviours and every one of them is a thing several animals do at once, which is why nothing in this
 *  class is a fight and all the interesting code is in shared goals that take a pod as an argument:
 *  {@link BaitBallGoal} drives a shoal into a ball and makes them take it in turns; {@link WashFloeGoal} lines them up
 *  abreast and runs them at a floe; {@link HarryGoal} presses a great whale and then gives up on it; {@link BlowGoal}
 *  brings them all up to breathe together. The pod itself is one box query on a clock -- {@link #pod} -- returned in a
 *  STABLE ORDER (by entity id), which is what lets four animals agree on whose turn it is without a leader, a message
 *  or a shared object anywhere.
 *
 *  <h2>Teaching the young</h2>
 *  A calf follows its mother's flank rather than the pod's line, watches her first passes at a baitball, and is then
 *  given a practice turn in which it takes nothing. Subsequent passes can catch fish.
 *
 *  <h2>It never attacks a player unprovoked</h2>
 *  R333 says so in as many words, so this animal has NO target goal that can ever pick a player: the only one it has is
 *  {@link HurtByTargetGoal}, which by construction only ever targets something that has already hurt it. Nothing else
 *  in the class reads a player at all -- the wave-wash refuses to take one off a floe ({@link #provokedBy}), and the
 *  baitball's shoal test excludes them. A player can swim in a pod of orcas indefinitely and be ignored, which is both
 *  what the requirement asks for and what actually happens. */
public final class Orca extends Cetacean implements Mind.Holder,BlowGoal.Rises,BaitBallGoal.Pod,FollowLeaderGoal.Follower {
    /** Everything one can be caught doing. */
    public enum Work {CRUISE,RISE,BLOW,BALL,PASS,LINE,HARRY,DIVE,KELP_LEFT,KELP_RIGHT,FAMILY_LEFT,FAMILY_RIGHT,GRAVEL_RUB}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Orca.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Orca.class,EntityDataSerializers.BYTE);
    /** Whether this one is a calf's mother -- a cow with a calf beside her -- which is drawn nowhere but is what the
     *  calf follows, and which is sent so the client can keep a calf on the right flank. */
    private static final EntityDataAccessor<Boolean> COW=SynchedEntityData.defineId(Orca.class,EntityDataSerializers.BOOLEAN);
    /** R378. Breaths blown, counted and sent, so the client's blow goes up on the tick of the breath. */
    private static final EntityDataAccessor<Byte> BREATHS=SynchedEntityData.defineId(Orca.class,EntityDataSerializers.BYTE);

    // Signed start tick in this animal's normal blow. The sign faces the other member of the pair.
    private static final EntityDataAccessor<Byte> LOOKOUT=SynchedEntityData.defineId(Orca.class,EntityDataSerializers.BYTE);

    /** What one has. It is a predator and it is fast -- the fastest thing in this mod's sea -- and its health is a
     *  large animal's without being a boss's. */
    public static final double STAND=40,SWIM_SPEED=1.6,STRIKE=6;
    /** The breath. Far shorter than the great whale's: a pod is at the surface every half minute or so, which is what
     *  makes "surfacing to blow together" something a player sees repeatedly rather than once. */
    public static final int DOWN=420,RISE_TICKS=50,UP=80,BLOWS=2;
    /** How close the pod keeps in formation, how long an animal holds its leader, and how far it looks for one. */
    public static final double POD=22,BEHIND=3.2;
    public static final int LOYALTY=600;
    /** How far a calf holds off its mother's flank, and which side: the side is the calf's own and never changes, so a
     *  pod read from above is not mirror-symmetric. */
    // Leave room for independent fluke strokes and the raised inner paddle in a bank.
    public static final double FLANK=3.35;

    /** R432. Client only: how it is really moving (see {@link org.realisticworldgen.fabric.mob.SwimMotion}). A hard turn
     *  is six degrees a tick, working speed a fifth of a block a tick, and the tail beats from once in ninety ticks at rest
     *  to once in thirty at full effort: quicker than a humpback's by three times, and still a big animal's beat. */
    public final org.realisticworldgen.fabric.mob.SwimMotion motion=Swim.motion();
    /** Its swim's numbers on their own, so the studio can pose the stroke without loading the entity class. */
    public static final class Swim {
        // About .19 rad/tick, with an exact period even on long-running worlds.
        private static final float BEAT=Mth.TWO_PI/33;

        /** Match the visible stroke, including the UUID offset used by the renderer.
         * Correct the rate first: at rest .07 + the old .05 pull never caught .19.
         * Even opposite strokes meet during the shortest 36-tick line-up. */
        public static float lineStroke(org.realisticworldgen.fabric.mob.SwimMotion swim,UUID id,
                                       long tick,float formation,boolean line) {
            if(!line&&formation==0)return 0;
            float blend=Mth.approach(formation,line?1:0,.125F);
            float pace=BEAT;
            if(line) {
                float own=(id.getMostSignificantBits()>>>40)/(float)(1<<24)*Mth.TWO_PI;
                float target=Math.floorMod(tick,33)*BEAT;
                float gap=Mth.wrapDegrees((target-own-swim.strokeO-BEAT)*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
                pace+=Math.clamp(gap,-.11F,.11F);
            }
            // Preserve the previous endpoint and the ordinary stroke on release.
            swim.stroke+=blend*(pace-swim.rate(swim.effort));
            return blend;
        }

        private Swim() {}
        public static org.realisticworldgen.fabric.mob.SwimMotion motion() {
            return new org.realisticworldgen.fabric.mob.SwimMotion(6F,.2F,.07F,.21F);
        }
    }
    /** R432. Client only, eased, so nothing the pod does snaps: how far up at the surface it is; how hard it is DASHING
     *  (a pass through a ball, the run at a floe); how far into the PLUNGE under a floe; how hard it is pressing a
     *  quarry; and how far into circling a ball. */
    public float up,upO,dash,dashO,plunge,plungeO,press,pressO,ball,ballO;
    /** R432. How far under the surface the top of its box is held while it is up, in blocks (see {@link BlowGoal}). */
    public static final double SURFACED=.3;

    private BlowGoal breath;
    private BaitBallGoal baitball;
    private WashFloeGoal floe;
    private HarryGoal harry;
    private OrcaBreakoff breakoff;
    private OrcaSealChaseGoal sealChase;
    private FollowLeaderGoal follow;
    /** The pod, cached between searches: a box query on the shared clock and never per tick. */
    private List<Orca> cachedPod=List.of();
    private int podSearch;
    private double podRadius;
    private UUID motherId;
    private Orca mother;
    private int motherSearch,cowUntil;
    private Vec3 flankTarget;
    private final OrcaWake wake=new OrcaWake();
    private final OrcaSpyhop lookout=new OrcaSpyhop(this);
    private float spyhopO,spyhop;
    private final OrcaKelpBrush fronds=new OrcaKelpBrush();
    private float brushO,brush;
    private final OrcaFamilyRoll family=new OrcaFamilyRoll();
    private float rollO,roll;
    private float watchO,watch;
    private float formationO,formation;
    private final OrcaGravelRub gravel=new OrcaGravelRub();
    private float rubO,rub;

    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.ORCA,random);return mind;}
    public Orca(EntityType<? extends Orca> type,Level level) {
        super(type,level);
        // R349: a swim that goes where a goal sends it, path or no path (see SwimControl).
        moveControl=new org.realisticworldgen.fabric.mob.SwimControl<>(this,85,12,.021F,.1F);
        // R432: vanilla's swimming look control levels the pitch this control sets (see SwimControl.Look).
        lookControl=new org.realisticworldgen.fabric.mob.SwimControl.Look(this,12);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SWIM_SPEED)
                .add(Attributes.ATTACK_DAMAGE,STRIKE)
                .add(Attributes.FOLLOW_RANGE,32);
    }
    @Override protected PathNavigation createNavigation(Level level) {return new WaterBoundPathNavigation(this,level);}
    @Override protected void registerGoals() {
        breath=new BlowGoal(this,1.0,DOWN,RISE_TICKS,UP,BLOWS,SURFACED,
                ordinal->{
                    if(ordinal<0) {spout();return;}
                    setWork(switch(BlowGoal.Breath.values()[ordinal]) {
                        case RISING->Work.RISE;case BLOWING->Work.BLOW;case SOUNDING->Work.DIVE;default->Work.CRUISE;},0);
                },
                AtmosphereContent.voice("orca","blow"));
        goalSelector.addGoal(0,breath);
        // R433: a mind -- nothing frightens an orca, but hunger says when a pod goes after a whale.
        Minds.wire(this,mind(),goalSelector);
        // Nothing a pod does outranks breathing, and the three hunts are ordered by how rare and how legible they are:
        // a floe run is the rarest and the most worth interrupting a baitball for. R349: and a BALL outranks a WHALE.
        // Harrying came first until a pod was first seen at a real ball, where it left sixty fish to worry the humpback
        // lunging through them and chased it out of sight; a ball is a meal and a grown whale is a thing a pod gives up on.
        floe=new WashFloeGoal(this,1.0,this,this::provokedBy);
        goalSelector.addGoal(2,floe);
        baitball=new BaitBallGoal(this,1.0);
        goalSelector.addGoal(3,baitball);
        breakoff=new OrcaBreakoff(this,this::freeSwim);
        harry=new HarryGoal(this,1.0,this,OrcaBreakoff::quarry) {
            @Override public void stop() {
                var last=quarry();
                super.stop();
                breakoff.released(last);
            }
        }
                .when(()->mind().hunger()>.35F).killed(prey->mind().ate(prey.blockPosition()));
        goalSelector.addGoal(4,harry);
        // BF-B4: a hungry orca runs down ONE grey seal in open water, then is sated for a day (OrcaSealChaseGoal).
        sealChase=new OrcaSealChaseGoal(this,this::mind,1.2);
        goalSelector.addGoal(5,sealChase);
        // TRAVELLING IN FORMATION. The shared follow goal is already a line held at a distance; a calf overrides it
        // below by holding its mother's flank instead, which is the formation R333 actually describes.
        follow=new FollowLeaderGoal(this,1.0,POD,BEHIND,LOYALTY).steady();
        goalSelector.addGoal(6,new HoldFlank());
        goalSelector.addGoal(6,breakoff);
        goalSelector.addGoal(7,follow);
        goalSelector.addGoal(8,new RandomSwimmingGoal(this,1.0,30));
        // THE ONLY WAY A PLAYER IS EVER A TARGET. HurtByTargetGoal cannot pick anything that has not hurt this animal,
        // so R333's "never attack a player unprovoked" is a property of the goal list and not of a condition somewhere
        // that could be got wrong.
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1.4,true));
        targetSelector.addGoal(1,new HurtByTargetGoal(this,Orca.class));
    }
    @Override public BlowGoal blowGoal() {return breath;}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}
    /** Retaliation starts with the attacker and can continue while that target is held.
     *  Mob.getTarget() calls canAttack() to validate a player, so only read the stored
     *  target here. Vanilla still validates the result on the outer call. */
    public boolean provokedBy(LivingEntity who) {
        return who!=null&&(getTargetUnchecked()==who||getLastHurtByMob()==who);
    }

    // ---------------------------------------------------------------- the pod

    /** THE POD, in a stable order. Sorted by entity id so every animal of the pod computes the SAME list and therefore
     *  agrees on whose turn it is -- no leader, no shared object, no message. Refreshed on the shared search clock. */
    @Override public List<Orca> pod(double radius) {
        if(--podSearch<=0||radius!=podRadius||!podStillHere(radius)) {
            podRadius=radius;
            podSearch=MobBehaviour.SEARCH_EVERY;
            cachedPod=level().getEntitiesOfClass(Orca.class,getBoundingBox().inflate(radius),Orca::isAlive).stream()
                    .sorted(Comparator.comparingInt(Orca::getId)).toList();
        }
        return cachedPod;
    }

    // A saved turn cannot be taken by a dead, untracked or departing member. Refresh
    // early only on loss so a replacement already beside us can take its own turn.
    private boolean podStillHere(double radius) {
        var box=getBoundingBox();
        for(int i=0;i<cachedPod.size();i++) {
            var member=cachedPod.get(i);
            if(member==this)continue;
            if(!member.isAlive()||member.level()!=level()||level().getEntity(member.getUUID())!=member
                    ||!member.getBoundingBox().intersects(box.minX-radius,box.minY-radius,box.minZ-radius,
                            box.maxX+radius,box.maxY+radius,box.maxZ+radius))return false;
        }
        return true;
    }

    @Override public void passing(boolean passing) {setWork(passing?Work.PASS:Work.BALL,0);}
    @Override public boolean learner() {return isBaby();}
    @Override public LivingEntity teacher() {
        return isBaby()&&isAlive()&&nearby(mother)&&level().getEntity(mother.getUUID())==mother?mother:null;
    }

    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var calf=GreatWhales.ORCA.create(level,EntitySpawnReason.BREEDING);
        if(calf!=null) calf.motherId=getUUID();
        return calf;
    }

    private boolean nearby(Orca adult) {
        return adult!=null&&adult!=this&&adult.isAlive()&&!adult.isBaby()
                &&adult.level()==level()&&distanceToSqr(adult)<POD*POD;
    }

    private boolean lostMother(Entity adult) {
        if(adult==null) return false;
        var reason=adult.getRemovalReason();
        if(reason!=null) return reason.shouldDestroy();
        return adult.level()==level()&&(!(adult instanceof Orca cow)||cow.isBaby()||!cow.isAlive());
    }

    private void releaseFlank() {
        wake.finish();
        if(flankTarget==null) return;
        // SwimControl keeps a destination until arrival. Do not cancel a newer order to breathe or hunt.
        var move=getMoveControl();
        if(move.hasWanted()&&move.getSpeedModifier()==1.1&&move.getWantedX()==flankTarget.x
                &&move.getWantedY()==flankTarget.y&&move.getWantedZ()==flankTarget.z)
            move.setWantedPosition(getX(),getY(),getZ(),0);
        flankTarget=null;
    }

    private void updateFamily() {
        // Each nearby calf refreshes this independently, including while blowing or teaching.
        if(cow()&&(isBaby()||tickCount>=cowUntil)) entityData.set(COW,false);
        if(!isBaby()||!isAlive()) {
            mother=null;
            motherId=null;
            motherSearch=0;
            return;
        }
        if(motherId!=null) {
            var known=level().getEntity(motherId);
            boolean linked=mother!=null&&motherId.equals(mother.getUUID());
            if(known instanceof Orca adult&&nearby(adult)) {
                mother=adult;
            } else if(motherId.equals(getUUID())||lostMother(known)||known==null&&linked&&lostMother(mother)) {
                motherId=null;
                mother=null;
                motherSearch=0;
            } else if(linked||motherSearch==0) {
                // Let the parent arrive across a chunk boundary or portal before seeking help.
                mother=null;
                motherSearch=tickCount+MobBehaviour.SEARCH_EVERY*3;
            }
        }
        if(teacher()==null) {
            mother=null;
            if(tickCount<motherSearch) return;
            motherSearch=tickCount+MobBehaviour.SEARCH_EVERY*3;
            mother=(Orca)MobBehaviour.nearest(this,POD,e->e instanceof Orca adult&&nearby(adult));
            if(mother==null) return;
            // An orphan adopts. A temporarily separated calf keeps its original family link.
            if(motherId==null) motherId=mother.getUUID();
        }
        mother.cowUntil=mother.tickCount+3;
        if(!mother.cow()) mother.entityData.set(COW,true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.CRUISE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(COW,false);
        data.define(BREATHS,(byte)0);
        data.define(LOOKOUT,(byte)0);
    }
    /** The breath count. It wraps; only its CHANGING means anything. */
    public byte blows() {return entityData.get(BREATHS);}
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return entityData.get(PHASE)/100F;}
    /** Whether this one has a calf on her flank. */
    public boolean cow() {return entityData.get(COW);}
    private void setWork(Work next,float phase) {
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        byte hundredths=(byte)Math.clamp(Math.round(phase*100),0,100);
        if(entityData.get(PHASE)!=hundredths) entityData.set(PHASE,hundredths);
    }

    OrcaSpyhop lookout() {return lookout;}
    void lookoutStart(int tick) {entityData.set(LOOKOUT,(byte)tick);}
    float raised() {
        return working()==Work.BLOW?OrcaSpyhop.lift(Math.round(phase()*UP),entityData.get(LOOKOUT),isBaby()):0;
    }
    public float formation(float partial) {return Mth.lerp(partial,formationO,formation);}
    public float watching(float partial) {return Mth.lerp(partial,watchO,watch);}
    public float familyRoll(float partial) {return Mth.lerp(partial,rollO,roll);}
    public float gravelRub(float partial) {return Mth.lerp(partial,rubO,rub);}
    public float kelpBrush(float partial) {return Mth.lerp(partial,brushO,brush);}
    public float spyhop(float partial) {return Mth.lerp(partial,spyhopO,spyhop);}

    @Override public void onRemoval(RemovalReason reason) {
        releaseFlank();
        family.finish();
        lookout.finish();
        if(breakoff!=null) breakoff.stop();
        super.onRemoval(reason);
    }

    // SwimControl can keep a destination across goals. A calf may replace the ordinary
    // formation order, but never an order to breathe, retaliate or join a hunt.
    private boolean freeSwim() {
        return isAlive()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()
                &&getTarget()==null&&breath!=null&&!breath.canUse()&&breath.breath()==BlowGoal.Breath.DOWN
                &&(floe==null||floe.phase()==WashFloeGoal.Phase.NONE)
                &&(harry==null||harry.quarry()==null)&&(baitball==null||baitball.ball()==null)
                &&(sealChase==null||!sealChase.pursuing());
    }

    private boolean wakeReady() {
        return OrcaWake.available(working(),calm(wake.active()?12F:.9F),family.active(),
                baitball!=null&&baitball.shoal()!=null,breakoff!=null&&breakoff.active());
    }

    private int flankSide() {return (getUUID().getLeastSignificantBits()&1)==0?-1:1;}

    // Claim MOVE before the ordinary pod line and random navigation can
    // replace this order on the next tick. Release it on a blocked approach.
    private final class HoldFlank extends Goal {
        private int retry;
        HoldFlank() {setFlags(EnumSet.of(Flag.MOVE));}

        @Override public boolean canUse() {
            return mother!=null&&tickCount>=retry&&teacher()==mother&&freeSwim();
        }
        @Override public boolean requiresUpdateEveryTick() {return true;}
        @Override public void start() {getNavigation().stop();}
        @Override public void stop() {releaseFlank();}
        @Override public void tick() {
            if(!canUse()) {stop();return;}
            var target=OrcaFamilyRoll.flank(mother.position(),mother.yBodyRot,flankSide());
            boolean open=OrcaFamilyRoll.openFlank(level(),position(),target,getBbWidth(),getBbHeight());
            if(!open||wake.active()) {
                boolean ready=mother.getUUID().equals(motherId)&&wakeReady()&&mother.wakeReady();
                target=wake.step(level(),level().getGameTime(),getId(),mother.wake,ready,flankSide(),
                        OrcaFamilyRoll.Swim.of(mother),OrcaFamilyRoll.Swim.of(Orca.this),target,open);
            }
            if(target==null) {
                retry=tickCount+OrcaFamilyRoll.CHECK;
                stop();
                return;
            }
            flankTarget=target;
            getMoveControl().setWantedPosition(target.x,target.y,target.z,1.1);
        }
    }

    private boolean calm() {return calm(.9F);}

    private boolean calm(float limit) {
        return freeSwim()&&!lookout.active()&&hurtTime==0&&getLastHurtByMob()==null
                &&!horizontalCollision&&!verticalCollision&&isUnderWater()&&getScale()==1
                &&Math.abs(getXRot())<=5&&Math.abs(Mth.wrapDegrees(yBodyRot-yBodyRotO))<=limit
                &&OrcaFamilyRoll.cruising(working(),getAirSupply(),getMaxAirSupply());
    }

    // The lesson is visual only. BaitBallGoal still owns the instructor,
    // credit for a completed pass, the calf's turn and all movement orders.
    private boolean attentive() {
        return isAlive()&&isInWater()&&!isNoAi()&&!isPassenger()&&!isVehicle()
                &&getTarget()==null&&hurtTime==0&&getLastHurtByMob()==null
                &&!horizontalCollision&&!verticalCollision&&breath!=null&&!breath.canUse();
    }

    private float watchPass(Vec3 ball) {
        if(!isBaby()||mother==null||mother.baitball==null||!mother.baitball.passing()
                ||baitball.passing()||!attentive()||!mother.attentive())return 0;
        var shoal=baitball.shoal();
        if(shoal==null||shoal.over()||!OrcaLesson.paired(motherId,mother.getUUID(),
                teacher()==mother,shoal==mother.baitball.shoal(),mother.working()))return 0;
        return OrcaLesson.phase(level(),getEyePosition(),yBodyRot,mother.getEyePosition(),ball,shoal.radius());
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            motion.tick(this);
            spyhopO=spyhop;
            spyhop=Mth.approach(spyhop,raised(),.18F);
            upO=up;dashO=dash;plungeO=plunge;pressO=press;ballO=ball;
            var work=working();
            brushO=brush;
            brush=OrcaKelpBrush.ease(brush,work);
            float p=phase();
            watchO=watch;
            watch=OrcaLesson.ease(watch,work,p,isBaby());
            rollO=roll;
            roll=OrcaFamilyRoll.ease(roll,work,p,isBaby());
            rubO=rub;
            rub=OrcaGravelRub.ease(rub,work,p);
            float rising=work==Work.BLOW?1:work==Work.RISE?.6F:0;
            up+=Math.clamp(rising-up,-.05F,.05F);
            boolean line=work==Work.LINE;
            dash+=Math.clamp((work==Work.PASS||line&&p>.4F&&p<.7F?1:0)-dash,-.05F,.08F);
            plunge+=Math.clamp((line&&p>.7F&&p<.95F?1:0)-plunge,-.04F,.08F);
            press+=Math.clamp((work==Work.HARRY?p:0)-press,-.04F,.06F);
            ball+=Math.clamp((work==Work.BALL||work==Work.PASS?1:0)-ball,-.03F,.05F);
            formationO=formation;
            if(line||formation>0) formation=Swim.lineStroke(motion,getUUID(),level().getGameTime(),formation,line);
            return;
        }
        var previousMother=mother;
        updateFamily();
        lookout.tick();
        if(mother!=previousMother||flankTarget!=null&&!freeSwim()) releaseFlank();
        long now=level().getGameTime();
        if(family.active()&&(!calm()||!family.renew(now,isBaby()))) family.finish();
        if(floe!=null&&floe.phase()!=WashFloeGoal.Phase.NONE) {
            setWork(Work.LINE,switch(floe.phase()) {
                case LINE->.2F;case RUN->.6F;case DIVE->.85F;default->1F;});
            return;
        }
        if(harry!=null&&harry.quarry()!=null) {setWork(Work.HARRY,harry.passing()?1:.3F);return;}
        if(baitball!=null&&baitball.shoal()!=null) {
            if(working()==Work.BALL&&isBaby())setWork(Work.BALL,watchPass(baitball.ball()));
            return;
        }
        // R432. The breath is a sequence and the model is told where in it the animal is (see Whale.aiStep).
        if(breath!=null&&breath.breath()!=BlowGoal.Breath.DOWN) {
            setWork(switch(breath.breath()) {
                case RISING->Work.RISE;case BLOWING->Work.BLOW;default->Work.DIVE;},breath.progress());
            return;
        }
        if(sealChase!=null&&sealChase.pursuing()) {setWork(Work.PASS,0);return;}
        // The ordinary swim rig banks into the turn. Keep the other cruise displays out of it.
        if(breakoff!=null&&breakoff.active()) {setWork(Work.CRUISE,0);return;}
        // A CALF HOLDS ITS MOTHER'S FLANK. This is the formation R333 names, and it is worth being a special case:
        // a calf in the pod's ordinary line would be somewhere behind an aunt, which is not what a player sees.
        if(isBaby()&&family.due(now)) {
            if(mother==null||flankTarget==null||wake.active()) family.finish();
            else {
                boolean linked=mother.getUUID().equals(motherId)&&teacher()==mother;
                family.meet(level(),now,mother.family,flankSide(),linked&&calm()&&mother.calm(),
                        OrcaFamilyRoll.Swim.of(mother),OrcaFamilyRoll.Swim.of(this));
            }
        }
        if(family.active()) {
            setWork(family.work(),family.phase(now));
            return;
        }
        // The existing flank order owns movement throughout a gravel rub.
        var work=fronds.tick(this);
        if(work==Work.CRUISE&&gravel.due(tickCount)) {
            float progress=gravel.step(level(),tickCount,working(),readyToRub(),isBaby(),
                    position(),yBodyRot,getDeltaMovement());
            if(progress>=0) {setWork(Work.GRAVEL_RUB,progress);return;}
        }
        setWork(work,(float)Math.min(1,getDeltaMovement().length()*4));
    }

    private boolean readyToRub() {
        if(!freeSwim()||lookout.active()||family.active()||hurtTime>0||getLastHurtByMob()!=null
                ||horizontalCollision||verticalCollision||!isUnderWater()||getScale()!=1
                ||getAirSupply()<getMaxAirSupply()||Math.abs(getXRot())>5
                ||Math.abs(Mth.wrapDegrees(yBodyRot-yBodyRotO))>1.2F)return false;
        if(!isBaby())return !cow();
        return !wake.active()&&mother!=null&&flankTarget!=null&&teacher()==mother&&mother.getUUID().equals(motherId)
                &&mother.working()==Work.CRUISE&&mother.calm()
                &&OrcaGravelRub.beside(position(),mother.position(),mother.yBodyRot,yBodyRot,flankSide());
    }

    /** The blow. Smaller and lower than a great whale's, and the pod does it together, which is the thing R333 asks a
     *  player to be able to see from a distance. Counted here and drawn by the client ({@code OrcaThrows}, R378): a
     *  server-sent particle reaches only players within thirty-two blocks, which is not a distance. */
    private void spout() {
        if(!(level() instanceof ServerLevel)) return;
        entityData.set(BREATHS,(byte)(entityData.get(BREATHS)+1));
    }

    // ---------------------------------------------------------------- spawning and dying

    /** R202, R333. Cold and polar seas, open and deep enough to work ({@link MobSpawns#inOrcaWater}). */
    public static boolean checkSpawnRules(EntityType<Orca> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.inOrcaWater(level,pos);
    }
    /** R349. SWIMMING AS A SWIMMER. {@code LivingEntity}'s own water travel gives any mob a fixed two hundredths of a
     *  block a tick of push, whatever its speed -- the pace of a zombie wading -- so an orca crossed the sea at two
     *  blocks a second whatever its attributes said. This is the dolphin's travel: the push is the speed the move control
     *  asked for ({@link org.realisticworldgen.fabric.mob.SwimControl}), the water takes a tenth of it back each tick,
     *  and nothing sinks it, because it is not a fish. */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        moveRelative(getSpeed(),input);
        // Tread water together while looking up. Keep the breath goal's entire vertical correction.
        float brake=lookout.brake();
        if(brake>0) setDeltaMovement(getDeltaMovement().multiply(1-.38*brake,1,1-.38*brake));
        move(net.minecraft.world.entity.MoverType.SELF,getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(.9));
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    /** A pod is never tidied away -- except one a baitball drew in from over the horizon (R349), once it is not working
     *  a ball any more: it goes back where it came from. */
    @Override public boolean removeWhenFarAway(double distance) {
        return entityTags().contains(Baitballs.DRAWN)&&(baitball==null||baitball.shoal()==null);
    }
    /** The pod's baitball goal, for a report. */
    @Override public BaitBallGoal baitBallGoal() {return baitball;}
    @Override public boolean isPushable() {return true;}
    @Override public boolean canBeLeashed() {return false;}
    /** R333, said twice because it is the clause a player will test. An orca is never hostile to a player who has not
     *  hit one: it has no target goal that can choose a player, and this refuses the last back door -- an orca does not
     *  even swing at a player it happens to bump into. */
    @Override public boolean canAttack(LivingEntity target) {
        if(target instanceof Player&&!provokedBy(target)) return false;
        return super.canAttack(target);
    }
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("orca","call");}
    /** R398. Its own cry: a toothed whale in pain buzzes and screams, which a breath does not. */
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("orca","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("orca","death");}
    @Override protected float getSoundVolume() {return 1.2F;}
    @Override public int getAmbientSoundInterval() {return 180;}
    private static final EntityDimensions CALF=EntityDimensions.scalable(1.1F,.9F).withEyeHeight(.7F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?CALF:super.getDefaultDimensions(pose);
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(isBaby()&&motherId!=null) output.store("Mother",UUIDUtil.CODEC,motherId);
        if(sealChase!=null&&sealChase.satedUntil()>level().getGameTime())
            output.putLong("SealHuntAfter",sealChase.satedUntil());
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        family.finish();
        gravel.reset();
        if(breakoff!=null) breakoff.stop();
        releaseFlank();
        motherId=isBaby()?input.read("Mother",UUIDUtil.CODEC).orElse(null):null;
        mother=null;
        motherSearch=0;
        cowUntil=0;
        entityData.set(COW,false);
        if(sealChase!=null) sealChase.restore(input.getLongOr("SealHuntAfter",0));
        mind().load(input);
    }
}
