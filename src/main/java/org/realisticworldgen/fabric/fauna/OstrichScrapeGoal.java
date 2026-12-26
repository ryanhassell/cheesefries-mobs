package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdSeason;
import org.realisticworldgen.fabric.bird.EggClock;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestLedger;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.NaturalSite;

import static org.realisticworldgen.fabric.bird.BirdEggs.Species.OSTRICH;
import static org.realisticworldgen.fabric.bird.BirdNestBlock.*;

/** One wild pair, one clutch. No stock, player-bred or named adults build. */
final class OstrichScrapeGoal extends Goal {
    private static final NaturalSite.Quota LIMIT=new NaturalSite.Quota("ostrich_scrape",1,2);
    private final Ostrich bird;
    private BlockPos nest,seat;
    private Ostrich mate;
    private long next,refresh;
    private int steps;
    private boolean sat;

    OstrichScrapeGoal(Ostrich bird) {
        this.bird=bird;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    private boolean turn(ServerLevel level) {
        return level.dimension()==Level.OVERWORLD&&bird.male()!=Lion.daylight(level.getDefaultClockTime())
                &&bird.availableForScrape()&&bird.onGround();
    }

    private static boolean bare(ServerLevel level,BlockPos p) {
        if(!level.hasChunkAt(p)||!level.getWorldBorder().isWithinBounds(p)
                ||!level.getBlockState(p).is(Blocks.AIR)||!level.getBlockState(p.above()).isAir()
                ||!level.getBlockState(p.above(2)).isAir()) return false;
        var floor=level.getBlockState(p.below());
        return floor.is(Blocks.GRASS_BLOCK)||floor.is(Blocks.DIRT)||floor.is(Blocks.COARSE_DIRT)
                ||floor.is(Blocks.SAND)||floor.is(Blocks.RED_SAND);
    }

    private static boolean live(ServerLevel level,BlockPos p) {
        if(!level.hasChunkAt(p)) return false;
        var state=level.getBlockState(p);
        return state.is(BirdContent.BIRD_NEST)&&state.getValue(KIND)==Kind.SCRAPE&&finished(state)
                &&state.getValue(SPECIES)==OSTRICH&&!empty(state)&&state.getValue(HATCH)<EggClock.NESTLINGS;
    }

    private static boolean savanna(ServerLevel level,BlockPos p) {
        var planet=MobSpawns.planet(level);
        if(planet!=null) return OstrichContent.ostrichColumn(planet,p.getX(),p.getZ());
        var biome=level.getBiome(p);
        return biome.is(Biomes.SAVANNA)||biome.is(Biomes.SAVANNA_PLATEAU)||biome.is(Biomes.WINDSWEPT_SAVANNA);
    }

    private static boolean outsideSpawn(ServerLevel level,BlockPos p) {
        if(!(level.getServer() instanceof DedicatedServer server)||server.spawnProtectionRadius()<=0) return true;
        var home=level.getRespawnData();
        return home.dimension()!=level.dimension()||Math.max(Math.abs(home.pos().getX()-p.getX()),
                Math.abs(home.pos().getZ()-p.getZ()))>server.spawnProtectionRadius();
    }

    private boolean partner(ServerLevel level,Ostrich other) {
        return other.level()==level&&other.male()&&!other.laid&&other.getAge()==0&&other.availableForScrape()
                &&other.onGround()&&other.getBlockY()==bird.getBlockY()&&bird.distanceToSqr(other)<=36
                &&Canary.courtshipLoaded(bird.getEyePosition(),other.getEyePosition(),level::hasChunkAt)
                &&bird.hasLineOfSight(other);
    }

    private boolean ready(ServerLevel level,BlockPos p) {
        return !bird.male()&&!bird.laid&&bird.getAge()==0&&turn(level)&&bird.blockPosition().distManhattan(p)==1
                &&bare(level,bird.blockPosition())&&bare(level,p)&&NaturalSite.loaded(level,p)
                &&NaturalSite.griefing(level)&&outsideSpawn(level,p)&&bird.mayInteract(level,p)&&level.mayInteract(bird,p)
                &&level.canSeeSky(p)&&!bird.getBoundingBox().intersects(new AABB(p))
                &&level.getEntities(bird,new AABB(p),e->e.isAlive()).isEmpty();
    }

    // The ledger can retain unloaded positions. Filter by distance first, then check a short, level lane.
    @Override public boolean canUse() {
        if(!(bird.level() instanceof ServerLevel level)||level.getGameTime()<next) return false;
        long now=level.getGameTime();
        next=now+200+Math.floorMod(bird.getId(),37);
        if(!turn(level)||!level.hasChunkAt(bird.blockPosition())) return false;
        var here=bird.blockPosition();
        var ledger=NestLedger.of(level);
        var nearby=ledger.near(here,EggClock.COUNT_RADIUS,now);
        nearby.removeIf(hit->hit.entry().species()!=OSTRICH);
        nearby.sort(java.util.Comparator.comparingDouble(hit->hit.pos().distSqr(here)));
        for(var hit:nearby) {
            var p=hit.pos();
            if(p.getY()!=here.getY()||p.distSqr(here)>36||!live(level,p)
                    ||!NestClaims.free(level,p,bird.getUUID(),null)) continue;
            var perch=p.relative(Direction.getApproximateNearest(here.getX()-p.getX(),0,here.getZ()-p.getZ()));
            if(perch.getY()!=here.getY()||!lane(level,perch)) continue;
            nest=p;seat=perch;mate=null;
            return true;
        }
        if(!nearby.isEmpty()||bird.male()||bird.laid||bird.getAge()!=0||!NaturalSite.griefing(level)
                ||!BirdSeason.nesting(level,here)||!ledger.allows(here,OSTRICH,now)) return false;
        var family=level.getEntitiesOfClass(Ostrich.class,new AABB(here).inflate(EggClock.COUNT_RADIUS),Ostrich::isAlive);
        if(family.size()<2||family.size()>OSTRICH.localCap()-2) return false;
        Ostrich cock=null;
        for(var other:family) {
            if(other.isBaby()) return false;
            if(partner(level,other)) cock=other;
        }
        if(cock==null) return false;
        for(var dir:Direction.Plane.HORIZONTAL) {
            var p=here.relative(dir);
            if(!ready(level,p)||!NestClaims.free(level,p,bird.getUUID(),null)) continue;
            nest=p;seat=here;mate=cock;
            return true;
        }
        return false;
    }

    private boolean lane(ServerLevel level,BlockPos to) {
        var at=bird.blockPosition();
        if(at.getY()!=to.getY()||at.distSqr(to)>36) return false;
        for(var p:BlockPos.betweenClosed(at,to)) if(!bare(level,p)) return false;
        return level.getEntities(bird,new AABB(to),e->e.isAlive()).isEmpty();
    }

    @Override public void start() {
        if(nest==null||!(bird.level() instanceof ServerLevel level)
                ||!NestClaims.claim(level,nest,bird.getUUID(),null)) {nest=seat=null;mate=null;return;}
        bird.getNavigation().stop();
        steps=0;
        refresh=level.getGameTime()+100;
        if(mate!=null) {
            if(!lay(level)) {stop();return;}
            bird.laid=mate.laid=true;
            mate=null;
            NestLedger.touch(level,nest);
        }
    }

    private static boolean hasExit(ServerLevel level,BlockPos nest,BlockPos seat) {
        for(var dir:Direction.Plane.HORIZONTAL) {
            var p=nest.relative(dir);
            if(!p.equals(seat)&&bare(level,p)&&level.getEntities((net.minecraft.world.entity.Entity)null,new AABB(p),e->e.isAlive()).isEmpty()) return true;
        }
        return false;
    }

    private boolean lay(ServerLevel level) {
        if(!ready(level,nest)||!partner(level,mate)||!bird.blockPosition().equals(seat)
                ||NestLedger.of(level).near(nest,EggClock.COUNT_RADIUS,level.getGameTime()).stream()
                        .anyMatch(hit->hit.entry().species()==OSTRICH)
                ||!BirdSeason.nesting(level,nest)||!savanna(level,nest)
                ||!hasExit(level,nest,seat)||!NaturalSite.claim(level,nest,LIMIT).ok()) return false;
        var state=BirdContent.BIRD_NEST.defaultBlockState().setValue(KIND,Kind.SCRAPE)
                .setValue(SPECIES,OSTRICH).setValue(EGGS,2);
        return level.getBlockState(nest).is(Blocks.AIR)&&level.setBlock(nest,state,3)
                &&level.getBlockState(nest)==state;
    }

    boolean guarding(BlockPos pos) {return pos.equals(nest)&&bird.work()==Ostrich.Work.SIT_NEST&&sitting();}
    boolean sitting() {
        return sat&&bird.getDeltaMovement().horizontalDistanceSqr()<=.0004&&nest!=null&&bird.level() instanceof ServerLevel level&&turn(level)
                &&bird.blockPosition().equals(seat)&&bare(level,seat)&&live(level,nest);
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return nest!=null&&steps<(sat?600:200)&&bird.level() instanceof ServerLevel level&&turn(level)
                &&live(level,nest)&&bare(level,seat)&&(!sat||bird.blockPosition().equals(seat));
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        long now=bird.level().getGameTime();
        if(now>=refresh) {
            if(!NestClaims.claim(bird.level(),nest,bird.getUUID(),null)) {stop();return;}
            refresh=now+100;
        }
        steps++;
        bird.getLookControl().setLookAt(nest.getX()+.5,nest.getY()+.1,nest.getZ()+.5);
        if(bird.blockPosition().equals(seat)&&(sat||bird.position().distanceToSqr(Vec3.atBottomCenterOf(seat))<.09)) {sat=true;return;}
        if(!lane((ServerLevel)bird.level(),seat)) {stop();return;}
        var to=Vec3.atBottomCenterOf(seat);
        bird.getMoveControl().setWantedPosition(to.x,to.y,to.z,1.2);
    }
    @Override public void stop() {
        if(nest!=null) NestClaims.release(bird.level(),nest,bird.getUUID(),null);
        sat=false;nest=seat=null;mate=null;
    }
}
