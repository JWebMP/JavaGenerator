package com.jwebmp.java.generator;

import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.java.generator.client.*;
import com.jwebmp.java.generator.client.model.JavaDesign;
import com.jwebmp.java.generator.client.spi.JavaTypeAdapter;
import java.util.*;

/** Stateless exporter. A capture/emission context is allocated per invocation. */
public final class JavaGenerator implements JavaSourceExporter {
    private final List<JavaTypeAdapter> adapters;

/**
 * Creates a generator that uses the {@link JavaTypeAdapter} services found on the module path plus the built in core adapter.
 */
    public JavaGenerator() {
        this(ServiceLoader.load(JavaTypeAdapter.class).stream()
                .map(ServiceLoader.Provider::get)
                .toList());
    }

/**
 * Creates a generator with explicit adapters plus the built in core adapter. Adapters with a higher priority are tried first.
 *
 * @param adapters the trusted type adapters
 */
    public JavaGenerator(Collection<? extends JavaTypeAdapter> adapters) {
        List<JavaTypeAdapter> all = new ArrayList<>(adapters);
        all.add(new CoreTypeAdapter());
        this.adapters = all.stream()
                .sorted(Comparator.comparingInt(JavaTypeAdapter::priority)
                        .reversed()
                        .thenComparing(a -> a.getClass().getName()))
                .toList();
    }

    @Override
    public JavaDesign capture(IComponentHierarchyBase<?, ?> component, JavaExportOptions options) {
        Objects.requireNonNull(component);
        Objects.requireNonNull(options);
        return new ComponentCapture(adapters, options).capture(component);
    }

    @Override
    public JavaExportResult generate(JavaDesign design, JavaExportOptions options) {
        return new JavaSourceWriter(Objects.requireNonNull(design), Objects.requireNonNull(options)).generate();
    }

    @Override
    public JavaExportResult exportJson(String json, JavaExportOptions options, JavaClassConfiguration configuration) {
        return export(JavaComponentIO.fromJson(json), options, configuration);
    }
}
