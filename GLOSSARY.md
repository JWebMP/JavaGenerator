# Terms

| Term | Meaning |
| --- | --- |
| Component hierarchy | Ordered, single-parent tree of existing JWebMP components |
| Design | Versioned, editable reconstruction document; retains declared state and intent supplied by its author |
| Component JSON | Existing JWebMP input with concrete componentClass discriminators; frontend entrypoint |
| Java class configuration | Explicit imports, declarations and body statements merged with annotated contributions |
| Construction | Structured Java constructor or owner accessor and arguments |
| Mutation | Public method call, optionally reached through zero-argument accessors |
| Adapter | Trusted plugin mapping for constructors or state without a standard reconstruction contract |
| Component reference | Symbolic reference preserving identity of a component in the exported tree |
| Factory output | A Java class with a static create() method returning the original concrete type |
| Subclass output | A generated component extending the original root type |
| Explicit ID | ID exposed through the component's id attribute; retained by the default policy |
| Generated ID | Framework identity assigned during construction; optional snapshot state |
