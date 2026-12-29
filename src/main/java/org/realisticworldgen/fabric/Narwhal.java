package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.fauna.RareCoat;
import org.realisticworldgen.fabric.mob.BreathingHoleGoal;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;

/** R364. The narwhal of the water under the arctic ice.
 *
 *  THE HOLE IS THE ANIMAL, and that is not a figure of speech -- it is the design. R364: "A pod keeps its breathing
 *  holes open in the ice and returns to them, SO A HOLE IN AN ICE SHEET MEANS NARWHALS ARE WORKING BENEATH IT and a
 *  player standing on the ice will see them come up." Every one of those clauses is about what a player finds on TOP
 *  of the ice, where the animal is not. So the artefact comes first and the whale second: {@link BreathingHoleGoal}
 *  cuts a one-block hole in the sheet, the pod goes back to it rather than cutting fresh ones, and vanilla's own
 *  freezing keeps trying to close it -- which is what turns "returns to them" from a mood into maintenance. A player
 *  walking a frozen sea who comes on an open hole has found a pod, and standing at it is how they see one.
 *
 *  THE POD IS A LINE AND NOT A CLOUD. R364 asks for "tight pods", and the shared {@link FollowLeaderGoal} is already
 *  exactly that -- each animal behind the one in front at a set distance -- so a pod strings out under the ice
 *  instead of milling, which is also what makes a pod legible from above through a hole.
 *
 *  THE TUSK IS NOT A DROP, in as many words: "the tusk is not a drop worth hunting one for." So it is not a drop at
 *  all. What it IS is a tool the animal uses in front of a player -- it stuns fish, and two bulls cross them -- and
 *  what a player gets from a narwhal (R302) is the hole, which is a place in the world that tells them something:
 *  under it is deep open water in a frozen sea, which is exactly the water the pod chose.
 *
 *  <h2>Cheap</h2>
 *  Nothing here searches the world on a tick. Breathing is a counter; the hole is remembered; the fish-stunning is a
 *  small box query on the shared search clock and only while the animal is actually hungry. */
public final class Narwhal extends WaterAnimal implements Mind.Holder,MobBehaviour.Keeps,FollowLeaderGoal.Follower,org.realisticworldgen.fabric.fauna.ShinyCharm.FreshFieldHost {
    private boolean freshCoat=true;

    @Override public boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    /** The whole of the animal: cruising with the pod, going up to the hole, breathing in it, and the tusk -- swept
     *  across a shoal to stun it, or crossed with another bull's. */
    public enum Work {CRUISE,RISE,BREATHE,STUN,SPAR,ANSWER_LEFT,ANSWER_RIGHT}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Narwhal.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Narwhal.class,EntityDataSerializers.BYTE);
    /** Ordinary zero-or-one tusk draw. The separate, synced rare decision can add a pair at first admission. */
    private static final EntityDataAccessor<Boolean> TUSKED=SynchedEntityData.defineId(Narwhal.class,EntityDataSerializers.BOOLEAN);

    /** What one has, and how fast it gets about. A narwhal is not fast; it is long. */
    public static final double STAND=24,SWIM_SPEED=1.15;
    /** R349. Its top speed in open water, blocks a tick at a goal's speed of one: a narwhal cruises at a few metres a
     *  second, a little under an orca's. */
    public static final double SWIM_TOP=.26;
    /** Ticks between one breath and the next, how long it stays up in the hole, and how far it will go for one. A
     *  whale's own clock -- vanilla's air supply is for something that drowns, and this does not. */
    public static final int BREATH_EVERY=900,BREATH_STAY=60,HOLE_LOOK=40;
    /** How far the tusk sweeps and how long a sweep lasts. */
    public static final double TUSK_REACH=3.4;
    public static final int STUN_TICKS=22,STUN_EVERY=340;
    /** How long a stunned fish drifts. The tusk does not kill: it stuns, which is what a narwhal's does and is also
     *  the version a player can watch happen and then watch end. */
    public static final int STUNNED_FOR=90;
    /** How close the pod keeps and how long an animal keeps its leader: a tight pod, held. */
    public static final double POD=16,BEHIND=2.4;
    public static final int LOYALTY=400;
    /** Ticks a full belly lasts. */
    public static final int FED=1600,FED_SPREAD=700;
    /** How often two tusked bulls cross tusks, and for how long. It is a greeting rather than a fight: nothing is
     *  hurt and R364 asks only that they "use the tusk against each other". */
    public static final int SPAR_EVERY=700,SPAR_TICKS=70;
    /** R364, R398. How seldom one animal whistles for the pod, and how many of them have to be within {@link #POD}
     *  before it is a pod at all. A narwhal on its own clicks; a pod TALKS, and the difference is the point. */
    public static final int POD_EVERY=520,POD_LEAST=2;

    private BreathingHoleGoal breathing;
    private FollowLeaderGoal follow;
    private int fed,stunIn,stunFor,sparIn,sparFor,search;
    /** Ticks until this one next considers whistling to the pod round it. */
    private int podIn;
    private NarwhalReply reply;
    public float answer,answerO;
    private BlockPos hole;
    /** Client only, eased: how far it is up in the hole, and how far through a sweep of the tusk. */
    public float up,upO,sweep,sweepO;
    /** Client only. Keep the striking part of the sweep through its recovery. */
    public float stunSweep,stunSweepO;

    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.NARWHAL,random);return mind;}
    public Narwhal(EntityType<? extends Narwhal> type,Level level) {
        super(type,level);
        // R349: a swim that goes where it is sent, path or no path, at a narwhal's pace (SwimControl).
        moveControl=new org.realisticworldgen.fabric.mob.SwimControl<>(this,70,10,
                org.realisticworldgen.fabric.mob.SwimControl.factor(SWIM_TOP,SWIM_SPEED),.1F);
        // R432: vanilla's swimming look control levels the pitch this control sets (see SwimControl.Look).
        lookControl=new org.realisticworldgen.fabric.mob.SwimControl.Look(this,10);
        fed=FED/2+random.nextInt(FED_SPREAD);
        stunIn=random.nextInt(STUN_EVERY);
        sparIn=random.nextInt(SPAR_EVERY);
        podIn=random.nextInt(POD_EVERY);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SWIM_SPEED)
                .add(Attributes.FOLLOW_RANGE,24);
    }
    @Override protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this,level);
    }
    @Override protected void registerGoals() {
        // THE HOLE FIRST, above everything: an animal that has to breathe and is under a sheet of ice has exactly
        // one priority, and a goal below the wandering would lose the argument at the worst possible moment.
        breathing=new BreathingHoleGoal(this,1.0,HOLE_LOOK,BREATH_EVERY,BREATH_STAY,
                surfacing->setWork(surfacing?Work.BREATHE:Work.CRUISE,1),
                AtmosphereContent.voice("narwhal","blow"));
        goalSelector.addGoal(0,breathing);
        // The pod, as a LINE. R364's "tight pods" is the shared goal at a short following distance and a long
        // loyalty, which is what keeps a pod from dissolving every time two of them cross.
        // R433: a mind; the pod closes up at what it hears and goes, together, away through the water.
        Minds.wire(this,mind(),goalSelector).wary(2,1.3,Minds.AWAY_IN_WATER);
        follow=new FollowLeaderGoal(this,1.0,POD,BEHIND,LOYALTY).steady();
        goalSelector.addGoal(3,follow);
        goalSelector.addGoal(6,new RandomSwimmingGoal(this,1.0,24));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.CRUISE.ordinal());
        data.define(PHASE,(byte)0);
        data.define(TUSKED,false);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return entityData.get(PHASE)/100F;}
    /** The model and the journal share one saved result. Two tusks still give a single sweep. */
    public boolean twinTusked() {return RareCoat.present(this);}
    public boolean tusked() {return !isBaby()&&(entityData.get(TUSKED)||twinTusked());}
    private void setWork(Work next,float phase) {
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        byte hundredths=(byte)Math.clamp(Math.round(phase*100),0,100);
        if(entityData.get(PHASE)!=hundredths) entityData.set(PHASE,hundredths);
    }
    @Override public BlockPos kept() {return hole;}
    @Override public void keep(BlockPos pos) {hole=pos;}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}

    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(
            net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,
            net.minecraft.world.entity.SpawnGroupData data) {
        entityData.set(TUSKED,random.nextInt(10)<5);
        return super.finalizeSpawn(level,difficulty,reason,data);
    }

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(fed>0) fed--;
        if(breathing!=null&&breathing.surfacing()) {reply=null;return;}
        if(stunFor>0||sparFor>0) reply=null;
        // THE TUSK AGAINST A SHOAL. R364: "use the tusk ... to stun fish." A sweep, not a stab: everything small in
        // front of the animal is knocked sideways and left drifting, and the narwhal takes one. The search runs on
        // the shared clock and only when the counter says it is time, so a cruising pod costs nothing.
        if(stunFor>0) {
            setWork(Work.STUN,1-stunFor/(float)STUN_TICKS);
            if(--stunFor==0) setWork(Work.CRUISE,0);
            return;
        }
        if(sparFor>0) {
            setWork(Work.SPAR,1-sparFor/(float)SPAR_TICKS);
            if(--sparFor==0) setWork(Work.CRUISE,0);
            return;
        }
        if(--stunIn<=0&&tusked()&&fed<=0) {
            stunIn=STUN_EVERY+random.nextInt(STUN_EVERY);
            if(--search<=0) {search=MobBehaviour.SEARCH_EVERY;sweepTusk();}
        }
        // TWO BULLS CROSSING TUSKS. Not a fight and not a contest over anything: R364 asks only that they use the
        // tusk against each other, and what that actually is in the animal is a slow crossed hold, like two people
        // shaking hands. Nothing is hurt and nothing is won.
        if(--sparIn<=0&&tusked()) {
            sparIn=SPAR_EVERY+random.nextInt(SPAR_EVERY);
            var near=MobBehaviour.nearest(this,5,e->e instanceof Narwhal other&&other.tusked()&&!other.isBaby());
            if(near!=null) {
                sparFor=SPAR_TICKS;
                MobBehaviour.face(this,near);
                playSound(AtmosphereContent.voice("narwhal","click"),.8F,1.1F);
            }
        }
        // R364, R398. THE POD'S CALLS. A click is echolocation and is made in the nose; a whistle is how they talk to
        // each other, and there is nobody to talk to unless the pod is actually here -- so it is counted and not
        // assumed, and a lone narwhal crossing open water says nothing at all.
        if(--podIn<=0) {
            podIn=POD_EVERY+random.nextInt(POD_EVERY/2);
            callPod();
        }
        if(reply!=null&&answerPod()) return;
        if(working()!=Work.BREATHE) setWork(Work.CRUISE,(float)Math.min(1,getDeltaMovement().length()*4));
    }

    private boolean calm() {
        return isAlive()&&!isBaby()&&!isSilent()&&!isNoAi()&&!isPassenger()&&!isVehicle()
                &&isInWater()&&isUnderWater()&&getScale()==1&&!horizontalCollision&&!verticalCollision
                &&breathing!=null&&breathing.hole()==null&&working()!=Work.BREATHE&&working()!=Work.RISE
                &&stunFor==0&&sparFor==0&&hurtTime==0&&getLastHurtByMob()==null&&getTarget()==null
                &&!mind().wants(Mind.Need.SAFETY)&&mind().fear()<.3F&&mind().threat()==null;
    }
    private int toward(Narwhal caller) {
        var forward=Vec3.directionFromRotation(0,yBodyRot);
        int side=NarwhalReply.side(forward,caller.position().subtract(position()));
        if(side==0||!NarwhalReply.clear(level(),NarwhalReply.sweep(position(),forward,tusked()),caller.position())
                ||!hasLineOfSight(caller)) return 0;
        return side;
    }
    // Use the original pod census. The reply spends a neighbour's next whistle, never starts a second census.
    private void callPod() {
        var pod=level().getEntitiesOfClass(Narwhal.class,getBoundingBox().inflate(POD),n->n!=this&&n.isAlive());
        if(pod.size()<POD_LEAST) return;
        playSound(AtmosphereContent.voice("narwhal","pod"),1F,.94F+random.nextFloat()*.14F);
        if(!calm()||reply!=null) return;
        Narwhal best=null;
        int side=0;
        double nearest=Double.POSITIVE_INFINITY;
        for(var other:pod) {
            double d=distanceToSqr(other);
            if(d>=nearest||other.reply!=null||!NarwhalReply.dueSoon(other.podIn)||!other.calm()) continue;
            int sign=other.toward(this);
            if(sign!=0) {best=other;nearest=d;side=sign;}
        }
        if(best!=null) best.reply=new NarwhalReply(getId(),best.tickCount,tickCount,side);
    }
    private boolean answerPod() {
        if(!(level().getEntity(reply.caller()) instanceof Narwhal caller)) {reply=null;return false;}
        var cue=reply.cue(tickCount,caller.tickCount);
        if(cue==NarwhalReply.Cue.STOP||!calm()||!caller.calm()
                ||toward(caller)!=reply.side()) {
            reply=null;
            return false;
        }
        int age=tickCount-reply.heardAt();
        setWork(reply.side()>0?Work.ANSWER_LEFT:Work.ANSWER_RIGHT,age/(float)NarwhalReply.END);
        if(cue==NarwhalReply.Cue.WHISTLE) {
            // Bring one call forward without shortening the interval to the following call.
            podIn+=POD_EVERY+random.nextInt(POD_EVERY/2);
            playSound(AtmosphereContent.voice("narwhal","pod"),.72F,1.12F);
        }
        return true;
    }
    /** One sweep of the tusk. Everything small in front is thrown aside and slowed, which is what stunning looks
     *  like from a player's side of the water, and one of them is the meal. */
    private void sweepTusk() {
        var ahead=position().add(getLookAngle().scale(TUSK_REACH*.5));
        var box=getBoundingBox().move(getLookAngle().scale(TUSK_REACH*.5)).inflate(TUSK_REACH*.5);
        boolean any=false;
        for(var entity:level().getEntities(this,box,e->e instanceof LivingEntity living&&living.isInWater()
                &&!(e instanceof Narwhal)&&e.getBbWidth()<1)) {
            any=true;
            var push=entity.position().subtract(ahead).normalize().scale(.34);
            entity.setDeltaMovement(push.x,.05,push.z);
            if(entity instanceof LivingEntity living)
                living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.SLOWNESS,STUNNED_FOR,3,false,false));
        }
        if(!any) return;
        stunFor=STUN_TICKS;
        fed=FED+random.nextInt(FED_SPREAD);
        mind().ate(blockPosition(),.5F);
        playSound(AtmosphereContent.voice("narwhal","click"),1F,.9F+random.nextFloat()*.2F);
    }
    private void ease() {
        upO=up;sweepO=sweep;stunSweepO=stunSweep;
        answerO=answer;
        var work=working();
        answer=NarwhalReply.turn(answer,work);
        float breathing=work==Work.BREATHE?1:work==Work.RISE?.5F:0;
        up=Math.clamp(up+Math.clamp(breathing-up,-.06F,.06F),0,1);
        float tusking=work==Work.STUN||work==Work.SPAR?1:0;
        float step=.16F;
        sweep=Math.clamp(sweep+Math.clamp(tusking-sweep,-step,step),0,1);
        stunSweep=Math.clamp(stunSweep+(work==Work.STUN?step:-step),0,sweep);
    }

    // ---------------------------------------------------------------- spawning and dying

    /** R202, R364. Deep, frozen-over, open water ({@link MobSpawns#inNarwhalWater}). The depth clause is the one
     *  that separates this animal from the walrus in the same sea, and it is the honest separator: a bottom feeder
     *  needs the bottom and a deep-water whale does not go near it. */
    public static boolean checkSpawnRules(EntityType<Narwhal> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.inNarwhalWater(level,pos);
    }
    /** R349's swim for a narwhal: the dolphin's travel, the push its control asks for. See {@link org.realisticworldgen.fabric.mob.SwimControl} for the crawl this
     *  replaces -- vanilla's water travel gave every mob the same two hundredths of push, less for a slow one. */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        org.realisticworldgen.fabric.mob.SwimControl.swimUnderRoof(this,input,0);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean isPushable() {return true;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected SoundEvent getAmbientSound() {return AtmosphereContent.voice("narwhal","click");}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("narwhal","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("narwhal","death");}
    @Override protected float getSoundVolume() {return .7F;}
    @Override public int getAmbientSoundInterval() {return 200;}
    /** A calf is two thirds of the animal and carries no tusk at all, which is the one thing a player can tell from
     *  the ice without counting anything. */
    private static final EntityDimensions CALF=EntityDimensions.scalable(.6F,.6F).withEyeHeight(.4F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?CALF:super.getDefaultDimensions(pose);
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        output.putBoolean("Tusked",tusked());
        mind().save(output);
        if(hole!=null) {
            output.putInt("HoleX",hole.getX());output.putInt("HoleY",hole.getY());output.putInt("HoleZ",hole.getZ());
        }
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",FED);
        entityData.set(TUSKED,input.getBooleanOr("Tusked",false));
        mind().load(input);
        int x=input.getIntOr("HoleX",Integer.MIN_VALUE);
        hole=x==Integer.MIN_VALUE?null:new BlockPos(x,input.getIntOr("HoleY",0),input.getIntOr("HoleZ",0));
        stunFor=0;sparFor=0;reply=null;
    }
    /** The hole this one is working, for the census and for anything that wants to draw it. */
    public BlockPos hole() {return hole;}
    /** Whether it is up in the hole with its head out, which is the moment R364 promises a player on the ice. */
    public boolean breathingNow() {return breathing!=null&&breathing.surfacing();}
}
