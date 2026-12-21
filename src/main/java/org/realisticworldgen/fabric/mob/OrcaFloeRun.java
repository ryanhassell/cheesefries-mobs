package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.realisticworldgen.fabric.mob.WashFloeGoal.Phase;

import static org.realisticworldgen.fabric.mob.WashFloeGoal.RUN_UP;
import static org.realisticworldgen.fabric.mob.WashFloeGoal.LINE_TICKS;
import static org.realisticworldgen.fabric.mob.WashFloeGoal.RUN_TICKS;
import static org.realisticworldgen.fabric.mob.WashFloeGoal.DIVE_TICKS;
import static org.realisticworldgen.fabric.mob.WashFloeGoal.WASH_TICKS;
import static org.realisticworldgen.fabric.mob.WashFloeGoal.Phase.*;

/** One lane of a wave wash. Pick a face of the ice from the pod's centre and keep it even after crossing
 * the floe. All depths refer to the swimmer's feet, measured from the underside of the ice. */
record OrcaFloeRun(BlockPos ice, Direction face, Vec3 edge, Vec3 forward) {
    static OrcaFloeRun lane(BlockPos ice,double podX,double podZ,double station) {
        double x=ice.getX()+.5,z=ice.getZ()+.5;
        Direction face=Math.abs(x-podX)>Math.abs(z-podZ)
                ?(x>podX?Direction.EAST:Direction.WEST):(z>podZ?Direction.SOUTH:Direction.NORTH);
        var f=Vec3.atLowerCornerOf(face.getUnitVec3i());
        return new OrcaFloeRun(ice,face,new Vec3(x-f.z*station,ice.getY()-1.42,z+f.x*station),f);
    }

    // Matches OrcaThrows.STRETCH. Each adult contributes just its own part of the wave.
    boolean inWave(Vec3 p,double width) {return Math.abs(across(p))<=1.4+width*.5;}
    private double across(Vec3 p) {return (p.x-edge.x)*forward.z-(p.z-edge.z)*forward.x;}

    Vec3 start() {return edge.subtract(forward.scale(RUN_UP));}
    double along(Vec3 feet) {return feet.subtract(edge).dot(forward);}
    private boolean linedUp(Vec3 feet) {
        return Math.abs(feet.y-edge.y)<.4&&feet.distanceToSqr(start())<.8*.8;
    }

    private static final double TURN_DOWN=-7.3;
    // SwimControl turns down at most five degrees per tick. Lead the visible plunge by several strokes
    // so the whole 1.9-block body passes below the lip, then swim straight out instead of turning back.
    Vec3 aim(Phase phase,Vec3 feet) {
        if(phase==LINE) return linedUp(feet)?edge:start();
        if(phase==RUN&&along(feet)<TURN_DOWN) return edge;
        if(phase==WASH) return edge.add(forward.scale(9)).add(0,-1.6,0);
        return edge.add(forward.scale(2.5)).add(0,-3.38,0);
    }

    double pace(Phase phase,Vec3 feet) {
        return switch(phase) {
            case LINE -> linedUp(feet)?0:.8;
            case RUN -> along(feet)<TURN_DOWN?1.9:1.55;
            case DIVE -> 1.55;
            default -> .8;
        };
    }

    Phase advance(LevelReader sea,Phase phase,int ticks,Vec3 feet,AABB body,Vec3 drift,Vec3 heading) {
        Phase to=next(phase,ticks,feet,body.getYsize());
        if(to==NONE) return NONE;
        if(to==RUN&&phase==LINE) {
            // A swimmer coming from the lip may arrive facing out to sea. Let it turn before accelerating.
            if(heading.dot(forward)<.97||drift.lengthSqr()>.01) to=LINE;
            else if(!open(sea)) return NONE;
        }
        // Include the entire body and room for the next stroke, even if a block just changed.
        if(!clear(sea,body.expandTowards(drift).inflate(.07))) return NONE;
        if(to==WASH&&phase==DIVE&&!outlet(sea,ice)) return NONE;
        return to;
    }

    private Phase next(Phase phase,int ticks,Vec3 feet,double height) {
        double along=along(feet);
        if(phase!=LINE&&Math.abs(across(feet))>1.1) return NONE;
        return switch(phase) {
            case LINE -> ticks>LINE_TICKS?NONE:ticks>LINE_TICKS/2&&linedUp(feet)?RUN:LINE;
            case RUN -> ticks>RUN_TICKS||along>=0?NONE:along>=-3.2?DIVE:RUN;
            case DIVE -> ticks>DIVE_TICKS||along>1.5?NONE:
                    along>=.5&&feet.y+height<ice.getY()-.1?WASH:DIVE;
            case WASH -> ticks>WASH_TICKS?NONE:WASH;
            default -> NONE;
        };
    }

    static boolean floating(LevelReader sea,BlockPos p) {
        if(!sea.hasChunkAt(p)) return false;
        var b=sea.getBlockState(p);
        return (b.is(Blocks.ICE)||b.is(Blocks.PACKED_ICE)||b.is(Blocks.BLUE_ICE)
                ||b.is(Blocks.FROSTED_ICE)||b.is(Blocks.SNOW_BLOCK))
                &&sea.getBlockState(p.below()).is(Blocks.WATER);
    }

    boolean onRim(LevelReader sea,BlockPos p) {
        if(!outlet(sea,p)) return false;
        int dx=p.getX()-ice.getX(),dz=p.getZ()-ice.getZ();
        if(dx*forward.x+dz*forward.z!=0) return false;
        for(int i=1;i<Math.abs(dx)+Math.abs(dz);i++)
            if(!floating(sea,ice.offset(i*Integer.signum(dx),0,i*Integer.signum(dz)))) return false;
        return true;
    }

    // A narrow rim with open water beyond it. Never push someone toward a bank or under a ceiling.
    boolean outlet(LevelReader sea,BlockPos p) {
        if(p.getY()!=ice.getY()||!floating(sea,p)) return false;
        for(int i=1;i<=3;i++) {
            var q=p.relative(face,i);
            if(!sea.hasChunkAt(q)||!sea.getBlockState(q.above()).isAir()
                    ||!sea.getBlockState(q.above(2)).isAir()||!sea.getBlockState(q.above(3)).isAir()
                    ||!sea.getBlockState(q.below()).is(Blocks.WATER)) return false;
            if(!sea.getBlockState(q).is(Blocks.WATER)&&(i!=1||!floating(sea,q))) return false;
        }
        return true;
    }

    // Only when a real dry quarry is on ice. Check the surface approach and deep exit before committing.
    boolean open(LevelReader sea) {
        if(!outlet(sea,ice)) return false;
        Vec3 lip=edge.subtract(forward.scale(2));
        return clear(sea,new AABB(start(),lip).inflate(.96,0,.96).expandTowards(0,1.9,0))
                &&clear(sea,new AABB(lip,edge.add(forward.scale(4))).inflate(.96,0,.96)
                        .setMaxY(ice.getY()).setMinY(ice.getY()-5));
    }

    static boolean clear(LevelReader sea,AABB box) {
        var p=new BlockPos.MutableBlockPos();
        for(int x=(int)Math.floor(box.minX);x<box.maxX;x++)
            for(int z=(int)Math.floor(box.minZ);z<box.maxZ;z++) {
                if(!sea.hasChunkAt(p.set(x,(int)Math.floor(box.minY),z))) return false;
                for(int y=(int)Math.floor(box.minY);y<box.maxY;y++)
                    if(!sea.getBlockState(p.setY(y)).is(Blocks.WATER)) return false;
            }
        return true;
    }
}
