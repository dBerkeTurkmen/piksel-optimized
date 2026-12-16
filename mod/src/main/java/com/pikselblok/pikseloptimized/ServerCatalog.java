package com.pikselblok.pikseloptimized;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Hand-checked facts bundled with the mod (piksel-optimized-servers.json): category and game modes per host, which
 * beat the guesses from name and MOTD, and the official domains of big brands that scam servers copy.
 */
public final class ServerCatalog {
    // Before BUNDLED: static fields initialize in order, and loading the bundled file needs it.
    private static final Gson GSON = new Gson();
    public static final ServerCatalog BUNDLED = loadBundled();

    /** A host whose numbers and name were checked by hand: never flagged as fake. */
    public record Entry(@Nullable ServerCategory category, @Nullable List<GameMode> modes) {}

    private record CatalogFile(@Nullable Map<String, Entry> servers, @Nullable Map<String, List<String>> brands) {}

    private final Map<String, Entry> servers;
    /** Brand word (folded, no spaces) to the domains that really belong to it. */
    private final Map<String, List<String>> brands;

    private ServerCatalog(Map<String, Entry> servers, Map<String, List<String>> brands) {
        this.servers = servers;
        this.brands = brands;
    }

    public static ServerCatalog parse(String json) {
        CatalogFile file = GSON.fromJson(json, CatalogFile.class);
        if (file == null) {
            return new ServerCatalog(Map.of(), Map.of());
        }
        return new ServerCatalog(
                file.servers() == null ? Map.of() : file.servers(), file.brands() == null ? Map.of() : file.brands());
    }

    private static ServerCatalog loadBundled() {
        try (InputStream stream = ServerCatalog.class.getResourceAsStream("/piksel-optimized-servers.json")) {
            if (stream == null) {
                throw new IllegalStateException("piksel-optimized-servers.json is missing from the mod jar");
            }
            return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException | JsonParseException exception) {
            throw new IllegalStateException("Unreadable piksel-optimized-servers.json", exception);
        }
    }

    /** Matches the host itself or any parent domain, so mc.example.net finds an entry for example.net. */
    public @Nullable Entry entry(String host) {
        String candidate = host;
        while (true) {
            Entry entry = servers.get(candidate);
            if (entry != null) {
                return entry;
            }
            int dot = candidate.indexOf('.');
            if (dot < 0 || candidate.indexOf('.', dot + 1) < 0) {
                return null;
            }
            candidate = candidate.substring(dot + 1);
        }
    }

    /** The brand a server copies: its host or list name uses the brand word, but the host is not the brand's own. */
    public @Nullable String impersonatedBrand(String host, String foldedListName) {
        String compactHost = host.replace("-", "");
        String compactName = foldedListName.replace(" ", "").replace("-", "");
        for (Map.Entry<String, List<String>> brand : brands.entrySet()) {
            String word = brand.getKey();
            if (!compactHost.contains(word) && !compactName.contains(word)) {
                continue;
            }
            boolean official = false;
            for (String domain : brand.getValue()) {
                if (host.equals(domain) || host.endsWith("." + domain)) {
                    official = true;
                    break;
                }
            }
            if (!official) {
                return word;
            }
        }
        return null;
    }
}
