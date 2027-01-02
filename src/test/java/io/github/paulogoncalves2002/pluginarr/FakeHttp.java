package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Answers from memory. Every other address gives 404. */
class FakeHttp extends Http {
    final Map<String, String> answers = new HashMap<>();
    final Map<String, byte[]> files = new HashMap<>();

    final Map<String, Integer> asked = new HashMap<>();
    final java.util.List<String> fetched = new java.util.ArrayList<>();
    boolean refuses;

    FakeHttp() {
        super("test", "");
    }

    @Override
    boolean accepts(String token) {
        return token.startsWith("github_pat_good");
    }

    @Override
    JsonElement get(String url) throws IOException {
        asked.merge(url, 1, Integer::sum);
        if (refuses) {
            throw new IOException("refused");
        }
        String answer = answers.get(url);
        return answer == null ? null : JsonParser.parseString(answer);
    }

    @Override
    JsonElement post(String url, String json) throws IOException {
        return get(url);
    }

    @Override
    void download(String url, Path target) throws IOException {
        fetched.add(url);
        Files.write(target, files.get(url));
    }
}
