package com.jwebmp.java.generator;

import com.jwebmp.java.generator.client.model.JavaDesign;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** JSON persistence of designs only; never loads or executes component constructors. */
public final class JavaDesignIO {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private JavaDesignIO() {}

    public static String toJson(JavaDesign design) {
        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(design) + "\n";
    }

    public static JavaDesign fromJson(String json) {
        return MAPPER.readValue(json, JavaDesign.class);
    }

    public static JavaDesign read(Path path) throws IOException {
        return fromJson(Files.readString(path, StandardCharsets.UTF_8));
    }

    public static void write(JavaDesign design, Path path) throws IOException {
        Files.writeString(path, toJson(design), StandardCharsets.UTF_8);
    }
}
