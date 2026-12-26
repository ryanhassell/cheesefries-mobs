package org.realisticworldgen.client;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.SalmonRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.fish.Salmon;

/** A short roll and two tail sweeps at the successful cut. The first guard check is at tick 20. */
public final class SalmonReddPose {
    private SalmonReddPose() {}
    static final int TICKS=18;
    // Weak identity keys: a replacement fish with the same network ID cannot inherit the cue.
    private static final Map<Salmon,Beat> CUTS=new MapMaker().weakKeys().makeMap();
    private static final RenderStateDataKey<Float> PHASE=RenderStateDataKey.create(()->"realistic_worldgen:redd_beat");

    // A second successful cut requires another full 40-tick gravel interval, even
    // after a panic. Keep the short deduplication window independent of visibility.
    static final class Beat {
        private final long start;
        private boolean cancelled;

        Beat(long now) {start=now;}

        boolean expired(long now) {return now<start||now-start>=40;}

        long age(long now) {
            return cancelled||expired(now)?-1:now-start;
        }

        void cancel() {cancelled=true;}
    }

    public static void cut(Salmon fish) {
        // An airborne fish might not render again until it lands.
        if(!fish.isAlive()||!fish.isInWater()) return;
        long now=fish.level().getGameTime();
        var last=CUTS.get(fish);
        if(last==null||last.expired(now)) CUTS.put(fish,new Beat(now));
    }

    public static void extract(Salmon fish,SalmonRenderState state,float partial) {
        var beat=CUTS.get(fish);
        if(beat==null) {
            sample(state,-1,partial);
            return;
        }
        long now=fish.level().getGameTime();
        if(!sample(state,fish.isAlive()?beat.age(now):-1,partial)) {
            if(beat.expired(now)) CUTS.remove(fish);
            else beat.cancel();
        }
    }

    static boolean sample(SalmonRenderState state,long age,float partial) {
        var data=(FabricRenderState)state;
        if(age>=0&&age<TICKS&&state.isInWater&&!state.hasRedOverlay&&state.deathTime==0) {
            data.setData(PHASE,(age+partial)/TICKS);
            return true;
        }
        // The renderer may reuse this state for a different fish.
        if(data.getData(PHASE)!=null) data.setData(PHASE,null);
        return false;
    }

    public static void rotate(SalmonRenderState state,PoseStack pose) {
        Float phase=((FabricRenderState)state).getData(PHASE);
        if(phase!=null) beat(pose,state.variant,phase);
    }

    static void beat(PoseStack pose,Salmon.Variant variant,float phase) {
        if(phase<=0||phase>=1) return;
        // Pivot just behind the gills at the baked midline, leaving the nose nearly stationary.
        float scale=switch(variant) {case SMALL->.5F;case MEDIUM->1F;case LARGE->1.5F;};
        float height=.25F*scale,front=-.375F*scale;
        float arc=Mth.sin(phase*Mth.PI);
        float weight=arc*arc;
        // Raise half a model pixel at full roll to keep the downturned pectoral fin clear.
        pose.translate(0,height+scale*weight/32F,front);
        pose.rotateDegrees(Axis.YP,12F*weight*Mth.sin(phase*2*Mth.TWO_PI));
        pose.rotateDegrees(Axis.ZP,48F*weight);
        pose.translate(0,-height,-front);
    }
}
