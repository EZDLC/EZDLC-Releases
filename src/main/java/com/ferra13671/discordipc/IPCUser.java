package com.ferra13671.discordipc;

import com.google.gson.JsonObject;

import java.net.URI;

public record IPCUser(String id, String username, String discriminator, String avatar, boolean bot, String flags, int premium_type) {

    public UserAvatar getAvatarImage() {
        if (this.avatar == null || this.avatar.isEmpty() || this.id == null || this.id.isEmpty()) {
            return null;
        }
        try {
            if (this.avatar.startsWith("a_"))
                return new UserAvatar(new URI(String.format("https://cdn.discordapp.com/avatars/%s/%s.gif", this.id, this.avatar)).toURL().openStream(), AvatarType.Gif);
            else
                return new UserAvatar(new URI(String.format("https://cdn.discordapp.com/avatars/%s/%s.png", this.id, this.avatar)).toURL().openStream(), AvatarType.Image);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    public static IPCUser fromJson(JsonObject jsonObject) {
        String id = jsonObject.has("id") && !jsonObject.get("id").isJsonNull() ? jsonObject.get("id").getAsString() : "";
        String username = jsonObject.has("global_name") && !jsonObject.get("global_name").isJsonNull()
                ? jsonObject.get("global_name").getAsString()
                : (jsonObject.has("username") && !jsonObject.get("username").isJsonNull() ? jsonObject.get("username").getAsString() : "User");
        String discriminator = jsonObject.has("discriminator") && !jsonObject.get("discriminator").isJsonNull() ? jsonObject.get("discriminator").getAsString() : "0";
        String avatar = jsonObject.has("avatar") && !jsonObject.get("avatar").isJsonNull() ? jsonObject.get("avatar").getAsString() : null;
        boolean bot = jsonObject.has("bot") && !jsonObject.get("bot").isJsonNull() && jsonObject.get("bot").getAsBoolean();
        String flags = jsonObject.has("flags") && !jsonObject.get("flags").isJsonNull() ? jsonObject.get("flags").getAsString() : "0";
        int premium_type = jsonObject.has("premium_type") && !jsonObject.get("premium_type").isJsonNull() ? jsonObject.get("premium_type").getAsInt() : 0;
        return new IPCUser(id, username, discriminator, avatar, bot, flags, premium_type);
    }
}
