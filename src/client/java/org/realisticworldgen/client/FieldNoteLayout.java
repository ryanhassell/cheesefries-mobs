package org.realisticworldgen.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;

/** Wrap once using the book's actual glyphs. A heading always has a line beneath it. */
final class FieldNoteLayout {
    static final int WIDTH=121, ROWS=7;
    record Line(FormattedCharSequence ink,boolean title) {}
    private final Font font;
    private final List<List<Line>> sheets = new ArrayList<>();

    FieldNoteLayout(Font font) { this.font=font; }
    /** Return the first sheet containing the new section, or -1 for no text. */
    int add(String heading,String text) {
        if (text.isBlank()) return -1;
        int start=-1;
        List<FormattedCharSequence> body=font.split(FaunaMinecraftiaScreen.ink(text),WIDTH);
        int i=0;
        while(i<body.size()) {
            if(sheets.isEmpty()||ROWS-sheets.getLast().size()<Math.min(body.size()-i,3)+1)
                sheets.add(new ArrayList<>());
            if (i==0) start=sheets.size()-1;
            var sheet=sheets.getLast();
            sheet.add(new Line(FaunaMinecraftiaScreen.ink(heading).getVisualOrderText(),true));
            while(i<body.size()&&sheet.size()<ROWS)sheet.add(new Line(body.get(i++),false));
        }
        return start;
    }
    int count() {return sheets.size();}
    List<Line> page(int i) {return sheets.get(i);}
}
