package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;

/** PF-W3. Settle over a live coral station, then brace, rasp forward and back off twice.
 * Uses the graze clock already sent to observers. No independent timer or extra bite reward. */
public final class ParrotfishScrape {
    private ParrotfishScrape() {}

    public static float press(int age) {
        if(age<8||age>=28)return 0;
        int t=(age-8)%10;
        return Math.min(1,Math.min(t,10-t)/3F);
    }

    public static Vec3 stroke(Vec3 to,float yaw,int age) {
        // The existing station target is .13 above the top of the coral. At the low
        // point leave .19 for the beak. Keep a .8-wide fish inside the feeding cell.
        float weight=press(age);
        double advance=age<11||age>=28?0:.075*Math.min(1,((age-11)%10)/4D)*weight;
        double dy=Math.clamp(to.y+.06+.032*(1-weight),-.049,.049);
        var delta=to.multiply(1,0,1).add(PelagicFish.forward(yaw).scale(advance));
        double span=delta.horizontalDistance();
        if(span>.055)delta=delta.scale(.055/span);
        return delta.add(0,dy,0);
    }
}
