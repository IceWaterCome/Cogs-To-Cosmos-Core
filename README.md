# Create: Cogs to Cosmos Core

A NeoForge 1.21.1 mod (mod id `ctccore`) that holds the Create: Cogs to Cosmos modpack together: fixes for broken mod content and glue between mods (item and fluid unification, repairs for broken recipe JSON).

Versions (Minecraft, NeoForge, JEI) are in [gradle.properties](gradle.properties); keep them in step with the modpack's `pack.toml`.

## Requirements

- JDK 21. Gradle itself must run on Java 17+, so point `JAVA_HOME` at JDK 21 (a Java 8 `JAVA_HOME` fails with "please run Gradle with Java 17 or newer"):

  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot"
  ```

## Commands

| Task | Command |
| --- | --- |
| Build | `.\gradlew build` (jar in `build/libs/`) |
| Test in the local modpack | `.\gradlew installToPack`, then `packwiz refresh` in the modpack. Expects the workspace layout (`<root>/mods/cogs-to-cosmos-core` next to `<root>/modpack`); pass `-PpackDir=<path>` otherwise |
| Dev client / server | `.\gradlew runClient` / `runServer` (game folder: `run/`; drop other mod jars into `run/mods/` to test against them) |
| IDE | Open this folder in IntelliJ IDEA as a Gradle project |

## Releasing

1. Bump `mod_version` in [gradle.properties](gradle.properties) and commit.
2. Tag and push: `git tag v0.1.0; git push origin v0.1.0`. CI ([release.yml](.github/workflows/release.yml)) builds the jar and attaches it to a GitHub Release.
3. In the modpack, point the mod's `.pw.toml` at the new release asset (`packwiz url add` with the asset URL) and remove any local `mods/ctccore.jar` left by `installToPack`.

## Unification

Several mods add the same material (steel from TFMG and Ad Astra, crude oil from TFMG, PneumaticCraft and Ad Astra, ...). Unification picks one preferred entry per group and makes the rest disappear from play:

1. **Groups** are built when tags load: every item tag matching a prefix (`c:ingots/`, `c:plates/`, ...), named tags, and explicit id groups. Groups sharing a member are merged. Fluid groups hold source fluids only. Ids of mods that are not installed are skipped. Buckets are items: list them in `items.groups` next to their fluid group.
2. **Preferred entry**: an id listed in `preferred`, else the one from the earliest mod in `modPriorities`, else alphabetical.
3. **Tags**: the preferred entry is added to every tag that holds a replaced entry, so tag-based machines and fuels keep working (for example Ad Astra's `ad_astra:zip_gun_propellants` accepts TFMG hydrogen).
4. **Recipes**: recipe JSON is rewritten before parsing, inputs and outputs alike, for every recipe type. This runs before KubeJS, so `server_scripts` see unified recipes; recipes added by KubeJS scripts are not rewritten (write them with the preferred ids).
5. **Drops and inventories**: a global loot modifier, dropped item entities, and player inventories (every 2 s) swap replaced items for the preferred one.
6. **JEI**: replaced items and fluids are hidden.
7. **World generation**: PneumaticCraft's oil lakes (surface and underground, configured feature `pneumaticcraft:oil_lake`) generate the preferred crude oil instead of `pneumaticcraft:oil`: `tfmg:crude_oil` or `createdieselgenerators:crude_oil`. Each override ships as a built-in data pack in the mod (`src/main/resources/packs/unify_oil_lakes`, `unify_oil_lakes_cdg`), added at the top of the pack order so it wins over PneumaticCraft's own file. World generation loads before tags, so the pack is picked from the config alone: unification on, the fluids not in `fluids.ignored`, the replacement shares a `fluids.groups` entry with `pneumaticcraft:oil` or `c:crude_oil` is in `fluids.tags`, and the replacement wins (`fluids.preferred`, else `modPriorities`). The choice is made when the server starts, so a config change needs a restart; it only affects chunks generated after that. The server log confirms the result: `Unification: pneumaticcraft:oil_lake places createdieselgenerators:crude_oil`.

The server log lists every group on each load (`Unification: ... <- [...]`): check it after adding mods.

Config: `config/ctccore/unify.json` (the modpack ships `config/ctccore/unify.json`; the mod writes [the default](src/main/resources/assets/ctccore/default-unify.json) if the file is missing). It is re-read on change, so `/reload` applies edits to tags, recipes and drops; JEI updates on the next world join.

| Key | Meaning |
| --- | --- |
| `enabled` | Master switch |
| `modPriorities` | Mod ids, most preferred first |
| `items` / `fluids` | `tagPrefixes`, `tags`, `groups` (lists of ids), `ignoredTags`, `ignored` (ids), `preferred` (ids that always win) |
| `propagateTags` | Add the preferred entry to the tags of replaced entries |
| `rewriteRecipes`, `ignoredRecipes` (`id` or `modid:*`), `ignoredRecipeTypes` | Recipe rewriting |
| `convertDrops`, `convertInventories`, `hideInJei` | Runtime conversion and JEI hiding |

Not covered yet: other world generation (ores from both mods still generate; other mods' fluid features are not checked), oil lakes in chunks generated before the mod was added, fluids already in tanks, and non-recipe data that names items directly (quests, advancements).

## Recipe format fixes

Some mods ship recipe JSON that fails to load. Before recipes are parsed (and before unification and KubeJS), the mod repairs known broken shapes. A fix matches the broken shape, never a recipe id, so once the mod's author fixes the file the fix simply stops matching; nothing is overwritten.

| Fix | Matches | Seen in |
| --- | --- | --- |
| Ingredient `"id"` -> `"item"` | In vanilla recipe types (crafting, cooking, stonecutting, smithing), an ingredient object with `"id"` and no `"item"`, `"tag"` or `"type"` (`"id"` is the item stack format, valid for results only) | `createdeco:placard` (Create Deco 2.1.3) |

Every repair is logged: `Recipe fix: createdeco:placard had 1 ingredient(s) with "id" instead of "item"`. When that line disappears after a mod update, the upstream file is fixed and the entry can be removed from `RecipeFormatFixes`.

