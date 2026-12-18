package org.realisticworldgen.fabric;

import java.util.UUID;

/** Measures the player's own movement. A bear walking toward a stationary player cannot trigger a rush. */
final class BearEncounter {
    enum Response {WATCH, SETTLE, RETREAT}
    private UUID player;
    private double x,y,z;
    private int still,approach;

    void reset() {player=null;still=approach=0;}

    Response observe(UUID id,boolean black,boolean visible,boolean sprint,boolean crouch,
                     double px,double py,double pz,double bearX,double bearZ) {
        double dx=px-x,dy=py-y,dz=pz-z;
        x=px;y=py;z=pz;
        if(!id.equals(player)) {reset();player=id;return Response.WATCH;}
        double moved=dx*dx+dy*dy+dz*dz;
        if(!black) {
            still=moved<.0004?Math.min(20,still+1):0;
            return still>=(crouch?5:12)?Response.SETTLE:Response.WATCH;
        }
        double tx=bearX-px,tz=bearZ-pz;
        double distance=Math.hypot(tx,tz);
        double closing=(dx*tx+dz*tz)/Math.max(distance,.01);
        boolean rushing=visible&&distance<=12&&moved<1&&closing>(sprint?.13:.245)
                &&closing*closing>.5*(dx*dx+dz*dz);
        approach=rushing?approach+1:0;
        return approach>=3?Response.RETREAT:Response.WATCH;
    }
}
