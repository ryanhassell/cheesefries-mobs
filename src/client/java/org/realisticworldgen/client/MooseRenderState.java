package org.realisticworldgen.client;

import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Moose;
import org.realisticworldgen.fabric.fauna.MooseRack;
import org.realisticworldgen.fabric.mob.Tell;

/** BIG FAUNA BF-B2 (2.5 item 4). THE RENDER CONTRACT of the moose: what the install's model reads off the entity, and the one hook
 *  BF-V fills with sound. The install (BF-I2, BF-I2a) wrote {@code MooseModel} and {@code MooseRenderer} to this.
 *
 *  <p>{@link Pose} is every state of the design (1.3): the server decides the ones it can ({@link org.realisticworldgen.fabric.fauna.Moose.Work})
 *  and the client adds the three gaits from the speed ({@link #gait}). The synced tell number is turned into the 0 to 1
 *  {@link #tell} by {@code Tell.progress}. The renderer fills the raw pose and shoreline blend each frame. */
public final class MooseRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,WALK,TROT,GALLOP,SWIM,WADE,WADE_FEED,GRAZE,BROWSE,STAND,CHARGE,SLEEP}
    public enum Voice {MOAN,CROAK,CALF_BLEAT,CHEW_SPLASH}

    public Pose pose=Pose.IDLE;
    /** What the bull carries now by the local month (never anything on a cow or a calf). */
    public MooseRack rack=MooseRack.NONE;
    public boolean male;
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next moose. */
    public float individual=.31F;
    /** 0 to 1 through the head-under dip of a wade_feed. */
    public float feed;
    /** Interpolated dry bite. A standalone pose without tick history uses the authored endpoint. */
    public float graze=-1,grazeApproach;
    private static final Moose.Work[] WORKS=Moose.Work.values();
    private final Pose[] bank=new Pose[Moose.Shore.TICKS+1];
    private final float[] share=new float[bank.length];
    private int count;

    void shore(Moose.Shore history,float partial) {
        count=0;
        if(history==null)return;
        if(!history.active()) {
            // A WORK packet can precede the client tick that starts the transition.
            if(pose==Pose.WADE||pose==Pose.SWIM||pose==Pose.WADE_FEED) {
                bank[0]=poseOf(WORKS[history.lastLand()],walkAnimationSpeed);
                share[0]=1;
                count=1;
            }
            return;
        }
        // Difference of cumulative easing weights. Even a reversal before the next
        // depth read retains its share of the original stride until it fades out.
        float previous=0;
        for(int ago=0;ago<bank.length;ago++) {
            float next=MobAnimations.ease((ago+partial)/Moose.Shore.TICKS);
            if(next<=previous)continue;
            Pose sample=poseOf(WORKS[history.work(ago)],history.speed(ago));
            if(sample==Pose.WADE_FEED)feed=history.phase(partial);
            int i=0;
            while(i<count&&bank[i]!=sample)i++;
            if(i==count) {
                bank[count]=sample;
                share[count++]=0;
            }
            share[i]+=next-previous;
            previous=next;
        }
    }
    int bankCount() {return count;}
    Pose bankPose(int i) {return bank[i];}
    float bankShare(int i) {return share[i];}

    /** A dry salt stop, with the last surface height retained through the lift. */
    public float lick;
    public int saltLayers;
    /** 0 to 1 through the 20-tick tell of a guarding cow (ears back, head low, hackles). */
    public float tell;
    /** 0 walk, 1 trot, 2 gallop: read from the speed. */
    public int gait;

    /** The walk-animation speed (blocks per tick times four, at most 1) above which a moving moose trots, and gallops. */
    public static final float TROT_FROM=Moose.Shore.TROT_FROM,GALLOP_FROM=Moose.Shore.GALLOP_FROM;

    /** Reads the entity: the synced state at the frame. A moose that is not working at something is idle, walking, trotting or galloping by its speed. */
    public void from(Moose moose) {
        male=moose.male();
        rack=moose.rack();
        individual=moose.individual();
        feed=moose.feedPhase();
        tell=Tell.progress(moose.tellSync(),Tell.STANDARD);
        float speed=Math.min(1F,walkAnimationSpeed);
        gait=gaitAt(speed);
        pose=poseOf(moose.work(),speed);
    }

    private static int gaitAt(float speed) {
        return Math.max(0,Moose.Shore.stride(speed));
    }

    static Pose poseOf(Moose.Work work,float speed) {
        int gait=gaitAt(speed);
        return switch(work) {
            case IDLE->speed<Moose.Shore.WALK_FROM?Pose.IDLE:gait==2?Pose.GALLOP:gait==1?Pose.TROT:Pose.WALK;
            case SWIM->Pose.SWIM;
            case WADE->Pose.WADE;
            case WADE_FEED->Pose.WADE_FEED;
            case GRAZE->Pose.GRAZE;
            case BROWSE->Pose.BROWSE;
            case STAND->Pose.STAND;
            case CHARGE->Pose.CHARGE;
            case SLEEP->Pose.SLEEP;
        };
    }

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case MOAN -> BigFaunaCall.MOOSE_MOAN;
            case CROAK -> BigFaunaCall.MOOSE_CROAK;
            case CALF_BLEAT -> BigFaunaCall.MOOSE_CALF_BLEAT;
            case CHEW_SPLASH -> BigFaunaCall.MOOSE_CHEW_SPLASH;
        };
        FaunaVoiceHook.play(this,call,individual);
    }
}
