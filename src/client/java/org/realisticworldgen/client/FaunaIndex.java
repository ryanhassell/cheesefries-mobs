package org.realisticworldgen.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.Set;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

/** The two pages share a selection. A new sighting can move a species in the index. */
final class FaunaIndex {
    static final int COLUMNS = 5, PAGE = COLUMNS * COLUMNS, FORMS_PER_PAGE = 4;
    record Animal(String species, List<Entry> forms, int seen) {
        boolean discovered() { return seen > 0; }

        int preferred(String dimension) {
            int first = -1;
            for (int i = 0; i < forms.size(); i++) {
                var entry = forms.get(i);
                if (onMap(entry, dimension)) return i;
                if (first < 0 && entry.seen()) first = i;
            }
            return Math.max(0, first);
        }
    }

    private final Set<String> pages;
    private boolean boundOnly;
    FaunaIndex() { this(Set.of()); }
    FaunaIndex(Set<String> pages) { this.pages=Set.copyOf(pages); }

    boolean bound(Animal animal) { return pages.contains(animal.species()); }
    boolean readable(Animal animal) { return animal.discovered() || bound(animal); }
    // A field page teaches the normal appearance, never the location or a hidden coat.
    // Registry order carries the native default (alphabetical book order need not).
    String portrait(Animal animal) {
        if (!readable(animal)) return null;
        if (animal == animal() && entry().seen()) return entry().form();
        if (animal.discovered()) return animal.forms().get(animal.preferred(dimension)).form();
        var forms = WildlifeMorphs.forms().get(animal.species());
        return forms == null || forms.isEmpty() ? null : forms.getFirst();
    }

    boolean boundOnly() { return boundOnly; }
    int boundCount() { return pages.size(); }
    boolean selectSpecies(String key) {
        for (int i=0;i<size();i++) if (at(i).species().equals(key)) {
            select(i);
            return true;
        }
        return false;
    }
    void toggleBound() {
        if (pages.isEmpty()) return;
        var all=source;
        if (!boundOnly && all.stream().noneMatch(e->pages.contains(e.species()))) return;
        boundOnly=!boundOnly;
        rebuild(all,dimension);
    }

    private List<Entry> source = List.of();
    private List<Animal> animals = List.of();
    private String dimension = "";
    private int found, formsFound, selected, variant;

    void refresh(List<Entry> entries, String world) {
        if (source == entries && dimension.equals(world)) return;
        rebuild(entries,world);
    }

    private void rebuild(List<Entry> entries,String world) {
        Entry old = empty() ? null : entry();
        boolean hadForms = old != null && animal().discovered();
        dimension = world;
        source = entries;
        var bySpecies = new TreeMap<String, List<Entry>>();
        for (var e : entries) bySpecies.computeIfAbsent(e.species(), k -> new ArrayList<>()).add(e);
        var ordered = new ArrayList<Animal>();
        found = formsFound = 0;
        for (var group : bySpecies.entrySet()) {
            var forms = group.getValue();
            forms.sort(Comparator.comparingInt((Entry e) -> switch (e.form()) {
                case "base" -> 0;
                case "shiny" -> 2;
                default -> 1;
            }).thenComparing(Entry::form));
            int seen = (int) forms.stream().filter(Entry::seen).count();
            if (seen > 0) found++;
            formsFound += seen;
            ordered.add(new Animal(group.getKey(), List.copyOf(forms), seen));
        }
        ordered.sort(Comparator.comparing(Animal::discovered).reversed()
                .thenComparing(animal -> WildlifeMorphs.speciesId(animal.species()).getPath()));
        totalAnimals=ordered.size();
        if (boundOnly) ordered.removeIf(a->!bound(a));
        animals = List.copyOf(ordered);
        selected = variant = 0;
        if (empty()) return;
        if (old != null) {
            for (int i = 0; i < size(); i++) if (at(i).species().equals(old.species())) {
                select(i);
                // An unknown page had no form selector. Keep the newly discovered form, even if rare.
                if (!hadForms) return;
                for (int j = 0; j < animal().forms().size(); j++) {
                    if (animal().forms().get(j).form().equals(old.form())) variant = j;
                }
                return;
            }
        }
        for (int i = 0; i < size(); i++) {
            if (at(i).forms().stream().anyMatch(e -> onMap(e, world))) {
                select(i);
                return;
            }
        }
        select(0);
    }

    static boolean onMap(Entry e, String world) {
        return e.seen() && !e.dimension().isEmpty() && e.dimension().equals(world);
    }

    boolean empty() { return animals.isEmpty(); }
    int size() { return animals.size(); }
    int found() { return found; }
    int totalAnimals() { return totalAnimals; }
    private int totalAnimals;
    int formsFound() { return formsFound; }
    int totalForms() { return source.size(); }
    int selected() { return selected; }
    int variant() { return variant; }
    Animal at(int index) { return animals.get(index); }
    Animal animal() { return at(selected); }
    Entry entry() { return animal().forms().get(variant); }
    int page() { return selected / PAGE; }
    int pages() { return (size() + PAGE - 1) / PAGE; }

    void select(int index) {
        if (empty()) return;
        selected = Math.clamp(index, 0, size() - 1);
        variant = animal().preferred(dimension);
    }

    void turn(int step) {
        int next = page() + step;
        if (next >= 0 && next < pages()) select(next * PAGE);
    }

    int firstRow() { return variant / FORMS_PER_PAGE * FORMS_PER_PAGE; }
    int formPages() { return (animal().forms().size() + FORMS_PER_PAGE - 1) / FORMS_PER_PAGE; }

    void turnForms(int step) {
        int next = firstRow() + step * FORMS_PER_PAGE;
        if (next >= 0 && next < animal().forms().size()) chooseVariant(next);
    }

    /** In the larger view only cycle through variants the player has actually found. */
    void cycleKnown(int step) {
        if (empty() || animal().seen() < 2 || step == 0) return;
        var list = animal().forms();
        for (int i = 1; i < list.size(); i++) {
            int next = Math.floorMod(variant + i * Integer.signum(step), list.size());
            if (list.get(next).seen()) {
                variant = next;
                return;
            }
        }
    }

    void chooseVariant(int index) {
        if (!empty() && animal().discovered()) variant = Math.floorMod(index, animal().forms().size());
    }
}
