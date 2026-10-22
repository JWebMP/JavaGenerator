# Usage

Use Java 25+ and Maven 4. The module inherits JWebMP 2.0.3-SNAPSHOT / GuicedEE 2.4.1 dependency management. From DevSuite:

```powershell
.\mvnw.cmd -o '-P?jwebmp' -pl JWebMP/plugins/java-generator-client,JWebMP/plugins/java-generator -am test '-Dtest=DesignContractTest,JavaGeneratorTest' '-Dsurefire.failIfNoSpecifiedTests=false' '-Dexec.skip=true'
```

The optional-profile spelling accommodates Maven 4's strict profile checks on selected child modules. Omit `-o` when dependencies are not cached.

## Frontend JSON to Java

```java
var generator = new JavaGenerator();
var options = JavaExportOptions.defaults("example.ui", "WelcomePanel").asComponent();
var result = generator.exportJson(componentJson, options);
JavaExportFiles.write(result, Path.of("src/main/java"));
```

Input follows the existing JWebMP component JSON contract. Each component has its concrete `componentClass`; fields carry component state and `children` contains further components. For example:

```json
{
  "componentClass": "com.jwebmp.core.base.html.DivSimple",
  "text": "Welcome",
  "classes": ["card"],
  "children": [
    {"componentClass": "com.jwebmp.core.base.html.Paragraph", "text": "Hello"}
  ]
}
```

The reader registers JWebMPJacksonModule and delegates reconstruction to IComponentBase.from, including nested child discriminators. It does not start GuicedEE. Constructors of the selected component types run during reconstruction; the hosting editor controls its supported component catalog. Component JSON fidelity is governed by JWebMP's existing Jackson contract. In-memory capture also supports state excluded from component JSON, such as dependency URLs mapped by core adapters. This library supplies the generation boundary; an HTTP endpoint and frontend editor belong to the host application.

## Export existing components

```java
var options = JavaExportOptions.defaults("example.ui", "WelcomePanelFactory");
var generator = new JavaGenerator();
var result = generator.export(component, options);
String java = result.javaSource();
JavaExportFiles.write(result, Path.of("src/main/java"));
```

Generated factories expose `public static <OriginalType> create()`. They preserve the original concrete component type, so existing annotations and behavior remain on that type. Source consumers need the component/plugin dependencies, not either generator library.

For a reusable component class extending the original type:

```java
var result = generator.export(component,
        JavaExportOptions.defaults("example.ui", "WelcomePanel").asComponent());
```

Use `withIds(PRESERVE_ALL)` for designs that refer to generated IDs in strings/scripts. Use `withModule("example.ui")` to emit a module descriptor containing discovered requires and the exported package. Review additional application/service-loader requirements; source type discovery does not infer an entire application runtime graph.

## Save and edit the design

```java
JavaDesign design = generator.capture(component, options);
JavaDesignIO.write(design, Path.of("welcome.design.json"));
JavaDesign loaded = JavaDesignIO.read(Path.of("welcome.design.json"));
var result = generator.generate(loaded, options);
```

JavaDesign is an internal capture model with optional persistence for tooling. Frontends can submit component JSON directly. Version 1 designs are immutable records. Constructors, setter calls, nested options, references, and declaration annotations are represented by structured values; explicit Java source configuration occupies its own field. Reading design JSON does not load component classes or execute constructors/snippets. Export does not decompile prior Java code or interpret rendered HTML.

## Contribute Java class code

Annotate the root component type with repeatable annotations from `com.jwebmp.java.generator.client.annotations`:

```java
@JavaImport("java.util.Locale")
@JavaField("private int visits;")
@JavaMethod("public String greeting() { return \"HELLO\".toLowerCase(Locale.ROOT); }")
@JavaBody("component.addAttribute(\"data-generated\", \"true\");")
public class WelcomeDefinition extends DivSimple<WelcomeDefinition> { }
```

Export with `options.asComponent()` for instance fields and methods on a reusable component. `@JavaClassAnnotation` adds an annotation declaration; `@JavaImplements` adds an interface; `@JavaModule` adds an explicit JPMS requirement. Declarations are read from the root class hierarchy, base first, in repeatable annotation order. Each contribution is copied verbatim with normalized LF line endings. Imports/interfaces/modules are qualified Java names; use fully qualified type names in snippets if imports collide. Snippet class annotations must include their `@` and field/method strings must contain complete declarations.

Alternatively pass an immutable `JavaClassConfiguration` alongside the component or JSON:

```java
var code = new JavaClassConfiguration(
    List.of(), List.of(), List.of(), // imports, annotation declarations, interfaces
    List.of("private int visits;"),
    List.of("public int visits() { return visits; }"),
    List.of("component.setText(\"Configured welcome\");"), // constructor/factory statements
    List.of()); // extra module requirements
var result = generator.exportJson(componentJson, options.asComponent(), code);
```

Caller configuration is appended after annotation contributions. Body statements run after all captured state calls, with `component` referring to the reconstructed root. In subclass mode, `this` refers to the generated component. In factory mode the body is in the static factory method, so use static class members. Snippets are explicit author-supplied code; component text, attributes and properties are always escaped literals. The generator does not compile or execute snippets automatically; compile the resulting sources as part of the consuming project.

## Add a mapping

Implement JavaTypeAdapter from the client module. Return a CONSTRUCT JavaValue with constructor arguments, declare constructor-managed fields in handledProperties(), and return extra mutations when needed. JavaCaptureContext.value() captures nested values; reference() refers to a component inside this design. Remaining fields are still checked.

Pass adapters explicitly through `new JavaGenerator(List.of(adapter))`, or publish the provider in **both** module-info.java (`provides JavaTypeAdapter with ...`) and META-INF/services/com.jwebmp.java.generator.client.spi.JavaTypeAdapter. Larger priority values win; ties are errors. Open serializable state packages to tools.jackson.databind, or handle those fields in an adapter. Core module opens do not need modification.

## File ownership

Default writes create files or accept identical content. A differing existing file is a conflict before any output is written. Choose ExistingFiles.OVERWRITE explicitly to regenerate owned output. Keep handwritten behavior in a separate class or take ownership of a one-time export. The library never commits or publishes files.

The CLI entrypoint is JavaGeneratorBootstrap. Use `--component-json component.json package.name ClassName output-source-root` for the frontend path, or `design.json package.name ClassName output-source-root` for a saved internal design. Both emit factories and run without bootstrapping GuicedEE. A zero-argument invocation is an explicit host bootstrap.
