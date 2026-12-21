package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Mind;
import org.realisticworldgen.fabric.mob.MineralLicks;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.UUID;

/** A brief visit to an exposed salt face. No digging, harvest, placed blocks or persistent site. */
public final class ElephantSaltGoal extends Goal {
    public static final int DURATION=64,FIRST=16,SECOND=28;
    /** A broad wall meets the tusks at 34 model pixels above the feet. */
    public static final float TUSK_HEIGHT=34F,TUSK_OFFSET=6.4F;
    private static final int RANGE=7,RETRY=240,COOLDOWN=2400;
    private final Elephant animal;
    private long nextSearch;
    private Site site;
    private Sites sites;
    private Spots.Claims claims;
    private Spots.Approach walk;
    private int elapsed,tick;
    private Vec3 planted;

    ElephantSaltGoal(Elephant animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    static boolean eligible(boolean calf,boolean calm,boolean dry,boolean free,Mind.Need need,MobBehaviour.Doing doing) {
        return !calf&&calm&&dry&&free&&doing==MobBehaviour.Doing.IDLE
                &&need!=Mind.Need.THIRST&&need!=Mind.Need.SAFETY&&need!=Mind.Need.REST;
    }

    private boolean ready() {
        return eligible(animal.isBaby(),animal.calm()&&!animal.isOnFire(),!animal.isInWater()&&!animal.isInLava(),
                !animal.isLeashed()&&!animal.isPassenger()&&!animal.isVehicle()&&!animal.isInLove(),
                animal.mind().need(),animal.doing());
    }

    record Site(BlockPos salt,Vec3 stand,Vec3 contact,Direction side,int feetY,int height,double radius) {
        boolean reached(Vec3 feet) {
            return Math.abs(feet.y-stand.y)<.025&&Spots.arrived(feet,stand,Spots.ARRIVED);
        }
        boolean scrape() {return contact.y-feetY>2;}
        boolean aligned(Vec3 feet) {return !scrape()||Spots.arrived(feet,stand,.06);}
        Vec3 aim(Vec3 feet) {
            // Keep both tips in the plane of the wall even after a small sideways step.
            if(!scrape())return contact;
            return side.getAxis()==Direction.Axis.X?new Vec3(contact.x,contact.y,feet.z)
                    :new Vec3(feet.x,contact.y,contact.z);
        }
    }

    /** Full halite at foot level or below, dry salt layers, and a vertical face at trunk height.
     * A cow and a bull need different standing distances. The ibex's one-cell approach would
     * put the elephant's head inside the wall. */
    record Sites(LevelReader level,Block halite,Block pile) {
        private static Block mineral(String path) {
            return BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",path)).orElse(null);
        }
        static Sites live(LevelReader level) {return new Sites(level,mineral("halite"),mineral("salt_pile"));}

        private boolean loaded(BlockPos at) {
            return level instanceof ServerLevel server
                    ?server.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4)!=null
                    :level.hasChunkAt(at);
        }

        private boolean open(BlockPos at) {
            if(!loaded(at)) return false;
            var state=level.getBlockState(at);
            return state.isAir()||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.TALL_GRASS);
        }

        private boolean saltAt(BlockPos pos,int feetY) {
            if(!loaded(pos)) return false;
            var state=level.getBlockState(pos);
            if(state.isAir()||!state.getFluidState().isEmpty()) return false;
            if(pile!=null&&state.is(pile)) return pos.getY()==feetY&&open(pos.above());
            if(halite==null||!state.is(halite)) return false;
            return pos.getY()==feetY+1||open(pos.above());
        }

        // Both tusks, including a bull's wider pair, must meet dry mineral on both strokes.
        private boolean broadWall(BlockPos salt,Direction side) {
            if(halite==null)return false;
            var across=side.getClockWise();
            for(int x=-1;x<=1;x++)for(int y=0;y<=1;y++) {
                var p=salt.relative(across,x).above(y);
                if(!loaded(p))return false;
                var state=level.getBlockState(p);
                if(!state.is(halite)||!state.getFluidState().isEmpty())return false;
            }
            return true;
        }

        private boolean safe(Site site) {
            // Reject buried faces before testing the larger footprint.
            var p=new BlockPos.MutableBlockPos();
            for(int step=1;step<=2;step++) for(int y=0;y<site.height;y++) {
                if(!open(p.set(site.salt.getX()+site.side.getStepX()*step,site.feetY+y,
                        site.salt.getZ()+site.side.getStepZ()*step))) return false;
                if(site.scrape()&&(!open(p.relative(site.side.getClockWise()))
                        ||!open(p.relative(site.side.getCounterClockWise()))))return false;
            }
            // Support the whole footprint, including the bull's extra width and height.
            int x0=Mth.floor(site.stand.x-site.radius),x1=Mth.floor(site.stand.x+site.radius);
            int z0=Mth.floor(site.stand.z-site.radius),z1=Mth.floor(site.stand.z+site.radius);
            for(int x=x0;x<=x1;x++) for(int z=z0;z<=z1;z++) {
                p.set(x,site.feetY-1,z);
                if(!loaded(p)) return false;
                var floor=level.getBlockState(p);
                if(!floor.getFluidState().isEmpty()||floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.CAMPFIRE)
                        ||floor.is(Blocks.SOUL_CAMPFIRE)||!floor.isFaceSturdy(level,p,Direction.UP)) return false;
                for(int y=0;y<site.height;y++) if(!open(p.set(x,site.feetY+y,z))) return false;
            }
            return true;
        }

        private Vec3 contact(BlockPos pos,int feetY,Direction side) {
            if(pos.getY()<feetY) return Vec3.atBottomCenterOf(pos.above());
            var state=level.getBlockState(pos);
            double height=pile!=null&&state.is(pile)?Math.min(.5,state.getValue(SnowLayerBlock.LAYERS)/8.0):.5;
            return Vec3.atBottomCenterOf(pos).add(0,height,0).relative(side,.5);
        }

        boolean intact(Site site) {
            return site.scrape()?broadWall(site.salt,site.side):saltAt(site.salt,site.feetY);
        }

        boolean valid(Site site) {
            return intact(site)&&(site.scrape()||contact(site.salt,site.feetY,site.side).equals(site.contact))&&safe(site);
        }

        Site plan(BlockPos pos,Vec3 from,float scale) {
            int y=Mth.floor(from.y);
            if(!saltAt(pos,y)) return null;
            Site best=null;
            for(Direction side:Direction.Plane.HORIZONTAL) {
                Vec3 hit=contact(pos,y,side);
                double reach=pos.getY()<y?2.7:pos.getY()==y?3.31:3.4;
                if(pos.getY()==y+1&&scale>=1&&scale<=Elephant.BULL_SCALE&&broadWall(pos,side)) {
                    hit=new Vec3(hit.x,y+TUSK_HEIGHT*scale/16,hit.z);
                    reach=3.2;
                }
                Vec3 stand=new Vec3(hit.x,y,hit.z).relative(side,reach*scale);
                if(best!=null&&stand.distanceToSqr(from)>=best.stand.distanceToSqr(from)) continue;
                var option=new Site(pos.immutable(),stand,hit,side,y,Mth.ceil(Elephant.TALL*scale),
                        Elephant.WIDE*scale*.5+Spots.ARRIVED);
                if(safe(option)) best=option;
            }
            return best;
        }

        Site reserve(Vec3 from,float scale,Spots.Claims claims,UUID who,RandomSource random,long now) {
            var origin=BlockPos.containing(from);
            // Discard blocked and occupied cells before the eight-candidate scan limit.
            var choices=new HashMap<BlockPos,Site>();
            var pos=MineralLicks.faceSpot(new Spots.LevelEnv(level),p->{
                if(!saltAt(p,origin.getY())||!claims.free(p,LooseSpots.LICK,who,LooseSpots.LICK_CAPACITY,now)) return false;
                Site option=plan(p,from,scale);
                if(option==null) return false;
                choices.put(option.salt,option);
                return true;
            },claims,who,origin,RANGE,1,1,random,now);
            return choices.get(pos);
        }
    }

    @Override public boolean canUse() {
        long now=animal.level().getGameTime();
        // Stagger the first scan across a newly loaded herd.
        if(now<nextSearch||animal.tickCount<animal.individual()*60||!animal.onGround()||!ready()) return false;
        nextSearch=now+RETRY+animal.getRandom().nextInt(100);
        sites=Sites.live(animal.level());
        if(sites.halite==null&&sites.pile==null)return false;
        claims=Spots.Claims.of(animal.level());
        site=sites.reserve(animal.position(),animal.getScale(),claims,animal.getUUID(),animal.getRandom(),now);
        return site!=null;
    }

    @Override public void start() {
        elapsed=tick=0;
        planted=null;
        walk=Spots.approach(animal,site.stand,Elephant.WALK);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return site!=null&&animal.level()==sites.level&&(planted!=null||elapsed<160)
                &&tick<DURATION&&ready()&&walk.state()!=Spots.State.GAVE_UP;
    }

    static boolean pulse(int tick) {return tick==FIRST||tick==SECOND;}

    @Override public void tick() {
        if(site==null) return;
        if(!canContinueToUse()||!(animal.level() instanceof ServerLevel level)||!sites.intact(site)
                ||elapsed%10==0&&(!claims.refresh(site.salt,LooseSpots.LICK,animal.getUUID(),level.getGameTime())
                ||!sites.valid(site))) {stop();return;}
        elapsed++;
        var progress=walk.tick();
        if(progress==Spots.State.GAVE_UP) {stop();return;}
        if(progress!=Spots.State.ARRIVED) return;
        if(!animal.onGround()||!site.reached(animal.position())) {stop();return;}
        if(!site.aligned(animal.position())) {
            if(planted!=null) {stop();return;}
            animal.getMoveControl().setWantedPosition(site.stand.x,site.stand.y,site.stand.z,.24);
            return;
        }
        var hit=site.aim(animal.position());
        float yaw=(float)Math.toDegrees(Math.atan2(animal.getX()-hit.x,hit.z-animal.getZ()));
        animal.setYRot(Mth.approachDegrees(animal.getYRot(),yaw,16));
        animal.setYBodyRot(animal.getYRot());
        animal.getLookControl().setLookAt(hit.x,hit.y,hit.z);
        if(planted==null) {
            if(Math.abs(Mth.wrapDegrees(yaw-animal.getYRot()))>2
                    ||animal.getDeltaMovement().horizontalDistance()>(site.scrape()?.005:.015)) return;
            if(!sites.valid(site)) {stop();return;}
            planted=animal.position();
            animal.beginSalt(hit);
        }
        if(animal.position().distanceToSqr(planted)>(site.scrape()?.0004:.01)
                ||(pulse(tick)&&!sites.valid(site))) {stop();return;}
        animal.setSaltTick(tick);
        if(pulse(tick)&&level.hasNearbyAlivePlayer(hit.x,hit.y,hit.z,32)) {
            Vec3 dust=hit.relative(site.salt.getY()>=site.feetY?site.side:Direction.UP,.055);
            var flecks=new BlockParticleOption(ParticleTypes.BLOCK,level.getBlockState(site.salt));
            if(site.scrape()) {
                double spread=TUSK_OFFSET*animal.getScale()/16;
                for(int sign=-1;sign<=1;sign+=2) {
                    var tip=dust.relative(site.side.getClockWise(),sign*spread);
                    level.sendParticles(flecks,tip.x,tip.y,tip.z,2,.035,.075,.035,.012);
                }
            } else level.sendParticles(flecks,dust.x,dust.y,dust.z,4,.045,.04,.045,.012);
        }
        if(++tick>=DURATION) nextSearch=level.getGameTime()+COOLDOWN+animal.getRandom().nextInt(1200);
    }

    @Override public void stop() {
        if(site==null) return;
        claims.release(site.salt,LooseSpots.LICK,animal.getUUID());
        animal.getNavigation().stop();
        animal.setSaltTick(-1);
        site=null;
        walk=null;
        sites=null;
        claims=null;
    }
}
