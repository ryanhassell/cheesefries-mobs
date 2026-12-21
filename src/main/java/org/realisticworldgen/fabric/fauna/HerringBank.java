package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;

/** SF-10. The signed turn survives the tail kick, even when the next heading is straight.
 *  Uses only the existing local yaw sample. No extra shoal queries or network data. */
final class HerringBank {
    private float heading=Float.NaN;
    private float impulse,previous,roll;

    void tick(float yaw,boolean swimming) {
        if(!swimming||!Float.isFinite(yaw)) {
            heading=Float.NaN;
            impulse=previous=roll=0;
            return;
        }
        float delta=Float.isNaN(heading)?0:Mth.wrapDegrees(yaw-heading);
        heading=yaw;
        float strength=Herring.flashOf(Math.abs(impulse),Math.abs(delta));
        impulse=Math.copySign(strength,Math.abs(delta)>=Herring.FLASH_TURN?delta:impulse);
        previous=roll;
        // Cross level on a reversal instead of snapping between two full flank poses.
        roll=Mth.approach(roll,impulse,.4F);
    }

    float strength() {return Math.abs(impulse);}
    float at(float partial) {return Mth.lerp(partial,previous,roll);}
}
