package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import org.realisticworldgen.fabric.mob.Spots;

public final class Capybara extends BankWalker {
    /** Positive for the arriving bather, negative for the one answering. */
    private static final EntityDataAccessor<Byte> GREETING=SynchedEntityData.defineId(Capybara.class,EntityDataSerializers.BYTE);
    public static final int GREET_TICKS=36,CALL=7,ANSWER=22;
    private Bath active;
    private Capybara partner;
    private long began;
    public float wet,wetO,soak,soakO;
    public Capybara(EntityType<? extends Capybara> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.MOVEMENT_SPEED,.235);
    }
    @Override protected float getSoundVolume() {return .17F;}
    @Override public int getAmbientSoundInterval() {return 428;}
    @Override protected SoundEvent getAmbientSound() {return greeting()==0?BigFaunaCall.CAPYBARA_PURR.event():null;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(GREETING,(byte)0);
    }
    public int greeting() {return entityData.get(GREETING);}
    @Override protected SoundEvent getHurtSound(DamageSource source) {return BigFaunaCall.CAPYBARA_WHISTLE.event();}
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide()) {
            wetO=wet;
            soakO=soak;
            wet=Mth.approach(wet,isInWater()?1:0,.14F);
            soak=Mth.approach(soak,stage()==WATER?1:0,.13F);
        }
    }
    /** Warm freshwater wetlands and the mineral rims of warm climate springs. */
    public static boolean habitat(org.realisticworldgen.planet.PlanetModel planet,int x,int z) {
        return RiverHunt.margin(planet,x,z)
                ||CrocodileContent.warmBand(org.realisticworldgen.fabric.mob.MobSpawns.thermal(planet,x,z))
                &&planet.hotSprings().claims(x,z);
    }
    static boolean bank(net.minecraft.world.level.LevelAccessor level,BlockPos pos) {
        if(RiverHunt.bank(level,pos,false))return true;
        var planet=org.realisticworldgen.fabric.mob.MobSpawns.planet(level);
        if(planet==null||!habitat(planet,pos.getX(),pos.getZ())||!level.getBlockState(pos).isAir()
                ||!level.getBlockState(pos.below()).isSolid())return false;
        for(var p:BlockPos.withinManhattan(pos.below(),4)) {
            if(p.getY()==pos.getY()-1&&level.hasChunkAt(p)&&level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER)
                    &&level.getBlockState(p.above()).isAir()&&planet.hotSprings().bathing(p.getX(),p.getZ(),p.getY()))return true;
        }
        return false;
    }
    @Override protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(0,new CapybaraRefuge(this));
    }

    @Override Trip journey() {return new Bath();}

    static boolean settled(int rested,int duration) {return rested>=10&&duration-rested>=GREET_TICKS;}
    static boolean inReach(double distanceSqr,double height) {
        return distanceSqr>=4&&distanceSqr<=25&&Math.abs(height)<=.55;
    }
    /** Capybara targets are air cells. Snow monkeys reserve the water block underneath. */
    static boolean reserve(Spots.Claims claims,BlockPos pool,java.util.UUID id,long now) {
        return claims.claim(pool.below(),SnowMonkey.CLAIM_BATH,id,1,now);
    }
    private boolean calm() {
        return active!=null&&stage()==WATER&&isAlive()&&!isNoAi()&&!isSilent()&&!alarmed()&&hurtTime==0&&!isOnFire()
                &&isInWater()&&active.canContinueToUse()&&active.range(active.pool)<.4
                &&water(active.pool.below())&&clear(active.pool)&&active.holdsPool();
    }
    private boolean available() {
        return active!=null&&!active.greeted&&settled(active.rested,active.duration)&&calm();
    }
    private boolean sees(Capybara peer) {
        return peer.level()==level()&&inReach(distanceToSqr(peer),getY()-peer.getY())&&hasLineOfSight(peer);
    }
    /** One look on settling. Both partners keep their own pool, exit and original bath clock. */
    private void invite() {
        if(!available())return;
        Capybara nearest=null;
        for(var peer:level().getEntitiesOfClass(Capybara.class,getBoundingBox().inflate(5,1,5),
                c->c!=this&&c.available()&&sees(c))) {
            if(nearest==null||distanceToSqr(peer)<distanceToSqr(nearest))nearest=peer;
        }
        if(nearest==null)return;
        partner=nearest;
        nearest.partner=this;
        active.greeted=nearest.active.greeted=true;
        began=nearest.began=level().getGameTime();
        entityData.set(GREETING,(byte)1);
        nearest.entityData.set(GREETING,(byte)-1);
    }
    private void endGreeting() {
        var other=partner;
        if(other==null)return;
        partner=null;
        entityData.set(GREETING,(byte)0);
        if(other.partner==this) {
            other.partner=null;
            other.entityData.set(GREETING,(byte)0);
        }
    }
    private void greet() {
        if(partner==null)return;
        long elapsed=level().getGameTime()-began;
        if(elapsed<0||elapsed>=GREET_TICKS||!calm()||!partner.calm()||!sees(partner)) {
            endGreeting();
            return;
        }
        getLookControl().setLookAt(partner,12,8);
        boolean reply=greeting()<0;
        int tick=(int)(elapsed+1)*(reply?-1:1);
        if(tick==greeting())return;
        entityData.set(GREETING,(byte)tick);
        if(elapsed==(reply?ANSWER:CALL))playSound(BigFaunaCall.CAPYBARA_PURR.event(),.22F,reply?1.08F:.97F);
    }

    private final class Bath extends Trip {
        private BlockPos pool;
        private int rested,duration;
        private boolean greeted;
        private long bathDay=Long.MIN_VALUE;
        private boolean holdsPool() {
            return Spots.Claims.of(level()).refresh(pool.below(),SnowMonkey.CLAIM_BATH,getUUID(),level().getGameTime());
        }
        @Override int limit() {return duration+126;}
        @Override boolean hours(ServerLevel level) {
            long t=Math.floorMod(level.getDefaultClockTime(),24000);
            return t>=10800&&t<13900&&!alarmed()&&Math.floorDiv(level.getDefaultClockTime(),24000)!=bathDay;
        }
        @Override boolean plan(BlockPos edge,Direction direction) {
            pool=edge.relative(direction,2);
            finish=edge;
            if(!(level() instanceof ServerLevel server)||!clear(edge.relative(direction))||!clear(pool)||!water(pool.below()))return false;
            if(!server.getEntitiesOfClass(Capybara.class,new net.minecraft.world.phys.AABB(pool.below()).inflate(.1),
                    c->c!=Capybara.this&&c.stage()==WATER).isEmpty())return false;
            var bath=SnowMonkey.bathOf(server);
            var cell=pool.below();
            boolean spring=bath.springing(cell);
            if(spring) {
                for(int dx:new int[]{-4,4})for(int dz:new int[]{-4,4})
                    if(!level().hasChunkAt(cell.offset(dx,0,dz)))return false;
                if(!bath.bathes(cell))return false;
            }
            // Reserve on entry, while two approaching animals can still see the same empty cell.
            if(!reserve(Spots.Claims.of(server),pool,getUUID(),server.getGameTime()))return false;
            duration=spring?1200+getRandom().nextInt(1201):76;
            return true;
        }
        @Override public void start() {
            super.start();
            active=this;
            greeted=false;
            rested=0;
        }
        @Override public void stop() {
            endGreeting();
            active=null;
            if(pool!=null)Spots.Claims.of(level()).release(pool.below(),SnowMonkey.CLAIM_BATH,getUUID());
            super.stop();
        }
        @Override public void tick() {
            age++;
            if(alarmed()||!water(pool.below())||!clear(pool)||age>duration+52||!holdsPool())stage(LEAVE);
            if(stage()==ENTER&&isInWater()&&range(pool)<.55) {
                stage(WATER);
                bathDay=Math.floorDiv(((ServerLevel)level()).getDefaultClockTime(),24000);
                playSound(BigFaunaCall.CAPYBARA_SOAK.event(),.19F,1);
            }
            if(stage()==WATER&&++rested>=duration)stage(LEAVE);
            if(stage()==WATER&&rested==12)invite();
            greet();
            if(stage()==LEAVE)land();
            else steer(pool,.137,isInWater()?lift(pool.getY()-.64+.035*Mth.sin(age*.14F)):getDeltaMovement().y);
        }
    }
}
