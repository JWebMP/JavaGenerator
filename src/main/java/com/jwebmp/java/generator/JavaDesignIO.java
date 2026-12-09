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

/**
 * Serialises a design as pretty printed JSON.
 *
 * @param design the design
 * @return the JSON text, ending with a new line
 */
    public static String toJson(JavaDesign design) {
        return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(design) + "\n";
    }

/**
 * Reads a design from JSON without constructing any component.
 *
 * @param json the JSON text
 * @return the design
 */
    public static JavaDesign fromJson(String json) {
        return MAPPER.readValue(json, JavaDesign.class);
    }

/**
 * Reads a design from a UTF-8 JSON file.
 *
 * @param path the JSON file
 * @return the design
 * @throws IOException when the file cannot be read
 */
    public static JavaDesign read(Path path) throws IOException {
        return fromJson(Files.readString(path, StandardCharsets.UTF_8));
    }

/**
 * Writes a design as UTF-8 JSON to a file, replacing it.
 *
 * @param design the design
 * @param path the target file
 * @throws IOException when the file cannot be written
 */
    public static void write(JavaDesign design, Path path) throws IOException {
        Files.writeString(path, toJson(design), StandardCharsets.UTF_8);
    }
}
