package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.joml.Vector3fc;
import org.realisticworldgen.fabric.fauna.Elephant;
import org.realisticworldgen.fabric.fauna.ElephantSaltGoal;
import org.realisticworldgen.fabric.mob.DigSeepGoal;
import org.realisticworldgen.fabric.mob.PushTreeGoal;
import org.realisticworldgen.fabric.mob.Tell;

/** BIG FAUNA BF-B6 (2.5 item 4). THE RENDER CONTRACT of the elephant: what the install's model reads off the entity, and the one hook
 *  BF-V fills with sound. The install (BF-I6) wrote {@code ElephantModel} and {@code ElephantRenderer} to this.
 *
 *  <p>{@link Pose} is every state of the design (1.7) and mirrors {@link org.realisticworldgen.fabric.fauna.Elephant.Work} one for one
 *  (the renderer fills it from {@code Elephant.work()}). Nothing here is eased: the renderer fills it each frame. */
public final class ElephantRenderState extends LivingEntityRenderState {
    /** Every state the model draws: idle (ear fan, trunk sway), walk, amble, drink (trunk to mouth), dig, push, browse, dust, ring, mock charge
     *  (ears out, trunk up), sleep (standing). */
    public enum Pose {IDLE,WALK,AMBLE,DRINK,DIG,PUSH,BROWSE,DUST,RING,MOCK_CHARGE,SLEEP,SALT,SPRAY}
    public enum Voice {RUMBLE,TRUMPET,CALF_SQUEAL,DIG,EAR_FLAP}

    public Pose pose=Pose.IDLE;
    /** A bull is the same type at scale 1.15 (the entity's own scale); both sexes carry tusks, the bull's longer. */
    public boolean male;
    /** The tick of the dig (0 to {@code DigSeepGoal.DIG_TICKS}) or of the push (0 to {@code PushTreeGoal.PUSH_TICKS}), -1 when none: the
     *  model plays the same key pose the server does. */
    public int digTick=-1,pushTick=-1;
    /** The synced tell of the mock charge ({@code Tell.progress} reads it against 20 ticks). */
    public int tell;
    /** The tell eased by the partial tick, 0 to 1 over {@code Tell.STANDARD}: what the mock charge's pose reads. */
    public float tellProgress;
    /** 0 to 1 from the UUID: puts the ear fan, the trunk sway and the stride out of step with the next elephant. */
    public float individual=.37F;

    /** The dig's and the push's progress, 0 to 1 over the server's 70 ticks (the tick and the frame's partial tick): the pick's dig loop phase. 0 when none runs. */
    public float digPhase,pushPhase;
    /** Position of the exposed salt relative to the feet, in unscaled model pixels. */
    public float saltTime,saltReach,saltHeight;
    public float sprayTime,dustTime;
    public float draw,drawReach;
    public boolean scoop;

    /** Reads the entity: every field of the contract. The ticks of the dig and the push step in whole ticks, so the frame's partial tick is added to them. */
    public void from(Elephant elephant,float partialTicks) {
        individual=elephant.individual();
        male=elephant.male();
        pose=Pose.values()[elephant.work().ordinal()];
        if(pose==Pose.SALT) salt(elephant.saltTick(),partialTicks,elephant.saltOffset());
        draw=drawReach=0;
        int tick=pose==Pose.DRINK&&!isBaby?elephant.drawTick():0;
        if(tick>0&&elephant.isAlive()&&!elephant.isNoAi()&&scale>0&&elephant.seepWater().isPresent()) {
            var water=elephant.seepWater().get();
            double dx=water.getX()+.5-elephant.getX(),dz=water.getZ()+.5-elephant.getZ();
            float reach=(float)Math.hypot(dx,dz)*16F/scale;
            if(Elephant.drawFits(reach,scale)&&Math.abs(elephant.getY()-water.getY()-1)<=.01) {
                draw=drawAmount(tick-1+Math.clamp(partialTicks,0F,1F));
                drawReach=reach;
                bodyRot=Mth.rotLerp(Math.min(1F,draw*2),bodyRot,(float)Math.toDegrees(Math.atan2(-dx,dz)));
            }
        }
        sprayTime=pose==Pose.SPRAY?elephant.sprayTick()+Math.clamp(partialTicks,0F,1F):0;
        dustTime=pose==Pose.DUST?elephant.dustTick()+Math.clamp(partialTicks,0F,1F):0;
        scoop=pose==Pose.SPRAY&&elephant.scooping();
        digTick=elephant.digTick();pushTick=elephant.pushTick();
        digPhase=progress(digTick,DigSeepGoal.DIG_TICKS,partialTicks);
        pushPhase=progress(pushTick,PushTreeGoal.PUSH_TICKS,partialTicks);
        tell=Tell.ticks(elephant.tellSync());
        tellProgress=elephant.tellSync()<=0?0F:Math.min(1F,(Tell.ticks(elephant.tellSync())+Math.max(0F,Math.min(1F,partialTicks)))/Tell.STANDARD);
    }

    static float drawAmount(float t) {
        float f=Math.clamp(Math.min(t,Elephant.DRAW_TICKS-t)/15F,0F,1F);
        return f*f*(3-2*f);
    }

    void salt(int tick,float partialTicks,Vector3fc offset) {
        if(tick<0||isBaby||scale<=0) {pose=Pose.IDLE;return;}
        saltTime=progress(tick,ElephantSaltGoal.DURATION,partialTicks)*ElephantSaltGoal.DURATION;
        saltReach=(float)Math.hypot(offset.x(),offset.z())*16F/scale;
        saltHeight=offset.y()*16F/scale;
        // The body yaw can still be interpolating when the animal stops at the face.
        float alignment=Math.min(1F,Math.min(saltTime,ElephantSaltGoal.DURATION-saltTime)/8F);
        bodyRot=Mth.rotLerp(alignment,bodyRot,(float)Math.toDegrees(Math.atan2(-offset.x(),offset.z())));
    }

    /** Progress 0 to 1 of an action {@code ticks} long that has run {@code tick} ticks (-1 when none runs), with the partial tick added. */
    public static float progress(int tick,int ticks,float partialTicks) {
        return tick<0?0F:Math.min(1F,(tick+Math.max(0F,Math.min(1F,partialTicks)))/ticks);
    }

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case RUMBLE -> BigFaunaCall.ELEPHANT_RUMBLE;
            case TRUMPET -> BigFaunaCall.ELEPHANT_TRUMPET;
            case CALF_SQUEAL -> BigFaunaCall.ELEPHANT_CALF_SQUEAL;
            case DIG -> BigFaunaCall.ELEPHANT_DIG;
            case EAR_FLAP -> BigFaunaCall.ELEPHANT_EAR_FLAP;
        };
        FaunaVoiceHook.play(this,call,individual);
    }
}
