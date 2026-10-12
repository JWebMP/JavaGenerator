# Implementation

| Responsibility | Owner |
| --- | --- |
| Portable design, values, mutations, annotations | java-generator-client/model |
| Options, result, exception, exporter contract | java-generator-client |
| Constructor/state extension contract | java-generator-client/spi |
| Capture existing component fields and relationships | ComponentCapture |
| Reference validation, dependency ordering, Java emission | JavaSourceWriter |
| Stateless public facade and adapter discovery | JavaGenerator |
| Component JSON reconstruction through the existing JWebMP reader | JavaComponentIO |
| Explicit class source contributions and repeatable annotations | java-generator-client / annotations |
| Versioned JSON document persistence | JavaDesignIO |
| Conflict-checked output writing | JavaExportFiles |
| Explicit CLI / optional GuicedEE startup | JavaGeneratorBootstrap |

Capture indexes hierarchy nodes by identity before reading state. It keeps parent/page pointers outside the design and turns references to in-tree components into symbolic IDs. Private state is read through Jackson AnnotatedField, using the opens already provided for serialization; public setters/accessors form the emitted reconstruction contract. Built-in mappings cover core state; adapters and automatic bean/record capture cover plugin state.

Emission first validates all references, then orders constructor dependencies, allocates component objects, clears constructor children, attaches declared children, and restores state. Nested values use local variables when they require multiple calls. Import collisions use qualified names. No exporter helper calls occur in generated source.

Getter-owned components use ACCESSOR values; PageOptions mappings initialize lazy metadata before obtaining those objects. Referenced components outside the child tree share the same identity index. Class contributions are captured from repeatable Java source annotations on the root hierarchy, then merged with explicit caller configuration. Snippet bodies run after state restoration and use the local alias component for the root. Snippets are emitted, never executed by the generator.

The modules are registered in DevSuite's jwebmp reactor and JWebMP BOM. Main/test JPMS packages remain separate; tests open only their own test packages. JavaSourceExporter is registered for module-path and classpath discovery. Adapter services are optional.

Validation lives in DesignContractTest and JavaGeneratorTest. The latter compiles sources with the JDK JavaCompiler and instantiates them in an isolated loader. Its fixtures cover nested HTML, collections/literals, deterministic IDs, constructor defaults, WebAwesome, Angular control flow/annotations, adapters, references, invalid designs, concurrency, and output conflicts. Application-specific constructors/handlers still require host acceptance.
