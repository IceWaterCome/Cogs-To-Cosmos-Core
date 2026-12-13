package com.createastralneo.fixes.unify;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;

/**
 * The result of unification for one registry (items or fluids): which ids get replaced by which.
 *
 * <p>Groups come from tags (by prefix or by name) and from explicit id lists in the config.
 * Groups that share a member are merged. Each group keeps one preferred id; every other
 * member maps to it.
 */
public final class UnifyMap {
    public static final UnifyMap EMPTY = new UnifyMap(Map.of(), Map.of());

    /** Replaced id -> preferred id. */
    private final Map<ResourceLocation, ResourceLocation> replacements;
    /** Preferred id -> sorted members (preferred first), for logging and tooling. */
    private final Map<ResourceLocation, List<ResourceLocation>> groups;

    private UnifyMap(Map<ResourceLocation, ResourceLocation> replacements, Map<ResourceLocation, List<ResourceLocation>> groups) {
        this.replacements = replacements;
        this.groups = groups;
    }

    public boolean isEmpty() {
        return replacements.isEmpty();
    }

    /** The preferred id for {@code id}, or {@code null} if {@code id} is not replaced. */
    public ResourceLocation replacement(ResourceLocation id) {
        return replacements.get(id);
    }

    public Map<ResourceLocation, ResourceLocation> replacements() {
        return replacements;
    }

    public Map<ResourceLocation, List<ResourceLocation>> groups() {
        return groups;
    }

    /**
     * Builds the map.
     *
     * @param tags     every tag of the registry, id -> member ids (nested tags already flattened)
     * @param eligible which ids may take part (e.g. only source fluids)
     */
    public static UnifyMap build(Map<ResourceLocation, ? extends Collection<ResourceLocation>> tags,
                                 UnifyConfig.Section section, List<String> modPriorities,
                                 Predicate<ResourceLocation> eligible) {
        Set<ResourceLocation> ignored = parseAll(section.ignored);
        Set<ResourceLocation> ignoredTags = parseAll(section.ignoredTags);
        Set<ResourceLocation> namedTags = parseAll(section.tags);
        Predicate<ResourceLocation> usable = id -> !ignored.contains(id) && eligible.test(id);

        // 1. Candidate groups
        List<Collection<ResourceLocation>> candidates = new ArrayList<>();
        new TreeMap<>(tags).forEach((tag, members) -> {
            if (ignoredTags.contains(tag)) return;
            if (namedTags.contains(tag) || matchesPrefix(tag, section.tagPrefixes)) {
                candidates.add(members);
            }
        });
        for (List<String> group : section.groups) {
            if (group != null) candidates.add(parseAll(group));
        }

        // 2. Merge groups that share a member (union-find)
        Map<ResourceLocation, ResourceLocation> parent = new HashMap<>();
        for (Collection<ResourceLocation> group : candidates) {
            ResourceLocation first = null;
            for (ResourceLocation id : group) {
                if (!usable.test(id)) continue;
                parent.putIfAbsent(id, id);
                if (first == null) first = id;
                else union(parent, first, id);
            }
        }
        Map<ResourceLocation, Set<ResourceLocation>> merged = new HashMap<>();
        for (ResourceLocation id : parent.keySet()) {
            merged.computeIfAbsent(find(parent, id), k -> new TreeSet<>()).add(id);
        }

        // 3. Pick the preferred member of each group
        Set<ResourceLocation> forced = parseAll(section.preferred);
        Comparator<ResourceLocation> order = Comparator
                .comparingInt((ResourceLocation id) -> forced.contains(id) ? 0 : 1)
                .thenComparingInt(id -> priority(id, modPriorities))
                .thenComparing(ResourceLocation::toString);

        Map<ResourceLocation, ResourceLocation> replacements = new HashMap<>();
        Map<ResourceLocation, List<ResourceLocation>> groups = new LinkedHashMap<>();
        merged.values().stream()
                .filter(members -> members.size() > 1)
                .map(members -> members.stream().sorted(order).toList())
                .sorted(Comparator.comparing(members -> members.get(0).toString()))
                .forEach(members -> {
                    ResourceLocation preferred = members.get(0);
                    groups.put(preferred, members);
                    for (int i = 1; i < members.size(); i++) replacements.put(members.get(i), preferred);
                });
        return new UnifyMap(Map.copyOf(replacements), groups);
    }

    private static boolean matchesPrefix(ResourceLocation tag, List<String> prefixes) {
        String s = tag.toString();
        for (String prefix : prefixes) {
            if (s.startsWith(prefix) && s.length() > prefix.length()) return true;
        }
        return false;
    }

    private static int priority(ResourceLocation id, List<String> modPriorities) {
        int i = modPriorities.indexOf(id.getNamespace());
        return i >= 0 ? i : Integer.MAX_VALUE;
    }

    private static ResourceLocation find(Map<ResourceLocation, ResourceLocation> parent, ResourceLocation id) {
        ResourceLocation root = id;
        while (!parent.get(root).equals(root)) root = parent.get(root);
        // path compression
        ResourceLocation cur = id;
        while (!cur.equals(root)) {
            ResourceLocation next = parent.get(cur);
            parent.put(cur, root);
            cur = next;
        }
        return root;
    }

    private static void union(Map<ResourceLocation, ResourceLocation> parent, ResourceLocation a, ResourceLocation b) {
        ResourceLocation ra = find(parent, a);
        ResourceLocation rb = find(parent, b);
        if (!ra.equals(rb)) parent.put(rb, ra);
    }

    static Set<ResourceLocation> parseAll(Collection<String> ids) {
        Set<ResourceLocation> out = new HashSet<>();
        for (String s : ids) {
            if (s == null) continue;
            ResourceLocation id = ResourceLocation.tryParse(s.startsWith("#") ? s.substring(1) : s);
            if (id != null) out.add(id);
        }
        return out;
    }
}
