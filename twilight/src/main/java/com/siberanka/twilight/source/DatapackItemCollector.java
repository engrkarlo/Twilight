/* Copyright (c) 2026 siberanka. Twilight License (PolyForm Noncommercial 1.0.0 + terms), see LICENSE.
 * Datapack discovery additions for the Twilight fork. */
package com.siberanka.twilight.source;

import com.google.gson.*;
import com.siberanka.twilight.integration.heads.HeadSources;
import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

/** Static discovery only: never runs a datapack function or grants an item. */
public final class DatapackItemCollector {
    private static final long MAX_FILE = 2L * 1024 * 1024;
    private static final long MAX_TOTAL = 64L * 1024 * 1024;
    private static final int MAX_ITEMS = 8192;
    private static final Pattern ID = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");
    // Literal serialized ItemStacks, with id and optional count before components.
    private static final Pattern STACK = Pattern.compile("\\{\\s*[\"']?id[\"']?\\s*:\\s*[\"']?((?:minecraft:)?[a-z0-9_]+)[\"']?\\s*,\\s*(?:[\"']?count[\"']?\\s*:\\s*\\d+[bBsS]?\\s*,\\s*)?[\"']?components[\"']?\\s*:\\s*\\{\\s*[\"']?(?:minecraft:)?item_model[\"']?\\s*:\\s*[\"']?([a-z0-9_.-]+:[a-z0-9_./-]+)[\"']?");
    private static final Pattern COMPONENT_ITEM = Pattern.compile("\\b((?:minecraft:)?[a-z0-9_]+)\\[\\s*(?:minecraft:)?item_model\\s*=\\s*[\"']?([a-z0-9_.-]+:[a-z0-9_./-]+)[\"']?");
    // A literal display item carrier with a macro model argument. Bind only in the same namespace
    // to structured block definitions; never assign every model to every vanilla item.
    private static final Pattern DISPLAY_MACRO = Pattern.compile("\\{\\s*[\"']?id[\"']?\\s*:\\s*[\"']?((?:minecraft:)?[a-z0-9_]+)[\"']?\\s*,\\s*(?:[\"']?count[\"']?\\s*:\\s*\\d+[bBsS]?\\s*,\\s*)?[\"']?components[\"']?\\s*:\\s*\\{\\s*[\"']?(?:minecraft:)?item_model[\"']?\\s*:\\s*[\"']?\\$\\(model\\)");
    private record BlockModel(String path, String model) {}
    private final Map<String, Set<String>> displayCarriers = new TreeMap<>();
    private final Set<BlockModel> blockModels = new LinkedHashSet<>();
    private final Set<String> entityHeads = new TreeSet<>();
    private static final Pattern MODEL_REFERENCE=Pattern.compile("[\"']?(?:minecraft:)?(?:item_model|model)[\"']?\\s*[:=]\\s*[\"']?([a-z0-9_.-]+:[a-z0-9_./-]+)");
    private final Set<String> referencedModels=new TreeSet<>();
    private final MacroDisplayDiscovery macroDisplays=new MacroDisplayDiscovery();
    private final ResourceIndex resources;
    private final Map<String, CustomItemDescriptor> items = new TreeMap<>();
    private final Set<String> displayModels = new TreeSet<>(), heads = new TreeSet<>(), displayHeads = new TreeSet<>();
    private final List<String> notices = new ArrayList<>();

    public record Result(List<CustomItemDescriptor> items, Set<String> displayModels,
                         Set<String> heads, Set<String> displayHeads, Set<String> entityHeads, int macroBlockMappings,
                         int macroDisplayMappings, Set<String> referencedModels, List<String> notices) {}

    private DatapackItemCollector(ResourceIndex resources) { this.resources = resources; }

    public static Result collect(ResourceIndex resources) throws IOException {
        return new DatapackItemCollector(resources).collect();
    }

    private Result collect() throws IOException {
        long total = 0;
        for (String path : resources.pathsStartingWith("data/")) {
            if (Arrays.stream(path.split("/")).anyMatch(part -> part.startsWith("._") || part.equals("__MACOSX"))) continue;
            boolean function = path.endsWith(".mcfunction");
            boolean json = path.endsWith(".json") && (path.contains("/loot_table/") || path.contains("/loot_tables/")
                    || path.contains("/recipe/") || path.contains("/recipes/")
                    || path.contains("/item_modifier/") || path.contains("/item_modifiers/"));
            if (!function && !json) continue;
            var asset = resources.find(path).orElseThrow();
            if (asset.size() > MAX_FILE || total + asset.size() > MAX_TOTAL) {
                note("datapack discovery: size limit skipped " + path);
                continue;
            }
            total += asset.size();
            String source = asset.readUtf8();
            if (function) {
                for (String line : source.split("\\R")) {
                    if (line.stripLeading().startsWith("#")) continue;
                    macroDisplays.accept(path,line);
                    references(line);
                    if (line.contains("eyJ") || line.contains("ewo") || line.contains("e3") || line.contains("textures.minecraft.net")) {
                        Set<String> found = HeadSources.literalSkins(line);
                        heads.addAll(found);
                        if (line.contains("item_display")) displayHeads.addAll(found);
                        if (line.contains("summon ") || line.contains("armor_stand") || line.contains("item_display"))
                            entityHeads.addAll(found);
                    }
                    if (!line.contains("item_model")) continue;
                    if (line.contains("summon ") && line.contains("item_display") && line.contains("$(model)")) {
                        var macro = DISPLAY_MACRO.matcher(line);
                        while (macro.find()) {
                            String base = qualify(macro.group(1));
                            if (base != null && base.startsWith("minecraft:"))
                                displayCarriers.computeIfAbsent(path.split("/")[1], ignored -> new TreeSet<>()).add(base);
                        }
                    }
                    for (Pattern pattern : List.of(STACK, COMPONENT_ITEM)) {
                        var matcher = pattern.matcher(line);
                        while (matcher.find()) {
                            String base = qualify(matcher.group(1)), model = qualify(matcher.group(2));
                            add(base, model, null, path);
                            if (line.contains("item_display")) displayModels.add("model=" + model);
                        }
                    }
                }
            } else {
                try {
                    JsonElement tree = JsonParser.parseString(source);
                    references(source);
                    heads.addAll(HeadSources.literalSkins(source));
                    visit(tree, List.of(), path, 0);
                    findBlockModels(tree, path, 0);
                } catch (RuntimeException invalid) {
                    note("datapack discovery: could not parse " + path);
                }
            }
        }
        int macroMappings = 0;
        for (BlockModel block : blockModels) {
            for (String carrier : displayCarriers.getOrDefault(block.path().split("/")[1], Set.of())) {
                int before = items.size();
                add(carrier, block.model(), null, block.path());
                if (items.containsKey(carrier + "|" + block.model())) displayModels.add("model=" + block.model());
                macroMappings += items.size() - before;
            }
        }
        int forwarded = 0;
        for (var mapping : macroDisplays.finish()) {
            int before=items.size();
            add(mapping.base(),mapping.model(),null,mapping.source());
            if(items.containsKey(mapping.base()+"|"+mapping.model()))displayModels.add("model="+mapping.model());
            forwarded+=items.size()-before;
        }
        return new Result(List.copyOf(items.values()), Set.copyOf(displayModels), Set.copyOf(heads),
                Set.copyOf(displayHeads), Set.copyOf(entityHeads), macroMappings, forwarded,
                Set.copyOf(referencedModels), List.copyOf(notices));
    }

    private void references(String text) {
        if(!text.contains("model"))return;
        var matcher=MODEL_REFERENCE.matcher(text);
        while(matcher.find()&&referencedModels.size()<32768)referencedModels.add(matcher.group(1));
    }

    private void findBlockModels(JsonElement element, String path, int depth) {
        if (depth > 64 || element == null || element.isJsonNull()) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) findBlockModels(child, path, depth + 1);
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            String model = qualify(string(object, "model")), block = qualify(string(object, "block"));
            if (model != null && block != null && block.startsWith("minecraft:")
                    && qualify(string(object, "loot_table")) != null && blockModels.size() < MAX_ITEMS)
                blockModels.add(new BlockModel(path, model));
            for (JsonElement child : object.asMap().values()) findBlockModels(child, path, depth + 1);
        }
    }

    private void visit(JsonElement element, List<JsonObject> inherited, String path, int depth) throws IOException {
        if (depth > 64 || element == null || element.isJsonNull()) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) visit(child, inherited, path, depth + 1);
            return;
        }
        if (!element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();
        List<JsonObject> modifiers = new ArrayList<>();
        for (String key : List.of("functions", "modifier", "modifiers"))
            components(object.get(key), modifiers, new HashSet<>(), depth + 1);
        modifiers.addAll(inherited); // entry modifiers run before pool/table modifiers
        String base = null;
        if ("minecraft:item".equals(qualify(string(object, "type")))) base = string(object, "name");
        if (base == null && object.has("components")) {
            base = string(object, "id");
            if (base == null) base = string(object, "item");
        }
        if (base != null) {
            List<JsonObject> all = new ArrayList<>();
            if (object.has("components") && object.get("components").isJsonObject())
                all.add(object.getAsJsonObject("components"));
            all.addAll(modifiers);
            // Keep conditional alternatives rather than assuming mutually exclusive loot conditions are true.
            for (JsonObject component : all) {
                String model = component(component, "item_model");
                if (model == null) continue;
                JsonObject equipment = equipment(component);
                if (equipment == null)
                    for (JsonObject other : all) if ((equipment = equipment(other)) != null) break;
                add(qualify(base), qualify(model), equipment, path);
            }
        }
        for (var entry : object.entrySet()) {
            if (Set.of("components", "functions", "modifier", "modifiers").contains(entry.getKey())) continue;
            visit(entry.getValue(), modifiers, path, depth + 1);
        }
    }

    private void components(JsonElement element, List<JsonObject> out, Set<String> active, int depth) throws IOException {
        if (depth > 64 || element == null || element.isJsonNull()) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) components(child, out, active, depth + 1);
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            reference(element.getAsString(), out, active, depth);
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            String kind = qualify(string(object, "function"));
            if (kind == null) kind = qualify(string(object, "type"));
            if ("minecraft:set_components".equals(kind) && object.has("components") && object.get("components").isJsonObject())
                out.add(object.getAsJsonObject("components"));
            if ("minecraft:reference".equals(kind)) reference(string(object, "name"), out, active, depth);
            for (String key : List.of("functions", "modifier", "modifiers"))
                components(object.get(key), out, active, depth + 1);
        }
    }

    private void reference(String name, List<JsonObject> out, Set<String> active, int depth) throws IOException {
        String id = qualify(name);
        if (id == null || !active.add(id)) return;
        try {
            String[] parts = id.split(":", 2);
            for (String folder : List.of("item_modifier", "item_modifiers")) {
                var file = resources.find("data/" + parts[0] + "/" + folder + "/" + parts[1] + ".json");
                if (file.isEmpty() || file.get().size() > MAX_FILE) continue;
                try { components(JsonParser.parseString(file.get().readUtf8()), out, active, depth + 1); }
                catch (RuntimeException invalid) { note("datapack discovery: invalid item modifier " + id); }
                break;
            }
        } finally { active.remove(id); }
    }

    private void add(String base, String model, JsonObject equipment, String path) {
        if (base == null || model == null || !base.startsWith("minecraft:") || base.equals("minecraft:air")) return;
        String[] parts = model.split(":", 2);
        if (resources.find("assets/" + parts[0] + "/items/" + parts[1] + ".json").isEmpty()) return;
        Optional<CustomItemDescriptor.Equipment> worn = Optional.empty();
        if (equipment != null) {
            String slot = string(equipment, "slot");
            if (slot != null && CustomItemDescriptor.Equipment.SLOTS.contains(slot))
                worn = Optional.of(new CustomItemDescriptor.Equipment(slot,
                        Optional.ofNullable(qualify(string(equipment, "asset_id")))));
        }
        String key = base + "|" + model;
        if (!items.containsKey(key) && items.size() >= MAX_ITEMS) {
            note("datapack discovery: item limit reached");
            return;
        }
        var descriptor = new CustomItemDescriptor("datapack:" + path.split("/")[1], base, Optional.of(model),
                OptionalInt.empty(), model, worn);
        items.merge(key, descriptor, (a, b) -> a.equipment().isEmpty() && b.equipment().isPresent() ? b : a);
    }

    private void note(String message) { if (notices.size() < 100 && !notices.contains(message)) notices.add(message); }
    private static JsonObject equipment(JsonObject components) {
        JsonElement e = components.has("minecraft:equippable") ? components.get("minecraft:equippable") : components.get("equippable");
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }
    private static String component(JsonObject object, String key) {
        return string(object, object.has("minecraft:" + key) ? "minecraft:" + key : key);
    }
    private static String string(JsonObject object, String key) {
        JsonElement e = object.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }
    private static String qualify(String value) {
        if (value == null || !ID.matcher(value).matches() || value.contains("..")) return null;
        return value.contains(":") ? value : "minecraft:" + value;
    }
}
