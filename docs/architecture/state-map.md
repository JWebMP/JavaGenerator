# Component state mapping

| Input | Java reconstruction | Policy |
| --- | --- | --- |
| Concrete component type | Constructor / custom adapter | Preserve; no generic HTML fallback |
| Ordered children | Clear defaults, then add(child) | Identity indexed before capture |
| Attributes, inline styles, overrides, HTML options | Accessor clear()/put(key, value) | Preserve complete collection |
| Classes | getClasses().clear(), addClass(value) | Preserve ordered set |
| Explicit / all IDs | setID(value) | EXPLICIT_ONLY default; PRESERVE_ALL optional |
| Text, tiny, tag and render flags | Corresponding public setter | Preserve authored rendering state |
| Properties / JSON objects | Map calls and structured nested values | Preserve values and component references |
| CSS name, CSS object, pseudo-type CSS map | setCssName(), setCss(), map calls | Typed CSS reconstruction |
| CSS / JavaScript references and themes | Clear/add typed values | Custom construction mappings where required |
| Features / events | Clear defaults, addFeature()/addEvent() with named objects constructed with owner where applicable | Behavior implementation remains in original library |
| Feature name, priority, order, scripts, variables | Public setters and collection calls | Preserve existing declarations |
| Plugin fields | Public setter, mutable collection accessor, record constructor | Adapter required for other state |
| Angular declaration annotations | Source annotation on subclass | Original concrete types retain annotations in factories |
| Getter-owned components and page metadata | Public getter/accessor, initialize where needed, then mutations | Reuse owned instances |
| Components held in plugin fields/options | Additional indexed component definitions | Preserve identity outside the child tree |
| Java source annotations / caller configuration | Class annotations, implements, fields, methods, final body statements | Explicit code; component literals remain escaped |
| Lifecycle flags, page/parent pointers, transient/static/synthetic/JsonIgnore state | Excluded / established by hierarchy add() | Not portable design state |
| Runtime business logic, loops, queries, original source formatting | Original named type / separately authored code | Never inferred from object snapshots |

Value mappings cover nulls, strings/chars, booleans, integral/floating values including NaN/infinity, enums/classes, arrays, lists, sets, maps, public records and reconstructible beans, UUID/URI, supported java.time parse values, BigInteger/BigDecimal, and StringBuilder/StringBuffer. Component references preserve identity. Repeated non-component mutable values are captured as value snapshots; use a custom mapping when shared identity itself is meaningful.
