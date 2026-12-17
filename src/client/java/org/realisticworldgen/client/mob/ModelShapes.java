package org.realisticworldgen.client.mob;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** R366. The shapes every animal in this mod is built out of, so that no two agents hand-stack the same cuboids twice.
 *
 *  R334 asks for a form that is BUILT -- "tapers, offsets and rotations rather than a stack of squares on one axis" --
 *  and for a pose that is never left mirror-symmetric. Both are easy to say and tedious to type, and what gets typed
 *  when it is tedious is a stack of squares on one axis. So the tedious half lives here: a run of boxes that narrows and
 *  leans as it goes, a chain of parts that tapers and curves, a plane and a crossed pair of them for anything too thin
 *  to be a box, and limbs repeated down both sides of a body with every one of them given its own angle.
 *
 *  {@link #jitter} is the spine of all of it. It is one fixed irregular sequence, never random, so a model is the same
 *  every time it is baked; every helper that repeats something reads it, so repeated things come out uneven by default
 *  and an author has to work to make a model symmetric rather than working to make it asymmetric. */
public final class ModelShapes {
    private ModelShapes() {}

    /** A fixed irregular sequence, -1 to 1, with no period a reader could pick out over the lengths a model uses. It is
     *  a hash rather than a table so it never runs out and never repeats at eight, which a table of eight does. */
    public static float jitter(int index) {
        int h=index*0x9E3779B9;
        h^=h>>>15;h*=0x85EBCA6B;h^=h>>>13;h*=0xC2B2AE35;h^=h>>>16;
        return (h>>>8)/(float)(1<<23)-1;
    }
    /** The same sequence on its own track, so two things that both vary do not vary together. */
    public static float jitter(int index,int track) {return jitter(index*31+track*1013);}
    /** A value varied about its middle by the given share: 1 with a spread of .15 comes back between .85 and 1.15. */
    public static float vary(float value,float spread,int index,int track) {return value*(1+spread*jitter(index,track));}

    /** Which way a run lies, or which way a plane faces. */
    public enum Axis {X,Y,Z}

    /** One box of a run: where its far end is, how wide and how tall it is there, and how far it is pushed across and
     *  up from the run's line. The across and up are what stop a body being a stack of squares on one axis. */
    public record Section(int texU,int texV,float end,float width,float height,float across,float up) {
        public Section(int texU,int texV,float end,float width,float height) {this(texU,texV,end,width,height,0,0);}
    }

    /** Boxes laid end to end along one axis INSIDE ONE PART, each its own size and its own offset across and up: a body
     *  that tapers, sags and leans rather than a stack of equal cuboids. The sections give the far end of each box, so a
     *  caller writes the shape as a profile -- where it reaches to and how thick it is there -- rather than as a list of
     *  origins and sizes it has to keep consistent by hand. */
    public static CubeListBuilder run(Axis along,float from,Section... sections) {
        var builder=CubeListBuilder.create();
        float at=from;
        for(var section:sections) {
            float length=section.end()-at;
            if(length<=0) throw new IllegalArgumentException("A run's sections must go forward: "+at+" to "+section.end());
            builder.texOffs(section.texU(),section.texV());
            switch(along) {
                case X->builder.addBox(at,-section.height()/2+section.up(),-section.width()/2+section.across(),
                        length,section.height(),section.width());
                case Y->builder.addBox(-section.width()/2+section.across(),at,-section.height()/2+section.up(),
                        section.width(),length,section.height());
                case Z->builder.addBox(-section.width()/2+section.across(),-section.height()/2+section.up(),at,
                        section.width(),section.height(),length);
            }
            at=section.end();
        }
        return builder;
    }

    /** How a chain of parts narrows and curves as it goes. */
    public record Taper(float length,float width,float height,float shrink,float bendX,float bendY,float bendZ,float wobble) {
        /** A straight chain that only narrows. */
        public Taper(float length,float width,float height,float shrink) {this(length,width,height,shrink,0,0,0,.25F);}
    }

    /** A chain of PARTS, each hanging off the last and each shorter and narrower than it: a neck, a tail, an arm, an
     *  antenna, a tentacle. Every link carries a rest bend, so the chain curves where it hangs instead of standing out
     *  straight, and every link's bend is varied by {@link #jitter}, so the curve is not a machine's arc. Links are
     *  named {@code <name>0}, {@code <name>1} and so on off the parent, and returned parent first so the caller can add
     *  something to the tip. The first texOffs is used for link 0 and each later link steps down the sheet by its own
     *  height, which is the packing a chain of boxes wants. */
    public static PartDefinition[] chain(PartDefinition parent,String name,int links,int texU,int texV,
            float x,float y,float z,Taper taper) {
        var built=new PartDefinition[links];
        var attach=parent;
        float length=taper.length(),width=taper.width(),height=taper.height();
        int v=texV;
        for(int i=0;i<links;i++) {
            var box=CubeListBuilder.create().texOffs(texU,v)
                    .addBox(-width/2,-height/2,0,Math.round(width),Math.round(height),Math.round(length));
            var pose=i==0
                    ?PartPose.offsetAndRotation(x,y,z,taper.bendX(),taper.bendY(),taper.bendZ())
                    :PartPose.offsetAndRotation(0,0,length,
                            vary(taper.bendX(),taper.wobble(),i,1),
                            vary(taper.bendY(),taper.wobble(),i,2),
                            vary(taper.bendZ(),taper.wobble(),i,3));
            built[i]=attach.addOrReplaceChild(name+i,box,pose);
            attach=built[i];
            v+=Math.round(height)+Math.round(width)+1;
            length=Math.max(1,length*taper.shrink());
            width=Math.max(1,width*taper.shrink());
            height=Math.max(1,height*taper.shrink());
        }
        return built;
    }

    /** One link of a {@link #curve}: how long it is and how far it is turned off the link before it. */
    public record Bend(float length,float x,float y,float z) {}

    /** A chain whose every link carries ITS OWN bend, for a shape that turns one way and then another: a musk ox's
     *  horn going out, down beside the face and hooking up; a ram's curl; a tusk; a claw; a boar's lower tusk.
     *
     *  {@link #chain} is the right tool for anything that curves ONE WAY -- a neck, a tail, a tentacle -- because one
     *  rest bend repeated down the links is what such a thing is. It is the wrong tool for a horn, and the first musk
     *  ox proved it: one bend repeated gave three boxes leaning further and further out, which is a longhorn steer's
     *  spike and reads as nothing like the thing that actually comes off a musk ox's boss. The shape here needs the
     *  first link to go OUT, the second to go DOWN and the third to come back UP, and those are three different
     *  numbers, so they are three arguments.
     *
     *  Links narrow by {@code shrink} as they go, are named {@code <name>0} upward, and are returned parent first. */
    public static PartDefinition[] curve(PartDefinition parent,String name,int texU,int texV,
            float x,float y,float z,float width,float height,float shrink,Bend... bends) {
        var built=new PartDefinition[bends.length];
        var attach=parent;
        float w=width,h=height;
        int v=texV;
        for(int i=0;i<bends.length;i++) {
            var bend=bends[i];
            var box=CubeListBuilder.create().texOffs(texU,v)
                    .addBox(-w/2,-h/2,0,Math.round(w),Math.round(h),Math.round(bend.length()));
            var pose=i==0
                    ?PartPose.offsetAndRotation(x,y,z,bend.x(),bend.y(),bend.z())
                    :PartPose.offsetAndRotation(0,0,bends[i-1].length(),bend.x(),bend.y(),bend.z());
            built[i]=attach.addOrReplaceChild(name+i,box,pose);
            attach=built[i];
            v+=Math.round(h)+Math.round(w)+1;
            w=Math.max(1,w*shrink);h=Math.max(1,h*shrink);
        }
        return built;
    }

    /** A flat plane -- a box with no thickness, drawn from both sides -- for anything a box would lie about: a fringe, a
     *  fin, a feather, a leaf, a crab's leg. The normal names the direction it has no thickness in. */
    public static CubeListBuilder plane(int texU,int texV,Axis normal,float x,float y,float z,float a,float b) {
        var builder=CubeListBuilder.create().texOffs(texU,texV);
        return switch(normal) {
            case X->builder.addBox(x,y,z,0,a,b);
            case Y->builder.addBox(x,y,z,a,0,b);
            case Z->builder.addBox(x,y,z,a,b,0);
        };
    }
    /** Two planes crossed through one another, which is how a thing with no flat side of its own is drawn with two
     *  quads: a tuft, a plume, a frill, a crest. One stands on edge and one lies flat, so between them the shape reads
     *  from every quarter instead of vanishing from two of them. */
    public static CubeListBuilder crossed(int upU,int upV,int flatU,int flatV,float length,float height,float width) {
        return CubeListBuilder.create()
                .texOffs(upU,upV).addBox(0,-height/2,0,length,height,0)
                .texOffs(flatU,flatV).addBox(0,0,-width/2,length,0,width);
    }

    /** Builds the shape of one limb onto the part the helper has already placed and angled. */
    @FunctionalInterface public interface Limb {
        /** @param side +1 on the animal's right, -1 on its left, so a caller writes one shape and mirrors by arithmetic.
         *  @param index the limb's station along the body, front first. */
        CubeListBuilder shape(int side,int index);
    }

    /** Limbs repeated down BOTH sides of a body: the eight of a crab, the six of a beetle, the four of a badger.
     *
     *  The helper places each limb at its own station along the body, fans it round from straight out between the two
     *  given angles, and droops it -- and then varies every one of those by {@link #jitter}, with the two sides on
     *  DIFFERENT tracks. That last part is the reason this exists: a loop that places limbs by index alone produces the
     *  mirror-symmetric animal R334 names as the first fault, and it produces it every time, in every model, unless
     *  somebody remembers. Here it cannot.
     *
     *  The BANK rolls each limb about its own length. A flat limb -- a crab's leg, a fin, a flipper -- held dead level
     *  vanishes edge on from the front and dead upright vanishes from above; banked, it shows something from both, which
     *  is what lets one plane do the work of a box.
     *
     *  Parts are named {@code <name>_right0}.. and {@code <name>_left0}.., counted from the front, and are returned
     *  as {@code [side][index]} with the right side first, so the caller can hang a foot or a claw off each one. */
    public static PartDefinition[][] pairedLimbs(PartDefinition body,String name,int perSide,float halfWidth,float y,
            float frontZ,float backZ,float fanFront,float fanBack,float droop,float bank,float spread,Limb limb) {
        var built=new PartDefinition[2][perSide];
        for(int s=0;s<2;s++) for(int i=0;i<perSide;i++) {
            float side=s==0?1:-1;
            float t=perSide==1?.5F:i/(float)(perSide-1);
            float z=Mth.lerp(t,frontZ,backZ);
            float fan=vary(Mth.lerp(t,fanFront,fanBack),spread,i,s);
            float hang=vary(droop,spread,i,s+2);
            float roll=vary(bank,spread,i,s+4);
            built[s][i]=body.addOrReplaceChild((s==0?name+"_right":name+"_left")+i,limb.shape(s==0?1:-1,i),
                    PartPose.offsetAndRotation(side*halfWidth,y,z,side*roll,side*fan,side*hang));
        }
        return built;
    }
}
