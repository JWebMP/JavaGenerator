# Java Generator contract

Export a JWebMP design into ordinary Java files suitable for review, version control, compilation, and continued HTML/Angular generation. Generated Java must reconstruct the declared design without depending on this exporter.

The primary path is component JSON → JWebMP objects → reflected construction/state calls → Java files. Existing object trees are also valid inputs. JavaDesign is the internal versioned capture model, optionally persisted for tooling. Explicit Java annotations/configuration add class members and body statements. Original loops, queries, conditions, and method bodies remain named dependencies unless their source is explicitly contributed.

Success means generated source compiles, reconstructed component state agrees with the design, supported rendering agrees, repeated generation is deterministic, and unsupported state fails with its path before writing. JSON reconstruction registers the existing JWebMP Jackson module on the shared mapper and invokes component constructors, without starting GuicedEE. Export does not write files, perform Git operations, or execute contributed snippets. File output is explicit.

Keep component hierarchy generics intact. Do not commit, revert, or run Maven clean when working on this repository.

Documentation: [rules](RULES.md), [guide](GUIDES.md), [implementation](IMPLEMENTATION.md), [glossary](GLOSSARY.md), [state mapping](docs/architecture/state-map.md), [dependency map](docs/architecture/dependency-map.md).
