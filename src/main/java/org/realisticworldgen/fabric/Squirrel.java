package org.realisticworldgen.fabric;

import org.realisticworldgen.fabric.fauna.CompanionShoulder;

import org.realisticworldgen.fabric.fauna.ShinyCharm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.fauna.WildCompanions;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.Bursts;
import org.realisticworldgen.fabric.mob.Cling;
import org.realisticworldgen.fabric.mob.FaceMemory;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.wood.Hollows;
import org.realisticworldgen.fabric.wood.LitterBlock;
import org.realisticworldgen.fabric.wood.NutCacheBlock;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.Wood;
import org.realisticworldgen.fabric.wood.WoodlandContent;

import java.util.ArrayDeque;
import java.util.UUID;
import java.util.function.Function;

/** R306. The squirrel of the nut woods: a small quick body, a tail as big as the rest of it, and a year spent planting.
 *
 *  <h2>What it is FOR (R302)</h2>
 *  It is the animal that PLANTS A WOOD and the animal whose STORES a player robs. Every autumn it takes nuts and cones out
 *  of the canopy and buries them one at a time across a wide scatter of ground, and stuffs more into its den; every
 *  winter it digs up the ones it remembers. The ones it forgets come up in spring as oaks and spruces, so a wood with
 *  squirrels in it grows saplings where squirrels chose to put them. Its caches in the ground and its store in a hollow
 *  are both findable and both robbable, and it strips its cones on one favourite stump, whose midden of scales tells a
 *  player the squirrel is about without the squirrel being seen.
 *
 *  <h2>How it moves, which is what makes it a squirrel and not a rat</h2>
 *  <ul>
 *  <li>IN BURSTS on the ground ({@link Bursts}): a dash, a dead stop sat up with the tail flicked over its back, a dash.</li>
 *  <li>UP AND DOWN TRUNKS ({@link Cling}): straight up the bark, and straight DOWN it head first, which nothing that
 *      walks on the ground can do.</li>
 *  <li>ROUND THE TRUNK. With something coming, it goes to the side of the tree away from it and stays there, going round
 *      as the thing goes round -- the spiral R306 names -- and SCOLDS from the bark: a chattering run of calls with the
 *      tail flicking with every one.</li>
 *  <li>THROUGH THE CANOPY in LEAPS, from one leaf top to the next, which is its "running along branches" in a world whose
 *      trees are leaf blocks round a trunk.</li>
 *  </ul>
 *
 *  <h2>Where it lives</h2>
 *  In a HOLLOW (R303). It takes the nearest one nothing else has -- a rot hole, or a woodpecker's old nest -- and sleeps
 *  in it through the night and through the rain with its face in the opening, and it stores nuts in it. */
public final class Squirrel extends Animal implements Mind.Holder,MobBehaviour.Keeps, ShinyCharm.LocalHost {
    private boolean restoredLocalCoat;
    @Override public boolean restoredLocalCoat() { return restoredLocalCoat; }

    /** What it is doing, which is what the model draws. */
    public enum Work {SIT,RUN,FREEZE,CLIMB,CLING,LEAP,DIG,EAT,STRIP,SCOLD,DEN,SNIFF}
    /** R433. What it knows, wants and fears ({@link Mind}), ticked from its own AI on the server. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.SQUIRREL,random);return mind;}
    /** What it is on its way to do. */
    enum Errand {
        NONE,WANDER,CANOPY,GATHER,CACHE,HOARD,RECOVER,PILFER,STRIP,EAT,DEN,FLEE,RAID;

        int accuracy() {return this==CACHE||this==RECOVER||this==PILFER?0:1;}
    }

    private static final EntityDataAccessor<Byte> WORK=SynchedEntityData.defineId(Squirrel.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(Squirrel.class,EntityDataSerializers.BYTE);
    /** What is in its mouth: nothing, an oak sapling or a spruce cone. Drawn, because the caching is the whole animal. */
    private static final EntityDataAccessor<Byte> CARRY=SynchedEntityData.defineId(Squirrel.class,EntityDataSerializers.BYTE);
    /** Whether it is on a trunk head DOWN, which it is whenever it is coming down one. */
    private static final EntityDataAccessor<Boolean> DOWN=SynchedEntityData.defineId(Squirrel.class,EntityDataSerializers.BOOLEAN);
    /** R433. Where its body is held, sent: on the bark (1), in the den (2), in a leap (4). The server moves it itself in
     *  all three; a client that did not know gave it gravity, a push and a wall to suffocate in. */
    private static final EntityDataAccessor<Byte> HELD=SynchedEntityData.defineId(Squirrel.class,EntityDataSerializers.BYTE);

    public static final double HALF=.2;
    /** Up and down the bark, blocks a tick. Down is a little slower, because it is head first and braking. */
    public static final double UP=.24,DOWN_SPEED=.18;
    /** The ground dash and the flee. */
    public static final double DASH=1.25,FLEE=1.6;
    /** How far it notices something, how close it lets a thing come before it goes up a tree, and how far it will run
     *  for a tree. */
    public static final int NOTICE=14,BOLT=9,TREE_RUN=12;
    /** How far out it scatters a cache from the tree it took the nut from, and how far apart it keeps two. */
    public static final int SCATTER_LEAST=5,SCATTER_MOST=15,CACHE_APART=3;
    /** How many caches it can remember, and the chance it remembers a new one at all. The rest are the forgotten ones. */
    public static final int REMEMBERS=12;
    public static final float REMEMBER_CHANCE=.62F;
    /** A belly lasts this long. */
    public static final int FED=4200;
    /** The work itself, in ticks. */
    public static final int GATHER_TICKS=34,DIG_TICKS=30,EAT_TICKS=60,STRIP_TICKS=110,HOARD_TICKS=24,RAID_TICKS=50;

    private Work work=Work.SIT;
    private Errand errand=Errand.NONE;
    private BlockPos errandAt,den,stump,raid;
    /** BN-10: the game time before which it takes no egg (it has just had one, or just failed to). */
    private long nextRaid;
    private int timer,fed,think,leapTicks,leapT,hops,chatter;
    private double climbTo;
    private Vec3 leapFrom,leapTo,leapLast;
    private boolean inDen,leapToBark;
    private Direction leapFace;
    private BlockPos leapTrunk;
    private Entity threat;
    private NutOfferGoal offer;
    private int nextSniff;
    private final ArrayDeque<BlockPos> caches=new ArrayDeque<>();
    // Let a hungry squirrel try another food source when a path ends short.
    static final class MissedFood {
        private final java.util.HashMap<BlockPos,Integer> failed=new java.util.HashMap<>();
        void mark(BlockPos at,int now) {
            failed.values().removeIf(t->now-t>=200);
            failed.put(at.immutable(),now);
        }
        boolean skip(BlockPos candidate,int now) {
            var tick=failed.get(candidate);
            return tick!=null&&now-tick<200;
        }
    }
    private final MissedFood missed=new MissedFood();
    private final Cling cling=new Cling(this,HALF);
    private final Bursts bursts=new Bursts(this,5,9,8,26);
    /** Client only, eased: how far up a trunk it is, how far it is head-down, how sat-up it is, the tail's flick, the leap,
     *  the dig, the nibble and the run. */
    public float barkO,bark,headDownO,headDown,sitO,sit,flickO,flick,leapO,leap,digO,dig,chewO,chew,runO,run,denO,denning,scoldO,scold;

    public Squirrel(EntityType<? extends Squirrel> type,Level level) {
        super(type,level);
        fed=random.nextInt(FED);
    }
    public static AttributeSupplier.Builder createAttributes() {
        // TEMPT_RANGE because the TemptGoal below reads it every tick on 26.3, and an attribute the supplier never
        // added throws: "Can't find attribute minecraft:tempt_range" crashed a world from play the first time a
        // squirrel's AI ticked near a player. Vanilla animals get it from Animal.createAnimalAttributes; this starts
        // from the mob's, so it is named. Ten blocks is vanilla's.
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5.0).add(Attributes.MOVEMENT_SPEED,.3)
                .add(Attributes.FOLLOW_RANGE,20).add(Attributes.TEMPT_RANGE,10);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        WildCompanions.register(this,goalSelector);
        goalSelector.addGoal(2,new BreedGoal(this,1.0));
        offer=new NutOfferGoal();
        goalSelector.addGoal(3,offer);
        goalSelector.addGoal(4,new FollowParentGoal(this,1.1));
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WORK,(byte)Work.SIT.ordinal());
        data.define(PHASE,(byte)0);
        data.define(CARRY,(byte)0);
        data.define(DOWN,false);
        data.define(HELD,(byte)0);
    }
    public Work working() {return Work.values()[Math.clamp(entityData.get(WORK),(byte)0,(byte)(Work.values().length-1))];}
    public float phase() {return Math.clamp(entityData.get(PHASE)/100F,0,1);}
    /** What it is carrying, or null. */
    public Wood.Nut carrying() {int c=entityData.get(CARRY);return c==1?Wood.Nut.ACORN:c==2?Wood.Nut.CONE:null;}
    public boolean headDown() {return entityData.get(DOWN);}
    private void setCarrying(Wood.Nut nut) {entityData.set(CARRY,(byte)(nut==null?0:nut==Wood.Nut.ACORN?1:2));}
    private void setWork(Work next) {
        if(working()!=next) entityData.set(WORK,(byte)next.ordinal());
        if(work!=next) {timer=0;entityData.set(PHASE,(byte)0);}
        work=next;
    }
    private void setPhase(int now,int of) {entityData.set(PHASE,(byte)Math.clamp(now*100/Math.max(1,of),0,100));}

    @Override public boolean isFood(ItemStack stack) {return stack.is(Items.OAK_SAPLING)||stack.is(WoodlandContent.SPRUCE_CONE);}
    /** R433. FED BY A PLAYER'S HAND: remembered, as a friend it lets come much nearer than a stranger (Mind#fedBy). */
    @Override public net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand) {
        boolean food=isFood(player.getItemInHand(hand));
        var result=super.mobInteract(player,hand);
        if(food&&result.consumesAction()&&!level().isClientSide()) {
            mind().fedBy(this,player);
            if(!isBaby()) fed=Math.max(fed,FED);
        }
        return result;
    }
    @Override public AgeableMob getBreedOffspring(ServerLevel level,AgeableMob partner) {
        var child=WoodlandLife.SQUIRREL.create(level,EntitySpawnReason.BREEDING);
        LandStock.inherit(this,partner,child);
        return child;
    }

    /** R202, R306. Nut wood: broadleaf, mixed and conifer forest in the boreal and temperate bands. */
    public static boolean checkSpawnRules(EntityType<Squirrel> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          net.minecraft.util.RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return MobSpawns.inNutWood(level,pos);
    }

    // ---------------------------------------------------------------- the tick

    @Override public boolean isPickable() {return !CompanionShoulder.riding(this)&&super.isPickable();}
    @Override public boolean canBeLeashed() {return !CompanionShoulder.riding(this)&&super.canBeLeashed();}
    @Override public boolean canUsePortal(boolean passengers) {
        return !CompanionShoulder.riding(this)&&super.canUsePortal(passengers);
    }

    @Override public void aiStep() {
        if(CompanionShoulder.tick(this))return;
        // The woodland routine uses manual travel outside the goal selector.
        // Release the old path before a companion goal installs its own.
        boolean companion=!level().isClientSide()&&(WildCompanions.bonded(this)||WildCompanions.eating(this));
        if(companion) {
            if(bursts.going()) bursts.stop();
            if(inDen||cling.on()||leapTicks>0||errand!=Errand.NONE||raid!=null) leaveErrand();
            if(entityData.get(HELD)!=0) entityData.set(HELD,(byte)0);
            threat=null;
        }
        super.aiStep();
        if(level().isClientSide()) {ease();return;}
        if(!isLocalInstanceAuthoritative()) return;
        if(companion) {
            // Finish any food already in its paws without modifying a cache or nest.
            if(carrying()!=null&&getDeltaMovement().horizontalDistanceSqr()<.001) {
                setWork(Work.EAT);
                eating();
            } else {
                setWork(getDeltaMovement().horizontalDistanceSqr()>=.001?Work.RUN:Work.SIT);
            }
            return;
        }
        if(!stillAtTree()) leaveErrand();
        byte held=(byte)((cling.on()?1:0)|(inDen?2:0)|(leapTicks>0?4:0));
        if(entityData.get(HELD)!=held) entityData.set(HELD,held);
        if(fed>0) fed--;
        // R433: what it runs from is what it has NOTICED -- seen, heard, or chattered at by another squirrel -- and not
        // every player in a box through the trunk it is behind.
        mind().tick(this);
        if(tickCount%10==0) threat=MobBehaviour.feared(this,NOTICE,this::fears);
        if(inDen) {denning();return;}
        if(leapTicks>0) {leaping();return;}
        if(cling.on()) {
            onTrunk();
            if(cling.on()) cling.hold();
            return;
        }
        entityData.set(DOWN,false);
        groundWork();
    }
    private void leaveErrand() {
        if(inDen&&den!=null) org.realisticworldgen.fabric.wood.WoodIndex.tenants(level(),den,0);
        if(raid!=null&&level() instanceof ServerLevel server) {
            org.realisticworldgen.fabric.mob.Spots.Claims.of(server).release(raid,org.realisticworldgen.fabric.mob.EggRaidGoal.CLAIM,getUUID());
            raid=null;
        }
        inDen=false;leapTicks=0;errandAt=null;
        toGround();
    }
    private boolean ready(BlockPos pos) {
        return level().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;
    }
    /** A teleport can leave a sleep, climb or leap pointing back at the old tree.
     *  Drop the hold before setPos or a collision sweep all the way back there. */
    private boolean stillAtTree() {
        if(leapTicks>0) {
            // Compare with where the last step ended, including any collision along the arc.
            return position().distanceToSqr(leapLast)<=2.5*2.5&&ready(BlockPos.containing(leapTo))
                    &&(!leapToBark||leapTrunk!=null&&ready(leapTrunk));
        }
        if(!inDen&&!cling.on()) return true;
        var anchor=inDen?den:cling.trunk();
        return anchor!=null&&blockPosition().closerThan(anchor,3)&&ready(anchor);
    }
    /** What it runs from: a player who is not a spectator, and anything that hunts small animals in a wood. */
    private boolean fears(Entity entity) {
        if(entity instanceof Player player) {
            if(!player.isSprinting()&&player.isHolding(stack->WildCompanions.likes(this,stack))) return false;
            return !player.isSpectator()&&(!player.isCreative()||entity.distanceToSqr(this)<36);
        }
        return entity instanceof net.minecraft.world.entity.animal.fox.Fox||entity instanceof net.minecraft.world.entity.animal.wolf.Wolf
                ||entity instanceof net.minecraft.world.entity.animal.feline.Cat||entity instanceof net.minecraft.world.entity.animal.feline.Ocelot
                ||entity instanceof BrownBear;
    }
    private double threatDistance() {return threat==null?Double.MAX_VALUE:Math.sqrt(threat.distanceToSqr(this));}

    // ---------------------------------------------------------------- on the ground

    static boolean recognizesOffer(FaceMemory faces,UUID visitor,long now,double distanceSqr) {
        // Mind.noticed scales NOTICE to a quarter of its usual reach for a friend.
        double flee=NOTICE*.25;
        return distanceSqr>flee*flee&&distanceSqr<=36
                &&faces.friendOf(visitor,now)&&!faces.grudgeAgainst(visitor,now);
    }

    /** A familiar hand with a nut. Pause once during vanilla temptation, outside
     *  the friend's flight distance. Only a real feeding click transfers food. */
    final class NutOfferGoal extends TemptGoal {
        private static final int SNIFF_TICKS=26;
        private Player visitor;
        private boolean shown;

        NutOfferGoal() {super(Squirrel.this,1.1,stack->WildCompanions.likes(Squirrel.this,stack),true);}

        @Override protected void navigateTowards(Player target) {
            if(work!=Work.SNIFF) super.navigateTowards(target);
        }
        @Override public void stop() {
            super.stop();
            shown=false;
            finish();
        }
        private void finish() {
            visitor=null;
            if(work==Work.SNIFF) setWork(Work.SIT);
        }
        private boolean offered() {
            if(!isRunning()||player==null||!player.isAlive()||player.isRemoved()||player.level()!=level()
                    ||!player.isShiftKeyDown()||player.isSpectator()||player.isPassenger()
                    ||!player.isHolding(stack->WildCompanions.likes(Squirrel.this,stack))) return false;
            if(!isAlive()||isNoAi()||bursts.going()||!onGround()||isPassenger()||isVehicle()||isInWater()||isInLava()
                    ||isOnFire()||isInPowderSnow||hurtTime>0||isInLove()||carrying()!=null||threat!=null
                    ||mind().threat()!=null&&mind().threat()!=player||mind().fear()>=.8F) return false;
            return recognizesOffer(mind().faces,player.getUUID(),level().getGameTime(),distanceToSqr(player))
                    &&getSensing().hasLineOfSight(player);
        }
        boolean sniff() {
            if(visitor==null) {
                if(work!=Work.SIT||errand!=Errand.NONE||shown||tickCount<nextSniff||!offered()) return false;
                visitor=player;
                shown=true;
                nextSniff=tickCount+120;
                getNavigation().stop();
                setWork(Work.SNIFF);
            } else if(work!=Work.SNIFF||player!=visitor||timer>=SNIFF_TICKS||!offered()) {
                finish();
                return false;
            }
            setPhase(++timer,SNIFF_TICKS);
            return true;
        }
    }

    private void groundWork() {
        if(offer!=null&&offer.sniff()) return;
        // Don't start a new foraging trip while vanilla temptation is bringing us to a hand.
        if(offer!=null&&offer.isRunning()&&threat==null&&errand==Errand.NONE&&!bursts.going()
                &&(work==Work.SIT||work==Work.RUN)) {
            setWork(getDeltaMovement().horizontalDistanceSqr()>=.001?Work.RUN:Work.SIT);
            return;
        }
        // Something coming, and close: for the nearest tree, in hard bursts. A tree is the only safety a squirrel has.
        if(threat!=null&&threatDistance()<BOLT&&errand!=Errand.FLEE) {
            var trunk=nearestTrunk(TREE_RUN);
            if(trunk!=null) {start(Errand.FLEE,trunk,FLEE);return;}
        }
        if(bursts.going()) {
            bursts.tick(errand==Errand.FLEE||threat!=null);
            setWork(bursts.frozen()?Work.FREEZE:Work.RUN);
            if(!bursts.done()) return;
            bursts.stop();
            arrive();
            return;
        }
        // Work that is done where it stands.
        switch(work) {
            case DIG->{digging();return;}
            case EAT->{eating();return;}
            case STRIP->{stripping();return;}
            default->{}
        }
        setWork(Work.SIT);
        if(++think<20+random.nextInt(40)) return;
        think=0;
        choose();
    }
    /** Set off on an errand to a place. */
    private void start(Errand next,BlockPos at,double speed) {
        errand=next;errandAt=at;
        if(digHere(next,blockPosition(),at,carrying())) {arrive();return;}
        // A trunk is reached by standing beside it, on the side the tree has room on.
        var goal=at;
        if(next==Errand.FLEE||next==Errand.GATHER||next==Errand.HOARD||next==Errand.DEN||next==Errand.CANOPY||next==Errand.RAID) {
            var face=trunkFace(next,at);
            if(face==null) {miss(next,at);return;}
            goal=at.relative(face);
            // Already at the foot of this tree. A zero-length path may report no route.
            if(next==Errand.GATHER&&!isBaby()&&blockPosition().equals(goal)) {arrive();return;}
        }
        if(!bursts.go(goal,speed,next.accuracy())) miss(next,at);
    }

    private void miss(Errand purpose,BlockPos at) {
        if(at!=null&&(purpose==Errand.GATHER||purpose==Errand.RECOVER||purpose==Errand.PILFER)) missed.mark(at,tickCount);
        errand=Errand.NONE;errandAt=null;
        setWork(Work.SIT);
    }

    private Direction trunkFace(Errand purpose,BlockPos base) {
        if(purpose==Errand.GATHER&&!isBaby()) {
            for(var side:Direction.Plane.HORIZONTAL) {
                if(base.relative(side).equals(blockPosition())&&Hollows.room(level(),blockPosition())) return side;
            }
        }
        return Hollows.openFace(level(),base);
    }

    /** WHAT TO DO NEXT, which is where the year is. */
    private void choose() {
        var season=BirdSeason.season(level(),blockPosition());
        // Night, or rain: to the den.
        if(!level().isBrightOutside()||PlanetGlobalWeather.precipitatingOver(level(),blockPosition())) {
            var home=den();
            if(home!=null) {start(Errand.DEN,trunkUnder(home),DASH);return;}
        }
        var nut=carrying();
        boolean canChange=canChangeWoodland();
        if(nut!=null) {
            float roll=random.nextFloat();
            // A cone can still be eaten on a stump even when the midden is disabled.
            if(nut==Wood.Nut.CONE&&roll<.35F&&stump()!=null) {start(Errand.STRIP,stump.above(),DASH);return;}
            // Hungry adults eat before storing food. Skip trips to a cache we cannot make.
            if(mealFirst(isBaby(),fed,canChange)) {setWork(Work.EAT);return;}
            if(roll<.25F&&den()!=null&&stored(den)) {start(Errand.HOARD,trunkUnder(den),DASH);return;}
            if(roll<.85F||season==BirdSeason.Season.AUTUMN) {
                var spot=scatter();
                if(spot!=null) {start(Errand.CACHE,spot,DASH);return;}
            }
            setWork(Work.EAT);return;
        }
        boolean hungry=fed<=0;
        // WINTER, and hungry: the caches it remembers.
        if(canChange&&hungry&&season==BirdSeason.Season.WINTER) {
            for(var it=caches.descendingIterator();it.hasNext();) {
                var spot=it.next();
                if(missed.skip(spot,tickCount)||!level().isLoaded(spot)) continue;
                start(Errand.RECOVER,spot,DASH);return;
            }
        }
        // Anybody's cache it happens across is fair game, in any season.
        if(canChange&&(hungry||random.nextInt(5)==0)) {
            var found=pilferable();
            if(found!=null) {start(Errand.PILFER,found,DASH);return;}
        }
        // BN-10: a nest of eggs in a tree the ledger knows of: up the trunk, one egg (EggRaidGoal's rules, at most one a day per nest).
        if(canChange&&level().getGameTime()>=nextRaid&&random.nextInt(hungry?3:6)==0) {
            var nest=raidNest();
            if(nest!=null) {raid=nest;start(Errand.RAID,trunkFor(nest),DASH);return;}
            nextRaid=level().getGameTime()+400;
        }
        // AUTUMN, and the late summer when the cones come: up a nut tree for one.
        boolean crop=season==BirdSeason.Season.AUTUMN||season==BirdSeason.Season.SUMMER&&random.nextInt(3)==0||hungry;
        if(crop) {
            var tree=nutTree();
            if(tree!=null) {start(Errand.GATHER,tree,DASH);return;}
        }
        // Otherwise it looks about: a burst or two across the floor, and now and then up a tree to look from.
        if(random.nextInt(3)==0) {
            var trunk=nearestTrunk(10);
            if(trunk!=null) {start(Errand.CANOPY,trunk,DASH);return;}
        }
        var wander=blockPosition().offset(random.nextInt(15)-7,0,random.nextInt(15)-7);
        start(Errand.WANDER,wander,DASH);
    }

    /** Got there: what it came to do. */
    private void arrive() {
        var at=errandAt;
        var was=errand;
        errand=Errand.NONE;
        if(at==null) return;
        switch(was) {
            case FLEE,GATHER,HOARD,DEN,CANOPY,RAID->{
                if(!blockPosition().closerThan(at,2.5)||!ready(at)) {miss(was,at);return;}
                var face=trunkFace(was,at);
                // To a den, up the side the hole is on, so it arrives at the opening rather than round the back of it.
                if((was==Errand.DEN||was==Errand.HOARD)&&den!=null&&ready(den)&&level().getBlockState(den).getBlock() instanceof TreeHollowBlock) {
                    var opening=level().getBlockState(den).getValue(TreeHollowBlock.FACING);
                    if(Hollows.room(level(),at.relative(opening))) face=opening;
                }
                if(face==null) {miss(was,at);return;}
                cling.attach(at,face,Math.max(getY(),at.getY()));
                if(!cling.holds(level(),cling.y())) {cling.release();miss(was,at);return;}
                errand=was;errandAt=at;
                climbTo=switch(was) {
                    case HOARD,DEN->den==null?cling.y():cling.feetAt(den);
                    case RAID->raid==null?cling.y():cling.feetAt(raid);
                    case FLEE->cling.y()+3+random.nextInt(4);
                    case CANOPY->cling.y()+2+random.nextInt(6);
                    default->cling.y()+24;
                };
                entityData.set(DOWN,false);
            }
            case CACHE,RECOVER,PILFER->{
                if(!digHere(was,blockPosition(),at,carrying())) {miss(was,at);return;}
                setWork(Work.DIG);errand=was;
            }
            case STRIP->{
                if(carrying()==Wood.Nut.CONE&&blockPosition().closerThan(at,2)) {setWork(Work.STRIP);errandAt=at;errand=Errand.STRIP;}
            }
            default->{}
        }
    }

    // ---------------------------------------------------------------- work on the ground

    static boolean mealFirst(boolean baby,int fed,boolean canChange) {
        return !canChange||!baby&&fed<=0;
    }

    static boolean mayChangeWoodland(boolean stocked,boolean mobGriefing) {
        return !stocked&&mobGriefing;
    }
    private boolean canChangeWoodland() {
        return level() instanceof ServerLevel server&&mayChangeWoodland(LandStock.stocked(this),server.getGameRules().get(GameRules.MOB_GRIEFING));
    }

    // A cache has no collision. Finishing a path beside it is not reaching it.
    static boolean digHere(Errand job,BlockPos feet,BlockPos target,Wood.Nut held) {
        return feet.equals(target)&&switch(job) {
            case CACHE->held!=null;
            case RECOVER,PILFER->held==null;
            default->false;
        };
    }

    /** DIGGING: a cache going in, or coming out. */
    private void digging() {
        // A rule can change on the way here. Keep the nut until eating() has actually fed it.
        if(!canChangeWoodland()) {
            errand=Errand.NONE;errandAt=null;setWork(carrying()!=null?Work.EAT:Work.SIT);
            return;
        }
        if(!digHere(errand,blockPosition(),errandAt,carrying())) {miss(errand,errandAt);return;}
        setPhase(++timer%10,10);
        if(timer<DIG_TICKS) return;
        if(level() instanceof ServerLevel server&&errandAt!=null) {
            if(errand==Errand.CACHE) {
                var nut=carrying();
                if(server.getBlockState(errandAt).isAir()&&NutCacheBlock.bury(server,errandAt,nut)) {
                    // REMEMBERED, or not. The ones it does not keep are the ones that come up as trees.
                    if(random.nextFloat()<REMEMBER_CHANCE) {
                        caches.addLast(errandAt);
                        while(caches.size()>REMEMBERS) caches.removeFirst();
                    }
                    setCarrying(null);
                    playSound(AtmosphereContent.voice("squirrel","dig"),.5F,1F+random.nextFloat()*.2F);
                }
            } else {
                var nut=unearth(errandAt,pos->{
                    var state=server.getBlockState(pos);
                    return state.is(WoodlandContent.NUT_CACHE)?state.getValue(NutCacheBlock.NUT):null;
                },pos->server.removeBlock(pos,false));
                caches.remove(errandAt);
                if(nut!=null) {
                    setCarrying(nut);
                    playSound(AtmosphereContent.voice("squirrel","dig"),.5F,1.1F);
                    setWork(Work.EAT);
                    errand=Errand.NONE;errandAt=null;
                    return;
                }
                miss(errand,errandAt);
                return;
            }
        }
        errand=Errand.NONE;errandAt=null;
        setWork(Work.SIT);
    }
    static Wood.Nut unearth(BlockPos target,Function<BlockPos,Wood.Nut> read,java.util.function.Predicate<BlockPos> remove) {
        var nut=read.apply(target);
        return nut!=null&&remove.test(target)?nut:null;
    }
    /** EATING: sat up on its haunches, the nut turned in its forepaws. */
    private void eating() {
        setPhase(++timer%8,8);
        crumbs();
        if(timer%20==0) playSound(AtmosphereContent.voice("squirrel","gnaw"),.35F,1F+random.nextFloat()*.3F);
        if(timer<EAT_TICKS) return;
        setCarrying(null);
        fed=FED+random.nextInt(FED/2);
        mind().ate(blockPosition(),.5F);
        setWork(Work.SIT);
    }
    /** STRIPPING A CONE on its stump: scale by scale, and the scales go on the midden beside it. */
    private void stripping() {
        if(stump==null||!blockPosition().closerThan(stump.above(),2)||!level().isLoaded(stump)
                ||!level().getBlockState(stump).is(BlockTags.LOGS)) {
            errand=Errand.NONE;errandAt=null;setWork(Work.EAT);
            return;
        }
        setPhase(++timer%12,12);
        crumbs();
        if(timer%16==0) playSound(AtmosphereContent.voice("squirrel","gnaw"),.4F,.9F+random.nextFloat()*.2F);
        if(timer<STRIP_TICKS) return;
        if(level() instanceof ServerLevel server&&canChangeWoodland()) {
            for(var side:Direction.Plane.HORIZONTAL) {
                var foot=LitterBlock.foot(server,stump.relative(side));
                if(foot!=null&&LitterBlock.add(server,foot,WoodlandContent.CONE_MIDDEN)) break;
            }
        }
        setCarrying(null);
        fed=FED;
        mind().ate(blockPosition(),.5F);
        errand=Errand.NONE;
        setWork(Work.SIT);
    }

    static boolean biteAt(Work work,Wood.Nut held,int tick) {
        if(held==null) return false;
        return switch(work) {
            case EAT->tick==20||tick==40;
            case STRIP->held==Wood.Nut.CONE&&(tick==32||tick==80);
            default->false;
        };
    }

    private void crumbs() {
        var held=carrying();
        if(!biteAt(work,held,timer)||!(level() instanceof ServerLevel server)) return;
        var food=held==Wood.Nut.ACORN?Items.OAK_SAPLING:WoodlandContent.SPRUCE_CONE;
        var paws=getEyePosition().add(getLookAngle().scale(.16));
        server.sendParticles(new ItemParticleOption(ParticleTypes.ITEM,food),
                paws.x,paws.y-.08,paws.z,2,.03,.02,.03,.01);
    }

    // ---------------------------------------------------------------- on a trunk

    private void onTrunk() {
        var level=level();
        // THE SPIRAL. With something about, it keeps to the side of the tree away from it, going round as it comes round,
        // and scolds from there.
        if(threat!=null&&threatDistance()<NOTICE+2) {
            var away=Hollows.awayFrom(level,cling.trunk(),threat.position());
            if(away!=null&&away!=cling.face()&&!cling.turning()) cling.turnTo(level,away);
            if(threatDistance()<5&&climbOne(UP)) return;
            if(cling.y()-groundBelow()>1.5) {scolding();return;}
            if(climbOne(UP)) return;
            scolding();
            return;
        }
        if(errand==Errand.FLEE) errand=Errand.CANOPY;
        double d=climbTo-cling.y();
        if(Math.abs(d)>.1) {
            boolean up=d>0;
            entityData.set(DOWN,!up);
            // In bursts on the bark too: a run, a stop pressed flat with the tail flicking.
            if(++timer%34<22) {
                if(!climbOne(up?Math.min(UP,d):Math.max(-DOWN_SPEED,d))) {atEnd(up);return;}
                setWork(Work.CLIMB);
                setPhase(tickCount%6,6);
            } else setWork(Work.CLING);
            return;
        }
        arrivedOnTrunk();
    }
    private boolean climbOne(double by) {return cling.climb(level(),by);}
    /** The bark has run out: at the top it is the canopy, at the bottom it is the ground. */
    private void atEnd(boolean up) {
        if(!up) {toGround();return;}
        // Something across the bark short of its den -- a branch, the canopy -- and no way round: it gives the den up.
        if((errand==Errand.DEN||errand==Errand.HOARD)&&den!=null&&Math.abs(cling.y()-cling.feetAt(den))>.4) {
            den=null;down();return;
        }
        climbTo=cling.y();
        arrivedOnTrunk();
    }
    private void toGround() {
        cling.release();
        entityData.set(DOWN,false);
        errand=Errand.NONE;
        setWork(Work.SIT);
    }
    private double groundBelow() {
        var cursor=cling.trunk().relative(cling.face()).mutable();
        for(int k=0;k<32;k++) {
            if(!Hollows.room(level(),cursor.below())) return cursor.getY();
            cursor.move(Direction.DOWN);
        }
        return cling.y()-32;
    }
    /** Where the climb was for. */
    private void arrivedOnTrunk() {
        switch(errand) {
            case GATHER->{
                if(tryCanopy()) return;
                // Nowhere to leap to: it takes the nut where it is, among the leaves round the trunk top.
                setWork(Work.CLING);
                setPhase(++timer%8,8);
                if(timer<GATHER_TICKS) return;
                var wood=Wood.of(level().getBlockState(cling.trunk()));
                if(wood!=null&&wood.nut()!=null) setCarrying(wood.nut());
                down();
            }
            case CANOPY->{
                if(random.nextInt(2)==0&&tryCanopy()) return;
                setWork(Work.CLING);
                if(++timer<40+random.nextInt(60)) return;
                down();
            }
            case DEN->{
                if(den!=null&&cling.onColumn(den)) {
                    var state=level().getBlockState(den);
                    if(TreeHollowBlock.vacant(state)||state.getBlock() instanceof TreeHollowBlock&&state.getValue(TreeHollowBlock.HELD).store()) {
                        if(cling.face()!=state.getValue(TreeHollowBlock.FACING)) {
                            if(!cling.turning()&&!cling.turnTo(level(),state.getValue(TreeHollowBlock.FACING))) {den=null;down();}
                            return;
                        }
                        if(cling.turning()) return;
                        enterDen();
                        return;
                    }
                }
                den=null;down();
            }
            case RAID->{
                if(raid==null||!(level() instanceof ServerLevel server)) {raid=null;down();return;}
                if(!canChangeWoodland()) {
                    org.realisticworldgen.fabric.mob.Spots.Claims.of(server).release(raid,org.realisticworldgen.fabric.mob.EggRaidGoal.CLAIM,getUUID());
                    raid=null;down();return;
                }
                setWork(Work.CLING);
                // Not within reach of the nest from the bark: the tree was no way to it, and it gives the raid up.
                if(position().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(raid))>9) {
                    nextRaid=server.getGameTime()+400;
                    org.realisticworldgen.fabric.mob.Spots.Claims.of(server).release(raid,org.realisticworldgen.fabric.mob.EggRaidGoal.CLAIM,getUUID());
                    raid=null;down();return;
                }
                if(++timer<RAID_TICKS) return;
                boolean took=org.realisticworldgen.fabric.mob.EggRaidGoal.raid(this,org.realisticworldgen.fabric.mob.EggRaidGoal.Raider.SQUIRREL,raid);
                nextRaid=server.getGameTime()+(took?org.realisticworldgen.fabric.mob.EggRaidGoal.SATIATED:400);
                if(took) {fed=FED/2;mind().ate(blockPosition(),.3F);}
                org.realisticworldgen.fabric.mob.Spots.Claims.of(server).release(raid,org.realisticworldgen.fabric.mob.EggRaidGoal.CLAIM,getUUID());
                raid=null;down();
            }
            case HOARD->{
                if(den!=null&&cling.onColumn(den)&&canChangeWoodland()&&level() instanceof ServerLevel server) {
                    var state=server.getBlockState(den);
                    if(state.getBlock() instanceof TreeHollowBlock) {
                        if(cling.face()!=state.getValue(TreeHollowBlock.FACING)) {
                            if(!cling.turning()&&!cling.turnTo(server,state.getValue(TreeHollowBlock.FACING))) down();
                            return;
                        }
                        setWork(Work.CLING);
                        if(++timer<HOARD_TICKS) return;
                        var held=state.getValue(TreeHollowBlock.HELD);
                        // Over an old bed of chips or the tree's own litter as readily as into an empty hole: a squirrel
                        // lines its larder with whatever is in there.
                        if(hoard(held,state.getValue(TreeHollowBlock.SPECIES),carrying(),
                                next->server.setBlock(den,state.setValue(TreeHollowBlock.HELD,next),3))) setCarrying(null);
                    }
                }
                down();
            }
            default->{
                setWork(Work.CLING);
                if(++timer<30+random.nextInt(50)) return;
                down();
            }
        }
    }
    private void down() {
        errand=errand==Errand.GATHER||errand==Errand.HOARD||errand==Errand.DEN||errand==Errand.RAID?Errand.NONE:errand;
        climbTo=cling.y()-40;
        timer=0;
    }
    /** SCOLDING: pressed to the bark on the far side, chattering, the tail flicking with every call. */
    private void scolding() {
        setWork(Work.SCOLD);
        entityData.set(DOWN,false);
        setPhase(tickCount%5,5);
        if(--chatter<=0) {
            chatter=52+random.nextInt(49);
            playSound(AtmosphereContent.voice("squirrel","chatter"),.55F,.95F+random.nextFloat()*.15F);
        }
    }

    // ---------------------------------------------------------------- the canopy

    /** Off the top of the trunk and onto a leaf top, if there is one within a leap. */
    private boolean tryCanopy() {
        var from=cling.trunk();
        for(int k=0;k<10;k++) {
            var at=from.offset(random.nextInt(7)-3,random.nextInt(4)-1,random.nextInt(7)-3);
            if(!perch(at)) continue;
            cling.release();
            leapTo(Vec3.atBottomCenterOf(at),false,null,null);
            hops=2+random.nextInt(4);
            return true;
        }
        return false;
    }
    /** A leaf top it can land on: air over leaves, with room above. */
    private boolean perch(BlockPos at) {
        return ready(at)&&level().getBlockState(at.below()).is(BlockTags.LEAVES)&&level().getBlockState(at).isAir()&&level().getBlockState(at.above()).isAir();
    }
    private void leapTo(Vec3 to,boolean toBark,BlockPos trunk,Direction face) {
        leapFrom=position();leapLast=leapFrom;leapTo=to;leapToBark=toBark;leapTrunk=trunk;leapFace=face;
        double span=leapFrom.distanceTo(to);
        leapTicks=Math.clamp((int)Math.round(span*3.2),5,14);leapT=0;
        setWork(Work.LEAP);
        playSound(net.minecraft.sounds.SoundEvents.AZALEA_LEAVES.stepSound().orElseThrow().value(),.4F,1.4F);
    }
    /** A LEAP: a real arc, steered tick by tick and stopped by whatever it hits. */
    private void leaping() {
        leapT++;
        float t=leapT/(float)leapTicks;
        double arc=Math.max(.6,Math.abs(leapTo.y-leapFrom.y)*.5+.5);
        var want=leapFrom.lerp(leapTo,t).add(0,Math.sin(t*Math.PI)*arc,0);
        move(MoverType.SELF,want.subtract(position()));
        leapLast=position();
        setPhase(leapT,leapTicks);
        var travel=leapTo.subtract(leapFrom);
        if(travel.horizontalDistanceSqr()>1e-4) {
            float yaw=(float)(Mth.atan2(travel.z,travel.x)*Mth.RAD_TO_DEG)-90;
            setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        }
        if(leapT<leapTicks) return;
        leapTicks=0;
        if(leapToBark&&leapTrunk!=null) {
            cling.attach(leapTrunk,leapFace,leapTo.y);
            if(cling.holds(level(),cling.y())) {errand=Errand.CANOPY;climbTo=cling.y()-40;entityData.set(DOWN,true);return;}
            cling.release();
        }
        // On a leaf top: another leap through the canopy, or back to a trunk and down.
        setWork(Work.FREEZE);
        if(--hops>0) {
            var here=blockPosition();
            for(int k=0;k<10;k++) {
                var at=here.offset(random.nextInt(7)-3,random.nextInt(3)-1,random.nextInt(7)-3);
                if(!perch(at)||at.equals(here)) continue;
                leapTo(Vec3.atBottomCenterOf(at),false,null,null);
                return;
            }
        }
        // Back to the bark: a trunk within a leap, with room on a face below the leaves.
        var here=blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) for(int dy=-1;dy>=-5;dy--) {
            cursor.set(here.getX()+dx,here.getY()+dy,here.getZ()+dz);
            if(dy==-1&&!ready(cursor)) break; // All five heights share this column.
            if(!Hollows.trunk(level().getBlockState(cursor))) continue;
            var face=Hollows.awayFrom(level(),cursor,position().add(dx*-4,0,dz*-4));
            if(face==null) continue;
            var spot=Hollows.onFace(cursor.immutable(),face,HALF,cursor.getY()+.5-getBbHeight()*.5);
            leapTo(spot,true,cursor.immutable(),face);
            // The gathered nut comes from the canopy it has just been through.
            if(errand==Errand.GATHER) {
                var wood=Wood.of(level().getBlockState(cursor));
                if(wood!=null&&wood.nut()!=null) setCarrying(wood.nut());
            }
            return;
        }
        // No trunk within a leap: it drops off the canopy the way it would off a branch, and lands on its feet.
        errand=Errand.NONE;
        setWork(Work.SIT);
    }

    // ---------------------------------------------------------------- the den

    private void enterDen() {
        cling.release();
        inDen=true;
        if(den!=null) mind().shelterAt(den);
        // Told to the wood, so a sugar glider colony or another squirrel is refused it while it is here.
        if(den!=null) org.realisticworldgen.fabric.wood.WoodIndex.tenants(level(),den,1);
        setWork(Work.DEN);
        playSound(AtmosphereContent.voice("squirrel","squeak"),.3F,1.2F);
    }
    /** IN THE DEN, with its face in the opening. It comes out in the morning when the rain has stopped -- or when the
     *  hollow is broken out from under it. */
    private void denning() {
        var state=den==null?null:level().getBlockState(den);
        if(state==null||!(state.getBlock() instanceof TreeHollowBlock)) {inDen=false;den=null;setWork(Work.SIT);return;}
        setWork(Work.DEN);
        var facing=state.getValue(TreeHollowBlock.FACING);
        var mouth=TreeHollowBlock.mouth(den,state);
        setPos(mouth.x-facing.getStepX()*.34,den.getY()+TreeHollowBlock.floor(state),mouth.z-facing.getStepZ()*.34);
        setDeltaMovement(Vec3.ZERO);
        float yaw=facing.toYRot();
        setYRot(yaw);yBodyRot=yaw;
        // Its face comes forward to look when something is near.
        setPhase(threat!=null?100:0,100);
        // Hungry in its den with a store beside it: it eats from the store.
        if(fed<=0&&state.getValue(TreeHollowBlock.HELD).store()&&level() instanceof ServerLevel server&&random.nextInt(200)==0) {
            if(!canChangeWoodland()||TreeHollowBlock.empty(server,den,state)) fed=FED;
        }
        if(level().isBrightOutside()&&!PlanetGlobalWeather.precipitatingOver(level(),blockPosition())&&random.nextInt(40)==0) {
            inDen=false;
            org.realisticworldgen.fabric.wood.WoodIndex.tenants(level(),den,0);
            cling.attach(den,facing,cling.feetAt(den));
            if(!cling.holds(level(),cling.y())) {cling.release();return;}
            errand=Errand.NONE;climbTo=cling.y()-40;
            entityData.set(DOWN,true);
        }
    }
    /** Its den: the one it has, if it still stands and is still free, or the nearest free hollow it can find. */
    private BlockPos den() {
        if(den!=null) {
            if(!ready(den)) return null; // Keep the remembered hollow until we can check it.
            var state=level().getBlockState(den);
            if(state.getBlock() instanceof TreeHollowBlock&&state.getValue(TreeHollowBlock.HELD).eggs()==0) return den;
            den=null;
        }
        if(random.nextInt(4)!=0) return null;
        den=Hollows.den(level(),blockPosition(),Hollows.DEN_LOOK,this::free);
        return den;
    }
    /** Whether its den has room for a store: nothing in it anybody is keeping. */
    private boolean stored(BlockPos hollow) {
        var state=level().getBlockState(hollow);
        return state.getBlock() instanceof TreeHollowBlock&&room(state.getValue(TreeHollowBlock.HELD),state.getValue(TreeHollowBlock.SPECIES));
    }
    private static boolean room(TreeHollowBlock.Held held,BirdEggs.Species species) {
        return held.room()&&!held.kept(species);
    }
    /** Recheck at the end of the climb. The nut leaves the mouth only after the write succeeds. */
    static boolean hoard(TreeHollowBlock.Held held,BirdEggs.Species species,Wood.Nut nut,
                         java.util.function.Predicate<TreeHollowBlock.Held> put) {
        return nut!=null&&room(held,species)&&put.test(nut==Wood.Nut.ACORN?TreeHollowBlock.Held.NUTS:TreeHollowBlock.Held.CONES);
    }
    /** A hollow no other squirrel calls its den. */
    private boolean free(BlockPos hollow) {
        if(org.realisticworldgen.fabric.wood.WoodIndex.tenants(level(),hollow)>0) return false;
        for(var other:level().getEntitiesOfClass(Squirrel.class,getBoundingBox().inflate(Hollows.DEN_LOOK*2)))
            if(other!=this&&hollow.equals(other.den)) return false;
        return true;
    }
    /** BN-10. The nest a squirrel will climb to for an egg, or null: the ledger's nests within reach that EggRaidGoal's rules
     *  allow it (tree nests only, no sitting parent, not raided today), that it can climb to, and that no other raider holds. */
    private BlockPos raidNest() {
        if(!(level() instanceof ServerLevel server)) return null;
        var hits=org.realisticworldgen.fabric.bird.NestLedger.nearLive(server,blockPosition(),org.realisticworldgen.fabric.mob.EggRaidGoal.RANGE);
        if(hits.isEmpty()) return null;
        var claims=org.realisticworldgen.fabric.mob.Spots.Claims.of(server);
        long now=server.getGameTime();
        var pick=org.realisticworldgen.fabric.mob.EggRaidGoal.choose(org.realisticworldgen.fabric.mob.EggRaidGoal.Raider.SQUIRREL,hits,
                blockPosition(),server::getBlockState,p->org.realisticworldgen.fabric.mob.EggRaidGoal.parentSitting(server,p),now,random,
                p->trunkOf(p)!=null&&claims.free(p,org.realisticworldgen.fabric.mob.EggRaidGoal.CLAIM,getUUID(),1,now));
        if(pick==null||!claims.claim(pick,org.realisticworldgen.fabric.mob.EggRaidGoal.CLAIM,getUUID(),1,now)) return null;
        return pick;
    }
    /** The base of the trunk a nest is in or beside (below it, or at one of its four sides), or null. */
    private BlockPos trunkOf(BlockPos nest) {
        var base=Hollows.base(level(),nest);
        if(base==null) base=Hollows.base(level(),nest.below());
        for(var side:Direction.Plane.HORIZONTAL) if(base==null) base=Hollows.base(level(),nest.relative(side));
        return base;
    }
    private BlockPos trunkFor(BlockPos nest) {var base=trunkOf(nest);return base==null?nest:base;}
    /** The trunk block a hollow is in, which is what the squirrel runs to and climbs. */
    private BlockPos trunkUnder(BlockPos hollow) {
        var base=Hollows.base(level(),hollow);
        return base==null?hollow:base;
    }

    // ---------------------------------------------------------------- finding things

    private BlockPos nearestTrunk(int reach) {
        var from=blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=reach;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            var chunk=level().getChunkSource().getChunkNow((from.getX()+dx)>>4,(from.getZ()+dz)>>4);
            if(chunk==null) continue;
            for(int dy=-1;dy<=2;dy++) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                if(!Hollows.trunk(chunk.getBlockState(cursor))) continue;
                var base=Hollows.base(level(),cursor);
                if(base!=null&&Hollows.height(level(),base)>=Hollows.TRUNK_LEAST&&Hollows.openFace(level(),base)!=null) return base;
            }
        }
        return null;
    }
    /** A tree that bears what it caches, with a crown on it. */
    private BlockPos nutTree() {
        boolean closeFirst=!isBaby()&&fed<=0;
        if(closeFirst) {
            var close=besideTrunk(blockPosition(),this::nutBaseAt);
            if(close!=null) return close;
        }
        var cursor=new BlockPos.MutableBlockPos();
        for(int k=closeFirst?1:0;k<20;k++) {
            int x=getBlockX()+random.nextInt(29)-14,z=getBlockZ()+random.nextInt(29)-14;
            if(!level().isLoaded(cursor.set(x,getBlockY(),z))) continue;
            var trunk=Hollows.trunkNear(level(),cursor,x,getBlockY(),z);
            if(trunk!=null) {
                var base=nutBaseAt(trunk);
                if(base!=null) return base;
            }
        }
        return null;
    }
    /** Trade one random 17-block vertical probe for the eight neighbours at foot and head height. */
    static BlockPos besideTrunk(BlockPos here,Function<BlockPos,BlockPos> check) {
        for(var cell:BlockPos.spiralAround(here,1,Direction.EAST,Direction.SOUTH)) {
            if(cell.equals(here)) continue;
            var base=check.apply(cell);
            if(base==null) base=check.apply(cell.above());
            if(base!=null) return base;
        }
        return null;
    }
    private BlockPos nutBaseAt(BlockPos trunk) {
        if(!level().isLoaded(trunk)) return null;
        var state=level().getBlockState(trunk);
        if(!Hollows.trunk(state)) return null;
        var wood=Wood.of(state);
        if(wood==null||wood.nut()==null) return null;
        var base=Hollows.base(level(),trunk);
        if(base==null||missed.skip(base,tickCount)
                ||Hollows.height(level(),base)<Hollows.TRUNK_LEAST||Hollows.openFace(level(),base)==null) return null;
        return Hollows.dying(level(),base)?null:base.immutable();
    }
    /** A WIDE SCATTER: a patch of earth well out from here, in a fresh direction, and clear of the caches it remembers. */
    private BlockPos scatter() {
        for(int k=0;k<12;k++) {
            double angle=random.nextDouble()*Math.PI*2;
            int r=SCATTER_LEAST+random.nextInt(SCATTER_MOST-SCATTER_LEAST+1);
            int x=getBlockX()+(int)Math.round(Math.cos(angle)*r),z=getBlockZ()+(int)Math.round(Math.sin(angle)*r);
            if(!level().isLoaded(new BlockPos(x,getBlockY(),z))) continue;
            for(int y=getBlockY()+3;y>=getBlockY()-4;y--) {
                var at=new BlockPos(x,y,z);
                if(!NutCacheBlock.soil(level(),at.below())||!level().getBlockState(at).isAir()) continue;
                boolean clear=true;
                for(var c:caches) if(c.closerThan(at,CACHE_APART)) {clear=false;break;}
                if(clear) return at;
                break;
            }
        }
        return null;
    }
    /** A cache in the ground nearby, anybody's. */
    private BlockPos pilferable() {
        var from=blockPosition();
        var p=new BlockPos.MutableBlockPos();
        for(int z=-6;z<=6;z++) for(int x=-6;x<=6;x++) {
            p.setWithOffset(from,x,-2,z);
            if(!level().isLoaded(p)) continue;
            for(int y=-2;y<=2;y++,p.move(Direction.UP)) {
                if(level().getBlockState(p).is(WoodlandContent.NUT_CACHE)&&!missed.skip(p,tickCount)) return p.immutable();
            }
        }
        return null;
    }
    /** ITS STUMP: the top of a short trunk or a fallen log, which it keeps for good once it has found one. */
    private BlockPos stump() {
        if(stump!=null&&level().isLoaded(stump)&&level().getBlockState(stump).is(BlockTags.LOGS)&&level().getBlockState(stump.above()).isAir()) return stump;
        stump=null;
        var from=blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int k=0;k<24&&stump==null;k++) {
            cursor.set(from.getX()+random.nextInt(25)-12,from.getY()+2,from.getZ()+random.nextInt(25)-12);
            if(!level().isLoaded(cursor)) continue;
            for(int dy=0;dy<5;dy++,cursor.move(Direction.DOWN)) {
                var state=level().getBlockState(cursor);
                if(!state.is(BlockTags.LOGS)) continue;
                if(!level().getBlockState(cursor.above()).isAir()) break;
                var under=level().getBlockState(cursor.below());
                var under2=level().getBlockState(cursor.below(2));
                boolean low=under.isSolid()&&!under.is(BlockTags.LOGS)||under.is(BlockTags.LOGS)&&under2.isSolid()&&!under2.is(BlockTags.LOGS);
                if(low) stump=cursor.immutable();
                break;
            }
        }
        return stump;
    }
    @Override public BlockPos kept() {return den;}
    @Override public void keep(BlockPos pos) {den=pos;}
    /** The caches it remembers, for a test or a report. */
    public java.util.Collection<BlockPos> remembered() {return java.util.Collections.unmodifiableCollection(caches);}

    // ---------------------------------------------------------------- the client's easing

    private void ease() {
        barkO=bark;headDownO=headDown;sitO=sit;flickO=flick;leapO=leap;digO=dig;chewO=chew;runO=run;denO=denning;scoldO=scold;
        var state=working();
        boolean onBark=state==Work.CLIMB||state==Work.CLING||state==Work.SCOLD;
        bark=approach(bark,onBark?1:0,.25F);
        headDown=approach(headDown,onBark&&headDown()?1:0,.2F);
        sit=approach(sit,state==Work.FREEZE||state==Work.EAT||state==Work.STRIP||state==Work.SIT||state==Work.SNIFF?1:0,.22F);
        leap=state==Work.LEAP?phase():approach(leap,0,.3F);
        dig=approach(dig,state==Work.DIG?1:0,.25F);
        chew=approach(chew,state==Work.EAT||state==Work.STRIP?1:0,.2F);
        run=approach(run,state==Work.RUN||state==Work.CLIMB?1:0,.35F);
        denning=approach(denning,state==Work.DEN?1:0,.3F);
        scold=approach(scold,state==Work.SCOLD?1:0,.25F);
        // THE FLICK is a jerk and a slow settle: up fast when it stops or calls, and down over a few frames.
        boolean jerk=(state==Work.FREEZE&&random.nextInt(18)==0)||(state==Work.SCOLD&&phase()<.05F)||(state==Work.SIT&&random.nextInt(60)==0);
        flick=jerk?1:approach(flick,0,.12F);
    }
    private static float approach(float value,float target,float rate) {
        return Math.clamp(value+Math.clamp(target-value,-rate,rate),Math.min(value,target),Math.max(value,target));
    }

    // ---------------------------------------------------------------- physics and the rest

    /** R433. Held by its own movement, answered on either side: the server's state there, what it sent here. */
    private boolean held(int bit) {
        if(level().isClientSide()) return (entityData.get(HELD)&bit)!=0;
        return switch(bit) {case 1->cling.on();case 2->inDen;default->leapTicks>0;};
    }
    @Override public void travel(Vec3 input) {
        if(held(1)||held(2)||held(4)) return;
        super.travel(input);
    }
    @Override protected double getDefaultGravity() {return held(1)||held(2)||held(4)?0:.08;}
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return false;}
    @Override public boolean isPushable() {return !CompanionShoulder.riding(this)&&!held(1)&&!held(2);}
    @Override public boolean isInWall() {return !held(2)&&!held(1)&&super.isInWall();}

    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        boolean hurt=super.hurtServer(level,source,damage);
        if(hurt&&isAlive()&&!WildCompanions.bonded(this)&&!WildCompanions.eating(this)) {
            // The normal hurt event already plays on impact. Keep the den squeak separate.
            if(inDen&&den!=null) {inDen=false;}
            if(!cling.on()) {
                var trunk=nearestTrunk(TREE_RUN);
                if(trunk!=null) {errand=Errand.NONE;start(Errand.FLEE,trunk,FLEE);}
            }
        }
        return hurt;
    }
    @Override public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Fed",fed);
        output.putByte("Carry",entityData.get(CARRY));
        Woodpecker.put(output,"Den",den);
        Woodpecker.put(output,"Stump",stump);
        output.putInt("Caches",caches.size());
        int i=0;
        for(var c:caches) Woodpecker.put(output,"Cache"+(i++),c);
        mind().save(output);
    }
    @Override public void readAdditionalSaveData(ValueInput input) {
        restoredLocalCoat = true;
        super.readAdditionalSaveData(input);
        fed=input.getIntOr("Fed",FED);
        entityData.set(CARRY,input.getByteOr("Carry",(byte)0));
        den=Woodpecker.get(input,"Den");
        stump=Woodpecker.get(input,"Stump");
        caches.clear();
        int n=input.getIntOr("Caches",0);
        for(int i=0;i<n&&i<REMEMBERS;i++) {var c=Woodpecker.get(input,"Cache"+i);if(c!=null) caches.addLast(c);}
        inDen=false;cling.release();leapTicks=0;errand=Errand.NONE;
        mind().load(input);
        setWork(Work.SIT);
    }

    @Override protected SoundEvent getAmbientSound() {
        if(inDen) return null;
        return working()==Work.SCOLD?null:AtmosphereContent.voice("squirrel","chatter");
    }
    @Override public int getAmbientSoundInterval() {return 400;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return AtmosphereContent.voice("squirrel","hurt");}
    @Override protected SoundEvent getDeathSound() {return AtmosphereContent.voice("squirrel","death");}
    /** Claws on bark and on leaf litter: a patter, not a tread. */
    @Override protected void playStepSound(BlockPos pos,BlockState state) {
        playSound(AtmosphereContent.voice("squirrel","step"),.12F,1.1F+random.nextFloat()*.3F);
    }
    @Override protected float getSoundVolume() {return .6F;}
    @Override public float getVoicePitch() {return isBaby()?1.17F:1F+random.nextFloat()*.07F;}
    @Override protected Entity.MovementEmission getMovementEmission() {return Entity.MovementEmission.EVENTS;}
}
