# JWebMP Java Generator

Transforms frontend component JSON into JWebMP objects, reflects their structure, and emits readable Java factories or component subclasses. Existing object trees can also be exported directly. Generated source recreates component state and continues through the existing HTML/Angular pipeline without depending on the exporter.

Use `generator.exportJson(componentJson, options)` or `generator.export(component, options)`. Repeatable annotations and `JavaClassConfiguration` supply custom imports, annotations, interfaces, fields, methods, and body statements. The frontend supplies JWebMP JSON with `componentClass` on each node; it does not need to author a JavaDesign document.

Start with [the usage guide](GUIDES.md). The repository also contains [the contract](PACT.md), [rules](RULES.md), [implementation ownership](IMPLEMENTATION.md), [state mappings](docs/architecture/state-map.md), and [dependency map](docs/architecture/dependency-map.md).

Java 25+, Maven 4; module com.jwebmp.java.generator; artifact com.jwebmp.plugins:java-generator. Custom construction and behavior state use java-generator-client adapters. Export is explicit and performs no Git operations or automatic startup.
