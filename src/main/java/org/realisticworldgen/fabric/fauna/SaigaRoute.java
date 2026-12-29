package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MigrateRouteGoal;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MineralLicks;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.UUID;
import java.util.function.Supplier;

/** PT-4. A saiga can stop at salt during the ordinary pause between migration hops.
 * The herd's route, follow distance and higher-priority needs still take precedence. */
final class SaigaRoute extends MigrateRouteGoal {
    static final int SEARCH_RADIUS=5,DURATION=80,LIMIT=120,RETRY=260,COOLDOWN=2400;
    static final byte STAND=71;
    private final Saiga animal;
    private final Supplier<Sites> ground;
    private long nextSearch;
    private Sites sites;
    private Site site;
    private Spots.Claims claims;
    private Spots.Approach walk;
    private int elapsed,licking;

    SaigaRoute(Saiga animal,Supplier<Sites> ground) {
        super(animal,.95,Saiga.ROUTE);
        spreading(Saiga.HOP_CLAIM,Saiga.HOP_CAPACITY);
        this.animal=animal;
        this.ground=ground;
    }

    record Site(BlockPos salt,BlockPos feet,Vec3 stand,int layers) {
        boolean planted(Vec3 at) {
            return Math.abs(at.y-stand.y)<.01&&Spots.arrived(at,stand,.025);
        }
        void release(Spots.Claims claims,UUID who) {
            claims.release(salt,LooseSpots.LICK,who);
            claims.release(feet,STAND,who);
        }
    }

    record Sites(LevelReader level,Block halite,Block pile) {
        // Use the active registry. A missing mineral should never fall back to air.
        static Sites registered(LevelReader level) {
            return new Sites(level,mineral("halite"),mineral("salt_pile"));
        }
        private static Block mineral(String name) {
            var id=net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen",name);
            var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(id);
            return block==Blocks.AIR?null:block;
        }

        private boolean firm(BlockPos p) {
            var floor=level.getBlockState(p);
            return floor.getFluidState().isEmpty()&&floor.isFaceSturdy(level,p,Direction.UP)
                    &&!floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(Blocks.CACTUS);
        }
        // A flush rock surface or a shallow, dry pile. A raised block or taller pile
        // would meet the head before the nose can move into the licking pose.
        private int layers(BlockPos p,int y) {
            if(!level.hasChunkAt(p))return -1;
            var state=level.getBlockState(p);
            // Most columns have no salt. Only read clearance and support for a matching surface.
            boolean rock=halite!=null&&p.getY()==y-1&&state.is(halite);
            if(!rock&&(pile==null||p.getY()!=y||!state.is(pile)))return -1;
            if(!state.getFluidState().isEmpty()||!level.getBlockState(p.above()).isAir())return -1;
            if(rock)return level.getBlockState(p.above(2)).isAir()?0:-1;
            if(!state.hasProperty(SnowLayerBlock.LAYERS)||!firm(p.below()))return -1;
            int layers=state.getValue(SnowLayerBlock.LAYERS);
            return layers<=3?layers:-1;
        }
        private boolean open(BlockPos feet) {
            return level.hasChunkAt(feet)&&level.getBlockState(feet).isAir()
                    &&level.getBlockState(feet.above()).isAir()&&firm(feet.below());
        }
        boolean valid(Site site) {
            return layers(site.salt,site.feet.getY())==site.layers&&open(site.feet);
        }
        Site plan(BlockPos p,Vec3 from,Spots.Claims claims,UUID who,long now) {
            int y=Mth.floor(from.y);
            int layers=layers(p,y);
            if(layers<0)return null;
            var centre=p.atY(y);
            Site best=null;
            // The rising neck reaches farther over the thicker layers.
            double reach=.845+.10*Math.max(0,layers-1);
            for(var side:Direction.Plane.HORIZONTAL) {
                var feet=centre.relative(side);
                if(!open(feet)||!claims.free(feet,STAND,who,1,now))continue;
                var stand=Vec3.atBottomCenterOf(centre).relative(side,reach);
                if(best==null||stand.distanceToSqr(from)<best.stand.distanceToSqr(from))
                    best=new Site(p.immutable(),feet,stand,layers);
            }
            return best;
        }
        Site reserve(Vec3 from,Spots.Claims claims,UUID who,RandomSource random,long now) {
            return reserve(from,claims,who,random,now,SEARCH_RADIUS);
        }
        Site reserve(Vec3 from,Spots.Claims claims,UUID who,RandomSource random,long now,int radius) {
            var salt=MineralLicks.faceSpot(new Spots.LevelEnv(level),
                    p->claims.free(p,LooseSpots.LICK,who,1,now)&&plan(p,from,claims,who,now)!=null,
                    claims,who,BlockPos.containing(from),radius,1,0,random,now);
            if(salt==null)return null;
            var site=plan(salt,from,claims,who,now);
            if(site!=null&&claims.claim(site.feet,STAND,who,1,now))return site;
            claims.release(salt,LooseSpots.LICK,who);
            return null;
        }
    }

    private boolean ready() {
        return !animal.isBaby()&&animal.isAlive()&&!animal.alarmed()&&!animal.roaring()&&animal.hurtTime==0
                &&!animal.isInLove()&&!animal.isLeashed()&&!animal.isPassenger()&&!animal.isVehicle()
                &&!animal.isInWater()&&!animal.isInLava()&&!animal.isOnFire()&&animal.getTarget()==null
                &&animal.doing()==MobBehaviour.Doing.IDLE&&animal.mind().need()==Mind.Need.NONE
                &&animal.mind().fear()<.2F&&animal.mind().awake(animal)>.5;
    }

    @Override public boolean canUse() {
        if(super.canUse())return true;
        long now=animal.level().getGameTime();
        if(animal.level().isClientSide()||now<nextSearch||animal.tickCount<20+animal.individual()*60
                ||!animal.getNavigation().isDone()||!animal.onGround()||!ready())return false;
        nextSearch=now+RETRY+animal.getRandom().nextInt(100);
        sites=ground.get();
        claims=Spots.Claims.of(animal.level());
        site=sites.reserve(animal.position(),claims,animal.getUUID(),animal.getRandom(),now);
        return site!=null;
    }
    @Override public boolean requiresUpdateEveryTick() {return site!=null;}
    @Override public void start() {
        if(site==null) {super.start();return;}
        elapsed=licking=0;
        walk=Spots.approach(animal,site.stand,.64);
    }
    @Override public boolean canContinueToUse() {
        if(site==null)return super.canContinueToUse();
        return animal.level()==sites.level&&ready()&&licking<DURATION&&(licking>0||elapsed<LIMIT)
                &&walk.state()!=Spots.State.GAVE_UP&&sites.valid(site);
    }
    @Override public void tick() {
        if(site==null) {super.tick();return;}
        var now=animal.level().getGameTime();
        if(!canContinueToUse()||elapsed++%10==0&&(!claims.refresh(site.salt,LooseSpots.LICK,animal.getUUID(),now)
                ||!claims.refresh(site.feet,STAND,animal.getUUID(),now))) {stop();return;}
        if(walk.tick()!=Spots.State.ARRIVED)return;
        if(!animal.onGround()||!site.planted(animal.position())) {
            if(licking>0||!animal.onGround()||animal.position().distanceToSqr(site.stand)>.16) {stop();return;}
            animal.getMoveControl().setWantedPosition(site.stand.x,site.stand.y,site.stand.z,.28);
            return;
        }
        var centre=Vec3.atBottomCenterOf(site.salt).add(0,site.layers==0?1:site.layers*.125,0);
        animal.getLookControl().setLookAt(centre.x,centre.y,centre.z);
        float yaw=(float)Math.toDegrees(Math.atan2(animal.getX()-centre.x,centre.z-animal.getZ()));
        animal.setYRot(Mth.approachDegrees(animal.getYRot(),yaw,16));
        animal.setYBodyRot(animal.getYRot());
        if(Math.abs(Mth.wrapDegrees(yaw-animal.getYRot()))>2||animal.getDeltaMovement().horizontalDistance()>.015) {
            if(licking>0)stop();
            return;
        }
        if(licking++==0)animal.salt(site.layers);
        if(licking>=DURATION)nextSearch=now+COOLDOWN;
    }
    @Override public void stop() {
        if(site!=null) {
            site.release(claims,animal.getUUID());
            animal.salt(-1);
            site=null;
            sites=null;
            claims=null;
            walk=null;
        }
        super.stop();
    }
}
