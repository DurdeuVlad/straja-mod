package com.dwurdy.straja.adapter.out.minecraft;

import com.dwurdy.straja.domain.model.Tr;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.network.chat.Component;
import com.dwurdy.straja.domain.model.Text;

/** Loads the guard manual in the server language from data so the handbook is maintainable content. */
public final class GuardManualContent {
    private static final String MANUALS = "/data/straja/manual/";
    private static final Gson GSON = new Gson();
    private static ManualBook cached;
    private static String cachedResource = "";

    /** The finished book. */
    public record ManualBook(String title, String author, List<Component> pages) {}

    private GuardManualContent() {}

    public static ManualBook content() {
        String resource = MANUALS + Tr.language() + ".json";
        if (GuardManualContent.class.getResource(resource) == null) {
            resource = MANUALS + Tr.SOURCE_LANGUAGE + ".json";
        }
        synchronized (GuardManualContent.class) {
            if (cached == null || !resource.equals(cachedResource)) {
                cached = load(resource);
                cachedResource = resource;
            }
            return cached;
        }
    }

    private static ManualBook load(String resource) {
        try (InputStream stream = GuardManualContent.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IllegalStateException("Missing " + resource);
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                ManualFile file = GSON.fromJson(reader, ManualFile.class);
                if (file == null || file.pages == null || file.pages.isEmpty()) {
                    throw new IllegalStateException("Manual has no pages");
                }
                var pages = file.pages.stream()
                        .<Component>map(page -> Component.literal(
                                clean(page.title) + "\n\n" + clean(page.body)))
                        .toList();
                return new ManualBook(
                        clean(file.title),
                        clean(file.author).isBlank() ? "Straja" : clean(file.author), pages);
            }
        } catch (Exception error) {
            com.dwurdy.straja.StrajaMod.LOGGER.error(
                    Text.STRAJA_PREFIX + "Could not load the guard manual; using emergency fallback", error);
            return fallback();
        }
    }

    private static ManualBook fallback() {
        return new ManualBook(Tr.t("The Straja Manual"), "Straja", List.of(Component.literal(
                Tr.t("Manual unavailable\n\nAsk the Commissioner for a new copy."))));
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replaceAll("\\p{Cntrl}", " ").trim();
    }

    private static final class ManualFile {
        String title;
        String author;
        List<Page> pages;
    }

    private static final class Page {
        String title;
        String body;
    }
}
