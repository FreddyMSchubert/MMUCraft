package uk.co.httpsmmuminecraftsociety.mainmod.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceKey;

public final class SparseStructures {
    static final int NON_VANILLA_SPREAD_FACTOR = 3;
    private static final float END_FREQUENCY = 0.9F;

    private SparseStructures() {
    }

    public static void apply(ResourceKey<?> elementKey, JsonElement json) {
        if (!json.isJsonObject() || elementKey.identifier().getNamespace().equals("minecraft")) {
            return;
        }

        String registry = elementKey.registryKey().identifier().getPath();
        JsonObject definition = json.getAsJsonObject();
        if (registry.equals("worldgen/structure")) {
            if (isEndStructure(elementKey.identifier().toString()) && definition.has("biomes")) {
                definition.addProperty("biomes", "#minecraft:is_end");
            }
            return;
        }
        if (!registry.equals("worldgen/structure_set")) {
            return;
        }

        JsonObject placement = definition.getAsJsonObject("placement");
        if (placement == null || !placement.has("type")) {
            return;
        }

        boolean end = containsEndStructure(definition.getAsJsonArray("structures"));
        if (end && placement.get("type").getAsString().equals("minecraft:concentric_rings")) {
            placement.addProperty("preferred_biomes", "#minecraft:is_end");
            placement.addProperty("count", Math.max(1, Math.round(placement.get("count").getAsInt() * END_FREQUENCY)));
            return;
        }
        if (!placement.get("type").getAsString().equals("minecraft:random_spread")
                || !placement.has("spacing")
                || !placement.has("separation")) {
            return;
        }

        if (end) {
            float frequency = placement.has("frequency") ? placement.get("frequency").getAsFloat() : 1.0F;
            placement.addProperty("frequency", frequency * END_FREQUENCY);
            return;
        }

        int factor = switch (elementKey.identifier().getNamespace()) {
            case "explorify" -> 3;
            case "qrafty" -> 4;
            case "structory" -> 2;
            case "structory_towers" -> 5;
            case "nova_structures" -> 2;
            default -> NON_VANILLA_SPREAD_FACTOR;
        };

        placement.addProperty(
                "spacing",
                Math.multiplyExact(placement.get("spacing").getAsInt(), factor)
        );
        placement.addProperty(
                "separation",
                Math.multiplyExact(placement.get("separation").getAsInt(), factor)
        );
    }

    private static boolean containsEndStructure(JsonArray structures) {
        if (structures == null) {
            return false;
        }
        for (JsonElement entry : structures) {
            if (entry.isJsonObject() && entry.getAsJsonObject().has("structure")
                    && isEndStructure(entry.getAsJsonObject().get("structure").getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isEndStructure(String id) {
        if (id.startsWith("nullscape:") || id.equals("qrafty:overworld_leak")) {
            return true;
        }
        String path = id.substring(id.indexOf(':') + 1);
        for (String part : path.split("[/_]")) {
            if (part.equals("end")) {
                return true;
            }
        }
        return false;
    }
}
