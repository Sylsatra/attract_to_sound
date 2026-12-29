package com.example.soundattract.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Fabric does not search for classes with event listeners, so a forgotten one would silently do nothing. */
class SubscribersTest {
    private static final Pattern MARK = Pattern.compile("^@(?:[\\w.]+\\.)?Mod\\.EventBusSubscriber\\((.*?)\\)\\s*\\R(?:public|final|class|@)",
            Pattern.MULTILINE | Pattern.DOTALL);

    @Test
    void everyMarkedClassIsListed() throws IOException {
        Path root = Path.of("src/main/java/com/example/soundattract");
        var marked = Map.of("game", new TreeSet<String>(), "mod", new TreeSet<String>(),
                "client game", new TreeSet<String>(), "client mod", new TreeSet<String>());
        try (var files = Files.walk(root)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                var mark = MARK.matcher(Files.readString(file));
                if (!mark.find()) continue;
                String name = root.relativize(file).toString().replace('\\', '/').replace(".java", "").replace('/', '.');
                marked.get((mark.group(1).contains("Dist.CLIENT") ? "client " : "")
                        + (mark.group(1).contains("Bus.MOD") ? "mod" : "game")).add(name);
            }
        }
        check(marked.get("game"), Subscribers.GAME);
        check(marked.get("mod"), Subscribers.MOD);
        check(marked.get("client game"), Subscribers.CLIENT_GAME);
        check(marked.get("client mod"), Subscribers.CLIENT_MOD);
    }

    private static void check(TreeSet<String> marked, List<String> listed) {
        assertEquals(marked, new TreeSet<>(listed));
        assertEquals(marked.size(), listed.size());
    }
}
