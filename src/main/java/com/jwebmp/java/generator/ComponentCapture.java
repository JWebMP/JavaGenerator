package com.jwebmp.java.generator;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jwebmp.core.Component;
import com.jwebmp.core.base.ComponentBase;
import com.jwebmp.core.base.interfaces.IComponentHierarchyBase;
import com.jwebmp.java.generator.client.*;
import com.jwebmp.java.generator.client.model.*;
import com.jwebmp.java.generator.client.spi.*;
import tools.jackson.databind.introspect.AnnotatedField;

import java.lang.annotation.Annotation;
import java.lang.reflect.*;
import java.math.*;
import java.net.URI;
import java.time.*;
import java.time.Duration;
import java.time.Period;
import java.util.*;

/** Captures public reconstruction contracts, never invokes constructors or renders HTML. */
final class ComponentCapture implements JavaCaptureContext {
    private final List<JavaTypeAdapter> adapters;
    private final JavaExportOptions options;
    private final IdentityHashMap<Object, String> componentIds = new IdentityHashMap<>();
    private final IdentityHashMap<Object, Boolean> valueStack = new IdentityHashMap<>();
    private final List<IComponentHierarchyBase<?, ?>> referencedComponents = new ArrayList<>();
    private final IdentityHashMap<Object, JavaValue> ownedConstructions = new IdentityHashMap<>();
    private final IdentityHashMap<Object, JavaValue> receivers = new IdentityHashMap<>();
    private Object owner;

    ComponentCapture(List<JavaTypeAdapter> adapters, JavaExportOptions options) {
        this.adapters = adapters;
        this.options = options;
    }

    JavaDesign capture(IComponentHierarchyBase<?, ?> root) {
        index(root, "root", Collections.newSetFromMap(new IdentityHashMap<>()));
        ComponentDesign capturedRoot = node(root, "root");
        List<ComponentDesign> definitions = new ArrayList<>();
        for (int i = 0; i < referencedComponents.size(); i++)
            definitions.add(node(referencedComponents.get(i), "references[" + i + "]"));
        return new JavaDesign(
                JavaDesign.CURRENT_VERSION,
                capturedRoot,
                annotations(root.getClass()),
                definitions,
                JavaClassConfiguration.from(root.getClass()));
    }

    private void index(IComponentHierarchyBase<?, ?> component, String path, Set<Object> ancestors) {
        if (ancestors.contains(component)) throw fail(path, "A component hierarchy cycle cannot be exported");
        if (componentIds.containsKey(component)) throw fail(path, "A component appears under more than one parent");
        componentIds.put(component, "component" + componentIds.size());
        ancestors.add(component);
        int i = 0;
        for (Object child : children(component, path)) {
            if (!(child instanceof IComponentHierarchyBase<?, ?> hierarchy))
                throw fail(path + ".children[" + i + "]", "Child is not a component hierarchy");
            index(hierarchy, path + ".children[" + i++ + "]", ancestors);
        }
        ancestors.remove(component);
    }

    private ComponentDesign node(IComponentHierarchyBase<?, ?> component, String path) {
        Object previousOwner = owner;
        owner = component;
        try {
            JavaTypeAdapter adapter = adapter(component.getClass(), path);
            JavaValue construction = construction(component, adapter, path);
            List<JavaMutation> mutations = coreState(component, path);
            mutations.addAll(beanMutations(component, adapter == null ? Set.of() : adapter.handledProperties(), path));
            if (adapter != null) mutations.addAll(adapter.mutations(component, this, path));
            finishState(component, mutations, path);
            List<ComponentDesign> children = new ArrayList<>();
            int i = 0;
            for (Object child : children(component, path))
                children.add(node((IComponentHierarchyBase<?, ?>) child, path + ".children[" + i++ + "]"));
            return new ComponentDesign(componentIds.get(component), construction, mutations, children);
        } finally {
            owner = previousOwner;
        }
    }

    private JavaTypeAdapter adapter(Class<?> type, String path) {
        var matches = adapters.stream().filter(a -> a.supports(type)).toList();
        if (matches.size() > 1 && matches.get(0).priority() == matches.get(1).priority())
            throw fail(
                    path,
                    "Ambiguous adapters for " + type.getName() + " at priority "
                            + matches.getFirst().priority());
        return matches.isEmpty() ? null : matches.getFirst();
    }

    private JavaValue construction(Object source, JavaTypeAdapter adapter, String path) {
        if (ownedConstructions.containsKey(source)) return ownedConstructions.get(source);
        if (adapter != null)
            return Objects.requireNonNull(adapter.construction(source, this, path), "Adapter construction");
        Class<?> type = source.getClass();
        publicType(type, path);
        if (type == Component.class) {
            Component<?, ?, ?, ?, ?> component = (Component<?, ?, ?, ?, ?>) source;
            return JavaValue.construct(
                    type.getCanonicalName(),
                    value(component.getTag(), path + ".tag"),
                    value(component.getComponentType(), path + ".componentType"),
                    value(component.getInlineClosingTag(), path + ".inlineClosingTag"));
        }
        if (source instanceof ComponentBase<?> component) {
            try {
                type.getConstructor(com.jwebmp.core.base.servlets.enumarations.ComponentTypes.class);
                return JavaValue.construct(
                        type.getCanonicalName(), value(component.getComponentType(), path + ".componentType"));
            } catch (NoSuchMethodException ignored) {
            }
        }
        try {
            type.getConstructor();
            return JavaValue.construct(type.getCanonicalName());
        } catch (NoSuchMethodException ignored) {
        }
        if (owner != null && source != owner) {
            var candidates = Arrays.stream(type.getConstructors())
                    .filter(c -> c.getParameterCount() == 1 && c.getParameterTypes()[0].isInstance(owner))
                    .toList();
            if (candidates.size() == 1) return JavaValue.construct(type.getCanonicalName(), reference(owner, path));
        }
        throw fail(path, "No public reconstruction constructor for " + type.getName() + "; register a JavaTypeAdapter");
    }

    private List<JavaMutation> coreState(Object source, String path) {
        List<JavaMutation> result = new ArrayList<>();
        if (!(source instanceof ComponentBase<?>)) return result;
        // Lifecycle flags, request/page pointers, and generated identity are not design state.
        if (source instanceof IComponentHierarchyBase<?, ?>) result.add(JavaMutation.on("getChildren", "clear"));
        for (String accessor : List.of(
                "getThemes",
                "getCssReferences",
                "getJavascriptReferences",
                "getFeatures",
                "getEvents",
                "getQueries",
                "getVariables")) copyCollection(source, accessor, result, path);
        for (String property : List.of(
                "Text",
                "Tiny",
                "Tag",
                "ClosingTag",
                "NewLineForRawText",
                "NewLineForClosingTag",
                "RenderTextBeforeChildren",
                "RenderTag",
                "RenderChildren",
                "RenderIDAttribute",
                "InvertColonRender",
                "CssName",
                "Name",
                "Priority",
                "SortOrder",
                "RenderAfterLoad",
                "JavascriptRenderedElsewhere")) {
            Method getter = getter(source.getClass(), property);
            Method setter = setter(source.getClass(), "set" + property, getter == null ? null : getter.getReturnType());
            if (getter != null && setter != null) {
                String field = Character.toLowerCase(property.charAt(0)) + property.substring(1);
                Object propertyValue = existingField(source, field, path);
                if (propertyValue != null)
                    result.add(JavaMutation.call(setter.getName(), value(propertyValue, path + "." + property)));
                else if (!setter.getParameterTypes()[0].isPrimitive())
                    result.add(JavaMutation.call(
                            setter.getName(),
                            JavaValue.typedNull(getter.getReturnType().getCanonicalName())));
            }
        }
        Method renderIdGetter = method(source.getClass(), "isRenderIDAttibute");
        Method idGetter = getter(source.getClass(), "ID");
        Object attributes = existingField(source, "attributes", path);
        if (options.idPolicy() == JavaExportOptions.IdPolicy.PRESERVE_ALL && idGetter != null) {
            result.add(JavaMutation.call("setID", value(invoke(idGetter, source, path + ".id"), path + ".id")));
        } else if (attributes instanceof Map<?, ?> map && map.get("id") instanceof String explicitId) {
            result.add(JavaMutation.call("setID", value(explicitId, path + ".id")));
        }
        if (renderIdGetter != null)
            result.add(JavaMutation.call(
                    "setRenderIDAttribute",
                    value(invoke(renderIdGetter, source, path + ".renderId"), path + ".renderId")));
        Object css = existingField(source, "css", path);
        if (css != null) {
            result.add(JavaMutation.call("setCss", value(css, path + ".css")));
        }
        copyMap(source, "getCssTypeHashMap", result, path);
        Method componentGetter = getter(source.getClass(), "Component");
        if (componentGetter != null) {
            Object component = invoke(componentGetter, source, path + ".component");
            if (component != null)
                result.add(JavaMutation.call("setComponent", reference(component, path + ".component")));
        }
        return result;
    }

    private void finishState(Object source, List<JavaMutation> result, String path) {
        if (!(source instanceof ComponentBase<?>)) return;
        // Setters may add/remove attributes or classes. Restore the captured collections last.
        for (String accessor : List.of(
                "getAttributes", "getStyles", "getOverrideAttributes", "getOption", "getProperties", "getJsonObjects"))
            copyMap(source, accessor, result, path);
        copyCollection(source, "getClasses", result, path);
    }

    private void copyMap(Object source, String accessor, List<JavaMutation> target, String path) {
        Method getter = method(source.getClass(), accessor);
        if (getter == null) return;
        String field = switch (accessor) {
            case "getOption" -> "options";
            default -> Character.toLowerCase(accessor.charAt(3)) + accessor.substring(4);
        };
        Object map = existingField(source, field, path);
        if (map == null) {
            target.add(JavaMutation.on(accessor, "clear"));
            return;
        }
        if (!(map instanceof Map<?, ?> entries)) return;
        target.add(JavaMutation.on(accessor, "clear"));
        for (var entry : sortedEntries(entries))
            target.add(JavaMutation.on(
                    accessor,
                    "put",
                    value(entry.getKey(), path + "." + accessor + ".key"),
                    value(entry.getValue(), path + "." + accessor + "[" + entry.getKey() + "]")));
    }

    private void copyCollection(Object source, String accessor, List<JavaMutation> target, String path) {
        Method getter = method(source.getClass(), accessor);
        if (getter == null) return;
        String field = Character.toLowerCase(accessor.charAt(3)) + accessor.substring(4);
        Object collection = existingField(source, field, path);
        if (collection == null) {
            target.add(JavaMutation.on(accessor, "clear"));
            return;
        }
        if (!(collection instanceof Collection<?> values)) return;
        target.add(JavaMutation.on(accessor, "clear"));
        int i = 0;
        String adder = switch (accessor) {
            case "getEvents" -> "addEvent";
            case "getFeatures" -> "addFeature";
            case "getThemes" -> "addTheme";
            case "getClasses" -> "addClass";
            case "getCssReferences" -> "addCssReference";
            case "getJavascriptReferences" -> "addJavaScriptReference";
            default -> null;
        };
        for (Object item : ordered(values)) {
            JavaValue captured = value(item, path + "." + accessor + "[" + i++ + "]");
            target.add(adder == null ? JavaMutation.on(accessor, "add", captured) : JavaMutation.call(adder, captured));
        }
    }

    private List<JavaMutation> beanMutations(Object source, Set<String> handled, String path) {
        List<JavaMutation> result = new ArrayList<>();
        for (Field field : beanFields(source.getClass())) {
            JsonIgnore ignore = field.getAnnotation(JsonIgnore.class);
            if (handled.contains(field.getName()) || (ignore != null && ignore.value())) continue;
            String name = field.getName();
            if (field.getDeclaringClass().getName().equals("com.jwebmp.core.Page") && name.equals("pageInitialized"))
                continue;
            String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            Method getter = getter(source.getClass(), capitalized);
            Object fieldValue = readField(field, source, path + "." + name);
            Method setter = setter(source.getClass(), "set" + capitalized, field.getType());
            if (setter != null)
                result.add(JavaMutation.call(
                        setter.getName(),
                        fieldValue == null
                                ? JavaValue.typedNull(field.getType().getCanonicalName())
                                : value(fieldValue, path + "." + name)));
            else if (fieldValue instanceof Map<?, ?> map) {
                if (getter == null)
                    throw fail(path + "." + name, "Collection has no public accessor; register a JavaTypeAdapter");
                result.add(JavaMutation.on(getter.getName(), "clear"));
                for (var entry : sortedEntries(map))
                    result.add(JavaMutation.on(
                            getter.getName(),
                            "put",
                            value(entry.getKey(), path),
                            value(entry.getValue(), path + "." + name)));
            } else if (fieldValue instanceof Collection<?> collection) {
                if (getter == null)
                    throw fail(path + "." + name, "Collection has no public accessor; register a JavaTypeAdapter");
                result.add(JavaMutation.on(getter.getName(), "clear"));
                for (Object item : ordered(collection))
                    result.add(JavaMutation.on(getter.getName(), "add", value(item, path + "." + name)));
            } else if (fieldValue instanceof IComponentHierarchyBase<?, ?> && getter != null) {
                JavaValue receiver = componentIds.containsKey(source)
                        ? JavaValue.reference(componentIds.get(source))
                        : receivers.get(source);
                if (receiver == null)
                    throw fail(
                            path + "." + name, "Constructor-owned component needs a stable owner accessor or adapter");
                receiver = CoreTypeAdapter.prepareOwnedReceiver(source, name, receiver);
                JavaValue owned =
                        JavaValue.accessor(fieldValue.getClass().getCanonicalName(), receiver, getter.getName());
                JavaValue previous = ownedConstructions.putIfAbsent(fieldValue, owned);
                if (previous != null && !previous.equals(owned))
                    throw fail(path + "." + name, "Conflicting ownership accessors for a component");
                reference(fieldValue, path + "." + name);
            } else if (fieldValue != null || field.getType().isPrimitive())
                throw fail(
                        path + "." + name,
                        "State has no public setter; register a JavaTypeAdapter for "
                                + source.getClass().getName());
        }
        return result;
    }

    @Override
    public JavaValue reference(Object component, String path) {
        String id = componentIds.get(component);
        if (id == null) {
            if (!(component instanceof IComponentHierarchyBase<?, ?> hierarchy))
                throw fail(path, "Not a component reference");
            index(hierarchy, path, Collections.newSetFromMap(new IdentityHashMap<>()));
            referencedComponents.add(hierarchy);
            id = componentIds.get(component);
        }
        return JavaValue.reference(id);
    }

    @Override
    public Object field(Object source, String name, String path) {
        for (Class<?> type = source.getClass(); type != null; type = type.getSuperclass()) {
            try {
                return readField(type.getDeclaredField(name), source, path);
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw fail(path, "No field named " + name + " on " + source.getClass().getName());
    }

    @Override
    public JavaValue value(Object source, String path) {
        if (source == null) return JavaValue.nil();
        if (source instanceof IComponentHierarchyBase<?, ?>) return reference(source, path);
        if (source instanceof String string) return JavaValue.string(string);
        if (source instanceof Boolean bool) return JavaValue.bool(bool);
        if (source instanceof Byte) return JavaValue.scalar(JavaValue.Kind.BYTE, source.toString());
        if (source instanceof Short) return JavaValue.scalar(JavaValue.Kind.SHORT, source.toString());
        if (source instanceof Integer) return JavaValue.scalar(JavaValue.Kind.INTEGER, source.toString());
        if (source instanceof Long) return JavaValue.scalar(JavaValue.Kind.LONG, source.toString());
        if (source instanceof Float) return JavaValue.scalar(JavaValue.Kind.FLOAT, source.toString());
        if (source instanceof Double) return JavaValue.scalar(JavaValue.Kind.DOUBLE, source.toString());
        if (source instanceof Character character)
            return JavaValue.scalar(JavaValue.Kind.CHARACTER, character.toString());
        if (source instanceof Enum<?> enumeration)
            return new JavaValue(
                    JavaValue.Kind.ENUM,
                    enumeration.getDeclaringClass().getCanonicalName(),
                    enumeration.name(),
                    null,
                    null,
                    null);
        if (source instanceof Class<?> type)
            return new JavaValue(JavaValue.Kind.CLASS, type.getCanonicalName(), null, null, null, null);
        if (source instanceof Annotation annotation) {
            List<JavaValue.Entry> members = new ArrayList<>();
            for (Method member : Arrays.stream(annotation.annotationType().getDeclaredMethods())
                    .sorted(Comparator.comparing(Method::getName))
                    .toList())
                members.add(new JavaValue.Entry(
                        JavaValue.string(member.getName()),
                        value(
                                invoke(member, annotation, path + "." + member.getName()),
                                path + "." + member.getName())));
            return new JavaValue(
                    JavaValue.Kind.ANNOTATION,
                    annotation.annotationType().getCanonicalName(),
                    null,
                    null,
                    members,
                    null);
        }
        if (source instanceof BigDecimal || source instanceof BigInteger)
            return JavaValue.construct(source.getClass().getCanonicalName(), JavaValue.string(source.toString()));
        if (source instanceof UUID)
            return JavaValue.staticCall("java.util.UUID", "fromString", JavaValue.string(source.toString()));
        if (source instanceof URI)
            return JavaValue.staticCall("java.net.URI", "create", JavaValue.string(source.toString()));
        if (source instanceof ZoneOffset)
            return JavaValue.staticCall("java.time.ZoneOffset", "of", JavaValue.string(source.toString()));
        if (source instanceof ZoneId)
            return JavaValue.staticCall("java.time.ZoneId", "of", JavaValue.string(source.toString()));
        if (source instanceof Instant
                || source instanceof LocalDate
                || source instanceof LocalTime
                || source instanceof LocalDateTime
                || source instanceof OffsetTime
                || source instanceof OffsetDateTime
                || source instanceof ZonedDateTime
                || source instanceof Year
                || source instanceof YearMonth
                || source instanceof MonthDay
                || source instanceof Duration
                || source instanceof Period)
            return JavaValue.staticCall(
                    source.getClass().getCanonicalName(), "parse", JavaValue.string(source.toString()));
        if (source.getClass() == Date.class)
            return JavaValue.construct("java.util.Date", value(((Date) source).getTime(), path));
        if (source instanceof StringBuilder || source instanceof StringBuffer)
            return JavaValue.construct(source.getClass().getCanonicalName(), JavaValue.string(source.toString()));
        if (valueStack.put(source, Boolean.TRUE) != null)
            throw fail(path, "Cyclic non-component value; provide an adapter or remove the cycle");
        try {
            Class<?> type = source.getClass();
            JavaTypeAdapter adapter = adapter(type, path);
            if (adapter == null && type.isArray()) {
                List<JavaValue> elements = new ArrayList<>();
                for (int i = 0; i < Array.getLength(source); i++)
                    elements.add(value(Array.get(source, i), path + "[" + i + "]"));
                return JavaValue.sequence(
                        JavaValue.Kind.ARRAY, type.getComponentType().getCanonicalName(), elements);
            }
            if (adapter == null && source instanceof Map<?, ?> map) {
                if (map instanceof SortedMap<?, ?> sorted && sorted.comparator() != null)
                    throw fail(path, "A sorted map with a custom comparator requires an adapter");
                List<JavaValue.Entry> entries = new ArrayList<>();
                for (var entry : sortedEntries(map))
                    entries.add(new JavaValue.Entry(
                            value(entry.getKey(), path + ".key"), value(entry.getValue(), path + ".value")));
                return new JavaValue(
                        JavaValue.Kind.MAP,
                        map instanceof SortedMap<?, ?> ? "java.util.TreeMap" : null,
                        null,
                        null,
                        entries,
                        null);
            }
            if (adapter == null && source instanceof Collection<?> collection) {
                if (collection instanceof SortedSet<?> sorted && sorted.comparator() != null)
                    throw fail(path, "A sorted set with a custom comparator requires an adapter");
                List<JavaValue> elements = new ArrayList<>();
                int i = 0;
                for (Object item : ordered(collection)) elements.add(value(item, path + "[" + i++ + "]"));
                String collectionType = collection instanceof SortedSet<?>
                        ? "java.util.TreeSet"
                        : collection instanceof LinkedList<?> ? "java.util.LinkedList" : null;
                return JavaValue.sequence(
                        source instanceof Set<?> ? JavaValue.Kind.SET : JavaValue.Kind.LIST, collectionType, elements);
            }
            if (adapter == null && type.isRecord()) {
                publicType(type, path);
                List<JavaValue> args = new ArrayList<>();
                for (RecordComponent field : type.getRecordComponents())
                    args.add(value(
                            invoke(field.getAccessor(), source, path + "." + field.getName()),
                            path + "." + field.getName()));
                return JavaValue.object(type.getCanonicalName(), args, List.of());
            }
            JavaValue constructor = construction(source, adapter, path);
            if (constructor.kind() == JavaValue.Kind.ACCESSOR) receivers.put(source, constructor);
            List<JavaMutation> mutations = coreState(source, path);
            mutations.addAll(beanMutations(source, adapter == null ? Set.of() : adapter.handledProperties(), path));
            if (adapter != null) mutations.addAll(adapter.mutations(source, this, path));
            finishState(source, mutations, path);
            mutations.addAll(0, constructor.mutations());
            return new JavaValue(
                    constructor.kind(),
                    constructor.type(),
                    constructor.text(),
                    constructor.values(),
                    constructor.entries(),
                    mutations);
        } finally {
            valueStack.remove(source);
        }
    }

    private List<JavaAnnotation> annotations(Class<?> type) {
        List<JavaAnnotation> result = new ArrayList<>();
        for (Annotation annotation : type.getDeclaredAnnotations()) {
            // Angular metadata remains metadata, not an implementation of arbitrary Java methods.
            if (!annotation.annotationType().getName().startsWith("com.jwebmp.core.base.angular.client.annotations."))
                continue;
            Map<String, JavaValue> members = new TreeMap<>();
            for (Method member : annotation.annotationType().getDeclaredMethods()) {
                Object memberValue = invoke(member, annotation, "annotations." + member.getName());
                members.put(member.getName(), value(memberValue, "annotations." + member.getName()));
            }
            result.add(new JavaAnnotation(annotation.annotationType().getCanonicalName(), members));
        }
        return result.stream()
                .sorted(Comparator.comparing(JavaAnnotation::type))
                .toList();
    }

    private static Object readField(Field field, Object source, String path) {
        try {
            // JWebMP already opens its serializable state to Jackson. Use that existing JPMS boundary,
            // without invoking lazy getters, serializing whole trees, or widening core module opens.
            AnnotatedField accessor = new AnnotatedField(null, field, null);
            accessor.fixAccess(true);
            return accessor.getValue(source);
        } catch (RuntimeException e) {
            throw new JavaExportException(
                    path,
                    "Cannot inspect state; open " + field.getDeclaringClass().getPackageName()
                            + " to tools.jackson.databind or provide a JavaTypeAdapter that handles this field",
                    e);
        }
    }

    private static Object existingField(Object source, String name, String path) {
        for (Class<?> type = source.getClass(); type != null; type = type.getSuperclass()) {
            try {
                return readField(type.getDeclaredField(name), source, path + "." + name);
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static List<?> children(IComponentHierarchyBase<?, ?> source, String path) {
        if (source instanceof ComponentBase<?>) {
            Object children = existingField(source, "children", path);
            return children == null ? List.of() : (List<?>) children;
        }
        return source.getChildren();
    }

    private static List<Field> beanFields(Class<?> type) {
        Map<String, Field> fields = new TreeMap<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            if (current.getName().startsWith("com.jwebmp.core.base.Component")) continue;
            for (Field field : current.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())
                        && !Modifier.isTransient(field.getModifiers())
                        && !field.isSynthetic()) fields.putIfAbsent(field.getName(), field);
            }
        }
        return List.copyOf(fields.values());
    }

    private static List<? extends Map.Entry<?, ?>> sortedEntries(Map<?, ?> map) {
        var entries = new ArrayList<>(map.entrySet());
        if (!(map instanceof LinkedHashMap<?, ?>) && !(map instanceof SortedMap<?, ?>))
            entries.sort(Comparator.comparing(entry -> scalarOrder(entry.getKey())));
        return entries;
    }

    private static Collection<?> ordered(Collection<?> values) {
        if (values instanceof Set<?> && !(values instanceof LinkedHashSet<?>) && !(values instanceof SortedSet<?>)) {
            var sorted = new ArrayList<>(values);
            sorted.sort(Comparator.comparing(ComponentCapture::scalarOrder));
            return sorted;
        }
        return values;
    }

    private static String scalarOrder(Object value) {
        if (value == null) return "";
        if (value instanceof String
                || value instanceof Number
                || value instanceof Boolean
                || value instanceof Character
                || value instanceof Enum<?>) return value.getClass().getName() + ":" + value;
        throw fail("collection", "Unordered collections with complex keys/items need an ordered collection or adapter");
    }

    private static Method getter(Class<?> type, String property) {
        Method get = method(type, "get" + property);
        if (get == null && property.endsWith("Meta"))
            get = method(type, "get" + property.substring(0, property.length() - 4));
        return get != null ? get : method(type, "is" + property);
    }

    private static Method method(Class<?> type, String name) {
        try {
            return type.getMethod(name);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static Method setter(Class<?> type, String name, Class<?> parameter) {
        if (parameter == null) return null;
        try {
            return type.getMethod(name, parameter);
        } catch (NoSuchMethodException ignored) {
        }
        return Arrays.stream(type.getMethods())
                .filter(m -> m.getName().equals(name)
                        && m.getParameterCount() == 1
                        && !m.isBridge()
                        && boxed(m.getParameterTypes()[0]).isAssignableFrom(boxed(parameter)))
                .sorted(Comparator.comparing(Method::toGenericString))
                .findFirst()
                .orElse(null);
    }

    private static Class<?> boxed(Class<?> type) {
        if (!type.isPrimitive()) return type;
        return Map.<Class<?>, Class<?>>of(
                        boolean.class,
                        Boolean.class,
                        byte.class,
                        Byte.class,
                        short.class,
                        Short.class,
                        int.class,
                        Integer.class,
                        long.class,
                        Long.class,
                        float.class,
                        Float.class,
                        double.class,
                        Double.class,
                        char.class,
                        Character.class)
                .getOrDefault(type, type);
    }

    private static Object invoke(Method method, Object source, String path) {
        if (method == null) throw fail(path, "No public state accessor");
        try {
            return method.invoke(source);
        } catch (ReflectiveOperationException e) {
            throw new JavaExportException(path, "Cannot read " + method.getName(), e);
        }
    }

    static void publicType(Class<?> type, String path) {
        for (Class<?> current = type; current != null; current = current.getEnclosingClass())
            if (!Modifier.isPublic(current.getModifiers()) || current.getCanonicalName() == null)
                throw fail(path, "Exported types must be public named classes: " + type.getName());
    }

    private static JavaExportException fail(String path, String message) {
        return new JavaExportException(path, message);
    }
}
