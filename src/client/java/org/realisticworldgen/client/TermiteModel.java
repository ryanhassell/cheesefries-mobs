package org.realisticworldgen.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

import java.util.HashMap;

public final class TermiteModel extends EntityModel<TermiteRenderState> {
    public static final int TEX=32;
    /** Walk position (the game's walkAnimationPos) for one full cycle of the legs. A body walks about .03 blocks a tick, so the
     *  game's position moves about .12 a tick: seven ticks a cycle, the quick scuttle of a small thing. */
    public static final float STRIDE=.85F;
    /** The legs' swing at full speed, the pause's pitch, the nip's pitch and the jaws' drop, radians. */
    public static final float SWING=(float)Math.toRadians(15),PAUSE=(float)Math.toRadians(20),NIP_PITCH=(float)Math.toRadians(14),
            JAW_DROP=(float)Math.toRadians(18);
    /** The bob of the walk, the nip's lunge and drop, model units. */
    public static final float BOB=.25F,LUNGE=.5F,DROP=.25F;

    /** name, parent, texture origin, box (x,y,z,w,h,d) relative to the pivot, pivot (model space, ground at y 24), rotation degrees. */
    private record P(String name,String parent,int u,int v,float x,float y,float z,int w,int h,int d,float px,float py,float pz,float rx,float ry,float rz) {}
    private static final P[] ADULT={
        new P("thorax","",0,0, -1.5F,-1F,-1F,3,2,2, 0F,21.75F,-.5F, 0F,0F,0F),
        new P("abdomen","",0,5, -2F,-1.5F,0F,4,3,4, 0F,21.5F,0F, 0F,0F,0F),
        new P("head","",0,17, -2F,-3F,-2F,4,3,2, 0F,23.25F,-1.25F, 0F,0F,0F),
        new P("jaws","head",0,22, -1.5F,-.5F,-.5F,3,1,1, 0F,-.6F,-2.25F, 0F,0F,0F),
        new P("antenna_l","head",16,17, 0F,-1F,-.5F,0,2,1, 1.25F,-2.5F,-1.25F, -30F,0F,20F),
        new P("antenna_r","head",16,20, 0F,-1F,-.5F,0,2,1, -1.25F,-2.5F,-1.25F, -30F,0F,-20F),
        new P("leg_f","",20,0, -2F,-1F,0F,4,2,0, 0F,23F,-.75F, 0F,25F,0F),
        new P("leg_m","",20,3, -2F,-1F,0F,4,2,0, 0F,23F,1F, 0F,-25F,0F),
        new P("leg_h","",20,6, -2F,-1F,0F,4,2,0, 0F,23F,2.75F, 0F,25F,0F)};
    private static final P[] YOUNG={
        new P("body","",0,0, -1.5F,-1F,-2F,3,2,4, 0F,22.5F,.75F, 0F,0F,0F),
        new P("head","",0,10, -2F,0F,-2F,4,3,2, 0F,20.75F,-1F, 0F,0F,0F),
        new P("leg_f","",18,10, -1.5F,-.5F,0F,3,1,0, 0F,23.5F,-.25F, 0F,25F,0F),
        new P("leg_m","",18,12, -1.5F,-.5F,0F,3,1,0, 0F,23.5F,1F, 0F,-25F,0F),
        new P("leg_h","",18,14, -1.5F,-.5F,0F,3,1,0, 0F,23.5F,2.25F, 0F,25F,0F)};

    public static LayerDefinition createBodyLayer() {return layer(ADULT);}
    public static LayerDefinition createYoungLayer() {return layer(YOUNG);}
    private static LayerDefinition layer(P[] rows) {
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(P r:rows) {
            var cubes=CubeListBuilder.create().texOffs(r.u(),r.v()).addBox(r.x(),r.y(),r.z(),r.w(),r.h(),r.d());
            defs.put(r.name(),defs.get(r.parent()).addOrReplaceChild(r.name(),cubes,
                    PartPose.offsetAndRotation(r.px(),r.py(),r.pz(),(float)Math.toRadians(r.rx()),(float)Math.toRadians(r.ry()),(float)Math.toRadians(r.rz()))));
        }
        return LayerDefinition.create(mesh,TEX,TEX);
    }

    private final ModelPart head,body,abdomen,jaws,antL,antR,lf,lm,lh;
    private final float[] rHead,rBody,rAbd,rJaws,rAntL,rAntR,rLf,rLm,rLh;

    public TermiteModel(ModelPart root) {
        super(root);
        head=root.getChild("head");
        body=root.hasChild("body")?root.getChild("body"):root.getChild("thorax");
        abdomen=root.hasChild("abdomen")?root.getChild("abdomen"):null;
        jaws=head.hasChild("jaws")?head.getChild("jaws"):null;
        antL=head.hasChild("antenna_l")?head.getChild("antenna_l"):null;
        antR=head.hasChild("antenna_r")?head.getChild("antenna_r"):null;
        lf=root.getChild("leg_f");lm=root.getChild("leg_m");lh=root.getChild("leg_h");
        rHead=rest(head);rBody=rest(body);rAbd=abdomen==null?null:rest(abdomen);rJaws=jaws==null?null:rest(jaws);
        rAntL=antL==null?null:rest(antL);rAntR=antR==null?null:rest(antR);
        rLf=rest(lf);rLm=rest(lm);rLh=rest(lh);
    }

    private static float[] rest(ModelPart p) {return new float[] {p.x,p.y,p.z,p.xRot,p.yRot,p.zRot};}
    private static void put(ModelPart p,float[] r,float dx,float dy,float dz,float rx,float ry,float rz) {
        p.x=r[0]+dx;p.y=r[1]+dy;p.z=r[2]+dz;p.xRot=r[3]+rx;p.yRot=r[4]+ry;p.zRot=r[5]+rz;
    }
    static float c01(float v) {return Math.clamp(v,0,1);}
    /** Walk weight: nothing while still, full from the slowest walk a body keeps (about .12 of the game's speed number). */
    static float settle(float speed) {return c01(speed*8F);}

    @Override public void setupAnim(TermiteRenderState st) {
        super.setupAnim(st);
        float t=st.ageInTicks,own=st.individual*Mth.TWO_PI;
        float bow=c01(st.bow),nip=c01(st.nip);
        float go=settle(Math.min(1F,st.walkAnimationSpeed))*(1-bow);
        float w=st.walkAnimationPos/STRIDE*Mth.TWO_PI;
        float s=Mth.sin(w)*SWING*go;
        // A tripod: the front and hind rows swing one way, the middle row the other.
        put(lf,rLf,0,0,0,0,s,0);put(lh,rLh,0,0,0,0,s,0);put(lm,rLm,0,0,0,0,-s,0);
        float bob=-Math.abs(Mth.sin(w))*BOB*go;
        put(body,rBody,0,bob,0,0,0,0);
        if(abdomen!=null) put(abdomen,rAbd,0,bob,0,Mth.sin(w-.8F)*.06F*go,0,0);
        // The head: down in the pause, forward and down in the nip, with the body's bob.
        put(head,rHead,0,DROP*nip+bob,-LUNGE*nip,PAUSE*bow+NIP_PITCH*nip,0,0);
        if(jaws!=null) put(jaws,rJaws,0,0,0,JAW_DROP*nip,0,0);
        // The feelers twitch a little, never in step with the next body's.
        if(antL!=null) put(antL,rAntL,0,0,0,Mth.sin(t*.31F+own)*.12F,0,0);
        if(antR!=null) put(antR,rAntR,0,0,0,Mth.sin(t*.27F+own+1.7F)*.12F,0,0);
    }
}
