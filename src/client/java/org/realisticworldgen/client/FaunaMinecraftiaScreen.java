package org.realisticworldgen.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.realisticworldgen.fabric.fauna.FaunaNotes;
import org.realisticworldgen.fabric.fauna.NaturalistTable;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import org.realisticworldgen.atlas.BookBinding;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.realisticworldgen.client.FaunaIndex.Animal;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.FaunaMinecraftia;
import org.realisticworldgen.fabric.fauna.FieldMarks;

/** Fixed page coordinates keep the illustrated index and its hit targets in sync at every GUI scale. */
final class FaunaMinecraftiaScreen extends Screen {
    private static final int INK = 0xff412b20, MOSS = 0xff23554b, RUST = 0xff923f26;
    private static final int RULE = 0xffc29e69, FADED = 0xff63605c, LIGHT = 0xfffff4d6;
    private static final int GRID_X = 15, GRID_Y = 51, CELL = 25, ROWS_Y = 106, ROW = 11;
    private record Box(int x, int y, int w, int h) {
        boolean contains(double mx, double my) { return mx >= x && mx < x+w && my >= y && my < y+h; }
        void fill(GuiGraphicsExtractor g, int color) { g.fill(x,y,x+w,y+h,color); }
    }
    private static final Box BACK = new Box(15,186,22,16), NEXT = new Box(116,186,22,16);
    private static final Box CLOSE = new Box(279,0,15,18), MAP = new Box(171,186,112,16);
    private static final Box PREV_FORM = new Box(165,150,24,11), NEXT_FORM = new Box(265,150,24,11);
    private static final Box MODEL = new Box(165,32,124,72), DETAIL = new Box(165,32,124,134);
    private static final Box NOTE_MODEL = new Box(165,37,124,48), NOTE_DETAIL = new Box(165,37,124,130);
    private static final Box LOCAL_NOTE = new Box(197,23,74,9);
    private static final Box TOGGLE = new Box(273,20,15,11);
    private static final Box PREVIOUS = new Box(165,169,15,13), FOLLOWING = new Box(274,169,15,13);
    private static final Box NOTES = new Box(165,186,60,16), PIN = new Box(229,186,60,16);
    private static final Box NOTE_BACK = new Box(165,166,22,15), NOTE_NEXT = new Box(267,166,22,15);
    private static final Box PAGES = new Box(15,175,123,10), HEART = new Box(162,11,18,14);
    private final FaunaIndex index;
    private String newest;
    private boolean notes;
    private int sheet;
    private Animal layoutAnimal;
    private FieldNoteLayout layout;
    private int marksSheet=-1;
    private final FaunaPortraits portraits = new FaunaPortraits();
    private final String[] faces = new String[FaunaIndex.PAGE];
    private final FaunaStudyView study = new FaunaStudyView();
    private String facing;
    private static final float OPENING_ANGLE = -52f;
    private float yaw = OPENING_ANGLE;
    private boolean enlarged, pressed, moved;
    private double startX, startY;
    private float startYaw;
    // NaN keeps each variant's opening view. A manual angle belongs to this animal, across coats.
    private float pitch = Float.NaN, startPitch;
    private int left, top, mx, my;
    private float scale;

    FaunaMinecraftiaScreen() { this(ItemStack.EMPTY); }
    FaunaMinecraftiaScreen(ItemStack book) {
        super(Component.translatable("item.realistic_worldgen.fauna_minecraftia"));
        index=new FaunaIndex(NaturalistTable.pages(book));
        newest=NaturalistTable.latest(book);
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("gui.realistic_worldgen.fauna." + key, args).getString();
    }

    private String dimension() {
        return minecraft.level == null ? "" : minecraft.level.dimension().identifier().toString();
    }

    static float bookScale(int width, int height) {
        // Force Unicode Font can round the GUI scale up, leaving less than one full spread.
        if (width < 304 || height < 232) return Math.max(.5f, Math.min(width / 320f, height / 240f));
        return Math.max(1, Math.min(width / 320, height / 240));
    }

    private int pixels(int units) { return Math.round(units * scale); }

    @Override protected void init() {
        scale = bookScale(width,height);
        left = (width - pixels(304)) / 2;
        top = (height - pixels(232)) / 2;
        layout=null;
        tick();
    }

    @Override public void tick() {
        index.refresh(WildlifeDiscoveries.entries(),dimension());
        if(!newest.isEmpty() && index.selectSpecies(newest)) {
            newest="";
            notes=true;
        }
    }

    private boolean reading() {
        return !index.empty() && index.readable(index.animal()) && (notes || !index.animal().discovered());
    }

    private void flipNotes() {
        if(index.empty() || !index.readable(index.animal())) return;
        if(reading()&&!index.animal().discovered())return;
        notes=!notes;
        enlarged=pressed=false;
        sheet=0;
    }

    private void filter() {
        index.toggleBound();
        notes=index.boundOnly();
        enlarged=pressed=false;
        sheet=0;
    }

    private void turnSheet(int step) {
        if(layout!=null) sheet=Math.clamp(sheet+step,0,Math.max(0,layout.count()-1));
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g) { g.fill(0,0,width,height,0xb5191410); }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        mx = (int)Math.floor((g.mouseX()-left)/scale);
        my = (int)Math.floor((g.mouseY()-top)/scale);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(left,top);
        pose.scale(scale,scale);
        if (index.empty() || !reading() && !index.entry().seen()) enlarged = pressed = false;
        if (!index.empty() && !index.animal().species().equals(facing)) {
            facing = index.animal().species();
            resetView();
            enlarged = false;
        }
        binding(g);
        center(g,title.getString(),77,12,MOSS,122);
        if (index.empty()) center(g,tr("loading"),77,100,FADED,124);
        else {
            grid(g);
            if (reading()) drawNotes(g);
            else if (index.animal().discovered()) profile(g);
            else unknown(g);
        }
        boolean compare = !index.empty() && (enlarged ? index.animal().seen() : index.animal().forms().size()) > 1;
        String keys = reading() ? (enlarged ? "inspect_keys" : "notes_keys") : enlarged ? (compare ? "study_keys" : "inspect_keys") : (compare ? "keys" : "single_keys");
        center(g,tr(keys),152,223,LIGHT,304);
        pose.popMatrix();
        // Minecraft's picture-in-picture API takes absolute GUI coordinates, not the book transform.
        if (index.empty()) return;
        int first=index.page()*FaunaIndex.PAGE;
        for (int i=0; i<FaunaIndex.PAGE && first+i<index.size(); i++) {
            if (faces[i]==null) continue;
            var box=cell(i);
            portraits.draw(g,i,index.at(first+i).species(),faces[i],left+pixels(box.x+2),
                    top+pixels(box.y+2),pixels(19));
        }
        String form = shownForm();
        if (form != null) {
            var view = viewport();
            study.draw(g,index.animal().species(),form,left+pixels(view.x),top+pixels(view.y),
                    pixels(view.x+view.w)-pixels(view.x),pixels(view.y+view.h)-pixels(view.y),yaw,pitch);
        }
    }

    private Box viewport() {
        return reading() ? (enlarged ? NOTE_DETAIL : NOTE_MODEL) : (enlarged ? DETAIL : MODEL);
    }

    private String shownForm() {
        if (index.empty()) return null;
        if (reading()) return index.portrait(index.animal());
        return index.entry().seen() ? index.entry().form() : null;
    }

    private static final net.minecraft.network.chat.FontDescription FACE=
            new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("realistic_worldgen","folio"));
    static Component ink(String text) {return Component.literal(text).withStyle(s->s.withFont(FACE));}
    private static final Identifier LOUPES=Identifier.fromNamespaceAndPath("realistic_worldgen","textures/gui/fauna_loupes.png");
    private static final Identifier BINDING=Identifier.fromNamespaceAndPath("realistic_worldgen",BookBinding.TEXTURE);

    private void binding(GuiGraphicsExtractor g) {
        BookBinding.spread((x,y,w,h,u,v,sw,sh)->g.blit(GuiPipeline.TEXTURED,BINDING,x,y,u,v,w,h,sw,sh,
                BookBinding.WIDTH,BookBinding.HEIGHT),0,0,152,304,216,1);
        g.fill(15,25,138,26,RULE);
        CLOSE.fill(g,over(CLOSE) ? RUST : 0xff753123);
        g.fill(281,0,282,18,0xffcf8550);
        center(g,"x",287,5,LIGHT,10);
    }

    private void grid(GuiGraphicsExtractor g) {
        count(g,tr("species"),index.found(),index.totalAnimals(),15,29);
        count(g,tr("forms"),index.formsFound(),index.totalForms(),15,40);
        int first = index.page()*FaunaIndex.PAGE;
        for (int slot = 0; slot < FaunaIndex.PAGE && first+slot < index.size(); slot++) {
            Box cell = cell(slot);
            Animal animal = index.at(first+slot);
            boolean chosen = first+slot == index.selected();
            int x = cell.x, y = cell.y;
            cell.fill(g,chosen ? MOSS : over(cell) ? RUST : RULE);
            g.fill(x+1,y+1,x+22,y+22,chosen ? 0xffbdd4b3 : over(cell) ? LIGHT : 0xfff3dfb5);
            faces[slot] = index.portrait(animal);
            if (faces[slot] == null) center(g,"?",x+11,y+8,FADED,16);
            if (animal.seen() == animal.forms().size()) g.fill(x+3,y+21,x+20,y+22,MOSS);
            if (index.bound(animal)) {
                g.fill(x+16,y+1,x+21,y+8,RUST);
                g.fill(x+16,y+8,x+18,y+9,RUST);
                g.fill(x+19,y+8,x+21,y+9,RUST);
                g.fill(x+17,y+3,x+20,y+4,0xfff3cf70);
            }
            if (over(cell)) g.setTooltipForNextFrame(Component.literal(name(animal)),g.mouseX(),g.mouseY());
        }
        if(index.boundOnly()&&index.size()-first<=10) {
            g.fill(29,107,125,108,RULE);
            center(g,tr("collection",index.boundCount(),index.totalAnimals()),77,114,MOSS,118);
            int y=129;
            for(var line:font.split(ink(tr("bind_hint")),114)) {
                g.text(font,line,77-font.width(line)/2,y,INK,false);
                y+=10;
            }
        }
        center(g,index.boundOnly()?tr("all_species"):tr("bound",index.boundCount()),77,176,
                over(PAGES)?RUST:index.boundCount()>0?MOSS:FADED,122);
        if (over(PAGES)) g.setTooltipForNextFrame(font.split(Component.literal(tr("sources")+"\n"+tr("bind_hint")),
                Math.min(173,Math.max(95,width-g.mouseX()-20))),g.mouseX(),g.mouseY());
        button(g,BACK,"<",index.page()>0);
        button(g,NEXT,">",index.page()+1<index.pages());
        center(g,tr("page",index.page()+1,index.pages()),77,190,INK,75);
    }

    private String name(Animal animal) {
        return index.readable(animal) ? FaunaMinecraftia.animalName(animal.species()).getString() : tr("unknown");
    }

    private void unknown(GuiGraphicsExtractor g) {
        center(g,"?",227,65,FADED,118);
        center(g,tr("unknown"),227,108,FADED,118);
        g.fill(185,123,269,124,RULE);
        int y = 135;
        for (var line : font.split(ink(tr("guide_unknown")),118)) {
            g.text(font,line,227-font.width(line)/2,y,INK,false);
            y += 11;
        }
    }

    record NameSlot(int center, int limit) {}
    private static final NameSlot FULL_NAME = new NameSlot(219,105);
    private static final int AFTER_HEART = HEART.x + HEART.w + 2;
    private static final NameSlot BESIDE_HEART = new NameSlot((AFTER_HEART + TOGGLE.x) / 2, TOGGLE.x - AFTER_HEART - 1);

    static NameSlot profileName(Entry entry, int width) {
        // Leave short names centered. A long one must clear the whole click target, including its padding.
        if (FULL_NAME.center - (width + 1) / 2 < AFTER_HEART && entry.seen() && !FaunaNotes.treats(entry.species()).isEmpty())
            return BESIDE_HEART;
        return FULL_NAME;
    }

    private void profile(GuiGraphicsExtractor g) {
        var animal = index.animal();
        var current = index.entry();
        String heading = name(animal);
        var slot = profileName(current, font.width(ink(heading)));
        center(g,heading,slot.center,13,MOSS,slot.limit);
        String count = animal.seen()+" / "+animal.forms().size();
        // Keep the full name width in both views. The count line has room above the model.
        if (!LocalMarkings.hint(current).isEmpty()) {
            center(g,count,181,23,FADED,30);
            center(g,tr("local_note"),LOCAL_NOTE.x+LOCAL_NOTE.w/2,LOCAL_NOTE.y,
                    over(LOCAL_NOTE) ? RUST : MOSS,LOCAL_NOTE.w-2);
        } else {
            g.fill(166,27,196,28,RULE);
            g.fill(244,27,269,28,RULE);
            var lineage = FieldMarks.get(animal.species(), "warm");
            boolean lore = animal.seen() > 0 && lineage != null && lineage.lore();
            center(g,lore ? tr("lore_count",count) : count,220,24,FADED,48);
        }
        if (current.seen()) {
            companionNote(g,animal.species());
            if (over(TOGGLE)) TOGGLE.fill(g,RUST);
            g.blit(GuiPipeline.TEXTURED,LOUPES,TOGGLE.x,TOGGLE.y,enlarged ? 16 : 0,2,TOGGLE.w,TOGGLE.h,32,16);
            if (over(TOGGLE)) {
                var tip = Component.literal(tr(enlarged ? "smaller" : "larger"));
                if (tiltable()) tip.append("\n").append(tr("tilt"));
                g.setTooltipForNextFrame(tip,g.mouseX(),g.mouseY());
            }
        } else {
            center(g,"?",227,65,FADED,118);
        }
        if (enlarged) {
            boolean cycle = animal.seen() > 1;
            if (cycle) {
                button(g,PREVIOUS,"<",true);
                button(g,FOLLOWING,">",true);
            }
            center(g,variantName(current),227,171,current.form().equals("shiny") ? RUST : INK,cycle ? 91 : 118);
            if (my >= 168 && my < 183 && mx >= 181 && mx < 273) fieldNote(g,current);
            button(g,MAP,tr("smaller"),true);
            return;
        }
        g.fill(165,104,289,105,RULE);
        int first = index.firstRow();
        for (int i = first; i < Math.min(first+FaunaIndex.FORMS_PER_PAGE,animal.forms().size()); i++) {
            var e = animal.forms().get(i);
            var row = row(i-first);
            boolean selected = i == index.variant();
            if (selected || over(row)) row.fill(g,selected ? 0xffd1dfbd : LIGHT);
            if (selected) g.fill(165,row.y,167,row.y+ROW-1,MOSS);
            boolean rare = e.seen() && e.form().equals("shiny");
            String label = variantName(e);
            int color = !e.seen() ? FADED : rare ? RUST : INK;
            if (font.width(ink(label)) > 102) center(g,label,222,row.y+2,color,102);
            else g.text(font,ink(label),172,row.y+2,color,false);
            if (rare) star(g,279,row.y+5);
            if (over(row)) fieldNote(g,e);
        }
        if (index.formPages() > 1) {
            button(g,PREV_FORM,"<",first > 0);
            button(g,NEXT_FORM,">",first + FaunaIndex.FORMS_PER_PAGE < animal.forms().size());
            center(g,(first / FaunaIndex.FORMS_PER_PAGE + 1)+" / "+index.formPages(),227,151,MOSS,68);
        }
        button(g,NOTES,tr("notes"),true);
        location(g,index.entry());
    }

    // Allow for the four-pixel frame and vanilla's twelve-pixel cursor offset.
    static final ClientTooltipPositioner FIELD_NOTE_POSITION = (width, height, x, y, w, h) -> {
        // On a compact spread neither side may fit. Keep the note away from the hovered control.
        if (x < w + 16 && width - x < w + 16)
            return new org.joml.Vector2i((width - w) / 2, y < height / 2 ? height - h - 4 : 4);
        return DefaultTooltipPositioner.INSTANCE.positionTooltip(width - 4, height - 1, x, Math.max(y, 16), w, h);
    };

    private void fieldNote(GuiGraphicsExtractor g, Entry entry) {
        var lines = fieldNoteLines(font, entry, g.mouseX(), enlarged);
        if (!lines.isEmpty()) g.setTooltipForNextFrame(font, lines, FIELD_NOTE_POSITION, g.mouseX(), g.mouseY(), false);
    }

    static List<FormattedCharSequence> fieldNoteLines(Font font, Entry entry, int mouseX, boolean closeUp) {
        if (!entry.seen()) return List.of();
        var mark = FieldMarks.describe(entry.species(), entry.form());
        if (mark == null) return List.of();
        var evidence = WildlifeRecord.forEntry(entry);
        String kind = evidence != null ? evidence.heading() : mark.lore() ? "lore" : "field_marks";
        String headingText = mark.relative() ? mark.taxon() : tr(kind);
        var text = Component.literal(headingText + " · " + mark.label())
                .withStyle(net.minecraft.ChatFormatting.GOLD)
                .append(Component.literal("\n" + mark.note()).withStyle(net.minecraft.ChatFormatting.WHITE));
        String hint = LocalMarkings.hint(entry);
        if (!hint.isEmpty()) {
            text.append(Component.literal("\n" + hint).withStyle(net.minecraft.ChatFormatting.GREEN));
        }
        if (evidence != null && closeUp) {
            text.append(Component.literal("\n" + evidence.account()).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        return font.split(text, noteWidth(mouseX, 220));
    }

    static int noteWidth(int mouseX, int limit) {
        // On a compact spread, use both pages before wrapping a clue taller than the screen.
        return Math.clamp(mouseX - 20, 148, limit);
    }

    private static String variantName(Entry e) {
        if (!e.seen()) return "?";
        String name = FaunaMinecraftia.variantName(e.species(),e.form());
        if (e.form().equals("shiny")) return name.equals("shiny") ? tr("shiny") : tr("shiny")+" · "+name;
        return name.isEmpty() ? tr("standard") : Character.toUpperCase(name.charAt(0))+name.substring(1);
    }

    private void toggleLocalNote() {
        boolean jump = !reading() && !index.empty() && !LocalMarkings.hint(index.entry()).isEmpty();
        flipNotes();
        if (jump && reading()) {
            prepareNotes();
            sheet = Math.max(0, marksSheet);
        }
    }

    private void prepareNotes() {
        var animal=index.animal();
        String key=animal.species();
        // The index replaces its immutable animal on a new sighting, even on the same page.
        if(layout==null||layoutAnimal!=animal) {
            boolean samePage=layout!=null&&key.equals(layoutAnimal.species());
            layoutAnimal=animal;
            layout=new FieldNoteLayout(font);
            layout.add(tr("habit"),FaunaNotes.habitat(key));
            layout.add(tr("companion"),FaunaNotes.treats(key));
            layout.add(tr("tip"),FaunaNotes.tip(key));
            marksSheet=layout.add(tr("field_marks"),LocalMarkings.notes(animal));
            sheet=samePage?Math.min(sheet,layout.count()-1):0;
        }
    }

    private void drawNotes(GuiGraphicsExtractor g) {
        prepareNotes();
        var animal=index.animal();
        center(g,name(animal),219,13,MOSS,101);
        if (over(TOGGLE)) TOGGLE.fill(g,RUST);
        g.blit(GuiPipeline.TEXTURED,LOUPES,TOGGLE.x,TOGGLE.y,enlarged ? 16 : 0,2,TOGGLE.w,TOGGLE.h,32,16);
        center(g,tr(index.bound(animal)?"bound_note":"personal_note"),220,25,RUST,100);
        g.fill(165,36,289,37,RULE);
        if (enlarged) {
            button(g,MAP,tr("notes"),true);
            return;
        }
        g.fill(165,85,289,86,RULE);
        var lines=layout.page(sheet);
        int gap=Math.clamp((75-10*lines.size())/2,1,6);
        int y=89;
        for(var line:lines) {
            if(line.title()) {
                if(y>89)y+=gap;
                g.fill(166,y+2,169,y+5,RUST);
                g.fill(167,y+1,168,y+6,RUST);
            }
            g.text(font,line.ink(),line.title()?173:166,y,line.title()?MOSS:INK,false);
            y+=10;
        }
        if(layout.count()>1) {
            button(g,NOTE_BACK,"<",sheet>0);
            button(g,NOTE_NEXT,">",sheet+1<layout.count());
            center(g,tr("notes_more",sheet+1,layout.count()),227,169,FADED,66);
        } else g.fill(180,173,274,174,RULE);
        if(animal.discovered()) button(g,MAP,tr("smaller"),true);
        else {
            int baseline=183;
            for(var line:font.split(ink(tr("still_hidden")),121)) {
                g.text(font,line,227-font.width(line)/2,baseline,RUST,false);
                baseline+=10;
            }
        }
    }

    private void companionNote(GuiGraphicsExtractor g,String species) {
        var foods=FaunaNotes.treats(species);
        if (foods.isEmpty()) return;
        int red=over(HEART)?0xffc34937:RUST;
        g.fill(166,15,169,16,red);
        g.fill(170,15,173,16,red);
        g.fill(165,16,174,19,red);
        for(int i=1;i<=4;i++)g.fill(165+i,18+i,174-i,19+i,red);
        g.fill(166,16,168,17,LIGHT);
        if (!over(HEART)) return;
        var tip=Component.literal(tr("companion")).withStyle(net.minecraft.ChatFormatting.GOLD);
        tip.append(Component.literal("\n"+foods+"\n"+tr("read")).withStyle(net.minecraft.ChatFormatting.WHITE));
        if(org.realisticworldgen.fabric.fauna.CompanionShoulder.supports(species))
            tip.append(Component.literal("\n"+tr("shoulder")).withStyle(net.minecraft.ChatFormatting.YELLOW));
        var lines = font.split(tip,noteWidth(g.mouseX(),195));
        g.setTooltipForNextFrame(font,lines,FIELD_NOTE_POSITION,g.mouseX(),g.mouseY(),false);
    }

    private static void star(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x-4,y,x+5,y+1,RUST);
        g.fill(x,y-4,x+1,y+5,RUST);
        g.fill(x-1,y-1,x+2,y+2,0xffd38c23);
    }

    private void location(GuiGraphicsExtractor g, Entry e) {
        if (index.formPages() == 1) g.fill(165,155,289,156,RULE);
        if (!e.seen() || e.dimension().isEmpty()) {
            center(g,tr(e.seen() ? "missing" : "unseen"),227,175,FADED,124);
            return;
        }
        String world = switch (e.dimension()) {
            case "minecraft:overworld" -> tr("overworld");
            case "minecraft:the_nether" -> tr("the_nether");
            case "minecraft:the_end" -> tr("the_end");
            default -> e.dimension();
        };
        if (font.width(world) > 124) {
            if (mx >= 165 && mx < 289 && my >= 160 && my < 172)
                g.setTooltipForNextFrame(Component.literal(world),g.mouseX(),g.mouseY());
            world = font.plainSubstrByWidth(world,114)+"…";
        }
        center(g,world,227,163,MOSS,124);
        center(g,tr("location",e.x(),e.z()),227,174,INK,124);
        boolean here = FaunaIndex.onMap(e,dimension());
        boolean enabled = here && WildlifeAtlas.canOpen();
        button(g,PIN,tr("map"),enabled);
        if (!enabled && over(PIN)) g.setTooltipForNextFrame(Component.literal(tr(here ? "atlas" : "dimension")),g.mouseX(),g.mouseY());
    }

    private void count(GuiGraphicsExtractor g, String label, int n, int total, int x, int y) {
        g.text(font,ink(label),x,y,INK,false);
        String value = n+" / "+total;
        g.text(font,ink(value),x+123-font.width(ink(value)),y,MOSS,false);
    }

    private void button(GuiGraphicsExtractor g, Box box, String text, boolean enabled) {
        box.fill(g,!enabled ? 0xffddcca9 : over(box) ? RUST : MOSS);
        center(g,text,box.x+box.w/2,box.y+(box.h-8)/2,enabled ? LIGHT : FADED,box.w-4);
    }

    private void center(GuiGraphicsExtractor g, String text, int x, int y, int color, int limit) {
        float size = Math.min(1f,limit/(float)Math.max(1,font.width(ink(text))));
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x-Math.round(font.width(ink(text))*size/2),y);
        pose.scale(size,size);
        g.text(font,ink(text),0,0,color,false);
        pose.popMatrix();
    }

    private boolean over(Box box) { return box.contains(mx,my); }
    private static Box cell(int slot) {
        return new Box(GRID_X+slot%FaunaIndex.COLUMNS*CELL,GRID_Y+slot/FaunaIndex.COLUMNS*CELL,23,23);
    }
    private static Box row(int slot) { return new Box(165,ROWS_Y+slot*ROW,124,ROW); }

    static boolean localNoteAt(Entry entry, double x, double y) {
        return LOCAL_NOTE.contains(x,y) && !LocalMarkings.hint(entry).isEmpty();
    }

    private void openMap() {
        if (!index.empty() && FaunaIndex.onMap(index.entry(),dimension()) && WildlifeAtlas.canOpen())
            WildlifeAtlas.open(index.entry());
    }

    private boolean tiltable() {
        return shownForm()!=null && !FaunaStudies.flat(index.animal().species());
    }

    private float openingPitch() {
        return FaunaStudyView.openingPitch(index.animal().species(),shownForm());
    }

    private void resetView() {
        // A front view keeps both bat wingtips visible for comparison.
        yaw = "minecraft_bat".equals(facing) ? 0f : OPENING_ANGLE;
        pitch = Float.NaN;
        pressed = false;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double x = (event.x()-left)/scale, y = (event.y()-top)/scale;
        if (event.isRightMouse() && tiltable() && viewport().contains(x,y)) {
            resetView();
            return true;
        }
        if (!event.isLeftMouse()) return super.mouseClicked(event,twice);
        if (CLOSE.contains(x,y)) onClose();
        else if (index.empty()) return false;
        else if (BACK.contains(x,y)) index.turn(-1);
        else if (NEXT.contains(x,y)) index.turn(1);
        else if (PAGES.contains(x,y)) filter();
        else if (reading() && enlarged && MAP.contains(x,y)) enlarged=false;
        else if (reading() && !enlarged && NOTE_BACK.contains(x,y)) turnSheet(-1);
        else if (reading() && !enlarged && NOTE_NEXT.contains(x,y)) turnSheet(1);
        else if (reading() && MAP.contains(x,y)) flipNotes();
        else if (!reading() && enlarged && MAP.contains(x,y)) enlarged = false;
        else if (!reading() && !enlarged && index.animal().discovered() && NOTES.contains(x,y)) flipNotes();
        else if (!reading() && localNoteAt(index.entry(),x,y)) toggleLocalNote();
        else if (!reading() && !enlarged && PIN.contains(x,y)) openMap();
        else if (!reading() && HEART.contains(x,y) && index.entry().seen()
                && !FaunaNotes.treats(index.animal().species()).isEmpty()) flipNotes();
        else if (shownForm()!=null && TOGGLE.contains(x,y)) {
            enlarged = !enlarged;
        } else if (shownForm()!=null && viewport().contains(x,y)) {
            startX = event.x();
            startY = event.y();
            startYaw = yaw;
            startPitch = pitch;
            pressed = true;
            moved = false;
        } else if (!reading() && enlarged && index.animal().seen() > 1 && PREVIOUS.contains(x,y)) index.cycleKnown(-1);
        else if (!reading() && enlarged && index.animal().seen() > 1 && FOLLOWING.contains(x,y)) index.cycleKnown(1);
        else {
            int first = index.page()*FaunaIndex.PAGE;
            for (int i = 0; i < FaunaIndex.PAGE && first+i < index.size(); i++) {
                if (cell(i).contains(x,y)) { index.select(first+i); return true; }
            }
            if (reading() || enlarged || !index.animal().discovered()) return false;
            if (index.formPages() > 1) {
                if (PREV_FORM.contains(x,y)) { index.turnForms(-1); return true; }
                if (NEXT_FORM.contains(x,y)) { index.turnForms(1); return true; }
            }
            for (int i = 0; i < FaunaIndex.FORMS_PER_PAGE && index.firstRow()+i < index.animal().forms().size(); i++) {
                if (row(i).contains(x,y)) { index.chooseVariant(index.firstRow()+i); return true; }
            }
            return false;
        }
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!pressed || !event.isLeftMouse()) return super.mouseDragged(event,dx,dy);
        if (Math.abs(event.x()-startX)+Math.abs(event.y()-startY) > 2*scale) moved = true;
        if (moved) {
            yaw = (float)((startYaw+(event.x()-startX)*2.6/scale)%360);
            if (tiltable()) pitch = FaunaStudyView.dragPitch(startPitch,openingPitch(),(event.y()-startY)/scale);
        }
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (!pressed || !event.isLeftMouse()) return super.mouseReleased(event);
        pressed = false;
        double x = (event.x()-left)/scale, y = (event.y()-top)/scale;
        if (!moved && viewport().contains(x,y)) enlarged = !enlarged;
        return true;
    }

    @Override public void removed() {
        study.clear();
        portraits.clear();
        pressed = false;
        super.removed();
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (index.empty() || dy == 0) return false;
        int step = dy > 0 ? -1 : 1;
        if (x < left+152*scale) index.turn(step);
        else if (reading()) { if (!enlarged) turnSheet(step); }
        else if (enlarged && index.animal().seen() > 1) index.cycleKnown(step);
        else if (!enlarged && index.animal().discovered() && index.animal().forms().size() > 1)
            index.chooseVariant(index.variant()+step);
        else return false;
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if(!event.hasControlDown() && !event.hasAltDown()) {
            if(event.key()==InputConstants.KEY_B) { filter(); return true; }
            if(event.key()==InputConstants.KEY_N) { toggleLocalNote(); return true; }
            if(reading() && enlarged) {
                switch (event.key()) {
                    case InputConstants.KEY_ESCAPE, InputConstants.KEY_SPACE, InputConstants.KEY_RETURN -> { enlarged=false; return true; }
                    case InputConstants.KEY_LEFT -> { yaw=(yaw-15)%360; return true; }
                    case InputConstants.KEY_RIGHT -> { yaw=(yaw+15)%360; return true; }
                    default -> { return super.keyPressed(event); }
                }
            }
            if(reading()) {
                switch(event.key()) {
                    case InputConstants.KEY_TAB -> { turnSheet(event.hasShiftDown()?-1:1); return true; }
                    case InputConstants.KEY_SPACE,InputConstants.KEY_RETURN -> {
                        if(layout!=null&&sheet+1<layout.count())turnSheet(1);
                        else if(index.animal().discovered())flipNotes();
                        else sheet=0;
                        return true;
                    }
                    case InputConstants.KEY_ESCAPE -> {
                        if(index.animal().discovered()) { flipNotes(); return true; }
                    }
                }
            }
        }
        if (tiltable() && !event.hasControlDown() && !event.hasAltDown()) {
            switch (event.key()) {
                case InputConstants.KEY_R -> { resetView(); return true; }
                case InputConstants.KEY_W, InputConstants.KEY_S -> {
                    float current = Float.isNaN(pitch) ? openingPitch() : pitch;
                    pitch = FaunaStudyView.limitPitch(current + (event.key()==InputConstants.KEY_W ? -15 : 15));
                    return true;
                }
            }
        }
        if (enlarged) {
            switch (event.key()) {
                case InputConstants.KEY_ESCAPE, InputConstants.KEY_SPACE -> enlarged = false;
                case InputConstants.KEY_LEFT -> yaw = (yaw-15)%360;
                case InputConstants.KEY_RIGHT -> yaw = (yaw+15)%360;
                case InputConstants.KEY_UP, InputConstants.KEY_DOWN, InputConstants.KEY_TAB -> {
                    if (index.empty() || index.animal().seen() < 2) return false;
                    boolean back = event.key() == InputConstants.KEY_UP
                            || (event.key() == InputConstants.KEY_TAB && event.hasShiftDown());
                    index.cycleKnown(back ? -1 : 1);
                }
                default -> { return super.keyPressed(event); }
            }
            return true;
        }
        switch (event.key()) {
            case InputConstants.KEY_SPACE -> enlarged = !index.empty() && index.entry().seen();
            case InputConstants.KEY_LEFT -> index.select(index.selected()-1);
            case InputConstants.KEY_RIGHT -> index.select(index.selected()+1);
            case InputConstants.KEY_UP -> index.select(index.selected()-FaunaIndex.COLUMNS);
            case InputConstants.KEY_DOWN -> index.select(index.selected()+FaunaIndex.COLUMNS);
            case InputConstants.KEY_HOME -> index.select(0);
            case InputConstants.KEY_END -> index.select(index.size()-1);
            case InputConstants.KEY_PAGEUP -> index.turn(-1);
            case InputConstants.KEY_PAGEDOWN -> index.turn(1);
            case InputConstants.KEY_TAB -> {
                if (index.empty() || index.animal().forms().size() < 2) return false;
                index.chooseVariant(index.variant()+(event.hasShiftDown() ? -1 : 1));
            }
            case InputConstants.KEY_RETURN -> openMap();
            default -> { return super.keyPressed(event); }
        }
        return true;
    }
}
