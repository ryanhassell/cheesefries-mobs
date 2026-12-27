package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import static net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.BurrowMouth;
import org.realisticworldgen.fabric.fauna.FlatSprite;
import org.realisticworldgen.fabric.fauna.FlatSpriteContent;
import org.realisticworldgen.fabric.fauna.FlatSpriteVariant;
import org.realisticworldgen.fabric.mob.DigBurrowGoal;

/** SMALL FAUNA 2.17 (SF-3). The ONE renderer for every flat sprite (the earthworm, the lizard's tail): a single quad
 *  lying on the ground, a frame of a vertical sprite strip chosen by the sprite's age. Each type registers it with its own
 *  {@link Strip}; there is no per-type renderer class.
 *
 *  A {@link Strip} is a texture {@code 16 x (16 * frames)} (frames stacked top to bottom), an optional alternate texture
 *  of the same layout picked by the synced {@code alt} flag, the number of LOOP frames (frames {@code 0..loop-1}), whether
 *  the loop PING-PONGs (0 1 2 3 4 5 4 3 2 1 0 ...) or wraps, the number of LEAVING frames that follow the loop, the ticks
 *  one frame lasts, the quad size in blocks, and whether the light is the block's own world light (true) or full bright.
 *  The quad is cutout (pixels are on or off), lies at y + .01, and is turned by a yaw from the UUID so no two lie alike.
 *
 *  SF2-5: a sprite has a {@code face}. UP (the default, and the only one the earthworm and the tail use) is drawn exactly as
 *  before. A horizontal face is a sprite on a wall: the quad stands on the wall plane, {@link #LIFT} out from it, its
 *  picture upright (the top of every frame is world up) and spun in the plane by the same per-sprite yaw. The pure
 *  {@link #faceRotation} says how.
 *
 *  COST: one quad each, plus up to two turf layers for badger holes on bare soil.
 *  Sprites farther than {@link #CULL} blocks are not drawn and no more than
 *  {@link #MOST_DRAWN} are drawn in a frame ({@link Budget}); the server keeps the real number far below both. */
public final class FlatSpriteRenderer extends EntityRenderer<FlatSprite,FlatSpriteRenderer.State> {
    /** The farthest a sprite is drawn, blocks. */
    public static final double CULL=32;
    /** The most drawn in one frame. */
    public static final int MOST_DRAWN=48;
    /** Height of the quad above the surface it lies on. */
    static final float LIFT=.01F;

    /** A sprite type's look. */
    public record Strip(Identifier texture,Identifier altTexture,int frames,int loopFrames,boolean pingPong,
                        int leavingFrames,int ticksPerFrame,float size,boolean worldLight,boolean snapYaw) {
        /** A strip that lies at any yaw. */
        public Strip(Identifier texture,Identifier altTexture,int frames,int loopFrames,boolean pingPong,
                     int leavingFrames,int ticksPerFrame,float size,boolean worldLight) {
            this(texture,altTexture,frames,loopFrames,pingPong,leavingFrames,ticksPerFrame,size,worldLight,false);
        }
        public Strip {
            if(frames<1||loopFrames<1||loopFrames>frames||leavingFrames<0||loopFrames+leavingFrames>frames||ticksPerFrame<1)
                throw new IllegalArgumentException("bad strip: "+frames+"/"+loopFrames+"/"+leavingFrames+"/"+ticksPerFrame);
        }
    }

    /** What the quad is drawn from. */
    public static final class State extends EntityRenderState {
        public int frame;
        private float travel;
        public boolean alt;
        private boolean badgerSett;
        private int turfTint;
        public float yaw;
        public Direction face=Direction.UP;
        /** SF2-26: the index of the strip a sprite with more than one is drawn from (0 for every other sprite). */
        public int variant;
    }

    // ---------------------------------------------------------------- the pure parts

    /** The strip frame to draw. {@code age} is the sprite's age in ticks, {@code phase} its per-sprite offset, {@code
     *  leaveAge} ticks since it began to leave (only read when {@code leaving}), {@code leaveSpan} how long leaving lasts. */
    public static int frame(Strip strip,int age,int phase,boolean leaving,int leaveAge,int leaveSpan) {
        if(leaving&&strip.leavingFrames()>0) {
            int span=Math.max(1,leaveSpan);
            int step=Math.min(strip.leavingFrames()-1,Math.max(0,leaveAge)*strip.leavingFrames()/span);
            return strip.loopFrames()+step;
        }
        int step=Math.floorDiv(age+phase,strip.ticksPerFrame());
        if(strip.loopFrames()==1) return 0;
        if(!strip.pingPong()) return Math.floorMod(step,strip.loopFrames());
        int period=2*(strip.loopFrames()-1);
        int i=Math.floorMod(step,period);
        return i<strip.loopFrames()?i:period-i;
    }

    /** SF-31. A yaw snapped to the nearest 90 degrees: nearest-texel sampling shreds a two texel worm at any other angle. */
    public static float snapYaw(float yaw) {return Math.round(yaw/90F)*90F;}

    /** SF2-5. The turn that stands the quad on a wall: local X (texture right) to {@code up x n}, local Y (the quad's normal) to
     *  the face's direction {@code n}, local Z to straight down, so the top of the frame (local -Z) is world up. For
     *  {@link Direction#UP} it is the identity (the ground quad as it always was). Pure. */
    public static Quaternionf faceRotation(Direction face) {
        if(face==Direction.UP) return new Quaternionf();
        // right = up x n, with up = (0,1,0): (nz, 0, -nx)
        float nx=face.getStepX(),nz=face.getStepZ();
        return new Quaternionf().setFromNormalized(new Matrix3f(nz,0,-nx, nx,0,nz, 0,-1,0));
    }

    /** Whether a sprite at this squared distance is drawn. */
    public static boolean inRange(double distanceSq) {return distanceSq<=CULL*CULL;}

    /** The per-frame member cap: {@link #MOST_DRAWN} admitted per frame stamp, the rest refused. */
    public static final class Budget {
        private long stamp=Long.MIN_VALUE;private int drawn;
        private final java.util.HashSet<Integer> seen=new java.util.HashSet<>();
        public boolean admit(long frameStamp) {
            if(frameStamp!=stamp) {stamp=frameStamp;drawn=0;seen.clear();}
            return drawn++<MOST_DRAWN;
        }
        /** The renderer's call: a new frame starts when the stamp changes OR an entity id is met a second time.
         *  While the game is paused the game tick and the frozen partial tick repeat, so the stamp alone never
         *  changes; but each sprite is extracted once per frame, so a repeated id is a new (frozen) frame. */
        public boolean admit(long frameStamp,int entityId) {
            if(frameStamp!=stamp||!seen.add(entityId)) {stamp=frameStamp;drawn=0;seen.clear();seen.add(entityId);}
            return drawn++<MOST_DRAWN;
        }
    }
    private static final Budget BUDGET=new Budget();

    // ---------------------------------------------------------------- the renderer

    private final Strip strip;
    /** SF2-26: every strip of a sprite with variants (index = {@link FlatSpriteVariant#spriteVariant}); one element otherwise. They
     *  share size, frames and timing; only the texture differs. */
    private final Strip[] strips;

    public FlatSpriteRenderer(EntityRendererProvider.Context context,Strip strip) {this(context,new Strip[]{strip});}
    public FlatSpriteRenderer(EntityRendererProvider.Context context,Strip[] strips) {
        super(context);
        this.strips=strips.clone();
        this.strip=strips[0];
        for(var s:strips) if(s.frames()!=strip.frames()||s.loopFrames()!=strip.loopFrames()||s.size()!=strip.size())
            throw new IllegalArgumentException("the variants of one sprite share frames, loop and size");
        shadowRadius=0;shadowStrength=0;
    }

    /** SF2-26. The strip index drawn for a sprite with {@code count} strips: its own, kept inside the list. Pure. */
    public static int variantIndex(int wanted,int count) {return Math.max(0,Math.min(wanted,Math.max(1,count)-1));}

    /** Registers the one renderer for a sprite type with its strip. */
    public static <T extends FlatSprite> void register(EntityType<T> type,Strip strip) {
        EntityRenderers.register(ENTITY_RENDERER,type,context->new FlatSpriteRenderer(context,strip));
    }

    /** SF2-26: registers the one renderer for a sprite type that has several strips (the starfish). */
    public static <T extends FlatSprite> void register(EntityType<T> type,Strip[] variants) {
        EntityRenderers.register(ENTITY_RENDERER,type,context->new FlatSpriteRenderer(context,variants));
    }

    /** The sprites of this build (the earthworm registers its own from SF-17). */
    public static void registerAll() {
        register(FlatSpriteContent.LIZARD_TAIL,LIZARD_TAIL);
        register(FlatSpriteContent.BURROW_MOUTH,BURROW_MOUTH);
    }

    private static Identifier texture(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"textures/entity/"+path);}
    /** 2.18: six animation frames, 4 ticks each, ping-pong, no leaving frames, a .5 block quad. */
    public static final Strip LIZARD_TAIL=new Strip(texture("lizard_tail/lizard_tail.png"),null,6,6,true,0,4,.5F,true);

    /** 2.17: eight frames (0-5 the wriggle loop, ping-pong, 3 ticks each; 6-7 leaving), a half-out-of-its-hole alternate strip, a
     *  .75 block quad, lit by the world. The picked look (SF-31, look A: plain bands, a pale saddle) is in the strips; the quad lies
     *  at a multiple of 90 degrees so the worm's two texel rows are never shredded by the sampler. */
    public static final Strip HARVESTER=new Strip(texture("harvester_ant.png"),null,1,1,false,0,1,2F,true,true);

    public static final Strip EARTHWORM=new Strip(texture("earthworm/earthworm.png"),texture("earthworm/earthworm_half.png"),8,6,true,2,3,.75F,true,true);

    /** SF2-5. A burrow mouth (2.0.4 item 4): one frame, a one block quad so the hole's texels match the bank's, lit by the world,
     *  at a multiple of 90 degrees. The strip is the bank hole; the alternate (the synched {@code alt}, set for a ground mouth) is
     *  the ground hole with its fan of spoil. */
    public static final Strip BURROW_MOUTH=new Strip(texture("burrow_mouth/bank_hole.png"),texture("burrow_mouth/ground_hole.png"),1,1,false,0,1,1F,true,true);
    static final Identifier BADGER_SETT=texture("burrow_mouth/badger_sett.png");
    private static final Identifier GRASS_TOP=Identifier.withDefaultNamespace("textures/block/grass_block_top.png");
    private static final Identifier GRASS_SIDE=Identifier.withDefaultNamespace("textures/block/grass_block_side.png");
    private static final Identifier GRASS_FRINGE=Identifier.withDefaultNamespace("textures/block/grass_block_side_overlay.png");

    /** SF2-24: the ice worm, picked look A (the plain thread, "ice worm a"): 8 frames, the first six the wriggle (S, S, stretch, S,
     *  coil, tight coil) played ping-pong, 3 ticks a frame, then the two leaving frames (the worm into its dark slot in the ice), a .6
     *  block quad lit by the world, yaw snapped to 90 degrees (a one texel thread shreds at any other angle, like the earthworm). */
    public static final Strip ICE_WORM=new Strip(texture("ice_worm/ice_worm.png"),null,8,6,true,2,3,.6F,true,true);

    /** SF2-26: the starfish, picked look B (the dark arm edge row, "starfish b"): four strips of four frames, one per
     *  {@code Starfish.Variant} in its order (ochre orange, ochre purple, red, blue), 8 ticks a frame, a .6 block quad, lit by the
     *  world, free yaw (a chunky star shows no shredding). Never a leaving frame: it is simply gone. */
    public static final Strip[] STARFISH=starfishStrips();
    private static Strip[] starfishStrips() {
        var all=org.realisticworldgen.fabric.fauna.Starfish.Variant.values();
        var out=new Strip[all.length];
        for(int i=0;i<all.length;i++) out[i]=new Strip(texture("starfish/"+all[i].texture()),null,4,4,false,0,8,.6F,true);
        return out;
    }

    @Override public State createRenderState() {return new State();}

    @Override public boolean shouldRender(FlatSprite sprite,Frustum frustum,double camX,double camY,double camZ,float partialTicks) {
        double dx=sprite.getX()-camX,dy=sprite.getY()-camY,dz=sprite.getZ()-camZ;
        if(!inRange(dx*dx+dy*dy+dz*dz)) return false;
        return super.shouldRender(sprite,frustum,camX,camY,camZ,partialTicks);
    }
    @Override protected AABB getBoundingBoxForCulling(FlatSprite sprite,float partialTicks) {
        if(sprite.face()!=Direction.UP) {
            return new AABB(sprite.getX()-strip.size(),sprite.getY()-strip.size(),sprite.getZ()-strip.size(),
                    sprite.getX()+strip.size(),sprite.getY()+strip.size(),sprite.getZ()+strip.size());
        }
        return new AABB(sprite.getX()-strip.size(),sprite.getY(),sprite.getZ()-strip.size(),
                sprite.getX()+strip.size(),sprite.getY()+.1,sprite.getZ()+strip.size());
    }

    @Override public void extractRenderState(FlatSprite sprite,State state,float partialTicks) {
        super.extractRenderState(sprite,state,partialTicks);
        state.alt=sprite.alt();
        state.travel=(Math.floorMod(sprite.age()+sprite.phase(),80)+partialTicks)/80F;
        state.face=sprite.face();
        state.variant=sprite instanceof FlatSpriteVariant v?variantIndex(v.spriteVariant(),strips.length):0;
        state.yaw=strip.snapYaw()?snapYaw(sprite.lieYaw()):sprite.lieYaw();
        // The stamp changes every frame while the game runs; a paused game repeats it, so a repeated entity id also starts a frame.
        long stamp=sprite.level().getGameTime()*1000L+(long)(partialTicks*999F);
        state.frame=BUDGET.admit(stamp,sprite.getId())
                ?frame(strip,sprite.age(),sprite.phase(),sprite.leaving(),sprite.leaveAge(),FlatSprite.LEAVE_TICKS)
                :-1;
        state.badgerSett=sprite instanceof BurrowMouth mouth&&mouth.isBadgerSett();
        state.turfTint=0;
        if(state.badgerSett&&state.frame>=0&&sprite.level() instanceof ClientLevel level) {
            BlockPos host=sprite.blockPosition().relative(state.face.getOpposite());
            if(!level.hasChunkAt(host)) {state.frame=-1;return;}
            var soil=level.getBlockState(host);
            if(!DigBurrowGoal.earth(soil)) {state.frame=-1;return;}
            // Existing grass already has the world's lighting, resource pack, snow and biome tint.
            if(!soil.is(Blocks.GRASS_BLOCK)) state.turfTint=0xff000000|BiomeColors.getAverageGrassColor(level,host);
        }
    }

    @Override public void submit(State state,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        if(state.frame<0||state.isInvisible) return;
        var picked=strips[variantIndex(state.variant,strips.length)];
        var texture=state.alt&&picked.altTexture()!=null?picked.altTexture():picked.texture();
        float half=strip.size()/2F;
        float v0=(float)state.frame/strip.frames(),v1=(float)(state.frame+1)/strip.frames();
        int light=strip.worldLight()?state.lightCoords:net.minecraft.util.LightCoordsUtil.FULL_BRIGHT;
        pose.pushPose();
        if(state.face==Direction.UP) {
            pose.translate(0,LIFT,0);
        } else {
            pose.translate(state.face.getStepX()*LIFT,0,state.face.getStepZ()*LIFT);
            pose.rotate(faceRotation(state.face));
        }
        if(state.badgerSett) {
            // Keep the arch upright on banks and the excavated lip aligned to the block grid.
            settLayers(state.face,state.turfTint,(image,y,color)->settLayer(pose,collector,image,y,color,light));
            pose.popPose();
            return;
        }
        pose.rotate(new Quaternionf().rotationY((float)Math.toRadians(-state.yaw)));
        collector.submitCustomGeometry(pose,RenderTypes.entityCutout(MorphTextures.skin(state,texture)),(at,buffer)->{
            if(picked==HARVESTER) {
                // One shared strip. Walk the seed carriers back along the second lane.
                lane(buffer,at,-.5F,0,state.travel,light);
                lane(buffer,at,0,.5F,1-state.travel,light);
                return;
            }
            vertex(buffer,at,-half,0,-half,0,v0,light);
            vertex(buffer,at,-half,0,half,0,v1,light);
            vertex(buffer,at,half,0,half,1,v1,light);
            vertex(buffer,at,half,0,-half,1,v0,light);
        });
        pose.popPose();
    }

    @FunctionalInterface interface SettLayer {
        void draw(Identifier image,float offset,int color);
    }

    /** Local Y points out of the supporting face. A zero tint keeps the real grass underneath. */
    static void settLayers(Direction face,int tint,SettLayer layer) {
        if(tint!=0) {
            if(face!=Direction.UP) layer.draw(GRASS_SIDE,-.007F,-1);
            layer.draw(face==Direction.UP?GRASS_TOP:GRASS_FRINGE,-.0035F,tint);
        }
        layer.draw(BADGER_SETT,0,-1);
    }

    private static void settLayer(PoseStack pose,SubmitNodeCollector collector,Identifier texture,float y,int color,int light) {
        collector.submitCustomGeometry(pose,RenderTypes.entityCutout(texture),(at,buffer)->{
            vertex(buffer,at,-.5F,y,-.5F,0,0,light,color);
            vertex(buffer,at,-.5F,y, .5F,0,1,light,color);
            vertex(buffer,at, .5F,y, .5F,1,1,light,color);
            vertex(buffer,at, .5F,y,-.5F,1,0,light,color);
        });
    }

    private static void lane(VertexConsumer buffer,PoseStack.Pose at,float x,float u,float travel,int light) {
        float seam=2*travel-1;
        if(travel>0)lanePart(buffer,at,x,u,-1,seam,1-travel,1,light);
        if(travel<1)lanePart(buffer,at,x,u,seam,1,0,1-travel,light);
    }

    private static void lanePart(VertexConsumer buffer,PoseStack.Pose at,float x,float u,
                                 float start,float end,float v0,float v1,int light) {
        vertex(buffer,at,x,0,start,u,v0,light);
        vertex(buffer,at,x,0,end,u,v1,light);
        vertex(buffer,at,x+.5F,0,end,u+.5F,v1,light);
        vertex(buffer,at,x+.5F,0,start,u+.5F,v0,light);
    }

    private static void vertex(VertexConsumer buffer,PoseStack.Pose pose,float x,float y,float z,float u,float v,int light) {
        vertex(buffer,pose,x,y,z,u,v,light,-1);
    }
    private static void vertex(VertexConsumer buffer,PoseStack.Pose pose,float x,float y,float z,float u,float v,int light,int color) {
        buffer.addVertex(pose,x,y,z).setColor(color).setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,1,0);
    }
}
