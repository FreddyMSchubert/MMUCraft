package uk.co.httpsmmuminecraftsociety.mainmod.worldgen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class SparseStructuresCheck {
    public static void main(String[] args) {
        JsonObject endStructure = JsonParser.parseString("{\"biomes\":\"#qrafty:has_structure/end_blob\"}").getAsJsonObject();
        SparseStructures.apply(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("qrafty:end_blob")), endStructure);
        assert endStructure.get("biomes").getAsString().equals("#minecraft:is_end");

        JsonObject overworldStructure = JsonParser.parseString("{\"biomes\":\"#qrafty:has_structure/orbital\"}").getAsJsonObject();
        SparseStructures.apply(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("qrafty:orbital")), overworldStructure);
        assert overworldStructure.get("biomes").getAsString().equals("#qrafty:has_structure/orbital");

        JsonObject nullscapeStructure = JsonParser.parseString("{\"biomes\":\"#nullscape:has_structure/rift\"}").getAsJsonObject();
        SparseStructures.apply(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("nullscape:rift")), nullscapeStructure);
        assert nullscapeStructure.get("biomes").getAsString().equals("#minecraft:is_end");

        JsonObject endSet = JsonParser.parseString("""
                {"structures":[{"structure":"qrafty:end_blob","weight":1}],
                 "placement":{"type":"minecraft:random_spread","spacing":64,"separation":55}}
                """).getAsJsonObject();
        SparseStructures.apply(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.parse("qrafty:end_blob")), endSet);
        JsonObject endPlacement = endSet.getAsJsonObject("placement");
        assert endPlacement.get("spacing").getAsInt() == 64;
        assert endPlacement.get("separation").getAsInt() == 55;
        assert Math.abs(endPlacement.get("frequency").getAsFloat() - 0.9F) < 0.00001F;

        JsonObject overworldSet = JsonParser.parseString("""
                {"structures":[{"structure":"qrafty:orbital","weight":1}],
                 "placement":{"type":"minecraft:random_spread","spacing":40,"separation":20}}
                """).getAsJsonObject();
        SparseStructures.apply(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.parse("qrafty:orbital")), overworldSet);
        assert overworldSet.getAsJsonObject("placement").get("spacing").getAsInt() == 160;
        assert !overworldSet.getAsJsonObject("placement").has("frequency");

        JsonObject endShipSet = JsonParser.parseString("""
                {"structures":[{"structure":"nova_structures:end_ship","weight":1}],
                 "placement":{"type":"minecraft:random_spread","spacing":70,"separation":10,"frequency":0.25}}
                """).getAsJsonObject();
        SparseStructures.apply(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.parse("nova_structures:end_ship")), endShipSet);
        assert Math.abs(endShipSet.getAsJsonObject("placement").get("frequency").getAsFloat() - 0.225F) < 0.00001F;

        JsonObject ringSet = JsonParser.parseString("""
                {"structures":[{"structure":"nova_structures:end_castle","weight":1}],
                 "placement":{"type":"minecraft:concentric_rings","count":219,
                              "preferred_biomes":"#nova_structures:collections/end_voids"}}
                """).getAsJsonObject();
        SparseStructures.apply(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.parse("nova_structures:end_castle")), ringSet);
        JsonObject ringPlacement = ringSet.getAsJsonObject("placement");
        assert ringPlacement.get("count").getAsInt() == 197;
        assert ringPlacement.get("preferred_biomes").getAsString().equals("#minecraft:is_end");

        System.out.println("End structure placement checks passed.");
    }
}
