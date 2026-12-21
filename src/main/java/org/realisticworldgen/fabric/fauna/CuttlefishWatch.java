package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Mode;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Skin;

/** MF-B16. A hovering cuttlefish sights a fish in a diver's hand. Only
 * orientation and colouring change. The live prey goal keeps the strike. */
final class CuttlefishWatch {
    static final int WAIT=12,SHOW=27,REST=220;
    private static final ResourceKey<Item> HERRING=ResourceKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"raw_herring"));
    private UUID diver;
    private long last,next;
    private int age;
    private Vec3 previous;

    static boolean fish(ItemStack stack) {
        return !stack.isEmpty()&&(stack.is(Items.COD)||stack.is(Items.TROPICAL_FISH)||stack.is(HERRING));
    }

    static boolean offered(ItemStack main,ItemStack off) {
        return fish(main)||fish(off);
    }

    static boolean available(Mode mode,boolean calm,boolean sated,boolean courting) {
        return mode==Mode.HOVER&&calm&&!sated&&!courting;
    }

    UUID diver() {return diver;}
    boolean showing() {return age>WAIT;}

    // The existing fright sample owns the nearest-player query. A change of
    // viewer interrupts the display rather than transferring it mid-turn.
    void notice(long now,UUID id) {
        if(diver!=null) {
            if(!diver.equals(id)) stop();
        } else if(id!=null&&now>=next) {
            diver=id;
            last=now-1;
        }
    }

    void stop() {
        if(showing()) next=last+REST;
        age=0;
        previous=null;
        diver=null;
    }

    float step(LevelReader sea,long now,Vec3 centre,float yaw,Vec3 eye,Vec3 gaze) {
        if(diver==null||now!=last+1||age>=WAIT+SHOW||eye==null
                ||previous!=null&&eye.distanceToSqr(previous)>.07*.07) {
            stop();
            return yaw;
        }
        var d=eye.subtract(centre);
        double range=d.lengthSqr();
        float aim=(float)(Mth.atan2(d.z,d.x)*Mth.RAD_TO_DEG)-90;
        // The diver must look at the fish, outside its startle radius.
        // A slow sink is fine. Do not spin round or look through a reef.
        if(d.horizontalDistanceSqr()<3*3||range>5.5*5.5||Math.abs(d.y)>1.6
                ||gaze.dot(d)>-.88*Math.sqrt(range)||Math.abs(Mth.wrapDegrees(aim-yaw))>65
                ||!CuttlefishStrike.water(sea,new AABB(centre,centre).inflate(.38,.18,.38))
                ||!CuttlefishStrike.water(sea,new AABB(centre,eye))) {
            stop();
            return yaw;
        }
        last=now;
        previous=eye;
        age++;
        return Mth.approachDegrees(yaw,aim,5);
    }

    static float arms(float value,Mode mode,Skin skin) {
        if(mode==Mode.HOVER&&skin==Skin.CLOUDS) return Mth.approach(value,.60F,.09F);
        return Math.clamp(value+(mode==Mode.STALK||mode==Mode.STRIKE?.15F:-.15F),0F,1F);
    }
}
