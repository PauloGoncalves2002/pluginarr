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

    FakeHttp() {
        super("test", "");
    }

    @Override
    JsonElement get(String url) {
        String answer = answers.get(url);
        return answer == null ? null : JsonParser.parseString(answer);
    }

    @Override
    JsonElement post(String url, String json) {
        return get(url);
    }

    @Override
    void download(String url, Path target) throws IOException {
        Files.write(target, files.get(url));
    }
}
