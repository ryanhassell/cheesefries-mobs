package org.realisticworldgen.fabric;

import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** Fabric silently skips a whole class when its test entrypoint is missing. */
class GameTestRegistrationTests {
    @Test
    void allGameTestsHaveExactlyOneEntrypoint() throws Exception {
        var classes = Path.of(getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
        verify(classes, Path.of("src/test/resources/fabric.mod.json"));
    }

    static void verify(Path classes, Path manifest) throws IOException {
        var declared = JsonParser.parseString(Files.readString(manifest)).getAsJsonObject()
                .getAsJsonObject("entrypoints").getAsJsonArray("fabric-gametest");
        var registered = new TreeSet<String>();
        for (var entry : declared) {
            String name = entry.getAsString();
            assertTrue(registered.add(name), "Duplicate game test entrypoint " + name);
        }

        // Read annotations without loading the client or initializing any Minecraft classes.
        var discovered = new TreeSet<String>();
        var parser = ClassFile.of();
        try (var paths = Files.walk(classes)) {
            for (var file : paths.filter(p -> p.toString().endsWith(".class")).toList()) {
                var model = parser.parse(file);
                boolean hasTests = model.methods().stream()
                        .flatMap(m -> m.findAttribute(Attributes.runtimeVisibleAnnotations()).stream())
                        .flatMap(a -> a.annotations().stream())
                        .anyMatch(a -> a.className().equalsString(GameTest.class.descriptorString()));
                if (hasTests) discovered.add(model.thisClass().asInternalName().replace('/', '.'));
            }
        }
        assertFalse(discovered.isEmpty(), "No compiled game tests found under " + classes);
        var missing = new TreeSet<>(discovered);
        missing.removeAll(registered);
        var stale = new TreeSet<>(registered);
        stale.removeAll(discovered);
        assertTrue(missing.isEmpty() && stale.isEmpty(),
                "Check fabric-gametest entrypoints. Missing " + missing + ", stale " + stale);
    }
}
