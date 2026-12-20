package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.WildlifeSounds;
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
import net.minecraft.world.level.block.Blocks;

/** The pocket gopher surfaces directly through grass or dirt.
 *  It does not walk. It rises out of the plug ({@link #RISE_TICKS}), pushes spoil and looks about ({@link #LIFE_TICKS} in all), then scoots back
 *  and the hole is plugged, and it is gone. A hurt, or a player within {@link #FRIGHT} blocks, sends it back at once. It is never written to a chunk.
 *
 *  THE RENDER CONTRACT: {@link #surface()} 0..1 (rising out of the plug and sinking back), {@link #push()} 0..1 (the phase of pushing spoil, round once
 *  per {@link #PUSH_TICKS}), {@link #retreat()} 0..1 (the scoot back), {@link #individual()}. All synced; none eased here. */
public final class PocketGopher extends PathfinderMob implements SmallFauna {
    private static final EntityDataAccessor<Byte> SURFACE=SynchedEntityData.defineId(PocketGopher.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> PUSH=SynchedEntityData.defineId(PocketGopher.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> RETREAT=SynchedEntityData.defineId(PocketGopher.class,EntityDataSerializers.BYTE);

    public static final double MAX_HEALTH=3;
    /** Ticks: up out of the plug, the whole visit, the scoot back, a push; and the distance (blocks) at which a player sends it back. */
    public static final int RISE_TICKS=24,LIFE_TICKS=160,RETREAT_TICKS=30,PUSH_TICKS=24;
    public static final double FRIGHT=3;

    private int age,retreatAt=LIFE_TICKS-RETREAT_TICKS;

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
    }

    // ---------------------------------------------------------------- the visit, pure over the age

    /** 0..1: out of the plug (a smooth rise over {@link #RISE_TICKS}, then a smooth sink over the {@link #RETREAT_TICKS} from {@code retreatAt}). */
    public static float surface(int age,int retreatAt) {
        float up=smooth(age/(float)RISE_TICKS);
        float down=smooth((age-retreatAt)/(float)RETREAT_TICKS);
        return Mth.clamp(up*(1F-down),0F,1F);
    }
    /** 0..1: round once per {@link #PUSH_TICKS}, only while out and not yet retreating. */
    public static float pushPhase(int age,int retreatAt) {
        return age<RISE_TICKS||age>=retreatAt?0F:((age-RISE_TICKS)%PUSH_TICKS)/(float)PUSH_TICKS;
    }
    /** 0..1: the scoot back. */
    public static float retreatPhase(int age,int retreatAt) {return Mth.clamp((age-retreatAt)/(float)RETREAT_TICKS,0F,1F);}
    private static float smooth(float x) {x=Mth.clamp(x,0F,1F);return x*x*(3F-2F*x);}
    /** The age at which the scoot back starts when something sends it back at {@code age}: now, but never before it has risen. */
    public static int retreatFrom(int age,int retreatAt) {return Math.min(retreatAt,Math.max(age,RISE_TICKS));}

    public float surface() {return (entityData.get(SURFACE)&0xFF)/255F;}
    public float push() {return (entityData.get(PUSH)&0xFF)/255F;}
    public float retreat() {return (entityData.get(RETREAT)&0xFF)/255F;}
    public float individual() {return (getUUID().hashCode()&0xFFFF)/65535F;}

    private void sync(EntityDataAccessor<Byte> key,float value) {
        byte b=(byte)Math.round(Mth.clamp(value,0F,1F)*255F);
        if(entityData.get(key)!=b) entityData.set(key,b);
    }

    /** Something sends it back: a hurt, a player too near, a test. */
    public void frighten() {retreatAt=retreatFrom(age,retreatAt);}
    public int age() {return age;}

    /** One tick of the visit, server side; a test drives it by hand. Returns false once it is over. */
    boolean visitTick(boolean playerNear) {
        if(playerNear) frighten();
        age++;
        if(age==1&&level() instanceof ServerLevel server) {
                var soil=server.getBlockState(blockPosition().below());
                if(soil.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)||soil.is(net.minecraft.world.level.block.Blocks.DIRT))
                    playSound(WildlifeSounds.POCKET_GOPHER_DIG,.42F,.94F+random.nextFloat()*.12F);
                BurrowSoil.dig(server,blockPosition());
            }
        sync(SURFACE,surface(age,retreatAt));
        sync(PUSH,pushPhase(age,retreatAt));
        sync(RETREAT,retreatPhase(age,retreatAt));
        if(age>=retreatAt+RETREAT_TICKS) {puff(6);return false;}
        return true;
    }

    private void puff(int count) {
        if(level() instanceof ServerLevel server)
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.DIRT.defaultBlockState()),getX(),getY()+.05,getZ(),count,.12,.05,.12,.04);
    }

    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) return;
        boolean near=level().getNearestPlayer(getX(),getY(),getZ(),FRIGHT,EntitySelector.NO_SPECTATORS)!=null;
        if(!visitTick(near)) discard();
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
