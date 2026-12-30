package com.ferra13671.discordipc.activity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lombok.With;

@With
public record ActivityInfo(String details, String state, String largeImage, String largeText, String smallImage, String smallText, Long startTime, Party party, Button button1, Button button2) {

    public JsonObject toJson() {
        JsonObject jsonObject = new JsonObject();

        if (this.details != null)
            jsonObject.addProperty("details", this.details);
        if (this.state != null)
            jsonObject.addProperty("state", this.state);

        jsonObject.add("assets", getAssetsObject());
        jsonObject.add("timestamps", getTimestampsObject());

        if (this.party != null)
            jsonObject.add("party", this.party.toJson());

        if (this.button1 != null || this.button2 != null)
            jsonObject.add("buttons", getButtonsArray());

        jsonObject.addProperty("instance", false);

        return jsonObject;
    }

    private JsonObject getAssetsObject() {
        JsonObject jsonObject = new JsonObject();

        if (this.largeImage != null)
            jsonObject.addProperty("large_image", this.largeImage);
        if (this.largeText != null)
            jsonObject.addProperty("large_text", this.largeText);
        if (this.smallImage != null)
            jsonObject.addProperty("small_image", this.smallImage);
        if (this.smallText != null)
            jsonObject.addProperty("small_text", this.smallText);

        return jsonObject;
    }

    private JsonObject getTimestampsObject() {
        JsonObject jsonObject = new JsonObject();

        if (this.startTime != null)
            jsonObject.addProperty("start", this.startTime);

        return jsonObject;
    }

    private JsonArray getButtonsArray() {
        JsonArray jsonArray = new JsonArray();

        if (this.button1 != null)
            jsonArray.add(this.button1.toJson());
        if (this.button2 != null)
            jsonArray.add(this.button2.toJson());

        return jsonArray;
    }
}
