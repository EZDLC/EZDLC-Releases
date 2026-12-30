package com.ferra13671.discordipc.activity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public record Party(String id, int currentSize, int maxSize) {

    public JsonObject toJson() {
        JsonObject jsonObject = new JsonObject();

        jsonObject.addProperty("id", this.id);
        JsonArray sizeArray = new JsonArray();
        sizeArray.add(this.currentSize);
        sizeArray.add(this.maxSize);
        jsonObject.add("size", sizeArray);

        return jsonObject;
    }
}
