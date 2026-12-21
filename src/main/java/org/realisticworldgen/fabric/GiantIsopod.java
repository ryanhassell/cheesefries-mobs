package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import org.realisticworldgen.fabric.mob.GatherGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.WithdrawGoal;

/** R293. The giant isopod of the deep sea floor: round the brine pools of R217, the hydrothermal fields of R216 and the
 *  cold seeps that are the pools' own mussel beds.
 *
 *  <h2>A woodlouse the size of a cat, walking</h2>
 *  Everything about it is slow. It walks -- it does not swim, at all; a real one that leaves the bottom is tumbling
 *  rather than moving -- on fourteen short flat legs under a back of seven overlapping plates, at about a third of the
 *  speed of a crab, over ground a player will only ever see with a light in his hand. The silhouette is the plates: a
 *  segmented back that tapers at both ends, wider than it is tall, with the legs hidden under it from the side and the
 *  two long antennae out in front sweeping the floor, because an animal in permanent dark leads with its feelers.
 *
 *  <h2>The three things it does</h2>
 *  <ul>
 *  <li><b>Walks the floor.</b> Slowly, without going anywhere in particular, which is what a scavenger waiting for
 *      something to die does with its time.</li>
 *  <li><b>Gathers where there is something dead</b> ({@link GatherGoal}). This is the animal: they converge. A dozen
 *      spread over a hundred metres of floor all turn at once and arrive, and stay, and a player who has seen that
 *      happen has seen the only reason the deep floor is ever crowded.</li>
 *  <li><b>Curls into a ball when it is STRUCK</b> -- struck, not approached, which is why it uses
 *      {@link WithdrawGoal}'s struck mode and not its ordinary one. It will sit in the open beside a player all day.
 *      Hit it once and it rolls up, takes {@link #SHUT} of the damage while it is shut, and stays shut until whatever
 *      hit it has gone and stayed gone -- so clubbing one is slow, and waiting it out is the only quick way.</li>
 *  </ul>
 *
 *  <h2>What it gathers at (R293, R319, R311)</h2>
 *  R293's "gathers where there is something dead", in two forms, both through {@link GatherGoal}. A WHALE FALL within
 *  reach ({@link WhaleFallBlocks#nearestFall}), which draws every isopod near it and holds them as long as flesh or bone
 *  stands. And DROPPED FOOD: the meat a death drops (R311), or anything with a food component a player lets go of,
 *  draws every isopod within {@link GatherGoal#REACH} blocks and is eaten one item at a time, the stack despawning on
 *  vanilla's own item clock -- drop a raw cod over a brine pool and watch the floor converge on it.
 *
 *  <h2>R302, the use</h2>
 *  It is food, and it is the deep sea's own: a plate of white meat under the shell, {@link DeepFloorLife#RAW_ISOPOD}
 *  and {@link DeepFloorLife#COOKED_ISOPOD}, cooked worth as much as a steak. It is not easy food -- it lives under
 *  forty metres of water on the far side of a brine pool -- and the curl means a careless player needs several blows
 *  for one animal. */
public final class GiantIsopod extends PathfinderMob implements Mind.Holder,MobBehaviour.Withdraws,MobBehaviour.Alarmable,MobBehaviour.Busy {
    /** The share of a blow a curled isopod takes: the shell is armour and armour is the whole of its answer. */
    public static final float SHUT=.35F;
    /** How close something has to be to keep it shut, and how long it stays shut after that has gone. */
    public static final double FRIGHTENED=7;
    public static final int HOLD=260;
    /** How fast it walks, as a share of an ordinary animal's: a third, and it looks like it. */
    public static final double WALK=.55;

    private static final EntityDataAccessor<Boolean> CURLED=SynchedEntityData.defineId(GiantIsopod.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ALARMED=SynchedEntityData.defineId(GiantIsopod.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DOING=SynchedEntityData.defineId(GiantIsopod.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> PHASE=SynchedEntityData.defineId(GiantIsopod.class,EntityDataSerializers.FLOAT);

    private WithdrawGoal curl;
    /** Client only: how far into the curl it is, 0 flat to 1 a closed ball, now and last tick. */
    public float curled,curledO;
    private final IsopodEdge edge;

    public float probing(boolean positiveX,float partialTicks) {
        return edge==null?0:edge.pose(positiveX,partialTicks);
    }

    /** R433. What it knows, wants and fears ({@link Mind}): made on first asking, because the goals that read it are
     *  built inside the Mob constructor, before this class's own fields are. Server-side only in use. */
    private Mind mind;
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.GIANT_ISOPOD,random);return mind;}
    @Override public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return org.realisticworldgen.fabric.mob.WaterSpawn.fits(this,level);
    }

    public GiantIsopod(EntityType<? extends GiantIsopod> type,Level level) {
        super(type,level);
        edge=level.isClientSide()?new IsopodEdge():null;
        // It WALKS the sea floor. Water costs it nothing to path through and it never floats: an isopod that bobbed up
        // off the bottom would be an isopod that had stopped being one.
        setPathfindingMalus(PathType.WATER,0);
        setPathfindingMalus(PathType.WATER_BORDER,0);
        getNavigation().setCanFloat(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,10.0)
                .add(Attributes.MOVEMENT_SPEED,.12)
                .add(Attributes.KNOCKBACK_RESISTANCE,.6)
                .add(Attributes.STEP_HEIGHT,1.0);
    }
    /** R349. It WALKS THE FLOOR, and under vanilla's water travel it could not: two hundredths of push scaled by a
     *  walking speed of a tenth left it a thousandth of a block a tick on the sea bed, sent anywhere or not, so it never
     *  reached a whale fall. Its walking push against heavy water, weighed onto the floor (SwimControl.walkUnderwater). */
    @Override protected void travelInWater(net.minecraft.world.phys.Vec3 input,double gravity,boolean falling,double oldY) {
        org.realisticworldgen.fabric.mob.SwimControl.walkUnderwater(this,input);
    }
    @Override public boolean canBreatheUnderwater() {return true;}
    /** Nothing in the water pushes it about: a current that shoved this animal off its feet would undo the one thing it
     *  does, which is stand on the floor. */
    @Override public boolean isPushedByFluid() {return false;}
    @Override public boolean isPushable() {return !withdrawn();}

    @Override protected void registerGoals() {
        // R433: its mind: it stops and holds still at what it feels in the dark before the plates close.
        Minds.wire(this,mind(),goalSelector).wary(1,WALK*1.2,null);
        curl=new WithdrawGoal(this,FRIGHTENED,HOLD,MobBehaviour.A_BODY_COMING,true);
        goalSelector.addGoal(0,curl);
        goalSelector.addGoal(2,new GatherGoal(this,WALK));
        goalSelector.addGoal(4,new RandomStrollGoal(this,WALK*.6,140));
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(CURLED,false);
        data.define(ALARMED,false);
        data.define(DOING,(byte)MobBehaviour.Doing.IDLE.ordinal());
        data.define(PHASE,0F);
    }
    @Override public void setWithdrawn(boolean withdrawn) {entityData.set(CURLED,withdrawn);}
    @Override public boolean withdrawn() {return entityData.get(CURLED);}
    @Override public void setAlarm(boolean alarmed) {entityData.set(ALARMED,alarmed);}
    @Override public boolean alarmed() {return entityData.get(ALARMED);}
    @Override public void setDoing(MobBehaviour.Doing doing) {
        if(doing()!=doing) entityData.set(DOING,(byte)doing.ordinal());
    }
    @Override public MobBehaviour.Doing doing() {
        return MobBehaviour.Doing.values()[Math.clamp(entityData.get(DOING),(byte)0,(byte)(MobBehaviour.Doing.values().length-1))];
    }
    @Override public void setDoingPhase(float phase) {entityData.set(PHASE,phase);}
    public float phase() {return entityData.get(PHASE);}
    /** Whether it is standing at something dead, which the model draws it stooped over. */
    public boolean gathering() {return doing()==MobBehaviour.Doing.SCAVENGE&&phase()>0;}

    /** The coarse gate is the brine-pool biome and vanilla's deep oceans; the fine one is {@link MobSpawns}, which asks
     *  the model whether this column is the deep floor of a brine pool or a vent field. Off a planet of this mod the
     *  rule cannot be answered and nothing spawns, which is R202's cause being the point rather than a decoration. */
    public static boolean checkSpawnRules(EntityType<GiantIsopod> type,LevelAccessor level,EntitySpawnReason reason,
                                          BlockPos pos,RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        // On the FLOOR, not in the water column over it. Vanilla's in-water placement will offer any block of the sea,
        // and an isopod is an animal that has never in its life been off the bottom.
        if(!level.getBlockState(pos.below()).isSolid()) return false;
        return MobSpawns.onIsopodFloor(level,pos);
    }

    /** R293's own clause: struck, it curls. The blow lands first -- a curl is not a dodge -- and then the goal shuts it
     *  for as long as anything is still near. While it is shut the shell takes most of the blow. */
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        boolean shut=withdrawn();
        if(!super.hurtServer(level,source,shut?amount*SHUT:amount)) return false;
        if(curl!=null) curl.strike();
        return true;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            ease();
            edge.tick(level(),position(),yBodyRot,tickCount+getId(),
                    curled==0&&!withdrawn()&&!alarmed()&&hurtTime==0&&isAlive()&&isInWater()
                    &&!isNoAi()&&!isPassenger()&&!isVehicle()&&getScale()==1&&entityData.get(DOING)==MobBehaviour.Doing.IDLE.ordinal());
            return;
        }
        if(!isLocalInstanceAuthoritative()||!withdrawn()) return;
        // Shut: nothing at all. No path, no facing, no drift. It is a stone on the floor until the goal lets it out.
        setDeltaMovement(getDeltaMovement().multiply(.1,1,.1));
    }
    /** The client eases the curl, so the plates close over about half a second instead of the animal snapping into a
     *  ball between two frames. Closing is quicker than opening, because it is. */
    private void ease() {
        curledO=curled;
        float want=withdrawn()?1:0;
        curled=Math.clamp(curled+Math.clamp(want-curled,-.055F,.14F),0,1);
    }

    @Override protected SoundEvent getAmbientSound() {return null;}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return WildlifeSounds.GIANT_ISOPOD_HURT;}
    @Override protected SoundEvent getDeathSound() {return WildlifeSounds.GIANT_ISOPOD_DEATH;}
    @Override protected void playStepSound(BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {}
    /** A few at a time on one patch of floor, which is what makes the convergence at a body worth watching. */
    @Override public int getMaxSpawnClusterSize() {return 3;}
}
