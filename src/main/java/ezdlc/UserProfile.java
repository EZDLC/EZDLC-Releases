package ezdlc;

import lombok.Getter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class UserProfile {
    @Getter
    private static final UserProfile instance = new UserProfile();

    private final Map<String, String> cache = new ConcurrentHashMap<>();

    private UserProfile() {
        cache.put("username", "Unknown");
    }

    public String profile(String profile) {
        return cache.getOrDefault(profile, "");
    }

    public void set(String key, String value) {
        cache.put(key, value);
    }
}
