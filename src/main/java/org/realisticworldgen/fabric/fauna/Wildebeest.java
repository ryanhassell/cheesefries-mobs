package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.FollowLeaderGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MigrateRouteGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.NeedGoals;
import org.realisticworldgen.fabric.mob.ScatterGoal;
import org.realisticworldgen.fabric.season.Seasons;


/** LARGE FAUNA 2, LF2-B3 (design/large-fauna-2/wildebeest.md). THE WILDEBEEST: the biggest herd the mod has, fourteen high-shouldered grey
 *  antelope that walk the same route through the hot savanna and bolt as one. It never attacks.
 *
 *  <ul>
 *  <li><b>The route.</b> {@link MigrateRouteGoal} on {@link MigrateRouteGoal.Route#SAVANNA}: the same route on every visit, computed from the seed and
 *  the ground, no calendar. Each hop ends on a claimed cell ({@link #HOP_CLAIM}) that takes ONE animal ({@link #HOP_CAPACITY}), so a herd of
 *  fourteen lands on fourteen cells, never one. The herd strings out behind its leader ({@link FollowLeaderGoal}).</li>
 *  <li><b>Calving.</b> Calves join a group only in a fixed window of local months ({@link #calving}: January to March of the animal's own
 *  hemisphere, {@code Seasons.localPhase}); a natural spawn out of the window is never a calf. The stock row places young through the species' own
 *  NATURAL {@code finalizeSpawn} ({@link #calfAge}); a calf follows its mother ({@link FollowMotherGoal}) and runs on its own legs within minutes.</li>
 *  <li><b>The bolt.</b> {@code Mind.Style.BUNCH} ({@link Minds#WILDEBEEST}): a person who comes close finds the herd closed up, then gone as one.
 *  A wolf or a lion meets {@link Herd.Answer#SCATTER} ({@link ScatterGoal}): the herd comes apart as it runs. Hurt, an animal bolts.</li>
 *  <li><b>The crossing.</b> A migration hop meeting a river gathers the herd on separate bank cells, then the
 *  animals plunge together, swim for the far shore and bolt clear.</li>
 * </ul>
 *  Ten goals at most (counted in {@code WildebeestBehaviourTests}); the wildebeest changes no block and attacks nothing (no ATTACK_DAMAGE).
 *
 *  THE RENDER CONTRACT: {@link Work}, {@link #individual()}, {@link #plungeTicks()}; the client half is {@code WildebeestRenderState}. */
public final class Wildebeest extends Animal implements Herd,Mind.Holder,MobBehaviour.Alarmable,MobBehaviour.Busy,FollowLeaderGoal.Follower {
    /** Synced as an ordinal. New values go on the end. */
    public enum Work {IDLE,WALK,CANTER,GALLOP,GRAZE,MILL,PLUNGE,SWIM,BOLT,SLEEP,DRINK}
    public enum Voice {GNU,SNORT,CALF_BLEAT,SPLASH_RUSH}

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Wildebeest.class,EntityDataSerializers.BYTE);

    // ---------------------------------------------------------------- the numbers
    /** A calf is this fraction of the animal (hitbox .45 x .63), the look's .45. */
    public static final float CALF_SCALE=.45F;
    public static final float WIDE=1.0F,TALL=1.4F;
    public static final double STAND=20,SPEED=.30,FOLLOW=28;
    /** {@link Herd#stand} grown and as a calf; {@link Herd#gallop} grown and as a calf, in a pack's units (a grown wildebeest outruns a pack, a calf does not). */
    public static final double GROWN_STAND=1.0,CALF_STAND=.4,GROWN_GALLOP=.55,CALF_GALLOP=.36;
    /** How far it is frightened by a wolf or a lion, and how long it runs on after losing sight of one. */
    public static final double FRIGHTENED=22;
    public static final int RUNS_ON=170;
    /** The speed factors the goals use: the walk to a patch, the run from a person, and how far the herd keeps behind its leader. */
    public static final double WALK=.9,RUN=1.6,KEEP_BEHIND=2.6;
    /** The claim kind a hop's end cell is held under (BF kinds start at 64; 112 is LF2-B3's since the merge into lf2/main: the card took 110, which the giraffe's BrowseHighGoal.WATCH also took, and 111 is its LEAF), and how
     *  many wildebeest one cell takes: ONE, so fourteen animals land on fourteen cells. */
    public static final byte HOP_CLAIM=112;
    public static final int HOP_CAPACITY=1;
    /** The calving window in calendar months of the animal's own hemisphere (0 = January): January, February and March. */
    public static final int CALVING_FROM=0,CALVING_TO=2;
    /** In the window, the chance (percent) that a natural spawn joining a group is a calf. */
    public static final int CALF_PERCENT=30;
    /** The age a calf is spawned at: vanilla's baby age. */
    public static final int CALF_AGE=-24000;
    /** The live leap and water entry span just over a second. */
    public static final int PLUNGE_TICKS=24;

    private Mind mind;
    private ScatterGoal scatter;
    private FollowLeaderGoal follow;
    private MigrateRouteGoal route;
    WildebeestCrossingGoal crossing;
    private int alarm,plungeTicks,quietTicks;
    private static final byte BANK_GRUNT=102;
    private int gruntAt=-1;
    private final SavannaCalls.Reply reply=new SavannaCalls.Reply();
    private boolean milling,plunging;
    private final MotherLink<Wildebeest> family=new MotherLink<>(Wildebeest.class);
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private float doingPhase;
    private WrappedGoal drinkGoal,forageGoal;
    private int arrived=-1;
    private Work lastDip=Work.IDLE;
    private float dip,dipO;

    // Moving with the herd never changes the beard. Old UUID-only saves also close this gate.
    private boolean freshCoat=true;
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    public Wildebeest(EntityType<? extends Wildebeest> type,Level level) {
        super(type,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,STAND)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.FOLLOW_RANGE,FOLLOW);
    }
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.WILDEBEEST,random);return mind;}

    /** The goal count the test pins (at most ten). */
    public static final int GOALS=10;
    /** Ten goals: float, the scatter (a wolf or a lion), the mind's wary (a person: the bunch, then the bolt), a calf's mother, drink, graze, rest, the
     *  string behind a leader, the route, the river crossing. */
    @Override protected void registerGoals() {
        scatter=new ScatterGoal(this,1.75,FRIGHTENED,RUNS_ON,Wildebeest::predatorAfraid);
        follow=new FollowLeaderGoal(this,1.05,FOLLOW,KEEP_BEHIND,220).steady();
        crossing=new WildebeestCrossingGoal(this);
        route=new MigrateRouteGoal(this,.95,MigrateRouteGoal.Route.SAVANNA) {
            @Override protected boolean interceptHop(ServerLevel level,int x,int z) {return crossing.intercept(level,x,z);}
        }.spreading(HOP_CLAIM,HOP_CAPACITY);
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector).wary(2,RUN,null);
        goalSelector.addGoal(1,scatter);
        goalSelector.addGoal(3,crossing);
        goalSelector.addGoal(4,new FollowMotherGoal(this,this::motherOf,7,3.5,1.0,1.4));
        wiring.drink(5,WALK).forage(6,WALK,Minds.GRAZE).rest(7);
        for(var entry:goalSelector.getAvailableGoals()) {
            if(entry.getGoal() instanceof NeedGoals.Drink)drinkGoal=entry;
            if(entry.getGoal() instanceof NeedGoals.Forage)forageGoal=entry;
        }
        goalSelector.addGoal(8,follow);
        goalSelector.addGoal(9,route);
    }
    /** What starts the scatter: a wolf that is not somebody's, or a lion (by its registry id: the lion's own class is another card's). */
    public static boolean predatorAfraid(Entity entity) {
        if(entity instanceof Wolf wolf) return !wolf.isTame();
        return feared(FoodWeb.id(entity));
    }
    /** Pure: the registry ids that start the scatter besides a wild wolf: the lion. (The crocodile is not one: the herd meets it at the water and the crossing is B3b's.) */
    public static boolean feared(String typeId) {return FoodWeb.LION.equals(typeId);}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.IDLE.ordinal());
    }

    // ---------------------------------------------------------------- what the client reads (the render contract)

    public Work work() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    /** 0 to 1 from the UUID: puts the breath, the ear flick and the stride out of step with the next wildebeest. */
    public float individual() {return (getUUID().getLeastSignificantBits()&0xFFFF)/65535F;}
    /** Ticks into the plunge (0 when it is not plunging), counted on both sides from the synced state. */
    public int plungeTicks() {return plungeTicks;}
    private void setWork(Work next) {if(work()!=next) entityData.set(WORK,(byte)next.ordinal());}

    /** The crossing's hooks (LF2-B3b): the herd is milling on a bank, or plunging into the river. */
    public void setMilling(boolean milling) {this.milling=milling;}
    public void setPlunging(boolean plunging) {this.plunging=plunging;}
    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case GNU -> BigFaunaCall.WILDEBEEST_GNU;
            case SNORT -> BigFaunaCall.WILDEBEEST_SNORT;
            case CALF_BLEAT -> BigFaunaCall.WILDEBEEST_CALF_BLEAT;
            case SPLASH_RUSH -> BigFaunaCall.WILDEBEEST_SPLASH_RUSH;
        };
        SavannaCalls.play(this,call,voice==Voice.SPLASH_RUSH?.74F:.5F);
    }

    /** A short exchange on the bank, separate from the roaming herd's invitation. */
    boolean readyToGrunt() {return quietTicks==0&&!reply.pending()&&calmAtBank();}
    boolean calmAtBank() {
        return work()==Work.MILL&&milling&&!plunging&&!isBaby()&&!alarmed()&&hurtTime==0
                &&!isNoAi()&&!isPassenger()&&!isVehicle()&&!isOnFire()
                &&onGround()&&!isInWater()&&!isInLava()&&getNavigation().isDone()
                &&getDeltaMovement().horizontalDistanceSqr()<.04*.04&&SavannaCalls.canCall(this);
    }

    void gruntAtBank() {
        voice(Voice.GNU);
        level().broadcastEntityEvent(this,BANK_GRUNT);
        quietTicks=10; // eight ticks of audio, clear before the plunge and bolt
    }

    @Override public void handleEntityEvent(byte event) {
        if(event==BANK_GRUNT)gruntAt=tickCount;
        else super.handleEntityEvent(event);
    }

    public float bankGrunt(float partial) {
        return gruntAt<0?0:gruntLift(tickCount-gruntAt+partial);
    }
    static float gruntLift(float age) {
        if(age<=0||age>=10)return 0;
        float t=age<4?age/4:(10-age)/6;
        return t*t*(3-2*t);
    }

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return isBaby()?CALF_STAND:GROWN_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?CALF_GALLOP:GROWN_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    /** A wildebeest never holds anything. */
    @Override public boolean holding() {return false;}
    @Override public void tested(Entity by) {setAlarm(true);alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,60);}
    @Override public boolean alarmed() {return alarm>0;}
    @Override public LivingEntity leader() {return follow==null?null:follow.leader();}

    @Override public void setDoing(MobBehaviour.Doing doing) {
        this.doing=doing;
        if(doing==MobBehaviour.Doing.BROWSE)arrived=tickCount;
    }
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {doingPhase=phase;}
    /** Where this animal's route runs, for a command, a test or a report that wants to draw one. */
    public BlockPos ground(boolean second) {return route==null?blockPosition():route.ground(second);}

    // ---------------------------------------------------------------- the calendar and the tick

    /** Whether a calendar month (0 = January) is in the calving window. */
    public static boolean calvingMonth(int month) {return month>=CALVING_FROM&&month<=CALVING_TO;}
    /** Whether the local year phase is in the calving window: pure over the year phase (the animal's own hemisphere: {@code Seasons.localPhase}). */
    public static boolean calving(float localPhase) {return calvingMonth(MooseRack.month(localPhase));}
    /** Pure: the age a natural spawn gets. Out of the window it is grown whatever vanilla rolled; in the window a member that JOINS a group is a calf when
     *  vanilla rolled one or {@code roll} (0 to 99) is under {@link #CALF_PERCENT}; the first of a group is never a calf. */
    public static int calfAge(boolean inWindow,boolean joinsGroup,boolean vanillaRolledBaby,int roll) {
        if(!inWindow||!joinsGroup) return 0;
        return vanillaRolledBaby||roll<CALF_PERCENT?CALF_AGE:0;
    }
    /** Pure: the state to show, in the order of what beats what. {@code speed} is blocks per tick on the ground. */
    public static Work workFor(boolean plunging,boolean swimming,boolean milling,boolean bolting,MobBehaviour.Doing doing,double speed) {
        if(plunging) return Work.PLUNGE;
        if(swimming) return Work.SWIM;
        if(milling) return Work.MILL;
        if(bolting&&speed>.02) return Work.BOLT;
        if(speed>.15) return Work.GALLOP;
        if(speed>.085) return Work.CANTER;
        if(speed>.02) return Work.WALK;
        if(doing==MobBehaviour.Doing.SLEEP) return Work.SLEEP;
        if(doing==MobBehaviour.Doing.GRAZE) return Work.GRAZE;
        return Work.IDLE;
    }

    static Work atTarget(boolean drink,boolean forage,BlockState target) {
        if(drink)return target.is(Blocks.WATER)?Work.DRINK:Work.IDLE;
        return forage&&Minds.GRAZE.test(target)?Work.GRAZE:Work.IDLE;
    }

    /** Drink and Forage both report BROWSE at arrival. Use that tick's actual look point.
     * Being near water, walking to it or having just been pushed away isn't enough. */
    Work bankWork(Work base) {
        if(base!=Work.IDLE||doing!=MobBehaviour.Doing.BROWSE||arrived!=tickCount||alarmed()||hurtTime>0
                ||!onGround()||isInWater()||isInLava()||isOnFire()||isPassenger()||isVehicle()
                ||!navigation.isDone()||!getLookControl().isLookingAtTarget())return base;
        var aim=getLookControl().getWantedPosition();
        var pos=BlockPos.containing(aim);
        if(!level().isLoaded(pos))return base;
        var action=atTarget(drinkGoal!=null&&drinkGoal.isRunning(),forageGoal!=null&&forageGoal.isRunning(),
                level().getBlockState(pos));
        if(action==Work.IDLE)return base;
        var above=pos.above();
        if(!level().getBlockState(above).getCollisionShape(level(),above).isEmpty()
                ||!level().getFluidState(above).isEmpty())return base;
        var offset=aim.subtract(position());
        if(offset.y< -1.05||offset.y>.6||offset.horizontalDistanceSqr()>2.7*2.7)return base;
        for(var p:BlockPos.betweenClosed(blockPosition(),new BlockPos(pos.getX(),getBlockY(),pos.getZ()))) {
            if(!level().isLoaded(p)||!level().getBlockState(p).getCollisionShape(level(),p).isEmpty())return base;
        }
        if(offset.horizontalDistanceSqr()>.04) {
            float target=(float)(Mth.atan2(-offset.x,offset.z)*Mth.RAD_TO_DEG);
            float turn=Mth.approachDegrees(getYRot(),target,10);
            setYRot(turn);
            setYBodyRot(turn);
            if(Math.abs(Mth.wrapDegrees(target-turn))>12)return base;
        }
        return action;
    }
    public float dip(float partial) {return Mth.lerp(partial,dipO,dip);}
    public Work lastDip() {return lastDip;}
    void tickDip(Work pose) {
        boolean down=pose==Work.DRINK||pose==Work.GRAZE;
        if(down)lastDip=pose;
        dipO=dip;
        if(down||pose==Work.IDLE)dip=Mth.approach(dip,down?1:0,down?.07F:.1F);
        else dip=dipO=0;
    }

    @Override public void aiStep() {
        super.aiStep();
        // the plunge's own clock runs on both sides from the synced state, so the client's model reads the same phase
        plungeTicks=work()==Work.PLUNGE?Math.min(PLUNGE_TICKS-1,plungeTicks+1):0;
        if(level().isClientSide()) {
            var pose=work();
            if(gruntAt>=0&&(pose!=Work.MILL||tickCount-gruntAt>=10))gruntAt=-1;
            tickDip(pose);return;
        }
        if(alarm>0) alarm--;
        double speed=getDeltaMovement().horizontalDistance();
        if(speed>.02&&doing==MobBehaviour.Doing.SLEEP) doing=MobBehaviour.Doing.IDLE;
        boolean bolting=scatter!=null&&scatter.running()||alarm>0&&speed>.1;
        Work previous=work();
        setWork(bankWork(workFor(plunging,(isInWater()||crossing.swimming())&&!plunging,milling,bolting,doing,speed)));
        if(quietTicks>0) quietTicks--;
        if(work()==Work.BOLT&&previous!=Work.BOLT&&quietTicks==0&&!isBaby()) {
            voice(Voice.SNORT);
            quietTicks=60;
        }
        if(reply.pending()) {
            if(reply.tick(canAnswer())) {
                voice(Voice.GNU);
                quietTicks=140;
            }
        } else if(quietTicks==0&&SavannaCalls.due(this,isBaby()?900:1680)&&canAnswer()) {
            if(isBaby()) voice(Voice.CALF_BLEAT);
            else {
                voice(Voice.GNU);
                quietTicks=140;
                for(var neighbor:level().getEntitiesOfClass(Wildebeest.class,getBoundingBox().inflate(12),
                        w->w!=this&&!w.isBaby()&&w.canAnswer()&&!w.reply.pending()&&w.quietTicks==0)) {
                    neighbor.reply.invite(24);
                    break;
                }
            }
        }
    }

    private boolean canAnswer() {
        return !alarmed()&&(work()==Work.GRAZE||work()==Work.IDLE||work()==Work.WALK)&&SavannaCalls.canCall(this);
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** R202. The hot savanna column ({@link WildebeestContent#wildebeestColumn}), asked of the planet model at the column. */
    public static boolean checkSpawnRules(EntityType<Wildebeest> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return WildebeestContent.onSavanna(level,pos);
    }
    @Override public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty,EntitySpawnReason reason,net.minecraft.world.entity.SpawnGroupData data) {
        boolean joins=data!=null;
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        if(reason==EntitySpawnReason.NATURAL||reason==EntitySpawnReason.CHUNK_GENERATION) {
            boolean window=calving(Seasons.localPhase(level.getLevel(),blockPosition()));
            setAge(calfAge(window,joins,isBaby(),random.nextInt(100)));
        }
        return out;
    }
    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.WHEAT);}
    @Override public net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=WildebeestContent.WILDEBEEST.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) child.family.remember(this);
        LandStock.inherit(this,other,child);
        return child;
    }
    Wildebeest motherOf() {return family.resolve(this);}
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if(!isBaby()) family.clear();
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }

    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        family.save(output);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false;
        super.readAdditionalSaveData(input);
        family.load(input);
        mind().load(input);
        alarm=0;milling=false;plunging=false;
    }

    @Override protected float getSoundVolume() {return .6F;}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}

    private static final EntityDimensions CALF=EntityDimensions.scalable(WIDE*CALF_SCALE,TALL*CALF_SCALE).withEyeHeight(TALL*CALF_SCALE*.85F);
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {return isBaby()?CALF:super.getDefaultDimensions(pose);}
}
