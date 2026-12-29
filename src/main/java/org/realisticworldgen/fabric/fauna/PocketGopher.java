package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.WildPrey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;

/** The pocket gopher surfaces directly through grass or dirt.
 *  It does not walk. It rises out of the plug ({@link #RISE_TICKS}), pushes spoil and looks about ({@link #LIFE_TICKS} in all), then scoots back
 *  and the hole is plugged, and it is gone. A hurt, or a player within {@link #FRIGHT} blocks, sends it back at once. It is never written to a chunk.
 *
 *  THE RENDER CONTRACT: {@link #surface()} 0..1 (rising out of the plug and sinking back), {@link #push()} 0..1 (the phase of pushing spoil, round once
 *  per {@link #PUSH_TICKS}), {@link #plug()} (the closing stroke), {@link #retreat()} 0..1 (the scoot back), {@link #individual()}. */
public final class PocketGopher extends PathfinderMob implements SmallFauna,MobBehaviour.Prey {
    private static final EntityDataAccessor<Byte> SURFACE=SynchedEntityData.defineId(PocketGopher.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PUSH=SynchedEntityData.defineId(PocketGopher.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> RETREAT=SynchedEntityData.defineId(PocketGopher.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PLUG=SynchedEntityData.defineId(PocketGopher.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=3;
    /** Ticks: up out of the plug, the whole visit, the scoot back, a push; and the distance (blocks) at which a player sends it back. */
    public static final int RISE_TICKS=24,LIFE_TICKS=160,RETREAT_TICKS=30,PUSH_TICKS=24;
    public static final double FRIGHT=3;
    static final int PRESS=LIFE_TICKS-RETREAT_TICKS,RAKE=RISE_TICKS+4*PUSH_TICKS;

    private int age,retreatAt=PRESS;
    private BlockPos opening;
    private Block soil;
    private boolean frightened,pressed;

    public PocketGopher(EntityType<? extends PocketGopher> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,MAX_HEALTH).add(Attributes.MOVEMENT_SPEED,0);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(SURFACE,(byte)0);
        data.define(PUSH,(byte)0);
        data.define(RETREAT,(byte)0);
        data.define(PLUG,(byte)0);
    }

    // ---------------------------------------------------------------- the visit, pure over the age

    /** 0..1: out of the plug (a smooth rise over {@link #RISE_TICKS}, then a smooth sink over the {@link #RETREAT_TICKS} from {@code retreatAt}). */
    public static float surface(int age,int retreatAt) {
        float up=smooth(age/(float)RISE_TICKS);
        float down=smooth((age-retreatAt)/(float)RETREAT_TICKS);
        return Math.clamp(up*(1F-down),0F,1F);
    }
    /** 0..1: round once per {@link #PUSH_TICKS}, only while out and not yet retreating. */
    public static float pushPhase(int age,int retreatAt) {
        return age<RISE_TICKS||age>=retreatAt?0F:((age-RISE_TICKS)%PUSH_TICKS)/(float)PUSH_TICKS;
    }
    /** 0..1: the scoot back. */
    public static float retreatPhase(int age,int retreatAt) {return Math.clamp((age-retreatAt)/(float)RETREAT_TICKS,0F,1F);}
    private static float smooth(float x) {x=Math.clamp(x,0F,1F);return x*x*(3F-2F*x);}
    /** The age at which the scoot back starts when something sends it back at {@code age}: now, but never before it has risen. */
    public static int retreatFrom(int age,int retreatAt) {return Math.min(retreatAt,Math.max(age,RISE_TICKS));}

    public float surface() {return (entityData.get(SURFACE)&0xFF)/255F;}
    public float push() {return (entityData.get(PUSH)&0xFF)/255F;}
    public float plug() {return (entityData.get(PLUG)&0xFF)/255F;}
    public float retreat() {return (entityData.get(RETREAT)&0xFF)/255F;}
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}

    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=(byte)Math.round(Math.clamp(value,0F,1F)*255F);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }

    /** Something sends it back: a hurt, a player too near, a test. */
    public void frighten() {frightened=true;retreatAt=retreatFrom(age,retreatAt);}
    public int age() {return age;}

    /** Four ordinary pushes, then gather with both paws, press at the rim and release while sinking. */
    static final class ClosingStroke {
        static float phase(int age,boolean interrupted) {
            if(interrupted||age<=RAKE||age>=2*PRESS-RAKE)return 0;
            return (age-RAKE)/(float)(2*(PRESS-RAKE));
        }
    }

    private Block soilAt(BlockPos p) {
        if(!level().isLoaded(p)||!level().isEmptyBlock(p)||!level().isEmptyBlock(p.above()))return null;
        var ground=level().getBlockState(p.below());
        return ground.is(Blocks.GRASS_BLOCK)||ground.is(Blocks.DIRT)?ground.getBlock():null;
    }

    private boolean stillAtOpening() {
        return soil!=null&&distanceToSqr(opening.getX()+.5,opening.getY(),opening.getZ()+.5)<=.03*.03
                &&soilAt(opening)==soil;
    }

    /** The hunter asks again at the strike. A startled gopher is already escaping even
     *  on the first retreat tick, when its last synced pose can still be fully raised. */
    @Override public boolean takeableBy(PathfinderMob hunter) {
        return age>=RISE_TICKS&&age<retreatAt&&isAlive()&&!isPassenger()&&!isVehicle()&&!isInWater()
                &&hunter!=null&&hunter.level()==level()&&hunter.isAlive()
                &&FaunaTags.eats(FoodWeb.POCKET_GOPHER,hunter)&&FoodWeb.allows(hunter,this)
                &&WildPrey.ok(this)&&stillAtOpening()&&hunter.hasLineOfSight(this)&&!playerNear();
    }
    @Override public float worth() {return FoodWeb.preyWorth(FoodWeb.POCKET_GOPHER);}

    /** One tick of the visit, server side; a test drives it by hand. Returns false once it is over. */
    boolean visitTick(boolean playerNear) {
        if(playerNear) frighten();
        age++;
        if(age==1) {
            opening=blockPosition();
            // Admission and the first tick can straddle a player placing a roof or a block above the animal.
            if(level() instanceof ServerLevel server&&GopherContent.digSite(server,opening)) {
                playSound(WildlifeSounds.POCKET_GOPHER_DIG,.42F,.94F+random.nextFloat()*.12F);
                // One block of the gopher's column is the grass or dirt lip itself.
                BurrowSoil.dig(server,opening,GopherChips.LAST_DEPTH-1);
                // Dig may have changed grass into dirt. Closing is visual only, including with mobGriefing off.
                soil=soilAt(opening);
            }
        }
        float plug=ClosingStroke.phase(age,frightened);
        if(plug>0) {
            if(!stillAtOpening()||hurtTime>0
                    ||!isAlive()||isPassenger()||isVehicle()||isOnFire()) {
                soil=null;
                plug=0;
            } else if(age==PRESS) {
                pressed=true;
                puff(.42);
            }
        }
        sync(PLUG,plug);
        sync(SURFACE,surface(age,retreatAt));
        sync(PUSH,pushPhase(age,retreatAt));
        sync(RETREAT,retreatPhase(age,retreatAt));
        if(age>=retreatAt+RETREAT_TICKS) {
            if(!pressed&&stillAtOpening())puff(0);
            return false;
        }
        return true;
    }

    private void puff(double forward) {
        float yaw=yBodyRot*Mth.DEG_TO_RAD;
        if(level() instanceof ServerLevel server) {
            // Only the uninterrupted closing stroke can carry chips. A startled retreat stays plain.
            var chips=pressed?GopherChips.read(server,opening,server.getGameRules().get(GameRules.MOB_GRIEFING)):null;
            double x=getX()-forward*Mth.sin(yaw),z=getZ()+forward*Mth.cos(yaw);
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.DIRT.defaultBlockState()),
                    x,getY()+.04,z,chips==null?6:2,.08,.03,.08,.025);
            if(chips!=null) {
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,chips.texture.defaultBlockState()),
                        x,getY()+.1,z,4,.08,.05,.08,.045);
                chips.show(server,this);
            }
        }
    }

    // A dive can finish before our next AI tick. Recheck the same radius at contact,
    // leaving the retreat animation and its timing to the visit.
    private boolean playerNear() {
        return level().getNearestPlayer(getX(),getY(),getZ(),FRIGHT,EntitySelector.NO_SPECTATORS)!=null;
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        if(!visitTick(playerNear())) discard();
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float damage) {
        frighten();
        return super.hurtServer(level,source,damage);
    }
    @Override public boolean isPushable() {return false;}
    @Override public void push(Entity other) {}
    @Override public boolean shouldBeSaved() {return false;}
    @Override public boolean removeWhenFarAway(double distance) {return true;}

    @Override public boolean stocked() {return true;}
    @Override public void setStocked(boolean stocked) {}
}
