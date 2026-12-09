package com.jwebmp.java.generator;

import com.guicedee.modules.services.jsonrepresentation.IJsonRepresentation;
import com.jwebmp.core.base.interfaces.IComponentBase;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.core.implementations.JWebMPJacksonModule;
import com.jwebmp.java.generator.client.JavaExportException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Uses the existing JWebMP component JSON contract, without starting an application host. */
public final class JavaComponentIO {
    private static boolean mapperConfigured;

    private JavaComponentIO() {}

    private static synchronized void configureMapper() {
        if (!mapperConfigured) {
            IJsonRepresentation.registerModule(new JWebMPJacksonModule());
            mapperConfigured = true;
        }
    }

/**
 * Reconstructs a JWebMP component tree from component JSON.
 *
 * @param json JWebMP component JSON with a {@code componentClass} on every node
 * @return the root component
 * @throws JavaExportException when the document cannot be read or is not a hierarchy component
 */
    public static IComponentHierarchyBase<?, ?> fromJson(String json) {
        configureMapper();
        try {
            Object restored = IComponentBase.from(json);
            if (restored instanceof IComponentHierarchyBase<?, ?> component) return component;
            throw new JavaExportException("componentClass", "The component must implement IComponentHierarchyBase");
        } catch (JavaExportException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new JavaExportException("componentJson", "Cannot reconstruct the JWebMP component document", e);
        }
    }

/**
 * Reads UTF-8 component JSON from a file and reconstructs the component tree.
 *
 * @param path the JSON file
 * @return the root component
 * @throws IOException when the file cannot be read
 * @throws JavaExportException when the document cannot be read or is not a hierarchy component
 */
    public static IComponentHierarchyBase<?, ?> read(Path path) throws IOException {
        return fromJson(Files.readString(path, StandardCharsets.UTF_8));
    }
}
