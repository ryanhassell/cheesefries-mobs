package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public final class LionRenderState extends LivingEntityRenderState {
    public enum Pose {
        IDLE(166),WALK(26),TROT(17),RUN(13),CROUCH(110),STALK(40),POUNCE(20),
        FEED(40),REST(105),ROAR(60),GROWL_TELL(40),CUB_PLAY(24),SLEEP(90),SWIPE(12),LOOK_LEFT(80),DRINK(60);
        public final int ticks;
        Pose(int ticks) {this.ticks=ticks;}
    }
    public Pose pose=Pose.IDLE;
    public boolean male;
    public float phase;
}
