package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** MF-B13. A dropped fish must stay within a single, uninterrupted approach and strike. */
final class ChumStrike {
    enum Step {APPROACH,TELL,LUNGE,BITE,MISS}
    static final int LUNGE=6; // long enough to cross every phase of the five-tick act publisher
    final Tell tell=new Tell(Tell.MIN);
    private int burst;
    private boolean over;

    void reset() {
        tell.cancel();
        burst=0;
        over=false;
    }

    static boolean offered(ItemStack fish,boolean wet,boolean delayed) {
        return !fish.isEmpty()&&!fish.has(DataComponents.CUSTOM_NAME)&&ChumGoal.chum(fish.getItem(),wet,delayed);
    }

    static boolean eligible(boolean baby,boolean sated,boolean wet,boolean alarmed) {
        return !baby&&!sated&&wet&&!alarmed;
    }

    /** Aim just below floating food, or above the bed for a newly dropped stack. */
    static Vec3 aim(Vec3 item) {
        double floor=Math.floor(item.y);
        return new Vec3(item.x,Math.clamp(item.y,floor+.19,floor+.79),item.z);
    }

    /** Swept adult box. Only the top of a fin can enter air. No ray or block read in missing chunks. */
    static boolean clear(LevelReader level,Vec3 centre,Vec3 aim) {
        if(centre.distanceToSqr(aim)>4)return false;
        var box=AABB.ofSize(centre,.60,.35,.60).expandTowards(aim.subtract(centre));
        var low=BlockPos.containing(box.minX,box.minY,box.minZ);
        var high=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        if(!level.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high)) {
            var state=level.getBlockState(p);
            if(state.isAir()&&p.getY()>Math.max(centre.y,aim.y))continue;
            if(!state.getFluidState().is(Fluids.WATER)||!state.getCollisionShape(level,p).isEmpty())return false;
        }
        return true;
    }

    Step step(LevelReader level,Vec3 centre,Vec3 aim,double range,boolean aligned) {
        if(over)return Step.MISS;
        double distance=centre.distanceTo(aim);
        double height=Math.abs(centre.y-aim.y);
        if(!tell.winding()&&burst==0&&(distance>range||height>.45||distance<1))return Step.APPROACH;
        if(height>.52||distance>2||!clear(level,centre,aim))return miss();
        if(burst==0) {
            if(distance<.88)return miss();
            if(!tell.ready()) {
                tell.begin();
                tell.tick();
                return Step.TELL;
            }
            if(!aligned||!tell.strike())return miss();
        }
        if(!aligned)return miss();
        if(burst<LUNGE) {
            burst++;
            return Step.LUNGE;
        }
        over=true;
        return contact(centre,aim)?Step.BITE:Step.MISS;
    }

    static boolean contact(Vec3 centre,Vec3 fish) {
        var delta=fish.subtract(centre);
        return delta.horizontalDistanceSqr()>=.40*.40&&delta.lengthSqr()<=.82*.82&&Math.abs(delta.y)<=.30;
    }

    private Step miss() {
        over=true;
        tell.cancel();
        return Step.MISS;
    }

    /** Finish with the jaws at the item, not the centre of the shark. */
    Vec3 push(Vec3 delta) {
        double distance=delta.length();
        return delta.normalize().scale(Math.clamp((distance-.65)/(LUNGE+1-burst),0,.21));
    }
}
