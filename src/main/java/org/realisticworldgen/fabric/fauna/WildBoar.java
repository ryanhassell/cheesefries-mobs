package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.DigForageGoal;
import org.realisticworldgen.fabric.mob.FollowMotherGoal;
import org.realisticworldgen.fabric.mob.Herd;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RestGoal;
import org.realisticworldgen.fabric.mob.RoamGoal;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.List;
import java.util.UUID;

/** MORE FAUNA MF-B2 (design/more-fauna/wild_boar.md). THE WILD BOAR: a front-heavy, dark, bristled animal of the broadleaf wood that ROOTS
 *  the forest floor with its snout, leaves a trail of churned earth a player can follow to the sounder, and turns up a truffle under oak and
 *  birch now and then.
 *
 *  <h2>What it does</h2>
 *  <ul>
 *  <li>ROOTS ({@link DigForageGoal}): hungry ({@link Mind#hunger()} over .3, six meals a day), it works four patches in a row near its
 *      last (the trail), each turned to churned earth through {@code NaturalSite} (and a stocked body's through the {@code SiteLedger},
 *      put back after two days). Under an oak, dark oak, birch or pale oak within 5 a dig yields a truffle one time in three, at most one
 *      a boar a day ({@link WildBoarContent#truffleAt}). A roots find over shallow ore can turn up float instead.</li>
 *  <li>THE SOUNDER: wary as one ({@code Mind.Style.BUNCH}), roams about its first sow, the piglets follow their mother.</li>
 *  <li>WOLVES meet it through {@link Herd} (SCATTER): a male is hard to pull down ({@link #MALE_STAND}), a sow less, a piglet barely.</li>
 *  <li>A SOW WITH PIGLETS charges ({@link WildBoarGuardGoal}): a 20-tick tell, one rush, one strike; a male only after he was hurt.</li>
 *  <li>Between meals calm adults work a shoulder against a tree without marking it ({@link WildBoarRubGoal}).</li>
 *  </ul>
 *  The render contract is {@link #work()}, {@link #male()}, {@link #tellSync()} and {@link #individual()}; the client reads them in
 *  {@code WildBoarRenderState}. The sow is the SAME type at {@code Attributes.SCALE} {@link #SOW_SCALE}. */
public final class WildBoar extends Animal implements Mind.Holder,Herd,MobBehaviour.Alarmable,MobBehaviour.Busy,MobBehaviour.Keeps {
    /** Every state the model draws that the server decides (walk, trot and gallop are read from the speed on the client). */
    public enum Work {IDLE,SWIM,ROOT,CHEW,RUB,ALARM,CHARGE,SLEEP}
    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(WildBoar.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MALE=SynchedEntityData.defineId(WildBoar.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> TELL=SynchedEntityData.defineId(WildBoar.class,EntityDataSerializers.INT);

    /** Hitbox (spec 3): .7 wide, .85 tall, eyes at 0.7; the sow is the same type at .88, a piglet at .45. */
    public static final float WIDE=.7F,TALL=.85F,EYES=.7F;
    public static final float SOW_SCALE=.88F,PIGLET_SCALE=.45F;
    /** Health, speed, knockback resistance. */
    public static final double HEALTH=16,SPEED=.26,KNOCKBACK=.2;
    /** {@link Herd#stand} for a male, a sow and a piglet, and the gallop a pack measures (blocks a tick). */
    public static final double MALE_STAND=2.4,SOW_STAND=1.4,PIGLET_STAND=.4,MALE_GALLOP=.34,SOW_GALLOP=.32,PIGLET_GALLOP=.24;
    /** Chunks and groups: the share of single boars among the males of a fresh group, and of groups that come with piglets. */
    public static final double MALE_SHARE=.25,PIGLET_GROUP=1/3.0,PIGLET_CHANCE=.4;
    /** How long it chews after a dig (ticks). */
    public static final int CHEW_TICKS=40;

    private Mind mind;
    private MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    private boolean charging;
    private int alarm,chew;
    private BlockPos bed,home;
    /** The game day of the last truffle this boar turned up (one a boar a day); -1 for never. */
    private long lastTruffleDay=-1;

    // Each boar can try once. A miss leaves its original UUID appearance intact.
    private boolean freshCoat=true;
    boolean claimFreshCoat() {
        boolean fresh=freshCoat;
        freshCoat=false;
        return fresh;
    }

    public WildBoar(EntityType<? extends WildBoar> type,Level level) {
        super(type,level);
    }
    @Override protected PathNavigation createNavigation(Level level) {
        return new GuardTarget.Navigation(this,level);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH,HEALTH)
                .add(Attributes.MOVEMENT_SPEED,SPEED)
                .add(Attributes.KNOCKBACK_RESISTANCE,KNOCKBACK)
                .add(Attributes.ATTACK_DAMAGE,WildBoarGuardGoal.DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK,.8)
                .add(Attributes.FOLLOW_RANGE,20)
                .add(Attributes.STEP_HEIGHT,1.0);
    }

    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.WILD_BOAR,random);return mind;}
    /** Whether the sounder knows this player (fed from his hand): a known player is never charged. */
    public boolean knows(Player player) {
        return mind().faces.friendOf(player.getUUID(),level().getGameTime());
    }

    /** Ten goals of its own: float, guard, wary bunch, breeding, follow mother, rooting, a rub, the day bed, roam and watch a player.
     *  The floor {@code Minds.wire} adds (the mind ticked, surfacing and choking) is not counted. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        var wiring=Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(1,new WildBoarGuardGoal(this));
        wiring.wary(2,1.5,null);
        goalSelector.addGoal(3,new BreedGoal(this,1.0));
        goalSelector.addGoal(3,new FollowMotherGoal(this,this::mother,6,3.0,1.0,1.4));
        goalSelector.addGoal(4,new DigForageGoal(this,this,.8,()->!isBaby()&&mind().hunger()>.3F,
                WorldgenContent.CHURNED_EARTH::defaultBlockState,this::dug,this::turnedUp));
        goalSelector.addGoal(5,new WildBoarRubGoal(this));
        goalSelector.addGoal(6,new RestGoal(this,this,this,.8,this::drowsy,this::disturbed,this::spell,2400));
        goalSelector.addGoal(7,new RoamGoal(this,.8,10,24,28,()->home(),400,()->!isBaby()));
        goalSelector.addGoal(8,new LookAtPlayerGoal(this,Player.class,8F));
    }
    /** The idle model still glances around. Give grooming time only between meals and before the day bed. */
    boolean canRub() {
        return isAlive()&&!isBaby()&&!isInLove()&&!disturbed()&&!drowsy()&&chew==0&&hurtTime==0&&getTarget()==null
                &&!isPassenger()&&!isVehicle()&&!isInWater()&&!isInLava()&&!isOnFire()&&!isInPowderSnow
                &&mind().hunger()<=.3F&&mind().fear()<.25F&&mind().need()!=Mind.Need.SAFETY
                &&mind().need()!=Mind.Need.THIRST&&mind().need()!=Mind.Need.REST;
    }
    /** A boar's dig fed it a fifth of a meal. */
    private void dug(BlockPos at) {
        mind().ate(at,.2F);
        chew=CHEW_TICKS;
    }
    /** A truffle takes precedence. Only sift a successful roots find, after the usual terrain checks and write. */
    private ItemStack turnedUp(BlockPos at) {
        long day=SiteLedger.day(level().getGameTime());
        if(WildBoarContent.truffleAt(level(),at,getRandom(),day,lastTruffleDay)) {
            lastTruffleDay=day;
            return new ItemStack(WildBoarContent.TRUFFLE);
        }
        var roots=DigForageGoal.hangingRoots(getRandom());
        return level() instanceof ServerLevel server?BoarFloat.sift(server,at,roots):roots;
    }
    /** Lies up in the day bed, a spell of a minute or two, when it is tired (the mind's fatigue) or at midday. */
    private boolean drowsy() {return !isBaby()&&mind().fatigue()>.55F&&alarm==0;}
    private boolean disturbed() {return alarm>0||charging||Tell.winding(entityData.get(TELL));}
    private int spell() {return 1200+random.nextInt(1200);}
    /** The sounder's home: the first sow it was born near (or where it stands). */
    private BlockPos home() {
        if(home==null) home=blockPosition();
        return home;
    }
    private WildBoar mother() {
        List<WildBoar> grown=level().getEntitiesOfClass(WildBoar.class,getBoundingBox().inflate(16),m->m!=this&&!m.isBaby()&&!m.male()&&m.isAlive());
        WildBoar best=null;double bestD=Double.MAX_VALUE;
        for(var m:grown) {double d=distanceToSqr(m);if(d<bestD) {bestD=d;best=m;}}
        return best;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)0);
        data.define(MALE,false);
        data.define(TELL,0);
    }

    // ---------------------------------------------------------------- the render contract

    public Work work() {
        int i=entityData.get(WORK);
        return Work.values()[Math.clamp(i,0,Work.values().length-1)];
    }
    /** Whether it is a male (tusks, the larger cheek): a sow is the same rig at {@link #SOW_SCALE} with the tusks hidden. */
    public boolean male() {return entityData.get(MALE);}
    /** The synced tell number ({@link Tell#sync}): 0, or 1 plus the ticks the tell has run. */
    public int tellSync() {return entityData.get(TELL);}
    /** 0 to 1 from the UUID: puts its tail swing and ear flicks out of step with the next boar. */
    public float individual() {return individual(getUUID());}
    public static float individual(UUID id) {return (id.getLeastSignificantBits()&0xFFFF)/65535F;}

    // ---------------------------------------------------------------- behaviour seams

    /** The nearest piglet of its kind within {@code reach}, or null. */
    public WildBoar pigletNear(double reach) {
        List<WildBoar> young=level().getEntitiesOfClass(WildBoar.class,getBoundingBox().inflate(reach),m->m!=this&&m.isBaby()&&m.isAlive());
        WildBoar best=null;double bestD=Double.MAX_VALUE;
        for(var c:young) {double d=distanceToSqr(c);if(d<bestD) {bestD=d;best=c;}}
        return best!=null&&distanceTo(best)<=reach?best:null;
    }
    public void setTell(Tell tell) {
        int was=entityData.get(TELL);
        entityData.set(TELL,tell==null?0:tell.sync());
        // MF-V1: the charge's tell opens with a snort.
        if(!Tell.winding(was)&&tell!=null&&Tell.winding(tell.sync())) FaunaVoice.say(this,"wild_boar","snort",1F);
    }
    /** MF-V1 voices (wild_boar.md 8): soft contact grunts, the piglet's own squeak, a squeal when hurt; the snort is the tell's, the root is the dig's. */
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {return FaunaVoice.of("wild_boar",isBaby()?"piglet.squeak":"grunt");}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {return FaunaVoice.of("wild_boar",isBaby()?"piglet.squeak":"squeal");}
    public void setCharging(boolean on) {charging=on;}
    @Override public void setDoing(MobBehaviour.Doing doing) {this.doing=doing;}
    @Override public MobBehaviour.Doing doing() {return doing;}
    @Override public void setDoingPhase(float phase) {}
    /** The day bed the rest goal keeps. */
    @Override public BlockPos kept() {return bed;}
    @Override public void keep(BlockPos pos) {bed=pos;}

    // ---------------------------------------------------------------- what a pack sees

    @Override public Answer answer() {return Answer.SCATTER;}
    @Override public double stand() {return stand(isBaby(),male());}
    /** Piglet under a sow under a male: what a pack weighs. */
    public static double stand(boolean baby,boolean male) {return baby?PIGLET_STAND:male?MALE_STAND:SOW_STAND;}
    @Override public double gallop() {
        double health=getHealth()/Math.max(1,getMaxHealth());
        return (isBaby()?PIGLET_GALLOP:male()?MALE_GALLOP:SOW_GALLOP)*(.55+.45*Math.clamp(health,0,1));
    }
    @Override public boolean holding() {return false;}
    @Override public void tested(Entity by) {setAlarm(true);alarm=Math.max(alarm,MobBehaviour.SEARCH_EVERY*3);}
    @Override public void setAlarm(boolean alarmed) {if(alarmed) alarm=Math.max(alarm,60);}
    @Override public boolean alarmed() {return alarm>0;}

    // ---------------------------------------------------------------- the tick

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(alarm>0) alarm--;
        if(chew>0) chew--;
        Work work=Work.IDLE;
        if(charging) work=Work.CHARGE;
        else if(isInWater()) work=Work.SWIM;
        else if(Tell.winding(entityData.get(TELL))) work=Work.ALARM;
        else switch(doing) {
            case DIG->work=Work.ROOT;
            case RUB->{if(alarm>0) work=Work.ALARM;else if(canRub()&&onGround()) work=Work.RUB;}
            case REST->work=Work.SLEEP;
            default->{
                if(chew>0) work=Work.CHEW;
                else if(alarm>0) work=Work.ALARM;
            }
        }
        if(work.ordinal()!=entityData.get(WORK)) entityData.set(WORK,(byte)work.ordinal());
    }

    // ---------------------------------------------------------------- spawning, breeding, dying

    /** The spawn rule: dry standing room in the boar's wood ({@link WildBoarContent#onBoarGround}). */
    public static boolean checkSpawnRules(EntityType<WildBoar> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return WildBoarContent.onBoarGround(level,pos);
    }
    /** A group is decided by its first member: one group in three comes with piglets (the vanilla group data spawns them), and the first
     *  of a group with none is a male one time in four ({@link #MALE_SHARE}); every other grown body is a sow. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData data) {
        boolean first=data==null;
        if(first) data=new AgeableMob.AgeableMobGroupData(true,random.nextDouble()<PIGLET_GROUP?(float)PIGLET_CHANCE:0F);
        var out=super.finalizeSpawn(level,difficulty,reason,data);
        boolean piglets=out instanceof AgeableMob.AgeableMobGroupData g&&g.getBabySpawnChance()>0;
        entityData.set(MALE,isBaby()?random.nextBoolean():first&&!piglets&&random.nextDouble()<MALE_SHARE);
        applySex();
        return out;
    }
    /** The sow's rig is the male's at {@link #SOW_SCALE}; a piglet is scaled by its age ({@link #getAgeScale}). */
    private void applySex() {
        var scale=getAttribute(Attributes.SCALE);
        if(scale!=null) scale.setBaseValue(isBaby()||male()?1.0:SOW_SCALE);
    }
    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        applySex();
    }
    @Override public float getAgeScale() {return isBaby()?PIGLET_SCALE:1F;}

    @Override public boolean isFood(ItemStack stack) {
        return stack.is(Items.OAK_SAPLING)||stack.is(Items.CARROT)||stack.is(Items.POTATO)||stack.is(Items.BEETROOT)
                ||stack.is(WildBoarContent.TRUFFLE);
    }
    /** FED BY A PLAYER'S HAND: remembered, a friend the sounder never charges ({@code Mind#fedBy}). */
    @Override public net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) mind().fedBy(this,player);
        return result;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob other) {
        var child=WildBoarContent.WILD_BOAR.create(level,EntitySpawnReason.BREEDING);
        if(child!=null) child.entityData.set(MALE,random.nextBoolean());
        LandStock.inherit(this,other,child);
        return child;
    }

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()) setAlarm(true);
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Male",male());
        output.putLong("LastTruffleDay",lastTruffleDay);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        freshCoat=false; // including older saves with no coat attachment
        super.readAdditionalSaveData(input);
        entityData.set(MALE,input.getBooleanOr("Male",false));
        lastTruffleDay=input.getLongOr("LastTruffleDay",-1L);
        mind().load(input);
        applySex();
        alarm=0;
    }

    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    /** A boar is not a mount. */
    @Override protected boolean canAddPassenger(Entity passenger) {return false;}
}
