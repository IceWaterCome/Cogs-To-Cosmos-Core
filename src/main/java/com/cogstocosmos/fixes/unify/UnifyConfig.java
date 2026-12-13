package com.cogstocosmos.fixes.unify;

import com.cogstocosmos.fixes.CogsToCosmosFixes;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Unification settings, read from {@code config/cogstocosmosfixes/unify.json}.
 *
 * <p>The file is created from the bundled default on first start and re-read whenever it
 * changes, so edits apply on the next {@code /reload} (recipes, tags, drops) or world join (JEI).
 */
public final class UnifyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String DEFAULT_RESOURCE = "/assets/cogstocosmosfixes/default-unify.json";

    private static UnifyConfig current;
    private static FileTime currentStamp;

    // --- JSON fields (Gson keeps these defaults for keys missing from the file) ---
    public boolean enabled = true;
    /** Mod ids, most preferred first. A group's preferred entry is the one from the earliest mod. */
    public List<String> modPriorities = new ArrayList<>();
    public Section items = new Section();
    public Section fluids = new Section();
    /** Add the preferred entry to every tag that holds one of the replaced entries. */
    public boolean propagateTags = true;
    /** Rewrite recipe JSON (outputs and inputs) to the preferred ids. */
    public boolean rewriteRecipes = true;
    /** Recipe ids to leave alone; "modid:*" skips a whole namespace. */
    public List<String> ignoredRecipes = new ArrayList<>();
    /** Recipe types to leave alone, e.g. "minecraft:stonecutting". */
    public List<String> ignoredRecipeTypes = new ArrayList<>();
    /** Swap replaced items in loot drops and in dropped item entities. */
    public boolean convertDrops = true;
    /** Swap replaced items in player inventories (checked every 2 seconds). */
    public boolean convertInventories = true;
    /** Hide replaced items and fluids in JEI. */
    public boolean hideInJei = true;

    public static final class Section {
        /** Every tag whose id starts with one of these (and has a material after it) is a group. */
        public List<String> tagPrefixes = new ArrayList<>();
        /** Extra tags that each form a group. */
        public List<String> tags = new ArrayList<>();
        /** Explicit groups of ids that are the same thing (for things no tag links). */
        public List<List<String>> groups = new ArrayList<>();
        /** Tags never used as groups. */
        public List<String> ignoredTags = new ArrayList<>();
        /** Ids never replaced and never chosen. */
        public List<String> ignored = new ArrayList<>();
        /** Ids that win their group regardless of mod priority. */
        public List<String> preferred = new ArrayList<>();

        private Section normalize() {
            tagPrefixes = orEmpty(tagPrefixes);
            tags = orEmpty(tags);
            groups = orEmpty(groups);
            ignoredTags = orEmpty(ignoredTags);
            ignored = orEmpty(ignored);
            preferred = orEmpty(preferred);
            return this;
        }
    }

    public static synchronized UnifyConfig get() {
        Path file = FMLPaths.CONFIGDIR.get().resolve(CogsToCosmosFixes.MOD_ID).resolve("unify.json");
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                try (InputStream in = UnifyConfig.class.getResourceAsStream(DEFAULT_RESOURCE)) {
                    if (in == null) throw new IOException("missing " + DEFAULT_RESOURCE);
                    Files.copy(in, file);
                }
            }
            FileTime stamp = Files.getLastModifiedTime(file);
            if (current == null || !stamp.equals(currentStamp)) {
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    UnifyConfig parsed = GSON.fromJson(reader, UnifyConfig.class);
                    current = parsed != null ? parsed.normalize() : new UnifyConfig();
                }
                currentStamp = stamp;
                CogsToCosmosFixes.LOGGER.info("Loaded unification config from {}", file);
            }
        } catch (IOException | JsonParseException e) {
            CogsToCosmosFixes.LOGGER.error("Could not read {}, unification is off until it is fixed", file, e);
            UnifyConfig off = new UnifyConfig();
            off.enabled = false;
            current = off;
            currentStamp = null;
        }
        return current;
    }

    private UnifyConfig normalize() {
        modPriorities = orEmpty(modPriorities);
        items = (items != null ? items : new Section()).normalize();
        fluids = (fluids != null ? fluids : new Section()).normalize();
        ignoredRecipes = orEmpty(ignoredRecipes);
        ignoredRecipeTypes = orEmpty(ignoredRecipeTypes);
        return this;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list != null ? list : new ArrayList<>();
    }
}
