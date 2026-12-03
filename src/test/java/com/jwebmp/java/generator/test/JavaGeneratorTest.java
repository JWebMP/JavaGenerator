package com.jwebmp.java.generator.test;

import com.jwebmp.core.Component;
import com.jwebmp.core.base.html.DivSimple;
import com.jwebmp.core.base.html.Paragraph;
import com.jwebmp.core.base.html.Button;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.core.base.angular.components.NgFor;
import com.jwebmp.core.base.angular.client.annotations.angular.NgComponent;
import com.jwebmp.core.base.references.CSSReference;
import com.jwebmp.core.base.references.JavascriptReference;
import com.jwebmp.core.htmlbuilder.css.measurement.MeasurementCSSImpl;
import com.jwebmp.core.htmlbuilder.css.measurement.MeasurementTypes;
import com.jwebmp.core.events.buttonclick.ButtonClickAdapter;
import com.jwebmp.core.base.ajax.AjaxCall;
import com.jwebmp.core.base.ajax.AjaxResponse;
import com.jwebmp.core.Feature;
import com.jwebmp.core.htmlbuilder.javascript.JavaScriptPart;
import com.jwebmp.core.base.html.interfaces.GlobalFeatures;
import com.jwebmp.java.generator.*;
import com.jwebmp.java.generator.client.*;
import com.jwebmp.java.generator.client.model.*;
import com.jwebmp.java.generator.client.spi.*;
import com.jwebmp.java.generator.client.annotations.*;
import com.jwebmp.webawesome.components.button.WaButton;
import com.jwebmp.webawesome.components.Variant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.*;
import java.lang.reflect.InvocationTargetException;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

public class JavaGeneratorTest {
    @TempDir
    Path temporary;

    private final JavaGenerator generator = new JavaGenerator(List.of());
    private static final JavaExportOptions OPTIONS = JavaExportOptions.defaults("generated.example", "ExportedPanel");

    @Test
    void exportsFrontendComponentJsonThroughJWebMpObjects() throws Exception {
        String json = """
                {"componentClass":"com.jwebmp.core.base.html.DivSimple", "text":"Frontend title",
                 "attributes":{"id":"frontend","data-origin":"builder"}, "styles":{"display":"grid"},
                 "classes":["card"], "children":[
                    {"componentClass":"com.jwebmp.core.base.html.Paragraph","text":"Nested content"}]}
                """;
        var result = generator.exportJson(json, OPTIONS);
        assertEquals(result.javaSource(), generator.exportJson(json, OPTIONS).javaSource());
        var restored = (DivSimple<?>) instantiate(result, false);
        assertEquals("frontend", restored.getID());
        assertEquals("Frontend title", restored.getText());
        assertEquals("builder", restored.getAttributes().get("data-origin"));
        assertEquals("grid", restored.getStyles().get("display"));
        assertTrue(restored.getClasses().contains("card"));
        assertEquals("Nested content", ((Paragraph<?>) restored.getChildren().getFirst()).getText());
        assertSame(restored, ((Paragraph<?>) restored.getChildren().getFirst()).getParent());
    }

    @Test
    void exportsCanonicalComponentJson() throws Exception {
        var root = new DivSimple<>();
        root.setText("Canonical JSON");
        root.add(new Button<>("Save"));
        var restored = (DivSimple<?>) instantiate(generator.exportJson(root.toJson(), OPTIONS), false);
        assertEquals(root.getText(), restored.getText());
        assertEquals(1, restored.getChildren().size());
        assertEquals("Save", ((Button<?, ?, ?, ?, ?>) restored.getChildren().getFirst()).getText());
    }

    @Test
    void rejectsInvalidFrontendJson() {
        for (String json : List.of(
                "{}",
                "not JSON",
                "{\"componentClass\":\"java.lang.String\"}",
                "{\"componentClass\":\"missing.Component\"}"))
            assertThrows(JavaExportException.class, () -> generator.exportJson(json, OPTIONS));
    }

    @Test
    void compilesAnnotationContributionsIntoAComponentClass() throws Exception {
        var result = generator.export(new SnippetPanel(), OPTIONS.asComponent());
        var restored = (SnippetPanel) instantiate(result, true);
        assertEquals("configured", restored.getText());
        assertEquals("hello", restored.getClass().getMethod("greeting").invoke(restored));
        assertEquals(7, restored.getClass().getDeclaredField("count").getInt(restored));
        assertTrue(restored instanceof Runnable);
        assertTrue(result.javaSource().contains("@Deprecated"));
    }

    @Test
    void mergesExplicitConfigurationAndPersistsItWithTheDesign() throws Exception {
        var config = new JavaClassConfiguration(
                List.of("java.util.Locale"),
                List.of(),
                List.of(),
                List.of("public static final int VERSION = 1;"),
                List.of("public static String description() { return Locale.ROOT.toLanguageTag(); }"),
                List.of("component.addAttribute(\"configured\", \"true\");"),
                List.of());
        var result = generator.exportJson(
                "{\"componentClass\":\"com.jwebmp.core.base.html.DivSimple\",\"text\":\"input\"}", OPTIONS, config);
        assertEquals(
                config,
                JavaDesignIO.fromJson(JavaDesignIO.toJson(result.design())).configuration());
        var restored = (DivSimple<?>) instantiate(result, false);
        assertEquals("true", restored.getAttributes().get("configured"));
        assertTrue(result.javaSource().contains("public static final int VERSION"));
    }

    @JavaImport("java.util.Locale")
    @JavaClassAnnotation("@Deprecated")
    @JavaImplements("java.lang.Runnable")
    @JavaField("public int count = 7;")
    @JavaMethod("public String greeting() { return \"HELLO\".toLowerCase(Locale.ROOT); }")
    @JavaMethod("@Override public void run() { }")
    @JavaBody("component.setText(\"configured\");")
    public static class SnippetPanel extends DivSimple<SnippetPanel> {
        public SnippetPanel() {}
    }

    @Test
    void compilesAndReconstructsNestedHtmlState() throws Exception {
        DivSimple<?> root = new DivSimple<>();
        root.setID("root");
        root.setText("before");
        root.addClass("card");
        root.addStyle("display", "grid");
        root.addAttribute("data-purpose", "export");
        root.getProperties().put("numbers", Arrays.asList(1, null, 3));
        var nested = new DivSimple<>();
        nested.add(new Paragraph<>("Hello"));
        root.add(nested);
        root.add(new Button<>("Save"));
        var result = generator.export(root, OPTIONS);
        DivSimple<?> restored = (DivSimple<?>) instantiate(result, false);
        assertEquals(root.getID(), restored.getID());
        assertEquals(root.getAttributes(), restored.getAttributes());
        assertEquals(root.getStyles(), restored.getStyles());
        assertEquals(root.getClasses(), restored.getClasses());
        assertEquals(root.getProperties(), restored.getProperties());
        assertEquals(
                List.of(DivSimple.class, Button.class),
                restored.getChildren().stream().map(Object::getClass).toList());
        assertSame(
                restored,
                ((IComponentHierarchyBase<?, ?>) restored.getChildren().getFirst()).getParent());
        assertEquals(
                "Hello",
                ((Component<?, ?, ?, ?, ?>) ((IComponentHierarchyBase<?, ?>)
                                        restored.getChildren().getFirst())
                                .getChildren()
                                .getFirst())
                        .getText());
        assertFalse(result.javaSource().contains("com.jwebmp.java.generator"));
    }

    @Test
    void reconstructsStringAndNumericEdgeCases() throws Exception {
        var root = new DivSimple<>();
        String text = "quote \" slash \\ literal \\u000a newline\n\r\t\0 snowman ☃ emoji 😀";
        root.setText(text);
        root.getProperties().put("char", '\'');
        root.getProperties().put("byte", (byte) -128);
        root.getProperties().put("short", (short) -32768);
        root.getProperties().put("long", Long.MIN_VALUE);
        root.getProperties().put("float", Float.NaN);
        root.getProperties().put("double", Double.NEGATIVE_INFINITY);
        root.getProperties().put("primitiveArray", new int[] {1, 2});
        root.getProperties().put("matrix", new int[][] {{1}, {2}});
        var restored = (DivSimple<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals(text, restored.getText());
        assertEquals('\'', restored.getProperties().get("char"));
        assertEquals((byte) -128, restored.getProperties().get("byte"));
        assertEquals((short) -32768, restored.getProperties().get("short"));
        assertEquals(Long.MIN_VALUE, restored.getProperties().get("long"));
        assertEquals(Float.NaN, restored.getProperties().get("float"));
        assertEquals(Double.NEGATIVE_INFINITY, restored.getProperties().get("double"));
        assertArrayEquals(new int[] {1, 2}, (int[]) restored.getProperties().get("primitiveArray"));
        assertArrayEquals(new int[] {2}, ((int[][]) restored.getProperties().get("matrix"))[1]);
    }

    @Test
    void generatesIdenticalSourceFromEquivalentTreesWithGeneratedIds() {
        var first = new DivSimple<>().add(new Paragraph<>("same"));
        var second = new DivSimple<>().add(new Paragraph<>("same"));
        assertEquals(
                generator.export(first, OPTIONS).javaSource(),
                generator.export(second, OPTIONS).javaSource());
    }

    @Test
    void canPreserveAllIds() throws Exception {
        var root = new DivSimple<>();
        String id = root.getID();
        var restored = (DivSimple<?>)
                instantiate(generator.export(root, OPTIONS.withIds(JavaExportOptions.IdPolicy.PRESERVE_ALL)), false);
        assertEquals(id, restored.getID());
    }

    @Test
    void handlesConstructorCreatedChildrenAndOverriddenCollections() throws Exception {
        var root = new DefaultChildren();
        root.getChildren().clear();
        root.getClasses().clear();
        root.add(new Paragraph<>("replacement"));
        var restored = (DefaultChildren) instantiate(generator.export(root, OPTIONS), false);
        assertEquals(1, restored.getChildren().size());
        assertEquals("replacement", ((Paragraph<?>) restored.getChildren().getFirst()).getText());
        assertTrue(restored.getClasses().isEmpty());
    }

    @Test
    void retainsWebAwesomeConcreteTypesAndOptions() throws Exception {
        var root = new WaButton<>("Continue", Variant.Brand);
        root.setDisabled(true);
        var restored = (WaButton<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals(Variant.Brand, restored.getVariant());
        assertEquals(true, restored.getDisabled());
        assertEquals(root.getTag(), restored.getTag());
        assertEquals(root.getAttributes(), restored.getAttributes());
    }

    @Test
    void retainsAngularControlFlowProperties() throws Exception {
        var root = new NgFor<>("person", "people", "person.id");
        root.setIndex(true);
        root.add(new Paragraph<>("{{ person.name }}"));
        var restored = (NgFor<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals(root.getVariableName(), restored.getVariableName());
        assertEquals(root.getList(), restored.getList());
        assertEquals(root.getTrackBy(), restored.getTrackBy());
        assertTrue(restored.isIndex());
        assertEquals(1, restored.getChildren().size());
    }

    @Test
    void exportsAComponentSubclassWithAngularAnnotations() throws Exception {
        var root = new AnnotatedPanel();
        root.setText("Exported");
        var result = generator.export(root, OPTIONS.asComponent());
        Object restored = instantiate(result, true);
        assertInstanceOf(AnnotatedPanel.class, restored);
        assertEquals("Exported", ((AnnotatedPanel) restored).getText());
        assertEquals(
                "app-panel",
                restored.getClass().getAnnotation(NgComponent.class).value());
    }

    @Test
    void rejectsFinalSubclassButSupportsFactory() {
        var root = new FinalPanel();
        assertThrows(JavaExportException.class, () -> generator.export(root, OPTIONS.asComponent()));
        assertDoesNotThrow(() -> generator.export(root, OPTIONS));
    }

    @Test
    void roundTripsTheEditableDesignThroughJson() throws Exception {
        var root = new DivSimple<>().add(new Paragraph<>("original"));
        var design = generator.capture(root, OPTIONS);
        var json = JavaDesignIO.toJson(design);
        assertEquals(design, JavaDesignIO.fromJson(json));
        var originalRoot = design.root();
        var edited = new JavaDesign(new ComponentDesign(
                originalRoot.id(),
                originalRoot.construction(),
                List.of(JavaMutation.call("setText", JavaValue.string("edited"))),
                originalRoot.children()));
        var restored = (DivSimple<?>) instantiate(generator.generate(edited, OPTIONS), false);
        assertEquals("edited", restored.getText());
        assertEquals(1, restored.getChildren().size());
    }

    @Test
    void supportsCustomConstructorAdaptersWithoutConstructingDuringCapture() throws Exception {
        var root = new ConstructorPanel("mapped");
        int before = ConstructorPanel.constructions;
        var adapted = new JavaGenerator(List.of(new ConstructorAdapter()));
        var result = adapted.export(root, OPTIONS);
        assertEquals(before, ConstructorPanel.constructions);
        var restored = (ConstructorPanel) instantiate(result, false);
        assertEquals("mapped", restored.getLabel());
    }

    @Test
    void rejectsMissingConstructorsWithAnActionablePath() {
        var error = assertThrows(JavaExportException.class, () -> generator.export(new ConstructorPanel("x"), OPTIONS));
        assertEquals("root", error.path());
        assertTrue(error.getMessage().contains("JavaTypeAdapter"));
    }

    @Test
    void rejectsAmbiguousAdapters() {
        var adapted = new JavaGenerator(List.of(new ConstructorAdapter(), new ConstructorAdapter()));
        assertThrows(JavaExportException.class, () -> adapted.export(new ConstructorPanel("x"), OPTIONS));
    }

    @Test
    void reconstructsComponentReferencesInBeanProperties() throws Exception {
        var root = new ReferencePanel();
        var child = new Paragraph<>("referenced");
        root.add(child);
        root.setSelected(child);
        var restored = (ReferencePanel) instantiate(generator.export(root, OPTIONS), false);
        assertSame(restored.getChildren().getFirst(), restored.getSelected());
    }

    @Test
    void capturesComponentsOwnedByPropertiesOutsideTheChildTree() throws Exception {
        var root = new ReferencePanel();
        root.setSelected(new Paragraph<>("external"));
        var result = generator.export(root, OPTIONS);
        assertEquals(1, result.design().referencedComponents().size());
        var restored = (ReferencePanel) instantiate(result, false);
        assertTrue(restored.getChildren().isEmpty());
        assertEquals("external", ((Paragraph<?>) restored.getSelected()).getText());
    }

    @Test
    void rejectsHierarchyCyclesAndRepeatedChildren() {
        var root = new DivSimple<>();
        root.getChildren().add(root);
        assertThrows(JavaExportException.class, () -> generator.export(root, OPTIONS));
        root.getChildren().clear();
        var child = new Paragraph<>("duplicate");
        root.getChildren().add(child);
        root.getChildren().add(child);
        assertThrows(JavaExportException.class, () -> generator.export(root, OPTIONS));
    }

    @Test
    void rejectsCyclicValues() {
        var root = new DivSimple<>();
        var list = new ArrayList<>();
        list.add(list);
        root.getProperties().put("cycle", list);
        assertThrows(JavaExportException.class, () -> generator.export(root, OPTIONS));
    }

    @Test
    void resolvesForwardConstructorReferences() throws Exception {
        var child = new ComponentDesign("child", JavaValue.construct(Paragraph.class.getName()), List.of(), List.of());
        var root = new ComponentDesign(
                "root",
                JavaValue.construct(ConstructorReferencePanel.class.getCanonicalName(), JavaValue.reference("child")),
                List.of(),
                List.of(child));
        var restored =
                (ConstructorReferencePanel) instantiate(generator.generate(new JavaDesign(root), OPTIONS), false);
        assertSame(restored.getChildren().getFirst(), restored.getSelected());
    }

    @Test
    void rejectsUnresolvedAndCyclicConstructorReferences() {
        var root = new ComponentDesign(
                "root",
                JavaValue.construct(ConstructorReferencePanel.class.getCanonicalName(), JavaValue.reference("missing")),
                List.of(),
                List.of());
        assertThrows(JavaExportException.class, () -> generator.generate(new JavaDesign(root), OPTIONS));
        var self = new ComponentDesign(
                "root",
                JavaValue.construct(ConstructorReferencePanel.class.getCanonicalName(), JavaValue.reference("root")),
                List.of(),
                List.of());
        assertThrows(JavaExportException.class, () -> generator.generate(new JavaDesign(self), OPTIONS));
    }

    @Test
    void writesSourcesAndProtectsExistingEdits() throws Exception {
        var result = generator.export(new DivSimple<>(), OPTIONS.withModule("generated.example.module"));
        assertEquals(2, JavaExportFiles.write(result, temporary).size());
        JavaExportFiles.write(result, temporary);
        Path java = temporary.resolve("generated/example/ExportedPanel.java");
        Files.writeString(java, "handwritten");
        assertThrows(FileAlreadyExistsException.class, () -> JavaExportFiles.write(result, temporary));
        JavaExportFiles.write(result, temporary, JavaExportFiles.ExistingFiles.OVERWRITE);
        assertEquals(result.javaSource(), Files.readString(java));
    }

    @Test
    void preventsPathTraversalBeforeWritingAnyFile() {
        var result = generator.export(new DivSimple<>(), OPTIONS);
        var malicious =
                new JavaExportResult(result.design(), Map.of("../escape.java", "bad", "safe.java", "safe"), List.of());
        assertThrows(java.io.IOException.class, () -> JavaExportFiles.write(malicious, temporary));
        assertFalse(Files.exists(temporary.resolve("safe.java")));
    }

    @Test
    void rejectsInjectedLiteralTextInAnEditableDesign() {
        var root = new ComponentDesign(
                "root",
                JavaValue.construct(DivSimple.class.getName()),
                List.of(JavaMutation.call("setTiny", JavaValue.scalar(JavaValue.Kind.BOOLEAN, "true); bad()"))),
                List.of());
        assertThrows(JavaExportException.class, () -> generator.generate(new JavaDesign(root), OPTIONS));
    }

    @Test
    void capturesRecordsAndNullContainingOrderedCollections() throws Exception {
        var root = new DivSimple<>();
        root.getProperties().put("record", new ExampleRecord("record", 7));
        var map = new LinkedHashMap<>();
        map.put(null, "null key");
        map.put("second", null);
        root.getProperties().put("ordered", map);
        var restored = (DivSimple<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals(new ExampleRecord("record", 7), restored.getProperties().get("record"));
        assertEquals(map, restored.getProperties().get("ordered"));
    }

    @Test
    void supportsConcurrentExportsOnOneGenerator() throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = new ArrayList<Future<String>>();
            for (int i = 0; i < 8; i++)
                tasks.add(executor.submit(() -> generator
                        .export(new DivSimple<>().setText("same"), OPTIONS)
                        .javaSource()));
            var first = tasks.getFirst().get();
            for (var task : tasks) assertEquals(first, task.get());
        }
    }

    @Test
    void reproducesHtmlRendering() throws Exception {
        var root = new DivSimple<>();
        root.setID("render-root");
        root.setText("Heading");
        var paragraph = new Paragraph<>("Body");
        paragraph.setID("render-child");
        root.add(paragraph);
        var restored = (DivSimple<?>)
                instantiate(generator.export(root, OPTIONS.withIds(JavaExportOptions.IdPolicy.PRESERVE_ALL)), false);
        assertEquals(root.toString(true), restored.toString(true));
    }

    @Test
    void reproducesTypedCssRendering() throws Exception {
        var root = new DivSimple<>();
        root.setID("styled");
        root.setCssName("design-style");
        root.getCss().getPadding().setPaddingTop(new MeasurementCSSImpl(12.5, MeasurementTypes.Pixels));
        var restored = (DivSimple<?>)
                instantiate(generator.export(root, OPTIONS.withIds(JavaExportOptions.IdPolicy.PRESERVE_ALL)), false);
        assertEquals(
                root.renderCss(0, false, false, false).toString(),
                restored.renderCss(0, false, false, false).toString());
        assertEquals(
                root.getCss().getPadding().getPaddingTop().value(),
                restored.getCss().getPadding().getPaddingTop().value());
    }

    @Test
    void reconstructsDependencyReferences() throws Exception {
        var root = new DivSimple<>();
        root.getCssReferences().add(new CSSReference("theme", 1.0, "local.css", "remote.css", 10));
        root.getJavascriptReferences().add(new JavascriptReference("script", 1.0, "local.js", "remote.js", 20));
        var restored = (DivSimple<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals("local.css", restored.getCssReferences().iterator().next().getLocalReference());
        assertEquals(
                "remote.js",
                restored.getJavascriptReferences().iterator().next().getRemoteReference());
    }

    @Test
    void reconstructsNamedHandlersAndFeatureOptions() throws Exception {
        var root = new DivSimple<>();
        root.addEvent(new ClickHandler(root));
        var feature = new ExampleFeature(root);
        feature.setOptions(new ExampleOptions());
        feature.getOptions().setLabel("options");
        root.addFeature(feature);
        var restored = (DivSimple<?>) instantiate(generator.export(root, OPTIONS), false);
        var event = (ClickHandler) restored.getEvents().iterator().next();
        assertSame(restored, event.getComponent());
        var restoredFeature = (ExampleFeature) restored.getFeatures().iterator().next();
        assertSame(restored, restoredFeature.getComponent());
        assertEquals("options", restoredFeature.getOptions().getLabel());
    }

    @Test
    void preservesNullOverridesOfConstructorDefaults() throws Exception {
        var root = new NullableDefaults();
        root.setLabel(null);
        var restored = (NullableDefaults) instantiate(generator.export(root, OPTIONS), false);
        assertNull(restored.getLabel());
    }

    @Test
    void preservesClosingAndTextPlacementFlags() throws Exception {
        var root = new DivSimple<>();
        root.setClosingTag(false);
        root.setRenderTextBeforeChildren(false);
        root.setRenderTag(false);
        root.setRenderChildren(false);
        var restored = (DivSimple<?>) instantiate(generator.export(root, OPTIONS), false);
        assertFalse(restored.isClosingTag());
        assertFalse(restored.isRenderTextBeforeChildren());
        assertFalse(restored.isRenderTag());
        assertFalse(restored.isRenderChildren());
    }

    private Object instantiate(JavaExportResult result, boolean subclass) throws Exception {
        return compileAndInstantiate(result, subclass);
    }

    @Test
    void discoversExporterAndPluginAdaptersThroughServices() {
        assertTrue(ServiceLoader.load(JavaSourceExporter.class).stream()
                .anyMatch(provider -> provider.type() == JavaGenerator.class));
        assertDoesNotThrow(() -> new JavaGenerator().export(new ConstructorPanel("service"), OPTIONS));
    }

    @Test
    void preservesWebAwesomePrefixReferences() throws Exception {
        var root = new WaButton<>("Continue");
        var prefix = new DivSimple<>().setText("prefix");
        root.setPrefix(prefix);
        var restored = (WaButton<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals("prefix", ((DivSimple<?>) restored.getPrefix()).getText());
    }

    @Test
    void exportsPageOptionsAndConstructorOwnedMetadata() throws Exception {
        var root = new com.jwebmp.core.Page<>("Design title");
        root.getOptions().setAuthor("Author");
        root.getOptions().setDescription("Description");
        root.getOptions().setKeywords("java,export");
        root.getOptions().setGenerator("Builder");
        root.getOptions().setApplicationNameMeta("App");
        root.getOptions().setCompatibilityMode(com.jwebmp.core.base.client.InternetExplorerCompatibilityMode.IE11);
        root.getBody().add(new Paragraph<>("Page content"));
        var restored = (com.jwebmp.core.Page<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals("Design title", restored.getOptions().getTitle().getText());
        assertEquals(
                root.getOptions().getAuthor().getAttributes(),
                restored.getOptions().getAuthor().getAttributes());
        assertEquals(
                root.getOptions().getDescription().getAttributes(),
                restored.getOptions().getDescription().getAttributes());
        assertEquals(
                root.getOptions().getKeywords().getAttributes(),
                restored.getOptions().getKeywords().getAttributes());
        assertEquals(
                root.getOptions().getGenerator().getAttributes(),
                restored.getOptions().getGenerator().getAttributes());
        assertEquals(
                root.getOptions().getApplicationName().getAttributes(),
                restored.getOptions().getApplicationName().getAttributes());
        assertEquals(
                root.getOptions().getCompatibilityMode().getAttributes(),
                restored.getOptions().getCompatibilityMode().getAttributes());
        assertEquals(1, restored.getBody().getChildren().size());
        assertEquals(root.getAttributes(), restored.getAttributes());
    }

    @Test
    void preservesHiddenIdsWithoutMakingThemRender() throws Exception {
        var root = new DivSimple<>();
        var restored = (DivSimple<?>)
                instantiate(generator.export(root, OPTIONS.withIds(JavaExportOptions.IdPolicy.PRESERVE_ALL)), false);
        assertEquals(root.getID(), restored.getID());
        assertEquals(root.isRenderIDAttibute(), restored.isRenderIDAttibute());
        assertEquals(root.getAttributes(), restored.getAttributes());
    }

    @Test
    void exportsReadonlyConstructorOwnedChildren() throws Exception {
        var root = new OwnedPanel();
        root.getOwned().setText("edited");
        var restored = (OwnedPanel) instantiate(generator.export(root, OPTIONS), false);
        assertSame(restored.getOwned(), restored.getChildren().getFirst());
        assertEquals("edited", restored.getOwned().getText());
    }

    @Test
    void preservesImmutableValuesAndTimeZones() throws Exception {
        var root = new DivSimple<>();
        root.getProperties().put("zone", java.time.ZoneId.of("Africa/Johannesburg"));
        root.getProperties().put("offset", java.time.ZoneOffset.ofHours(2));
        root.getProperties().put("date", new Date(1234567));
        root.getProperties().put("instant", java.time.Instant.parse("2026-10-05T00:00:00Z"));
        root.getProperties().put("decimal", new java.math.BigDecimal("12.500"));
        root.getProperties().put("uri", java.net.URI.create("https://example.com/design"));
        var restored = (DivSimple<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals(root.getProperties(), restored.getProperties());
    }

    @Test
    void retainsComponentTypeConstructorArguments() throws Exception {
        var root = new DivSimple<>(com.jwebmp.core.base.servlets.enumarations.ComponentTypes.Span);
        var restored = (DivSimple<?>) instantiate(generator.export(root, OPTIONS), false);
        assertEquals(root.getComponentType(), restored.getComponentType());
        assertEquals(root.getTag(), restored.getTag());
    }

    @Test
    void reproducesDeclaredJavascript() throws Exception {
        var root = new DivSimple<>();
        root.addQuery(new StringBuilder("console.log('exported');"));
        var restored = (DivSimple<?>)
                instantiate(generator.export(root, OPTIONS.withIds(JavaExportOptions.IdPolicy.PRESERVE_ALL)), false);
        assertEquals(
                root.renderJavascript().toString(), restored.renderJavascript().toString());
    }

    @Test
    void compilesAnExportedModuleWithoutExporterLibraries() throws Exception {
        var result = generator.export(new DivSimple<>(), OPTIONS.withModule("generated.example.module"));
        Path sources = temporary.resolve("module-source"), classes = temporary.resolve("module-classes");
        JavaExportFiles.write(result, sources);
        Files.createDirectories(classes);
        List<Path> files;
        try (var paths = Files.walk(sources)) {
            files = paths.filter(p -> p.toString().endsWith(".java")).toList();
        }
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        var compiler = ToolProvider.getSystemJavaCompiler();
        try (var manager =
                compiler.getStandardFileManager(diagnostics, Locale.ROOT, java.nio.charset.StandardCharsets.UTF_8)) {
            assertTrue(
                    compiler.getTask(
                                    null,
                                    manager,
                                    diagnostics,
                                    List.of(
                                            "--release",
                                            "25",
                                            "-proc:none",
                                            "--module-path",
                                            compilerClasspath(),
                                            "-d",
                                            classes.toString()),
                                    null,
                                    manager.getJavaFileObjectsFromPaths(files))
                            .call(),
                    () -> diagnostics.getDiagnostics().toString());
        }
        assertTrue(Files.exists(classes.resolve("module-info.class")));
    }

    @Test
    void runsTheClasspathCliWithoutBootstrappingTheHost() throws Exception {
        var design = generator.capture(new DivSimple<>().setText("CLI export"), OPTIONS);
        Path json = temporary.resolve("cli.design.json"),
                output = temporary.resolve("cli-source"),
                log = temporary.resolve("cli.log");
        JavaDesignIO.write(design, json);
        Path executable = Path.of(
                System.getProperty("java.home"),
                "bin",
                System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java");
        var process = new ProcessBuilder(
                        executable.toString(),
                        "-cp",
                        String.join(java.io.File.pathSeparator, runtimeClasspath()),
                        JavaGeneratorBootstrap.class.getName(),
                        json.toString(),
                        OPTIONS.packageName(),
                        OPTIONS.className(),
                        output.toString())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        boolean completed = process.waitFor(30, TimeUnit.SECONDS);
        if (!completed) process.destroyForcibly();
        assertTrue(completed, "CLI timed out");
        assertEquals(0, process.exitValue(), () -> {
            try {
                return Files.readString(log);
            } catch (Exception e) {
                return e.toString();
            }
        });
        assertEquals(
                generator.generate(design, OPTIONS).javaSource(),
                Files.readString(output.resolve("generated/example/ExportedPanel.java")));
        assertFalse(Files.readString(log).contains("Starting Guice"));
    }

    @Test
    void runsTheComponentJsonClasspathCli() throws Exception {
        var root = new DivSimple<>().setText("Frontend CLI");
        root.add(new Paragraph<>("child"));
        Path json = temporary.resolve("component.json"),
                output = temporary.resolve("json-cli-source"),
                log = temporary.resolve("json-cli.log");
        Files.writeString(json, root.toJson());
        Path executable = Path.of(
                System.getProperty("java.home"),
                "bin",
                System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java");
        var process = new ProcessBuilder(
                        executable.toString(),
                        "-cp",
                        String.join(java.io.File.pathSeparator, runtimeClasspath()),
                        JavaGeneratorBootstrap.class.getName(),
                        "--component-json",
                        json.toString(),
                        OPTIONS.packageName(),
                        OPTIONS.className(),
                        output.toString())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        boolean completed = process.waitFor(30, TimeUnit.SECONDS);
        if (!completed) process.destroyForcibly();
        assertTrue(completed, "Component JSON CLI timed out");
        assertEquals(0, process.exitValue(), () -> {
            try {
                return Files.readString(log);
            } catch (Exception e) {
                return e.toString();
            }
        });
        assertEquals(
                generator.exportJson(root.toJson(), OPTIONS).javaSource(),
                Files.readString(output.resolve("generated/example/ExportedPanel.java")));
        assertFalse(Files.readString(log).contains("Starting Guice"));
    }

    @Test
    void allowsAnAdapterToOverrideCollectionReconstruction() throws Exception {
        JavaTypeAdapter mapAdapter = new JavaTypeAdapter() {
            @Override
            public boolean supports(Class<?> type) {
                return type == TreeMap.class;
            }

            @Override
            public Set<String> handledProperties() {
                Set<String> fields = new HashSet<>();
                for (Class<?> type = TreeMap.class; type != null; type = type.getSuperclass())
                    for (var field : type.getDeclaredFields()) fields.add(field.getName());
                return fields;
            }

            @Override
            public JavaValue construction(Object value, JavaCaptureContext context, String path) {
                return JavaValue.construct(
                        "java.util.TreeMap", JavaValue.staticCall("java.util.Collections", "reverseOrder"));
            }

            @Override
            public List<JavaMutation> mutations(Object value, JavaCaptureContext context, String path) {
                List<JavaMutation> mutations = new ArrayList<>();
                ((Map<?, ?>) value)
                        .forEach((key, entry) -> mutations.add(
                                JavaMutation.call("put", context.value(key, path), context.value(entry, path))));
                return mutations;
            }
        };
        var root = new DivSimple<>();
        var ordered = new TreeMap<String, String>(Comparator.reverseOrder());
        ordered.put("a", "first");
        ordered.put("b", "second");
        root.getProperties().put("ordered", ordered);
        assertThrows(JavaExportException.class, () -> generator.export(root, OPTIONS));
        var restored = (DivSimple<?>) instantiate(new JavaGenerator(List.of(mapAdapter)).export(root, OPTIONS), false);
        assertEquals(
                List.of("b", "a"),
                new ArrayList<>(((TreeMap<?, ?>) restored.getProperties().get("ordered")).keySet()));
    }

    @Test
    void avoidsImportCollisions() throws Exception {
        var root = new DivSimple<>();
        root.getProperties().put("utilDate", new Date(12));
        root.getProperties().put("sqlDateClass", java.sql.Date.class);
        var result = generator.export(root, OPTIONS);
        assertTrue(result.javaSource().contains("java.util.Date"));
        assertTrue(result.javaSource().contains("java.sql.Date"));
        var restored = (DivSimple<?>) instantiate(result, false);
        assertEquals(root.getProperties(), restored.getProperties());
    }

    @Test
    void rejectsReplacingAReferencedInputClass() {
        assertThrows(
                JavaExportException.class,
                () -> generator.export(
                        new DivSimple<>(), JavaExportOptions.defaults(DivSimple.class.getPackageName(), "DivSimple")));
    }

    private Object compileAndInstantiate(JavaExportResult result, boolean subclass) throws Exception {
        Path sourceRoot = temporary.resolve("source-" + UUID.randomUUID()),
                classes = temporary.resolve("classes-" + UUID.randomUUID());
        JavaExportFiles.write(result, sourceRoot);
        Files.createDirectories(classes);
        List<Path> sources;
        try (var paths = Files.walk(sourceRoot)) {
            sources = paths.filter(p -> p.toString().endsWith(".java")
                            && !p.getFileName().toString().equals("module-info.java"))
                    .toList();
        }
        String classpath = compilerClasspath();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler);
        try (var manager =
                compiler.getStandardFileManager(diagnostics, Locale.ROOT, java.nio.charset.StandardCharsets.UTF_8)) {
            var compiled = compiler.getTask(
                            null,
                            manager,
                            diagnostics,
                            List.of("--release", "25", "-proc:none", "-classpath", classpath, "-d", classes.toString()),
                            null,
                            manager.getJavaFileObjectsFromPaths(sources))
                    .call();
            assertTrue(compiled, () -> diagnostics.getDiagnostics() + "\n" + result.javaSource());
        }
        try (var loader = new URLClassLoader(
                new java.net.URL[] {classes.toUri().toURL()}, getClass().getClassLoader())) {
            var type = loader.loadClass("generated.example.ExportedPanel");
            return subclass
                    ? type.getConstructor().newInstance()
                    : type.getMethod("create").invoke(null);
        } catch (InvocationTargetException e) {
            throw new AssertionError("Generated source failed at runtime", e.getCause());
        }
    }

    private static String compilerClasspath() {
        return runtimeClasspath().stream()
                .filter(entry -> {
                    String normalized = entry.replace('\\', '/');
                    return !normalized.endsWith("/java-generator/target/classes")
                            && !normalized.endsWith("/java-generator-client/target/classes")
                            && !Path.of(entry).getFileName().toString().startsWith("java-generator-");
                })
                .collect(Collectors.joining(java.io.File.pathSeparator));
    }

    private static Set<String> runtimeClasspath() {
        LinkedHashSet<String> entries = new LinkedHashSet<>(
                Arrays.asList(System.getProperty("java.class.path").split(java.io.File.pathSeparator)));
        ModuleLayer.boot()
                .configuration()
                .modules()
                .forEach(module -> module.reference().location().ifPresent(uri -> {
                    if (uri.getScheme().equals("file")) entries.add(Path.of(uri).toString());
                }));
        return entries;
    }

    public static class DefaultChildren extends DivSimple<DefaultChildren> {
        public DefaultChildren() {
            add(new Paragraph<>("constructor default"));
            addClass("default");
        }
    }

    @NgComponent("app-panel")
    public static class AnnotatedPanel extends DivSimple<AnnotatedPanel> {
        public AnnotatedPanel() {}
    }

    public static final class FinalPanel extends DivSimple<FinalPanel> {
        public FinalPanel() {}
    }

    public static class ConstructorPanel extends DivSimple<ConstructorPanel> {
        static int constructions;
        private final String label;

        public ConstructorPanel(String label) {
            constructions++;
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public static class ConstructorAdapter implements JavaTypeAdapter {
        @Override
        public boolean supports(Class<?> type) {
            return type == ConstructorPanel.class;
        }

        @Override
        public JavaValue construction(Object source, JavaCaptureContext context, String path) {
            return JavaValue.construct(
                    ConstructorPanel.class.getCanonicalName(),
                    JavaValue.string(((ConstructorPanel) source).getLabel()));
        }

        @Override
        public Set<String> handledProperties() {
            return Set.of("label");
        }
    }

    public static class ReferencePanel extends DivSimple<ReferencePanel> {
        private IComponentHierarchyBase<?, ?> selected;

        public ReferencePanel() {}

        public IComponentHierarchyBase<?, ?> getSelected() {
            return selected;
        }

        public void setSelected(IComponentHierarchyBase<?, ?> selected) {
            this.selected = selected;
        }
    }

    public static class ConstructorReferencePanel extends DivSimple<ConstructorReferencePanel> {
        private final IComponentHierarchyBase<?, ?> selected;

        public ConstructorReferencePanel(IComponentHierarchyBase<?, ?> selected) {
            this.selected = selected;
        }

        public IComponentHierarchyBase<?, ?> getSelected() {
            return selected;
        }
    }

    public record ExampleRecord(String name, int count) {}

    public static class ClickHandler extends ButtonClickAdapter<ClickHandler> {
        public ClickHandler(IComponentHierarchyBase<?, ?> owner) {
            super(owner);
        }

        @Override
        public void onButtonClick(AjaxCall<?> call, AjaxResponse<?> response) {}
    }

    public static class ExampleOptions extends JavaScriptPart<ExampleOptions> {
        private String label;

        public ExampleOptions() {}

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }
    }

    public static class ExampleFeature extends Feature<GlobalFeatures, ExampleOptions, ExampleFeature> {
        public ExampleFeature(IComponentHierarchyBase<?, ?> owner) {
            super("example", owner);
        }

        @Override
        protected void assignFunctionsToComponent() {}
    }

    public static class NullableDefaults extends DivSimple<NullableDefaults> {
        private String label = "constructor default";

        public NullableDefaults() {}

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }
    }

    public static class OwnedPanel extends DivSimple<OwnedPanel> {
        private final Paragraph<?> owned;

        public OwnedPanel() {
            owned = new Paragraph<>("constructor");
            add(owned);
        }

        public Paragraph<?> getOwned() {
            return owned;
        }
    }
}
