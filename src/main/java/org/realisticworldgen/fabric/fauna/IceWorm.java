package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.PlanetGlobalWeather;
import org.realisticworldgen.fabric.WildlifeSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import org.realisticworldgen.fabric.SurfaceSnowBlock;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.season.FaunaClimate;

public class IceWorm extends FlatSprite {
    /** Ticks a worm lasts at the very most: 10 minutes. */
    public static final int MAX_AGE=12000;
    /** The day clock at which the sun is low or down: from 11000 (sunset begins) to 23500 (just before the sun is back up). */
    public static final long DIM_FROM=11000,DIM_TO=23500;
    /** The surface air band, degrees C, ends included. */
    public static final double AIR_MIN=-7,AIR_MAX=5;
    /** Width of the picture and of the type's quad, blocks (2.18: a .6 quad). */
    public static final float SIZE=.6F;

    public IceWorm(EntityType<? extends IceWorm> type,Level level) {
        super(type,level);
        life=MAX_AGE;
    }

    // ---------------------------------------------------------------- the pure rules (a test calls these)

    /** Whether the sun is low or down at the day clock {@code clock}: {@link #DIM_FROM} (inclusive) to {@link #DIM_TO} (exclusive). */
    public static boolean dimClock(long clock) {
        long t=Math.floorMod(clock,24000L);
        return t>=DIM_FROM&&t<DIM_TO;
    }
    /** Dim enough for the worms: the sun is low or down, or it is raining or snowing. */
    public static boolean dim(long clock,boolean precipitating) {return precipitating||dimClock(clock);}
    /** Whether the surface air suits them: {@link #AIR_MIN} to {@link #AIR_MAX} C, ends included. A NaN reading suits nothing. */
    public static boolean airOpen(double surfaceAirC) {return surfaceAirC>=AIR_MIN&&surfaceAirC<=AIR_MAX;}
    /** The whole rule of 2.18: dim AND the air in the band. */
    public static boolean open(long clock,boolean precipitating,double surfaceAirC) {return dim(clock,precipitating)&&airOpen(surfaceAirC);}
    /** Vanilla frozen biomes have no simulated seasons. Their fixed biome numbers put
     * deep frozen oceans permanently above the band and frozen peaks permanently below.
     * Use the mapped habitat and actual ice in those worlds. Planet weather keeps its air test. */
    static boolean openOnIce(boolean vanillaFrozen,long clock,boolean wet,double air) {
        return vanillaFrozen?dim(clock,wet):open(clock,wet,air);
    }
    /** The check: it stays while the rule holds and the ice it lies on is still there. */
    public static boolean stays(boolean open,boolean iceUnder) {return open&&iceUnder;}

    /** Past the first successful watch, a clear day sends the worm back under intact ice. */
    static boolean daylightRetreat(int age,boolean ice,boolean vanillaFrozen,long clock,boolean wet,double air) {
        return age>CHECK_EVERY&&ice&&!dim(clock,wet)&&(vanillaFrozen||airOpen(air));
    }

    // ---------------------------------------------------------------- the server's check

    /** The day clock the rule reads. A seam: a test sets it. (The checks run on the server only, where the level is a {@code ServerLevel}.) */
    protected long clockTime() {return ((ServerLevel)level()).getDefaultClockTime();}
    /** Planet levels hold the global rain flag clear. Sample the exposed patch for both emergence and retreat. */
    static boolean wetAt(ServerLevel level,BlockPos at) {
        return PlanetGlobalWeather.isPlanet(level)
                ?wetPhase(PlanetGlobalWeather.precipitationAt(level,at)):level.isRaining();
    }
    static boolean wetPhase(Biome.Precipitation phase) {
        return phase==Biome.Precipitation.RAIN||phase==Biome.Precipitation.SNOW;
    }
    protected boolean precipitating() {return wetAt((ServerLevel)level(),blockPosition());}
    /** The surface air at {@code at}, degrees C (the cached per-cell climate read). A seam: a test sets it. */
    protected double surfaceAirC(BlockPos at) {return FaunaClimate.at((ServerLevel)level(),at).surfaceAirC();}
    /** Whether the block under {@code at} is still a top of ice or snow (the same blocks the stock's block rule accepts). A seam. */
    protected boolean iceUnder(BlockPos at) {return MobSpawns.iceTop(level().getBlockState(at.below()));}

    // Both stock and natural arrivals use the integer foot cell. One layer of snow has
    // no collision, but covers the entire picture AND its .1-high pick box. Follow that
    // surface after admission and on the existing weather cadence, without changing cells.
    @Override public void tick() {
        super.tick();
        if((age()!=1&&age()%CHECK_EVERY!=0)||!(level() instanceof ServerLevel server)
                ||(naturalWatch==0&&!stocked())||leaving()||isRemoved()||onWall()||isPassenger()||isVehicle()) return;
        var at=blockPosition();
        if(!server.hasChunkAt(at)) return;
        var cover=server.getBlockState(at);
        if(getY()==at.getY()&&(cover.is(Blocks.SNOW)||cover.getBlock() instanceof SurfaceSnowBlock)
                &&cover.getValue(SnowLayerBlock.LAYERS)==1) {
            relocate(position().add(0,.125,0));
        } else if(getY()==at.getY()+.125&&cover.isAir()) {
            relocate(position().add(0,-.125,0));
        }
    }

    @Override protected void periodic() {
        BlockPos at=blockPosition();
        var server=(ServerLevel)level();
        // A sheltered ice cave does not share the seasonal air temperature of the surface above it.
        boolean vanillaFrozen=server.dimension()==Level.OVERWORLD
                &&(server.getBiome(at).is(net.minecraft.world.level.biome.Biomes.ICE_CAVES)
                ||MobSpawns.planet(server)==null&&VanillaHabitats.accepts("ice_worm",VanillaWildlife.biome(server,at)));
        long clock=clockTime();
        boolean wet=!dimClock(clock)&&precipitating();
        double air=vanillaFrozen?Double.NaN:surfaceAirC(at);
        boolean ice=iceUnder(at);
        if(stays(openOnIce(vanillaFrozen,clock,wet,air),ice)) return;
        // One small puff with the first burrowing frame, never on expiry, damage or missing ice.
        if(daylightRetreat(age(),ice,vanillaFrozen,clock,wet,air)&&!leaving()&&isAlive()&&!isInvisible()
                &&!isPassenger()&&!isVehicle()&&server.hasChunkAt(at)&&server.getBlockState(at).isAir()&&server.canSeeSky(at))
            server.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+.14,getZ(),2,.055,.015,.055,.01);
        leave();
    }

    // ---------------------------------------------------------------- food, the player

    /** The hunters in {@code #realistic_worldgen:eats/ice_worm} take it (the snow bunting flock), while it is alive and not leaving. */
    @Override public boolean takeableBy(PathfinderMob hunter) {return super.takeableBy(hunter)&&FaunaTags.eats(FoodWeb.ICE_WORM,hunter);}
    /** The food web's worth of an ice worm to a hunter (the table's .10). */
    @Override public float worth() {return .10F;}

    /** A hit from a player discards it (no item); nothing else can hurt a picture. */
    @Override public boolean skipAttackInteraction(Entity attacker) {
        if(attacker instanceof Player) {
            if(!level().isClientSide()) {
                playSound(WildlifeSounds.ICE_WORM_RELEASE,.34F,1F);
                discard();
            }
            return true;
        }
        return false;
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {return false;}

    // A thin pick box so it can be hit; a flat picture is still no obstacle and no target.
    @Override public boolean isPickable() {return isAlive()&&!leaving();}
    @Override public boolean isAttackable() {return true;}
    @Override public boolean canBeHitByProjectile() {return false;}
}
