package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static org.realisticworldgen.fabric.FlyingFish.*;

/** R348. A hand-held lantern emits no block light. A quiet rider can instead
 * be seen across a short, clear stretch of open water. No light is placed. */
final class FlyingFishLantern {
    private FlyingFishLantern() {}

    static boolean held(ItemStack hand) {
        return hand.is(Items.LANTERN)||hand.is(Items.SOUL_LANTERN);
    }

    static boolean lit(AbstractBoat boat) {
        if(!boat.isAlive()||!afloat(boat.isInWater(),boat.isUnderWater(),boat.getKnownMovement()))return false;
        for(var rider:boat.getPassengers()) {
            if(rider instanceof Player p&&p.isAlive()&&!p.isSpectator()&&!p.isInvisible()
                    &&(held(p.getMainHandItem())||held(p.getOffhandItem())))return true;
        }
        return false;
    }

    static boolean afloat(boolean wet,boolean submerged,Vec3 motion) {
        return wet&&!submerged&&motion.horizontalDistanceSqr()<=.02*.02;
    }

    static boolean calm(boolean day,boolean hurt,boolean protectedFish,float fear) {
        return !day&&!hurt&&!protectedFish&&fear<.8F;
    }

    // Outside the seven-block flight distance of a wary fish, within its usual boat query.
    static boolean inRange(Vec3 fish,Vec3 boat) {
        double d=fish.subtract(boat).horizontalDistanceSqr();
        return d>=7.25*7.25&&d<=SEE*SEE&&boat.y-fish.y>=0&&boat.y-fish.y<=3.5;
    }

    /** Only for a selected rider, once before the rise and once at takeoff.
     * Check the swept strip, including both sides of a diagonal corner. */
    static boolean clear(LevelReader sea,Vec3 fish,Vec3 deck) {
        double range=fish.subtract(deck).horizontalDistanceSqr();
        if(range<5*5||range>SEE*SEE)return false;
        double water=FlyingFishFlight.surface(sea,fish,4);
        if(!Double.isFinite(water)||deck.y-water<.08||deck.y-water>.6)return false;
        int y=Mth.floor(water);
        var p=new BlockPos.MutableBlockPos();
        double dx=deck.x-fish.x,dz=deck.z-fish.z,len=dx*dx+dz*dz;
        int maxX=Mth.floor(Math.max(fish.x,deck.x)+.18),maxZ=Mth.floor(Math.max(fish.z,deck.z)+.18);
        for(int x=Mth.floor(Math.min(fish.x,deck.x)-.18);x<=maxX;x++) {
            for(int z=Mth.floor(Math.min(fish.z,deck.z)-.18);z<=maxZ;z++) {
                double sx=x+.5-fish.x,sz=z+.5-fish.z;
                double t=Math.clamp((sx*dx+sz*dz)/len,0,1);
                double rx=sx-t*dx,rz=sz-t*dz;
                if(rx*rx+rz*rz>1)continue;
                if(!sea.hasChunk(x>>4,z>>4))return false;
                // The folded run-up advances at most two blocks before the glide.
                int low=t*t*len<=9?Math.min(y,Mth.floor(fish.y)):y;
                for(int h=low;h<=y;h++) {
                    var state=sea.getBlockState(p.set(x,h,z));
                    if(!state.is(Blocks.WATER)||!state.getFluidState().isSource())return false;
                }
                if(!sea.getBlockState(p.set(x,y+1,z)).isAir()
                        ||!sea.getBlockState(p.set(x,y+2,z)).isAir())return false;
            }
        }
        return true;
    }

    /** A shallower takeoff, with the same drag and gravity as a normal flight.
     * Horizontal travel after n steps is SPEED * KEEP * (1 - KEEP^n) / (1 - KEEP).
     * The fish aims once and the ordinary hull collision decides the landing. */
    static double lift(Vec3 at,Vec3 deck) {
        double range=at.subtract(deck).horizontalDistance();
        double n=Math.log1p(-range*(1-KEEP)/(SPEED*KEEP))/Math.log(KEEP);
        return Math.min(FlyingFishFlight.GLIDE_UP,(deck.y-at.y)/n+SINK*(n+1)*.5);
    }
}
