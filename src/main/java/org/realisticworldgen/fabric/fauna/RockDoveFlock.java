package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.Heights;
import org.realisticworldgen.fabric.RegionalWeatherService;
import org.realisticworldgen.fabric.bird.*;
import org.realisticworldgen.fabric.mob.MobSpawns;

import java.util.ArrayList;

/** One flock owns one ledge. A feeding patch is chosen without consulting underground features. */
public final class RockDoveFlock extends BirdFlock {
    private static final BirdEggs.Species DOVE=BirdEggs.Species.ROCK_DOVE;
    private static final EntityDataAccessor<Boolean> LOOSE=SynchedEntityData.defineId(RockDoveFlock.class,EntityDataSerializers.BOOLEAN);
    private BlockPos ledge,field;
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOOSE,false);
    }
    private int nextTrip,tripTicks,arcEnd;
    private boolean returning;
    public static final int COMMUTE_RANGE=96;
    static final int OPEN_TICKS=40;
    private DoveWatch watch;
    private int spread,previousSpread;

    public RockDoveFlock(EntityType<? extends BirdFlock> type,Level level) {super(type,level);}

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                  EntitySpawnReason reason,SpawnGroupData group) {
        var data=super.finalizeSpawn(level,difficulty,reason,group);
        setCount(rollCount(random,8,20));
        ledge=blockPosition().immutable();
        roost(ledge,wall(ledge));
        nextTrip=tickCount+60+random.nextInt(60);
        return data;
    }

    private Direction wall(BlockPos at) {
        for(var d:Direction.Plane.HORIZONTAL) {
            var side=at.relative(d);
            if(level().hasChunkAt(side)&&level().getBlockState(side).isSolidRender()) return d;
        }
        return Direction.NORTH;
    }

    @Override protected boolean canForage() {return false;}

    @Override protected int surfaceAt(int x,int z) {
        if(!level().hasChunkAt(new BlockPos(x,0,z))) return blockPosition().getY()-3;
        return super.surfaceAt(x,z);
    }

    @Override protected boolean landable(BlockPos at) {
        return supported(level(),at,false);
    }

    static boolean daytime(long ticks) {return Math.floorMod(ticks,24000)<11600;}

    // A fledgling flock starts above its nest. Ordinary roosts need a dry, intact floor.
    private static boolean supported(LevelReader level,BlockPos at) {
        return supported(level,at,true);
    }

    static boolean supported(LevelReader level,BlockPos at,boolean allowNest) {
        if(!level.hasChunkAt(at)) return false;
        var cell=level.getBlockState(at);
        if(!cell.getFluidState().isEmpty()||!cell.getCollisionShape(level,at).isEmpty()
                ||cell.is(Blocks.FIRE)||cell.is(Blocks.SOUL_FIRE)) return false;
        var below=at.below();
        var floor=level.getBlockState(below);
        if(floor.getBlock() instanceof BirdNestBlock&&floor.getValue(BirdNestBlock.KIND)==BirdNestBlock.Kind.LEDGE
                &&floor.getValue(BirdNestBlock.SPECIES)==DOVE) {
            if(!allowNest)return false;
            below=below.below();
            floor=level.getBlockState(below);
        }
        return !floor.is(Blocks.MAGMA_BLOCK)&&floor.getFluidState().isEmpty()&&floor.isFaceSturdy(level,below,Direction.UP);
    }

    // Glass lets skylight through and still blocks a vertical departure or descent.
    private static boolean openColumn(LevelReader level,BlockPos at) {
        return level.hasChunkAt(at)&&Heights.free(level,Heightmap.Types.MOTION_BLOCKING,at.getX(),at.getZ())<=at.getY();
    }

    private static boolean reachableHome(LevelReader level,BlockPos at) {
        return supported(level,at)&&openColumn(level,at);
    }

    // The flight descends vertically. Require a clear approach, rock at the back and an open drop.
    private static boolean shelf(LevelReader level,BlockPos at) {
        if(!level.hasChunkAt(at)||!level.getBlockState(at).isAir()||!level.getBlockState(at.above()).isAir()
                ||!level.canSeeSky(at)||!openColumn(level,at)) return false;
        var terrain=new NestSites.LevelTerrain(level);
        if(!terrain.stone(at.below())||!terrain.solid(at.below())) return false;
        boolean wall=false,drop=false;
        for(var d:Direction.Plane.HORIZONTAL) {
            var side=at.relative(d);
            if(!level.hasChunkAt(side)) continue;
            if(terrain.stone(side)&&terrain.solid(side)) wall=true;
            if(level.getBlockState(side).isAir()&&level.getBlockState(side.below()).isAir()) drop=true;
        }
        return wall&&drop;
    }

    static BlockPos returnLedge(LevelReader level,BlockPos home) {
        if(!level.hasChunkAt(home)) return null;
        if(reachableHome(level,home)) return home;
        for(var d:Direction.Plane.HORIZONTAL) {
            var side=home.relative(d);
            if(shelf(level,side)) return side;
        }
        return null;
    }

    // Only an intact commute can carry the diversion. Fall back to ordinary alarm flight on obstruction.
    void checkTrip() {
        if(mode()==Mode.STREAM&&(stream()==null||++tripTicks>880||horizontalCollision
                ||!level().hasChunkAt(BlockPos.containing(stream().route().get(waypoint())))
                // A clear arrival can brush the cliff. Check the destination before breaking formation.
                ||verticalCollision&&waypoint()==stream().route().size()-1&&stream().roostAt()!=null
                        &&!openColumn(level(),stream().roostAt()))) {
            startWheel(getX()+1,getZ());
            nextTrip=tickCount+180;
        }
    }

    // A feeding flock can stay grounded after its floor is dug out or flooded.
    // Check just its actual footing, which may differ from the morning destination after a flush.
    boolean checkField() {
        if(((tickCount+seed())&7)!=0||mode()!=Mode.FEED)return false;
        var at=blockPosition();
        if(landable(at))return false;
        if(at.equals(field))field=null;
        resetFallDistance();
        startWheel(getX()+1,getZ());
        return true;
    }

    @Override public void serverStep() {
        if(!(level() instanceof ServerLevel server)) return;
        if(ledge==null) ledge=blockPosition().immutable();
        checkTrip();
        // Mob.move accumulates fall distance even on a powered descent. A landing must not
        // damage the flock and trigger a second, spurious panic wheel.
        if(mode()!=Mode.FEED) resetFallDistance();
        super.serverStep();
        updateDiversion();
        if(mode()==Mode.STREAM||mode()==Mode.WHEEL||checkField()) return;
        if(mode()==Mode.ROOST&&((tickCount+seed())&31)==0&&server.hasChunkAt(ledge)&&!supported(server,ledge)) {
            startWheel(getX()+1,getZ());
            nextTrip=tickCount+180;
            return;
        }
        if(mode()==Mode.ROOST && ((tickCount+seed())&255)==0) duty(server);
        if(((tickCount+seed())&511)==0&&!isSilent()&&Math.floorMod(server.getDefaultClockTime(),24000)<13300)
            playSound(BigFaunaCall.ROCK_DOVE_COO.event(),.22F,.97F+.06F*random.nextFloat());
        if(tickCount<nextTrip) return;
        nextTrip=tickCount+100;
        boolean day=daytime(server.getDefaultClockTime());
        if(mode()==Mode.ROOST&&day) {
            if(!openColumn(server,blockPosition())) return;
            if(field==null||!landable(field)||!openColumn(server,field)) field=findField(server);
            if(field!=null) fly(server,field,false);
        } else if(mode()==Mode.FEED&&!day) {
            if(!openColumn(server,blockPosition())) return;
            var home=returnLedge(server,ledge);
            if(home!=null) fly(server,home,true);
        }
    }

    private BlockPos findField(ServerLevel server) {
        int start=random.nextInt(12);
        for(int i=0;i<12;i++) {
            double heading=(start+i)*Math.PI/6;
            int radius=36+random.nextInt(17);
            int x=ledge.getX()+(int)Math.round(radius*Math.cos(heading));
            int z=ledge.getZ()+(int)Math.round(radius*Math.sin(heading));
            if(!server.hasChunkAt(new BlockPos(x,0,z))) continue;
            int y=Heights.top(server,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)+1;
            BlockPos at=new BlockPos(x,y,z);
            if(Math.abs(y-ledge.getY())<=12&&landable(at)&&server.canSeeSky(at)) return at;
        }
        return null;
    }

    private void fly(ServerLevel server,BlockPos to,boolean home) {
        Vec3 dest=Vec3.atBottomCenterOf(to);
        double high=Math.max(dest.y,getY())+22;
        if(high>=server.getMaxY()) return;
        Vec3 a=new Vec3(getX(),high,getZ()),b=new Vec3(dest.x,high,dest.z);
        for(int i=0;i<=12;i++) {
            BlockPos p=BlockPos.containing(a.lerp(b,i/12.0));
            if(!server.hasChunkAt(p)||!server.canSeeSky(p)) {if(!home) field=null;return;}
        }
        var weather=RegionalWeatherService.sampleAt(server,getX(),getZ());
        Vec3 wind=weather==null?Vec3.ZERO:new Vec3(weather.windXMps(),0,weather.windZMps());
        var flight=DoveRoute.plan(MobSpawns.planet(server),new DoveRoute.Leg(a,b),wind,seed());
        startTrip(flight,to,home);
    }
    void startTrip(DoveRoute.Flight flight,BlockPos to,boolean home) {
        var route=new ArrayList<>(flight.path());
        route.add(Vec3.atBottomCenterOf(to));
        tripTicks=0;
        arcEnd=flight.confused()?DoveRoute.ARC+1:0;
        returning=home;
        watch=null;
        entityData.set(LOOSE,false);
        beginStream(new Stream(route,home?End.ROOST:End.FEED,to,home?wall(to):Direction.UP));
    }

    void updateDiversion() {
        if(mode()!=Mode.STREAM)arcEnd=0;
        boolean loose=mode()==Mode.STREAM&&waypoint()>1&&waypoint()<=arcEnd;
        entityData.set(LOOSE,loose);
        if(!loose) watch=null;
        else if(!level().isClientSide()) {
            if(watch==null) watch=new DoveWatch();
            watch.tick(this);
        }
    }

    public boolean confused() {return mode()==Mode.STREAM&&entityData.get(LOOSE);}
    // A commute is watched as a whole flock. The normal distance uses the size of a single bird.
    @Override public boolean shouldRenderAtSqrDistance(double distance) {
        if(mode()!=Mode.STREAM)return super.shouldRenderAtSqrDistance(distance);
        double range=COMMUTE_RANGE*Math.min(1,Entity.getViewScale());
        return distance<=range*range;
    }
    @Override public void aiStep() {
        super.aiStep();
        if(level().isClientSide())easeSpread();
    }
    void easeSpread() {
        if(mode()!=Mode.STREAM)previousSpread=spread=0;
        else if(tickCount<=1&&confused())previousSpread=spread=OPEN_TICKS;
        else {
            previousSpread=spread;
            spread=Math.clamp(spread+(confused()?1:-1),0,OPEN_TICKS);
        }
    }
    public float spread(float partial) {
        if(mode()!=Mode.STREAM)return 0;
        float t=(previousSpread+(spread-previousSpread)*partial)/OPEN_TICKS;
        return t*t*(3-2*t);
    }
    public boolean returning() {return mode()==Mode.STREAM&&returning;}

    @Override public void land(Vec3 at) {resetFallDistance();super.land(at);setArea(at);}
    @Override public void roost(BlockPos at,Direction face) {
        if(returning()) {
            // The cliff can change in flight. Only a successful landing moves the saved home.
            if(!(at.equals(ledge)?reachableHome(level(),at):shelf(level(),at))) {
                startWheel(getX()+1,getZ());
                return;
            }
            ledge=at.immutable();
        }
        resetFallDistance();super.roost(at,face);setArea(position());
    }

    private void duty(ServerLevel level) {
        if(!level.hasChunkAt(ledge)||!BirdSeason.nesting(level,ledge)||
                !level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)) return;
        BlockPos at=nextNest();
        if(at!=null) {
            if(!level.hasChunkAt(at)) return;
            var state=level.getBlockState(at);
            if(!Nests.isNest(state,BirdNestBlock.Kind.LEDGE)||state.getValue(BirdNestBlock.SPECIES)!=DOVE) {
                releaseNest(at);
                NestClaims.release(level,at,getUUID(),null);
                return;
            }
            if(!NestClaims.claim(level,at,getUUID(),null)) return;
            if(!BirdNestBlock.finished(state)) Nests.build(level,at,state);
            else if(state.getValue(BirdNestBlock.EGGS)<2&&BirdNestBlock.laid(state,DOVE)!=null)
                Nests.lay(level,at,state,DOVE);
            return;
        }
        if(!NestLedger.allows(level,ledge,DOVE)) return;
        var site=NestSites.ledge(new NestSites.LevelTerrain(level),ledge,random,
                p->!p.equals(ledge)&&level.hasChunkAt(p)&&NestClaims.free(level,p,getUUID(),null));
        if(site==null) return;
        var pos=site.pos();
        var nest=Nests.fresh(level,pos,BirdNestBlock.Kind.LEDGE,DOVE);
        if(nest==null||!NestClaims.claim(level,pos,getUUID(),null)) return;
        if(!level.setBlock(pos,nest,3)) {NestClaims.release(level,pos,getUUID(),null);return;}
        NestLedger.of(level).plan(pos,DOVE,BirdNestBlock.Kind.LEDGE,level.getGameTime());
        addNest(pos);
    }

    static LevelClock.Fledger fledger(LevelClock.Fledger previous) {
        return (level,nest,species,n)->{
            if(species!=DOVE) {previous.fledge(level,nest,species,n);return;}
            var at=Vec3.atCenterOf(nest);
            var flock=level.getEntitiesOfClass(RockDoveFlock.class,new AABB(at,at).inflate(64),f->f.isAlive())
                    .stream().min(java.util.Comparator.comparingDouble(f->f.distanceToSqr(at))).orElse(null);
            if(flock!=null) {flock.fledge(n);return;}
            var young=RockDoveContent.ROCK_DOVE.create(level,EntitySpawnReason.NATURAL);
            if(young==null) return;
            young.ledge=nest.above();
            young.roost(young.ledge,young.wall(young.ledge));
            young.setCount(Math.max(COUNT_MIN,n));
            young.setStocked(true);
            level.addFreshEntity(young);
        };
    }

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if(ledge!=null) output.putLong("DoveLedge",ledge.asLong());
        if(field!=null) output.putLong("DoveField",field.asLong());
    }
    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        arcEnd=previousSpread=spread=0;
        entityData.set(LOOSE,false);
        ledge=BlockPos.of(input.getLongOr("DoveLedge",blockPosition().asLong()));
        field=input.getLong("DoveField").map(BlockPos::of).orElse(null);
    }
}
