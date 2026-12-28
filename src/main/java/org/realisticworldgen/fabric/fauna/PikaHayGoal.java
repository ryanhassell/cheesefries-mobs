package org.realisticworldgen.fabric.fauna;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.SiteLedger;
import org.realisticworldgen.fabric.mob.Spots;

/** A short return to an existing pile, including after winter stops the harvest. */
final class PikaHayGoal extends Goal {
    static final int DRY=120,VISIT=62,APPROACH=65,COOLDOWN=1800;
    private final Pika pika;
    private final Supplier<SiteLedger> ledger;
    private Level level;
    private SiteLedger.Revert hay;
    private BlockPos pile;
    private Vec3 centre;
    private long next;
    private int steps,sorting;

    PikaHayGoal(Pika pika,Supplier<SiteLedger> ledger) {
        this.pika=pika;
        this.ledger=ledger;
        setFlags(EnumSet.of(Flag.LOOK,Flag.MOVE));
    }

    static boolean ready(SiteLedger.Revert entry,long now) {
        long left=entry.due()-now;
        return left>0&&left<=Pika.CACHE_LIFE-DRY&&Pika.CACHE.kind().equals(entry.kind())
                &&entry.original().isAir()&&entry.expected().is(Blocks.LEAF_LITTER)
                &&entry.expected().getValue(BlockStateProperties.SEGMENT_AMOUNT)==4;
    }

    // Steer only across a short, level patch. Check both corners of a diagonal before moving.
    static boolean clear(Level level,BlockPos from,SiteLedger.Revert entry) {
        var to=entry.at();
        if(from.getY()!=to.getY()||from.distSqr(to)>9)return false;
        for(var p:BlockPos.betweenClosed(from,to)) {
            if(!level.hasChunkAt(p))return false;
            var state=level.getBlockState(p);
            if(p.equals(to)?!state.equals(entry.expected()):!state.isAir())return false;
            var below=p.below();
            var ground=level.getBlockState(below);
            if(!ground.getFluidState().isEmpty()||ground.is(Blocks.MAGMA_BLOCK)
                    ||!ground.isFaceSturdy(level,below,Direction.UP))return false;
        }
        return true;
    }

    private boolean idle() {
        return pika.isAlive()&&!pika.isNoAi()&&pika.hurtTime==0&&!pika.isOnFire()
                &&pika.onGround()&&!pika.isInWater()&&!pika.isInLava()&&!pika.isLeashed()
                &&!pika.isPassenger()&&!pika.isVehicle()&&!pika.clipping()&&pika.sprig().isAir()
                &&pika.getNavigation().isDone()&&pika.getTarget()==null
                &&!WildCompanions.bonded(pika)&&!WildCompanions.eating(pika);
    }
    @Override public boolean canUse() {
        var world=pika.level();
        long now=world.getGameTime();
        if(world.isClientSide()||now<next||pika.tickCount<40||!idle())return false;
        next=now+140+pika.getRandom().nextInt(60);
        var book=ledger.get();
        if(book==null||book.size()==0)return false;
        for(var entry:book.reverts()) {
            if(!ready(entry,now)||entry.due()-now<=VISIT+APPROACH||!clear(world,pika.blockPosition(),entry))continue;
            var pos=entry.at();
            if(!Spots.Claims.of(world).claim(pos,LooseSpots.GRAZE,pika.getUUID(),1,now))continue;
            level=world;
            hay=entry;
            pile=pos;
            centre=Vec3.atBottomCenterOf(pos);
            steps=sorting=0;
            return true;
        }
        return false;
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public boolean canContinueToUse() {
        return hay!=null&&level==pika.level()&&idle()&&level.getGameTime()<hay.due()
                &&(sorting>0?sorting<VISIT:steps<APPROACH)&&clear(level,pika.blockPosition(),hay);
    }
    @Override public void tick() {
        if(!canContinueToUse()) {stop();return;}
        long now=level.getGameTime();
        if(steps++%10==0) {
            var book=ledger.get();
            if(book==null||!book.reverts().contains(hay)
                    ||!Spots.Claims.of(level).refresh(pile,LooseSpots.GRAZE,pika.getUUID(),now)) {stop();return;}
        }
        double distanceSqr=pika.position().distanceToSqr(centre);
        double speed=pika.getDeltaMovement().horizontalDistance();
        if(distanceSqr>.01||speed>.01) {
            if(sorting>0) {stop();return;}
            // Ease the final 0.3 blocks. Let drag settle the feet before lowering the nose.
            if(distanceSqr>.09||distanceSqr>.01&&speed<.025)
                pika.getMoveControl().setWantedPosition(centre.x,centre.y,centre.z,distanceSqr>.09?.32:.12);
            return;
        }
        if(sorting++==0) {
            pika.sortHay(true);
            next=now+COOLDOWN;
        }
    }
    @Override public void stop() {
        if(hay==null)return;
        Spots.Claims.of(level).release(pile,LooseSpots.GRAZE,pika.getUUID());
        var move=pika.getMoveControl();
        if(move.hasWanted()&&move.getWantedX()==centre.x&&move.getWantedY()==centre.y&&move.getWantedZ()==centre.z)
            move.setWait();
        pika.sortHay(false);
        hay=null;
        level=null;
    }
}
