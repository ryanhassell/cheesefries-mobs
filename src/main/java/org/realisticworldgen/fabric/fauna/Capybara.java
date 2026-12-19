package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

public final class Capybara extends BankWalker {
    public float wet,wetO,soak,soakO;
    public Capybara(EntityType<? extends Capybara> type,Level level) {super(type,level);}
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.MOVEMENT_SPEED,.235);
    }
    @Override protected float getSoundVolume() {return .17F;}
    @Override public int getAmbientSoundInterval() {return 428;}
    @Override protected SoundEvent getAmbientSound() {return BigFaunaCall.CAPYBARA_PURR.event();}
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
    @Override Trip journey() {return new Bath();}
    private final class Bath extends Trip {
        private BlockPos pool;
        private int rested,duration;
        private long bathDay=Long.MIN_VALUE;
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
            duration=spring?1200+getRandom().nextInt(1201):76;
            return true;
        }
        @Override public void start() {
            super.start();
            rested=0;
        }
        @Override public void tick() {
            age++;
            if(alarmed()||!water(pool.below())||!clear(pool)||age>duration+52)stage(LEAVE);
            if(stage()==ENTER&&isInWater()&&range(pool)<.55) {
                stage(WATER);
                bathDay=Math.floorDiv(((ServerLevel)level()).getDefaultClockTime(),24000);
                playSound(BigFaunaCall.CAPYBARA_SOAK.event(),.19F,1);
            }
            if(stage()==WATER&&++rested>=duration)stage(LEAVE);
            if(stage()==LEAVE)land();
            else steer(pool,.137,isInWater()?lift(pool.getY()-.64+.035*Mth.sin(age*.14F)):getDeltaMovement().y);
        }
    }
}
