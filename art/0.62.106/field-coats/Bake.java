package org.realisticworldgen.fabric.fauna;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.client.CoatPaint;
import org.realisticworldgen.client.MorphTextures;

/**
 * Offline sprite compiler. The grids are original, hand-placed strokes in the skin's native UVs.
 * Bundled bodies become complete skins; external bodies only get a transparent sheet of new ink.
 * Run with a 26.4.1 client classpath and the current Mobs classes and data on the classpath.
 * Arguments: input tables, project assets directory (assets/realistic_worldgen), output assets.
 */
public final class Bake {
    record Stroke(String selector, int x, int y, int[] colors, String[] rows, int line) {
        boolean matches(String path) {
            if (selector.isEmpty()) return true;
            for (String word : selector.split(",")) {
                if (word.startsWith("!") ? path.contains(word.substring(1)) : !path.contains(word)) return false;
            }
            return true;
        }
        static Stroke parse(String[] r, int line) {
            String selector = r[1].contains(":") ? r[1].substring(0,r[1].indexOf(':')) : "";
            String[] xy = r[1].substring(r[1].indexOf(':')+1).split(",");
            int[] colors = Arrays.stream(r[2].split(",")).mapToInt(t -> {
                if (!t.matches("[0-9A-Fa-f]{6}")) throw new IllegalArgumentException(t);
                return 0xff000000 | Integer.parseInt(t,16);
            }).toArray();
            String[] rows = r[3].split("/", -1);
            if (rows[0].isEmpty() || xy.length != 2 || colors.length < 1 || colors.length > 9)
                throw new IllegalArgumentException("Empty or malformed grid at "+line);
            for (var row : rows)
                if (row.length() != rows[0].length() || !row.matches("[.1-"+colors.length+"]+"))
                    throw new IllegalArgumentException("Bad grid at "+line+" "+Arrays.toString(r));
            return new Stroke(selector,Integer.parseInt(xy[0]),Integer.parseInt(xy[1]),colors,rows,line);
        }
        int draw(BufferedImage dest) {
            int collisions = 0;
            for (int i=0;i<rows.length;i++) for (int j=0;j<rows[i].length();j++) {
                char c = rows[i].charAt(j);
                if (c == '.') continue;
                if (dest.getRGB(x+j,y+i) != 0) collisions++;
                dest.setRGB(x+j,y+i,colors[c-'1']);
            }
            return collisions;
        }
    }

    public static void main(String... args) throws IOException {
        if (args.length != 3) throw new IllegalArgumentException("input projectAssets outputAssets");
        Path input=Path.of(args[0]), assets=Path.of(args[1]), output=Path.of(args[2]);
        ImageIO.setUseCache(false);
        Map<String,List<Stroke>> ink=new TreeMap<>();
        Map<String,RarePattern> patterns=new TreeMap<>();
        int line=0;
        for (String s:Files.readAllLines(input.resolve("brushes.tsv"))) {
            line++;
            if (s.isBlank() || s.startsWith("#")) continue;
            var r=s.split("\t");
            if (r.length!=4) throw new IllegalArgumentException("grid "+line);
            ink.computeIfAbsent(r[0],k->new ArrayList<>()).add(Stroke.parse(r,line));
        }
        for (String s:Files.readAllLines(input.resolve("zones.tsv"))) {
            if (s.isBlank() || s.startsWith("#")) continue;
            var r=s.split("\t");
            String key=r[0]; r[0]=key.split("\\.")[0];
            if(patterns.put(key, RarePattern.parse(r))!=null) throw new IllegalArgumentException(key);
        }
        int local=0,layers=0,painted=0;
        Set<Path> written=new HashSet<>();
        Set<Integer> used=new HashSet<>();
        List<String> summary=new ArrayList<>(), problems=new ArrayList<>();
        for (String s:Files.readAllLines(input.resolve("sheets.tsv"))) {
            if (s.isBlank() || s.startsWith("#")) continue;
            String[] r=s.split("\t");
            String species=r[0],form=r[1],key=species+(form.equals("shiny")?"":"."+form);
            var palette=Objects.requireNonNull(WildlifeMorphs.skinPalette(species,form),key);
            if (!key.equals(palette.design())) throw new IllegalArgumentException(key+" != "+palette.design());
            Identifier src=Identifier.parse(r[2]);
            int w=Integer.parseInt(r[3]),h=Integer.parseInt(r[4]);
            boolean own=src.getNamespace().equals("realistic_worldgen");
            if (!own && !src.getNamespace().equals("minecraft")) throw new IllegalArgumentException(src.toString());
            if (!src.getPath().startsWith("textures/entity/") || src.getPath().contains("..")) throw new IllegalArgumentException(s);
            Identifier id=MorphTextures.paintedId(src,palette);
            if (!id.getPath().startsWith("textures/coat/") || id.getPath().contains("..")) throw new IllegalArgumentException(s);
            Path file=output.resolve(id.getPath());
            if(!written.add(file))throw new IllegalArgumentException("duplicate "+file);
            BufferedImage sheet=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            int overlaps=0,grids=0;
            for (var patch:ink.getOrDefault(key,List.of())) {
                if (!patch.matches(src.getPath())) continue;
                if (r[5].equals("selected") && patch.selector.isEmpty()) continue;
                if (patch.x<0 || patch.y<0 || patch.x+patch.rows[0].length()>w || patch.y+patch.rows.length>h) {
                    problems.add(key+"\t"+src+"\toverflow\t"+patch.line);
                    continue;
                }
                overlaps+=patch.draw(sheet);
                used.add(patch.line);
                grids++;
            }
            int covered=0,visible=0;
            var pattern=patterns.getOrDefault(key,RarePattern.get(key));
            var paint=new CoatPaint(src,pattern==null ? palette : pattern.body(),w,h,pattern);
            BufferedImage base=null;
            if (own) {
                base=ImageIO.read(assets.resolve(src.getPath()).toFile());
                if (base.getWidth()!=w || base.getHeight()!=h) throw new IllegalArgumentException(src+" dimensions");
            }
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                int stroke=sheet.getRGB(x,y);
                if(stroke!=0) covered++;
                if(!own) continue;
                int original=base.getRGB(x,y);
                int ground=paint.pixel(x,y,original);
                int result=CoatPaint.stamp(original,ground,stroke);
                if(result!=ground) visible++;
                // The rare cricket's warm carapace is painted under its original resin glaze.
                // Bake this into the standalone asset so the journal and game share the same skin.
                if(key.equals("cave_cricket")) result=(result & 0xff000000)
                        | ((result >> 16 & 255)*158/255 << 16)
                        | ((result >> 8 & 255)*121/255 << 8)
                        | ((result & 255)*127/255);
                if((result>>>24)!=(original>>>24)) throw new IllegalArgumentException("alpha "+src);
                sheet.setRGB(x,y,result);
            }
            if(!own) visible=covered;
            if(grids==0 || visible==0)problems.add(key+"\t"+src+"\tno valid strokes\t"+grids);
            if(overlaps>0)problems.add(key+"\t"+src+"\toverlap\t"+overlaps);
            summary.add(key+"\t"+src+"\t"+id+"\t"+grids+"\t"+covered+"\t"+visible);
            painted+=visible;
            if(own)local++;else layers++;
            Files.createDirectories(file.getParent());
            if(!ImageIO.write(sheet,"png",file.toFile()))throw new IOException(file.toString());
        }
        for(var e:ink.entrySet()) for(var a:e.getValue())if(!used.contains(a.line)) problems.add(e.getKey()+"\t"+a.selector+"\tunused\t"+a.line);
        System.out.println(local+" complete skins, "+layers+" overlay sheets, "+painted+" brush points, "+used.size()+" stamps used");
        Files.write(input.resolve("report.tsv"),summary);
        Files.write(input.resolve("review.tsv"),problems);
        System.out.println("Review entries: "+problems.size());
    }
}
