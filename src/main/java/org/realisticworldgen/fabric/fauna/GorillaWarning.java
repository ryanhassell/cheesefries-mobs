package org.realisticworldgen.fabric.fauna;

/** A silverback warns first. Each visitor has a separate history of bluff charges. */
final class GorillaWarning {
    enum Response {NONE,BLUFF,STRIKE}
    static final int BEAT=20,COOLDOWN=200,WINDOW=1200;
    private long first,second,last;
    private int count;

    boolean expired(long now) {return now-last>WINDOW;}
    Response assess(long now,boolean eligible,boolean harmed,boolean advancing,boolean nearYoung) {
        if(!eligible)return Response.NONE;
        if(harmed)return Response.STRIKE;
        if(!advancing)return Response.NONE;
        return count>=2&&now-first<=WINDOW&&nearYoung?Response.STRIKE:Response.BLUFF;
    }
    void bluffed(long now) {
        if(count==0||now-last>WINDOW) {
            first=now;
            count=1;
        } else {
            first=count==1?first:second;
            second=now;
            count=2;
        }
        last=now;
    }
}
