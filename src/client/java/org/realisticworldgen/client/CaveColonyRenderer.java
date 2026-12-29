package org.realisticworldgen.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.ambient.BatModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.BatRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.BatRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.realisticworldgen.fabric.fauna.BirdFlock;
import org.realisticworldgen.fabric.fauna.CaveColony;
import org.realisticworldgen.fabric.fauna.CaveColonyContent;

/** The game supplies its own bat renderer assets. The flock only supplies member poses. */
public final class CaveColonyRenderer extends EntityRenderer<CaveColony,CaveColonyRenderer.State> {
    private final Map<CaveColony,Perches> perches=new WeakHashMap<>();
    private record Perches(BlockPos home,int until,int count,List<Vec3> spots) {}

    private static final int REST_RADIUS=18;
    // Cache only relative coordinates, in vanilla tie order. Chunks and faces can change between retries.
    private static final byte[] REST_OFFSETS=restOffsets();

    private static byte[] restOffsets() {
        var offsets=new java.io.ByteArrayOutputStream();
        for(var p:BlockPos.withinManhattan(BlockPos.ZERO,REST_RADIUS)) {
            offsets.write(p.getX());
            offsets.write(p.getY());
            offsets.write(p.getZ());
        }
        return offsets.toByteArray();
    }

    static int restCells() {return REST_OFFSETS.length/3;}
    static void restCell(BlockPos.MutableBlockPos cell,BlockPos home,int index) {
        int i=index*3;
        cell.set(home.getX()+REST_OFFSETS[i],home.getY()+REST_OFFSETS[i+1],home.getZ()+REST_OFFSETS[i+2]);
    }

    /** The server tracks the centre of the room. Find dry ledges and ceiling
     *  faces in the actual client terrain. Never draw a hovering row of sleepers. */
    private List<Vec3> restSites(CaveColony e) {
        var cached=perches.get(e);
        var home=e.blockPosition();
        if(cached!=null&&cached.home.equals(home)&&cached.until>e.tickCount&&cached.count==e.count())return cached.spots;
        var level=e.level();
        var result=new ArrayList<Vec3>();
        boolean bats=e.bats();
        var face=bats?Direction.DOWN:Direction.UP;
        // Both cells share a chunk. ClientLevel.hasChunkAt also accepts missing chunks.
        // Remember hits and misses only for this search so a retry sees newly arrived terrain.
        int radius=REST_RADIUS;
        int x0=(home.getX()-radius)>>4,z0=(home.getZ()-radius)>>4;
        int width=((home.getX()+radius)>>4)-x0+1,depth=((home.getZ()+radius)>>4)-z0+1;
        var chunks=new LevelChunk[width*depth];
        var checked=new boolean[chunks.length];
        var support=new BlockPos.MutableBlockPos();
        var toward=face.getOpposite();
        var cell=new BlockPos.MutableBlockPos();
        for(int i=0;i<restCells();i++) {
            restCell(cell,home,i);
            int cx=cell.getX()>>4,cz=cell.getZ()>>4;
            int slot=(cz-z0)*width+(cx-x0);
            if(!checked[slot]) {
                chunks[slot]=level.getChunkSource().getChunkNow(cx,cz);
                checked[slot]=true;
            }
            var chunk=chunks[slot];
            if(chunk==null)continue;
            support.setWithOffset(cell,toward);
            if(!level.isInValidBounds(support)||chunk.getSection(chunk.getSectionIndex(support.getY())).hasOnlyAir())continue;
            if(!chunk.getBlockState(cell).isAir()||!chunk.getBlockState(support).isFaceSturdy(level,support,face))continue;
            var at=Vec3.atBottomCenterOf(cell);
            if(bats) {
                for(int dx=-1;dx<=1;dx+=2)for(int dz=-1;dz<=1;dz+=2)
                    result.add(at.add(.247*dx,.44,.247*dz));
            } else {
                result.add(at.add(-.24,0,-.16));
                result.add(at.add(.24,0,.16));
            }
            if(result.size()>=e.count())break;
        }
        perches.put(e,new Perches(home,e.tickCount+(result.size()<e.count()?8:60),e.count(),result));
        return result;
    }
    private final BatModel bat;
    private final Identifier batSkin;
    private final OilbirdModel bird;
    public static final class State extends EntityRenderState {
        boolean bats;
        int count,seed,spiralStart=-1;
        float yaw;
        List<Vec3> sites=List.of();
        BirdFlock.Mode mode;
        final BatRenderState[] poses=new BatRenderState[120];
    }
    public static void register() {
        ModelLayerRegistry.registerModelLayer(OilbirdModel.LAYER,OilbirdModel::layer);
        EntityRenderers.register(ENTITY_RENDERER,CaveColonyContent.BATS,CaveColonyRenderer::new);
        EntityRenderers.register(ENTITY_RENDERER,CaveColonyContent.OILBIRDS,CaveColonyRenderer::new);
    }
    CaveColonyRenderer(EntityRendererProvider.Context context) {
        super(context);
        bat=new BatModel(context.bakeLayer(ModelLayers.BAT));
        batSkin=new BatRenderer(context).getTextureLocation(new BatRenderState());
        bird=new OilbirdModel(context.bakeLayer(OilbirdModel.LAYER));
    }
    @Override public State createRenderState() {return new State();}
    @Override protected AABB getBoundingBoxForCulling(CaveColony e,float partial) {
        var bounds=e.getBoundingBox().inflate(5,3,5);
        if(e.mode()==BirdFlock.Mode.ROOST)return e.getBoundingBox().inflate(19);
        return e.bats()&&e.mode()==BirdFlock.Mode.FEED?bounds.expandTowards(0,61,0):bounds;
    }
    @Override public void extractRenderState(CaveColony e,State s,float partial) {
        super.extractRenderState(e,s,partial);
        s.bats=e.bats();
        s.count=Math.min(s.bats?120:24,e.count());
        s.seed=e.seed();
        s.spiralStart=e.spiralStart();
        s.mode=e.mode();
        s.yaw=e.getYRot();
        if(s.mode==BirdFlock.Mode.ROOST) {
            s.sites=restSites(e);
            s.count=Math.min(s.count,s.sites.size());
        }
    }

    private static final int RISE=160;

    // Start at the passage formation, then climb into the slots the full column
    // will occupy eight seconds later. A moving modulo here would drop a bat
    // from the leading edge back to the mouth partway through its ascent.
    static float spiral(PoseStack stack,State s,int i,float phase) {
        float t=s.ageInTicks;
        float age=s.spiralStart<0?RISE:Math.max(0,t-s.spiralStart);
        float clock=age<RISE?s.spiralStart+RISE:t;
        float h=((i+.25F)/s.count+clock*.0045F)%1F;
        if(age<RISE)h*=age/RISE;
        float az=phase*.13F+25*h+t*.04F;
        float radius=.35F+Math.min(h*9,1)*(2.2F+.8F*Mth.sin(phase));
        float x=radius*Mth.cos(az),y=h*47,z=radius*Mth.sin(az);
        float heading=az*Mth.RAD_TO_DEG;
        if(age<20) {
            float a=phase+t*.018F;
            float blend=age/20;
            blend=blend*blend*(3-2*blend);
            x=Mth.lerp(blend,.62F*Mth.cos(a),x);
            // Height already rises from zero. Fade just the passage bob.
            y+=(1-blend)*.48F*Mth.sin(phase+t*.085F);
            z=Mth.lerp(blend,.62F*Mth.sin(a),z);
            // Pick the turn side once, even when the orbit crosses 180 degrees.
            float start=(phase*.13F+s.spiralStart*.04F)*Mth.RAD_TO_DEG;
            heading=s.yaw+blend*(Mth.wrapDegrees(start-s.yaw)+(heading-start));
        }
        stack.translate(x,y,z);
        return heading;
    }

    @Override public void submit(State state,PoseStack stack,SubmitNodeCollector draw,CameraRenderState camera) {
        super.submit(state,stack,draw,camera);
        if(state.isInvisible)return;
        boolean spiral=state.bats&&state.mode==BirdFlock.Mode.FEED;
        boolean rest=state.mode==BirdFlock.Mode.ROOST;
        boolean wheel=state.mode==BirdFlock.Mode.WHEEL;
        var skin=MorphTextures.skin(state,state.bats?batSkin:OilbirdModel.SKIN);
        for(int i=0;i<state.count;i++) {
            float phase=(i*2.39996F)+(state.seed&127);
            float t=state.ageInTicks;
            float heading=state.yaw;
            stack.pushPose();
            if(spiral) {
                heading=spiral(stack,state,i,phase);
            } else if(rest) {
                Vec3 at=state.sites.get(i);
                stack.translate(at.x-state.x,at.y-state.y,at.z-state.z);
                heading=51*Mth.sin(phase);
            } else {
                float a=phase+t*(wheel?.09F:.018F);
                float radius=wheel?2.55F:.62F;
                stack.translate(radius*Mth.cos(a),.48F*Mth.sin(phase+t*.085F),radius*Mth.sin(a));
                if(wheel)heading=a*Mth.RAD_TO_DEG;
            }
            stack.rotateDegrees(Axis.YP,180-heading);
            stack.scale(-1,-1,1);
            if(state.bats) {
                var pose=state.poses[i];
                if(pose==null)state.poses[i]=pose=new BatRenderState();
                pose.isResting=rest;
                pose.ageInTicks=t+i*4.17F;
                if(rest) {pose.restAnimationState.startIfStopped(0);pose.flyAnimationState.stop();}
                else {pose.restAnimationState.stop();pose.flyAnimationState.startIfStopped(0);}
                stack.translate(0,-1.501,0);
                draw.submitModel(bat,pose,stack,skin,state.lightCoords,OverlayTexture.NO_OVERLAY,state.outlineColor);
            } else {
                stack.scale(.48F,.48F,.48F);
                stack.translate(0,-1.501,0);
                draw.submitModel(bird,new OilbirdModel.Pose(t+phase,rest),stack,skin,
                        state.lightCoords,OverlayTexture.NO_OVERLAY,state.outlineColor);
            }
            stack.popPose();
        }
    }
}
