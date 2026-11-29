package com.jwebmp.java.generator;

import com.jwebmp.core.generics.WebReference;
import com.jwebmp.core.Page;
import com.jwebmp.core.PageOptions;
import com.jwebmp.core.htmlbuilder.css.measurement.MeasurementCSSImpl;
import com.jwebmp.java.generator.client.model.JavaValue;
import com.jwebmp.java.generator.client.model.JavaMutation;
import com.jwebmp.java.generator.client.spi.JavaCaptureContext;
import com.jwebmp.java.generator.client.spi.JavaTypeAdapter;
import java.util.Set;
import java.util.List;

/** Built-in mappings for core types whose construction is not a conventional bean. */
public final class CoreTypeAdapter implements JavaTypeAdapter {
    static JavaValue prepareOwnedReceiver(Object source, String field, JavaValue receiver) {
        if (!(source instanceof PageOptions<?>)) return receiver;
        String setter = switch (field) {
            case "author" -> "setAuthor";
            case "descriptionMeta" -> "setDescription";
            case "applicationNameMeta" -> "setApplicationNameMeta";
            case "generatorMeta" -> "setGenerator";
            case "keywordsMeta" -> "setKeywords";
            case "favIconLink" -> "setFavIcon";
            default -> null;
        };
        JavaMutation seed = setter == null ? null : JavaMutation.call(setter, JavaValue.string(""));
        if (field.equals("httpEquivMeta"))
            seed = JavaMutation.call(
                    "setCompatibilityMode",
                    new JavaValue(
                            JavaValue.Kind.ENUM,
                            "com.jwebmp.core.base.client.InternetExplorerCompatibilityMode",
                            "Edge",
                            null,
                            null,
                            null));
        if (seed == null) return receiver;
        // Each getter-owned value initializes only its own field once, before allocation.
        return new JavaValue(
                receiver.kind(),
                receiver.type(),
                receiver.text(),
                receiver.values(),
                receiver.entries(),
                List.of(seed));
    }

    @Override
    public boolean supports(Class<?> type) {
        return type == Page.class
                || type == PageOptions.class
                || type == MeasurementCSSImpl.class
                || type.getName().equals("com.jwebmp.core.base.references.CSSReference")
                || type.getName().equals("com.jwebmp.core.base.references.JavascriptReference");
    }

    @Override
    public int priority() {
        return -100;
    }

    @Override
    public Set<String> handledProperties() {
        return Set.of(
                "value", "measurementType", "localReference", "remoteReference", "htmlVersion", "pageInitialized");
    }

    @Override
    public JavaValue construction(Object source, JavaCaptureContext context, String path) {
        if (source.getClass() == Page.class) return JavaValue.construct(Page.class.getCanonicalName());
        if (source.getClass() == PageOptions.class)
            return JavaValue.accessor(
                    PageOptions.class.getCanonicalName(),
                    context.reference(context.field(source, "page", path + ".page"), path),
                    "getOptions");
        if (source instanceof MeasurementCSSImpl measurement)
            return JavaValue.construct(
                    source.getClass().getCanonicalName(),
                    context.value(measurement.value(), path + ".value"),
                    context.value(
                            context.field(measurement, "measurementType", path + ".measurementType"),
                            path + ".measurementType"));
        WebReference<?> reference = (WebReference<?>) source;
        return JavaValue.construct(
                source.getClass().getCanonicalName(),
                JavaValue.string(reference.getName()),
                context.value(reference.getVersion(), path + ".version"),
                JavaValue.string(reference.getLocalReference()),
                JavaValue.string(reference.getRemoteReference()),
                context.value(reference.getSortOrder(), path + ".sortOrder"));
    }
}
