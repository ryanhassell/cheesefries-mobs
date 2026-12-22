package org.realisticworldgen.fabric.mob;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;

/** RL-34. Belongs only to one uninterrupted fresh catch. The actual item
 *  changes mouths once. Only the recipient's normal swallow credits food. */
final class OtterProvision {
    enum Result {APPROACH,GIVEN,KEEP}
    static final int EAT=110,WAIT=85;
    static final double REACH=1.55,RANGE=6;
    private final ItemStack catchItem;
    private final UUID child;
    private final BlockPos pool;
    private Vec3 order;
    private double speed;
    private int ticks;
    private OtterPerchGoal guest;

    OtterProvision(ItemStack meal,UUID child,BlockPos pool) {
        catchItem=meal;
        this.child=child;
        this.pool=pool;
    }

    static boolean fish(ItemStack stack) {
        return stack.is(Items.COD)||stack.is(Items.SALMON)||stack.is(Items.TROPICAL_FISH);
    }

    double score(BlockPos seat,BlockPos from) {
        double d=seat.distSqr(pool);
        return -Math.sqrt(seat.distSqr(from))+(d<=RANGE*RANGE?14-2*Math.sqrt(d):0);
    }

    static boolean inReach(LevelReader level,Vec3 here,Vec3 there) {
        if(here.distanceToSqr(there)>RANGE*RANGE||Math.abs(here.y-there.y)>1.25) return false;
        var a=BlockPos.containing(here);
        var b=BlockPos.containing(there);
        return level.hasChunksAt(BlockPos.min(a,b),BlockPos.max(a,b));
    }

    boolean approachingCrayfish() {
        return ticks>0&&OtterPrey.crunchesLikeCrayfish(catchItem);
    }

    private static boolean readyForCrayfish(RiverOtter otter) {
        return !otter.restingFromCrayfish()&&!otter.isInLava()&&!otter.isInPowderSnow
                &&(otter.isInWater()||otter.onGround());
    }

    Result offer(RiverOtter parent,ItemStack meal,boolean surface) {
        var pup=parent.pupForMeal();
        if(pup==null||!child.equals(pup.getUUID())||parent.getMainHandItem()!=catchItem
                ||!inReach(parent.level(),parent.position(),pup.position())) return Result.KEEP;
        if(parent.isUnderWater()||pup.isUnderWater()) return Result.KEEP;
        boolean shell=OtterPrey.crunchesLikeCrayfish(catchItem);
        if(shell&&(!readyForCrayfish(parent)||!readyForCrayfish(pup))) return Result.KEEP;
        if(parent.distanceToSqr(pup)<=REACH*REACH) {
            if(!parent.hasLineOfSight(pup)||!give(parent.getMainHandItem(),meal,pup.getMainHandItem(),
                    stack->parent.setItemSlot(EquipmentSlot.MAINHAND,stack),
                    stack->pup.setItemSlot(EquipmentSlot.MAINHAND,stack))) return Result.KEEP;
            pup.setGuaranteedDrop(EquipmentSlot.MAINHAND);
            if(shell) parent.provisionedCrayfish();
            return Result.GIVEN;
        }
        // On a dry approach the pup comes to the perch. Leave ownership with the
        // parent until the same close-range, visible handoff above succeeds.
        if(!surface) {
            // Near the perch is not necessarily ashore. Recheck before every invitation and renewal.
            if(!OtterPerchGoal.perched(parent)||ticks>=WAIT||!pup.onGround()||pup.isInWater()||pup.horizontalCollision
                    ||catchItem.getCount()!=1||!catchItem.is(Items.SALMON)
                    ||!ChaseFishGoal.sameMeal(catchItem,meal)) return Result.KEEP;
            if(guest==null) guest=OtterPerchGoal.invite(parent,pup,catchItem);
            if(guest==null||!guest.renew(catchItem,parent.level().getGameTime())) return Result.KEEP;
            parent.getLookControl().setLookAt(pup);
            ticks++;
            return Result.APPROACH;
        }
        // Never leave a bank perch to chase a pup. At the surface allow a short,
        // level swim. The pup can move freely and a wall or a dive ends the offer.
        if(!parent.isInWater()||!pup.isInWater()||Math.abs(parent.getY()-pup.getY())>.45
                ||parent.horizontalCollision||ticks>=WAIT) return Result.KEEP;
        if(order==null&&parent.getDeltaMovement().horizontalDistanceSqr()>.07*.07) {
            ticks++;
            return Result.APPROACH; // let the previous chase coast down first
        }
        if(order==null||ticks%5==0) {
            if(!parent.hasLineOfSight(pup)) return Result.KEEP;
            steer(parent.getMoveControl(),parent.position(),pup.position());
            parent.getLookControl().setLookAt(pup);
        }
        ticks++;
        return Result.APPROACH;
    }

    void steer(MoveControl<?> control,Vec3 here,Vec3 to) {
        order=new Vec3(to.x,here.y,to.z);
        speed=here.distanceToSqr(order)<3.75*3.75?.17:RiverOtter.SPEED_CRUISE;
        control.setWantedPosition(order.x,order.y,order.z,speed);
    }

    void cancel(MoveControl<?> control,Vec3 here) {
        if(guest!=null) {guest.withdraw(catchItem);guest=null;}
        if(order!=null&&control.hasWanted()&&control.getSpeedModifier()==speed&&control.getWantedX()==order.x
                &&control.getWantedY()==order.y&&control.getWantedZ()==order.z)
            control.setWantedPosition(here.x,here.y,here.z,0);
        order=null;
    }

    boolean give(ItemStack hand,ItemStack meal,ItemStack mouth,Consumer<ItemStack> parent,Consumer<ItemStack> pup) {
        if(hand!=catchItem||hand.getCount()!=1||!mouth.isEmpty()
                ||(!fish(hand)&&!OtterPrey.crunchesLikeCrayfish(hand))||!ChaseFishGoal.sameMeal(hand,meal)) return false;
        parent.accept(ItemStack.EMPTY);
        pup.accept(hand);
        return true;
    }
}
