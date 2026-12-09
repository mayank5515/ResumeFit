package com.resumefit.llm;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Cache keys = SHA-256 of everything that can change the answer: model, task, prompt version,
 * the JSON schema, the system prompt and the user content. Change any of them and the old
 * entry is simply never looked up again.
 */
public final class CacheKeys {

    private CacheKeys() {}

    public static String chat(String model, LlmTask task, String schema, String system, String user) {
        return "llm:" + task.name().toLowerCase() + ":" + sha256(model, task.name(), Prompts.VERSION, schema, system, user);
    }

    public static String embedding(String model, int dimensions, String text) {
        return "emb:" + sha256(model, String.valueOf(dimensions), text);
    }

    static String sha256(String... parts) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String p : parts) {
                byte[] bytes = (p == null ? "" : p).getBytes(StandardCharsets.UTF_8);
                // Length-prefix each part so ("ab","c") and ("a","bc") can't collide.
                md.update(Integer.toString(bytes.length).getBytes(StandardCharsets.US_ASCII));
                md.update((byte) ':');
                md.update(bytes);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
