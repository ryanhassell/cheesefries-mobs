package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.planet.Deposits;

/** A brief pause to nose loose grit while roaming across an exposed showing. No ore-seeking path. */
final class MarmotShowingGoal extends Goal {
    private static final Identifier AIR=Identifier.parse("minecraft:air");
    private static final Identifier FLOAT=Identifier.parse("realistic_worldgen:ore_float_gold");
    private static final Identifier VEIN=Identifier.parse("realistic_worldgen:calcite_gold_ore");
    private static final int SNIFF=6;
    private static final double GRIT_HEIGHT=.15;
    private final Marmot animal;
    private BlockPos feet,last;
    private ServerLevel origin;
    private Showing showing;
    private int next,elapsed;

    MarmotShowingGoal(Marmot animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    record Showing(BlockPos at,boolean loose) {
        Vec3 surface() {return Vec3.atBottomCenterOf(at).add(0,loose?GRIT_HEIGHT:1.05,0);}
    }

    /** A real loose fragment has no placeable item. For solid ore, verify the exact exposed
     * block against its source after seeing it. No map query for rock, cover or empty ground. */
    static Showing find(Sett.Site site,BlockPos feet,Function<BlockPos,Identifier> read,Predicate<BlockPos> gold) {
        return find(site,feet,null,read,gold);
    }

    // The eye and the air above the pile are in adjoining cells. At the shared
    // edge the sightline to the grit must still be above the lip of the step.
    private static boolean seesOverLip(BlockPos feet,Vec3 eye,Direction side) {
        double back=.5-(eye.x-feet.getX()-.5)*side.getStepX()-(eye.z-feet.getZ()-.5)*side.getStepZ();
        return (eye.y-feet.getY())*.5>back*(1-GRIT_HEIGHT);
    }

    static Showing find(Sett.Site site,BlockPos feet,Vec3 eye,Function<BlockPos,Identifier> read,Predicate<BlockPos> gold) {
        if(!local(site,feet))return null;
        var at=read.apply(feet);
        if(FLOAT.equals(at))return new Showing(feet,true);
        if(!AIR.equals(at))return null;
        var under=feet.below();
        if(VEIN.equals(read.apply(under))&&gold.test(under))return new Showing(under,false);

        // A marmot still has to stand within eight of a mouth. Only a visible loose
        // pile may be one step beyond that boundary, still inside the home range.
        boolean standing=eye!=null&&feet.equals(BlockPos.containing(eye));
        Showing downhill=null;
        for(var side:Direction.Plane.HORIZONTAL) {
            var cell=feet.relative(side);
            boolean near=local(site,cell);
            boolean lip=standing&&downhill==null&&seesOverLip(feet,eye,side)
                    &&cell.below().distSqr(site.centre())<=Marmot.LEASH*Marmot.LEASH;
            if(!near&&!lip)continue;
            var cover=read.apply(cell);
            if(near&&FLOAT.equals(cover))return new Showing(cell,true);
            if(!AIR.equals(cover))continue;
            var floor=cell.below();
            var below=read.apply(floor);
            if(near&&VEIN.equals(below)&&gold.test(floor))return new Showing(floor,false);
            if(lip&&FLOAT.equals(below))downhill=new Showing(floor,true);
        }
        return downhill;
    }

    private static Identifier read(Level level,BlockPos at,int feetY) {
        if(!level.isInWorldBounds(at))return null;
        var chunk=level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
        if(chunk==null)return null;
        var state=chunk.getBlockState(at);
        if(state.isAir())return AIR;
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if(at.getY()<feetY&&FLOAT.equals(id)&&!state.getFluidState().isEmpty())return null;
        return id;
    }

    private static boolean gold(Level level,BlockPos at) {
        var planet=MobSpawns.planet(level);
        if(planet==null)return false;
        int x=at.getX(),z=at.getZ();
        return MarmotColonies.oreOf(Deposits.of(planet).near(x,z,x,z)).gold(x,at.getY(),z);
    }

    static boolean local(Sett.Site site,BlockPos cell) {
        if(site==null||cell.distSqr(site.centre())>Marmot.LEASH*Marmot.LEASH)return false;
        for(var m:site.mouths()) if(m.face()==Direction.UP&&cell.distSqr(m.cell())<=64)return true;
        return false;
    }

    private Showing find(ServerLevel level,BlockPos pos) {
        return find(animal.sett(),pos,animal.getEyePosition(),p->read(level,p,pos.getY()),p->gold(level,p));
    }

    private boolean willing() {
        return animal.calmForDust()&&animal.getTarget()==null&&animal.mind().awake(animal)>=.5
                &&Math.abs(animal.getY()-animal.getBlockY())<.01;
    }

    @Override public boolean canUse() {
        if(animal.tickCount<next||!(animal.level() instanceof ServerLevel level)||animal.sett()==null)return false;
        next=animal.tickCount+20;
        var pos=animal.blockPosition();
        if(last!=null&&last.distSqr(pos)<=9)return false;
        last=null;
        if(!willing())return false;
        showing=find(level,pos);
        if(showing==null)return false;
        origin=level;
        feet=pos;
        return true;
    }

    @Override public void start() {
        animal.getNavigation().stop();
        elapsed=0;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canContinueToUse() {
        return showing!=null&&animal.level()==origin&&elapsed<SNIFF+Marmot.DUST_TICKS&&feet.equals(animal.blockPosition())
                &&willing()&&local(animal.sett(),feet);
    }

    @Override public void tick() {
        if(!(animal.level() instanceof ServerLevel level)||!canContinueToUse()) {stop();return;}
        var point=showing.surface();
        animal.getLookControl().setLookAt(point.x,point.y,point.z,40,35);
        if(++elapsed!=SNIFF)return;
        if(!showing.equals(find(level,feet))) {stop();return;}
        last=feet;
        next=animal.tickCount+600;
        level.broadcastEntityEvent(animal,EntityEvent.SHAKE_WETNESS);
        level.sendParticles(ParticleTypes.WAX_ON,point.x,point.y,point.z,3,.08,.035,.08,.025);
    }

    @Override public void stop() {
        origin=null;
        feet=null;
        showing=null;
    }
}
