package com.pikselblok.pikselagent.construction;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

/** JSON shapes shared by /build/preview and /build/status. */
final class BuildJson {
    private BuildJson() {}

    static JsonArray materials(List<MaterialTally.Line> lines) {
        JsonArray array = new JsonArray();
        for (MaterialTally.Line line : lines) {
            JsonObject json = new JsonObject();
            json.addProperty("item", line.itemId());
            json.addProperty("needed", line.needed());
            json.addProperty("inInventory", line.inInventory());
            json.addProperty("missing", line.missing());
            array.add(json);
        }
        return array;
    }
}
