package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** LF2-B6. After a hit on the bank, paddle out and float with the nose up. Leave the
 * ordinary panic goal in charge when there is no safe entry away from the attacker. */
final class CapybaraRefuge extends Goal {
    private static final int MAX_TICKS=78, FLOAT_TICKS=28;
    private final Capybara animal;
    private LivingEntity attacker;
    private Route route;
    private int seen=Integer.MIN_VALUE,age,floating;

    CapybaraRefuge(Capybara animal) {
        this.animal=animal;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    private boolean free() {
        return animal.isAlive()&&animal.stage()==BankWalker.LAND&&!animal.isLeashed()&&!animal.isPassenger()
                &&!animal.isVehicle()&&!animal.isOnFire()&&animal.getAirSupply()>100;
    }

    static boolean recent(int now,int hit,int seen) {
        return hit!=seen&&now-hit>=4&&now-hit<=30;
    }

    @Override public boolean canUse() {
        if(!animal.alarmed())return false;
        int hit=animal.getLastHurtByMobTimestamp();
        if(!recent(animal.tickCount,hit,seen)||!free()||!animal.onGround()||animal.isInWater())return false;
        seen=hit; // at most one search per attack, including a miss
        var foe=animal.getLastHurtByMob();
        if(foe==null||!foe.isAlive()||foe.level()!=animal.level())return false;
        route=find(animal.level(),animal.position(),foe.position());
        if(route==null)return false;
        attacker=foe;
        return true;
    }

    @Override public void start() {
        animal.getNavigation().stop();
        age=floating=0;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return route!=null&&age<MAX_TICKS&&floating<FLOAT_TICKS&&free()&&animal.alarmed()
                &&!animal.horizontalCollision&&animal.getLastHurtByMobTimestamp()==seen
                &&attacker.isAlive()&&attacker.level()==animal.level()
                &&route.away(animal.position(),attacker.position());
    }
    @Override public void stop() {
        route=null;
        attacker=null;
    }
    @Override public void tick() {
        if(!canContinueToUse()||!route.clear(animal.level(),animal.position())) {
            route=null;
            return;
        }
        age++;
        Vec3 feet=animal.position();
        boolean wet=animal.isInWater();
        Vec3 motion=route.motion(feet,animal.getDeltaMovement().y,wet);
        if(wet&&motion.horizontalDistanceSqr()<.001)floating++;
        float yaw=Mth.approachDegrees(animal.getYRot(),route.dir.toYRot(),28);
        animal.setYRot(yaw);
        animal.setYBodyRot(yaw);
        animal.setYHeadRot(yaw);
        animal.setDeltaMovement(motion);
    }

    /** Flat, dry approach, two water cells and a clear third one beyond the nose.
     * A source block is intentional. Never aim for a current, a vent or a waterlogged obstacle. */
    private static boolean open(LevelReader level,BlockPos p) {
        return level.hasChunkAt(p)&&level.getBlockState(p).isAir()&&level.getBlockState(p.above()).isAir();
    }
    private static boolean dry(LevelReader level,BlockPos p) {
        var under=level.getBlockState(p.below());
        return under.getFluidState().isEmpty()&&!under.is(Blocks.MAGMA_BLOCK)&&!under.is(Blocks.CAMPFIRE)
                &&!under.is(Blocks.SOUL_CAMPFIRE)&&(under.is(Blocks.MUD)||under.isFaceSturdy(level,p.below(),Direction.UP));
    }
    private static boolean water(LevelReader level,BlockPos p) {
        var state=level.getBlockState(p.below());
        return state.is(Blocks.WATER)&&state.getFluidState().isSource()
                &&!level.getBlockState(p.below(2)).is(Blocks.MAGMA_BLOCK);
    }

    static Route find(LevelReader level,Vec3 feet,Vec3 foe) {
        // A vanilla mud bank supports the feet two pixels below the nominal rim.
        BlockPos origin=BlockPos.containing(feet.x,feet.y+.125,feet.z);
        if(!open(level,origin)||!dry(level,origin))return null;
        double ground=origin.getY()-(level.getBlockState(origin.below()).is(Blocks.MUD)?.125:0);
        if(Math.abs(feet.y-ground)>.01)return null;
        Route best=null;
        double score=-1;
        for(Direction dir:Direction.Plane.HORIZONTAL) {
            double away=(feet.x-foe.x)*dir.getStepX()+(feet.z-foe.z)*dir.getStepZ();
            if(away<0||away<=score)continue;
            for(int i=1;i<=4;i++) {
                var p=origin.relative(dir,i);
                if(!open(level,p))break;
                if(dry(level,p))continue;
                if(water(level,p)&&open(level,p.relative(dir))&&water(level,p.relative(dir))
                        &&open(level,p.relative(dir,2))&&water(level,p.relative(dir,2))) {
                    Route candidate=new Route(origin,dir,i);
                    if(!candidate.away(feet,foe)||!candidate.clear(level,feet))break;
                    best=candidate;
                    score=away;
                }
                break;
            }
        }
        return best;
    }

    record Route(BlockPos origin,Direction dir,int shore) {
        boolean away(Vec3 feet,Vec3 foe) {
            // A diagonally offset animal must not turn towards the threat to centre itself.
            double dx=feet.x-foe.x,dz=feet.z-foe.z;
            if(dx*dir.getStepX()+dz*dir.getStepZ()<0)return false;
            var goal=origin.relative(dir,shore+1);
            return dx*(goal.getX()+.5-feet.x)+dz*(goal.getZ()+.5-feet.z)>=-1e-6;
        }

        boolean clear(LevelReader level,Vec3 feet) {
            var p=BlockPos.containing(feet.x,origin.getY(),feet.z);
            int along=(p.getX()-origin.getX())*dir.getStepX()+(p.getZ()-origin.getZ())*dir.getStepZ();
            if(along<0||along>shore+1||!p.equals(origin.relative(dir,along))
                    ||feet.y<origin.getY()-.72||feet.y>origin.getY()+.2)return false;
            // A .77-wide swimmer can straddle a side column until it lines up with the lane.
            Direction side=dir.getClockWise();
            double offset=(feet.x-p.getX()-.5)*side.getStepX()+(feet.z-p.getZ()-.5)*side.getStepZ();
            if(offset<0)side=side.getOpposite();
            for(int i=along;i<=Math.min(shore+2,along+2);i++) {
                var cell=origin.relative(dir,i);
                if(!open(level,cell)||!(i<shore?dry(level,cell):water(level,cell)))return false;
                if(Math.abs(offset)>.11&&i<=along+1) {
                    var flank=cell.relative(side);
                    if(!open(level,flank)||!(i<shore?dry(level,flank):water(level,flank)))return false;
                }
            }
            return true;
        }

        Vec3 motion(Vec3 feet,double vertical,boolean wet) {
            var delta=Vec3.atBottomCenterOf(origin.relative(dir,shore+1)).subtract(feet);
            var flat=delta.multiply(1,0,1);
            double speed=Math.min(wet?.135:.195,flat.horizontalDistance()*.32);
            double rise=wet?Math.clamp((delta.y-.51)*.28+.006,-.08,.14):vertical;
            return flat.normalize().scale(speed).add(0,rise,0);
        }
    }
}
