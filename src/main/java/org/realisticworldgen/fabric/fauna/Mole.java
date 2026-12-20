package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.Minds;

/** SMALL FAUNA 2.6 (SF2-12). The mole that SURFACES. It is rare (the stock's mole row: one look in thirty, at night or in rain, and only
 *  where a molehill stands) and it is brief: it pops out of a hill in a spray of dirt, shuffles 2 to 5 blocks on its spade hands sniffing,
 *  and digs back in within {@link MoleMoves#HARD_LIMIT} ticks ({@link MoleMoves.Cycle}). A hurt, or a player within three blocks, and it digs in
 *  at once. Underground there is NO mole: the hills are laid by {@link MoleWorks} without an entity.
 *
 *  It eats nothing in the mod and nothing hunts it. A stocked mole is not persistent and is never written to a chunk; one that something asked
 *  to stay (a name tag) does not dig in by the clock and is saved.
 *
 *  THE RENDER CONTRACT (2.3 and 2.6): {@link #individual()}, {@link #inWater()}, {@link #swim()}, {@link #flee()} (the dig), and
 *  {@link #surface()} (0..1 popping out), {@link #paddle()} (the shuffle phase, 0..1 round per stride) and {@link #dig()} (0..1 over 20
 *  ticks, nose down). All synced; none eased here (the renderer eases). */
public final class Mole extends PathfinderMob implements Mind.Holder,SmallFauna {
    private static final EntityDataAccessor<Byte> SURFACE=SynchedEntityData.defineId(Mole.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DIG=SynchedEntityData.defineId(Mole.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PADDLE=SynchedEntityData.defineId(Mole.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=4,MOVEMENT_SPEED=.1;

    /** How a leg of the shuffle is walked: the navigation in the game, a stand-in in a test. */
    public interface Mover {
        /** Starts a leg; false if it could not. */
        boolean start(double x,double y,double z,double speed);
        boolean moving();
        void stop();
    }

    private boolean stocked;
    private Mind mind;
    private MoleMoves.Cycle cycle;
    private boolean popped,frightened;
    private int sniff;
    private double lastX=Double.NaN,lastZ=Double.NaN,stride;
    private Mover mover=new Mover() {
        @Override public boolean start(double x,double y,double z,double speed) {return getNavigation().moveTo(x,y,z,speed);}
        @Override public boolean moving() {return !getNavigation().isDone();}
        @Override public void stop() {getNavigation().stop();}
    };

    public Mole(EntityType<? extends Mole> type,Level level) {
        super(type,level);
        getNavigation().setCanFloat(false);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,MOVEMENT_SPEED);
    }
    /** Made on first asking: the goals that read it are built inside the {@code Mob} constructor, before this class's fields. */
    @Override public Mind mind() {if(mind==null) mind=new Mind(Minds.MOLE,random);return mind;}
    public MoleMoves.Cycle cycle() {if(cycle==null) cycle=new MoleMoves.Cycle(random);return cycle;}
    void mover(Mover mover) {this.mover=mover;}

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SURFACE,(byte)0);
        data.define(DIG,(byte)0);
        data.define(PADDLE,(byte)0);
    }
    @Override protected void registerGoals() {
        Minds.wire(this,mind(),goalSelector);
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }

    // ---------------------------------------------------------------- the render contract

    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}
    public boolean inWater() {return isInWater();}
    /** 0..1: the speed of the walk cycle. */
    public float swim() {return Math.clamp((float)getDeltaMovement().horizontalDistance()/.1F,0F,1F);}
    /** 0..1: the common "flee" of 2.3 is the dig. */
    public float flee() {return dig();}
    /** 0..1: popping out of the hill. */
    public float surface() {return entityData.get(SURFACE)/100F;}
    /** 0..1: the shuffle phase, once round per stride. */
    public float paddle() {return (entityData.get(PADDLE)&0xFF)/255F;}
    /** 0..1: through the dig, nose down. */
    public float dig() {return entityData.get(DIG)/100F;}

    private void sync(EntityDataAccessor<Byte> key,byte value) {
        if(entityData.get(key)!=value) entityData.set(key,value);
    }

    // ---------------------------------------------------------------- the surfacing

    /** Something made it dig in: a hurt, a test. */
    public void frighten() {frightened=true;}

    private boolean playerNear() {
        return level().getNearestPlayer(getX(),getY(),getZ(),MoleMoves.FRIGHT,EntitySelector.NO_SPECTATORS)!=null;
    }

    private void puff(int count) {
        if(level() instanceof ServerLevel server)
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.DIRT.defaultBlockState()),getX(),getY()+.1,getZ(),
                    count,.15,.1,.15,.05);
    }

    /** One tick of the mole's day, server side: the clock, the fright, the shuffle, the dig. A test drives it by hand. */
    void cycleTick() {
        var c=cycle();
        boolean stay=SmallFaunaStock.persistent(this);
        if(!popped) {popped=true;puff(12);}
        var before=c.phase();
        c.tick(!stay&&(frightened||playerNear()),stay);
        var now=c.phase();
        double moved=Double.isNaN(lastX)?0:Math.hypot(getX()-lastX,getZ()-lastZ);
        lastX=getX();lastZ=getZ();
        if(now==MoleMoves.Phase.ACTIVE) {
            c.walked(moved);
            stride=(stride+moved*1.2)%1.0;
            wander();
        } else if(mover.moving()) mover.stop();
        if(before!=MoleMoves.Phase.DIG&&now==MoleMoves.Phase.DIG) puff(8);
        sync(SURFACE,(byte)Math.round(c.surface()*100F));
        sync(DIG,(byte)Math.round(c.dig()*100F));
        sync(PADDLE,(byte)Math.round(stride*255D));
        if(now==MoleMoves.Phase.GONE) {
            puff(6);
            discard();
        }
    }

    /** The shuffle: a leg of 1 to 3 blocks to a soft top, a sniff of 20 to 60 ticks, until the walking budget is spent. */
    private void wander() {
        if(sniff>0) {sniff--;return;}
        if(mover.moving()) return;
        if(!cycle().mayWalk()) return;
        sniff=MoleMoves.sniffTicks(random);
        for(int t=0;t<6;t++) {
            double a=random.nextDouble()*Math.PI*2;
            int len=MoleMoves.legBlocks(random);
            int x=Mth.floor(getX()+Math.cos(a)*len),z=Mth.floor(getZ()+Math.sin(a)*len);
            for(int dy=1;dy>=-2;dy--) {
                var pos=new BlockPos(x,Mth.floor(getY())+dy,z);
                if(softTop(pos)&&mover.start(pos.getX()+.5,pos.getY(),pos.getZ()+.5,MoleMoves.PADDLE_SPEED)) return;
            }
        }
    }
    /** Soft earth a mole digs in at: grass, dirt, coarse dirt, podzol, mycelium, rooted dirt, mud and moss (by block, not by tag, so a plain test sees it). */
    public static boolean softFloor(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT)||state.is(Blocks.PODZOL)
                ||state.is(Blocks.MYCELIUM)||state.is(Blocks.ROOTED_DIRT)||state.is(Blocks.MUD)||state.is(Blocks.MOSS_BLOCK);
    }
    /** A cell it can stand in with soft earth under it and nothing but air or a molehill in it. */
    private boolean softTop(BlockPos pos) {
        var level=level();
        if(!level.isLoaded(pos)) return false;
        var here=level.getBlockState(pos);
        var floor=level.getBlockState(pos.below());
        return (here.isAir()||here.getBlock() instanceof MolehillBlock)&&here.getFluidState().isEmpty()&&softFloor(floor);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(!level().isClientSide()) cycleTick();
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        frighten();
        return super.hurtServer(level,source,damage);
    }

    // ---------------------------------------------------------------- where it comes from

    /** The stock puts it near a hill; an egg or a command puts it anywhere. */
    public static boolean checkSpawnRules(EntityType<Mole> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE||reason==EntitySpawnReason.COMMAND||reason==EntitySpawnReason.BUCKET) return true;
        return softFloor(level.getBlockState(pos.below()));
    }
    /** From the stock it comes up OUT OF the nearest molehill to where it was put; an egg or a command leaves it where it is. */
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,
                                                  SpawnGroupData group) {
        if(reason==EntitySpawnReason.NATURAL&&level.getLevel() instanceof ServerLevel server) {
            var planet=org.realisticworldgen.fabric.mob.MobSpawns.planet(server);
            if(planet!=null) {
                var hill=MoleWorks.nearestHill(MoleWorks.groundOf(server,planet),MoleWorksSavedData.of(server).hills(),blockPosition(),
                        MoleWorks.SURFACE_REACH);
                if(hill!=null) {
                    var state=server.getBlockState(hill);
                    double top=state.getBlock() instanceof MolehillBlock?MolehillBlock.TEXELS[state.getValue(MolehillBlock.LAYERS)-1]/16D:0;
                    setPos(hill.getX()+.5,hill.getY()+top,hill.getZ()+.5);
                }
            }
        }
        float yaw=random.nextFloat()*360;
        setYRot(yaw);yBodyRot=yaw;yHeadRot=yaw;
        return super.finalizeSpawn(level,difficulty,reason,group);
    }

    // ---------------------------------------------------------------- stocked, saved, despawned

    @Override public boolean stocked() {return stocked;}
    @Override public void setStocked(boolean stocked) {this.stocked=stocked;}
    @Override public boolean shouldBeSaved() {
        return SmallFauna.saves(stocked,SmallFaunaStock.persistent(this))&&super.shouldBeSaved();
    }
    /** A stocked mole that nobody is near goes at once, beyond 64 blocks. */
    public static boolean goesWhenFar(boolean stocked,boolean persistent,boolean playerWithin64) {return stocked&&!persistent&&!playerWithin64;}
    @Override public void checkDespawn() {
        if(level() instanceof ServerLevel server&&goesWhenFar(stocked,SmallFaunaStock.persistent(this),server.getNearestPlayer(this,64)!=null)) {
            discard();
            return;
        }
        super.checkDespawn();
    }
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource source) {return distance>6&&super.causeFallDamage(distance,multiplier,source);}

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        mind().save(output);
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        mind().load(input);
    }
}
