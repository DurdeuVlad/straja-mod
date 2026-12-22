package com.dwurdy.straja.adapter.out.persistence;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * Copies a store aggregate the way a JSON round trip would, without the text.
 * Repositories hand out copies, so a caller that changes its copy and then
 * decides not to write it changes nothing.
 */
final class DeepCopy {
    private static final ClassValue<Shape> SHAPES = new ClassValue<>() {
        @Override protected Shape computeValue(Class<?> type) {
            return Shape.of(type);
        }
    };

    private DeepCopy() {}

    /** @param fallback copies values of types this class does not take apart */
    @SuppressWarnings("unchecked")
    static <T> T of(T value, UnaryOperator<Object> fallback) {
        return (T) copy(value, fallback);
    }

    private static Object copy(Object value, UnaryOperator<Object> fallback) {
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean
                || value instanceof Character || value instanceof Enum<?> || value instanceof java.util.UUID) {
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = value instanceof SortedMap<?, ?> ? new TreeMap<>() : new LinkedHashMap<>();
            for (var entry : map.entrySet()) copy.put(entry.getKey(), copy(entry.getValue(), fallback));
            return copy;
        }
        if (value instanceof Set<?> set) return copyInto(set, new LinkedHashSet<>(), fallback);
        if (value instanceof List<?> list) return copyInto(list, new ArrayList<>(list.size()), fallback);
        if (value.getClass().isArray()) {
            int length = Array.getLength(value);
            Object copy = Array.newInstance(value.getClass().getComponentType(), length);
            for (int i = 0; i < length; i++) Array.set(copy, i, copy(Array.get(value, i), fallback));
            return copy;
        }
        Shape shape = SHAPES.get(value.getClass());
        if (shape.create == null) return fallback.apply(value);
        try {
            Object copy = shape.create.newInstance();
            for (Field field : shape.fields) field.set(copy, copy(field.get(value), fallback));
            return copy;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("cannot copy " + value.getClass().getName(), error);
        }
    }

    private static Object copyInto(Collection<?> from, Collection<Object> to, UnaryOperator<Object> fallback) {
        for (Object item : from) to.add(copy(item, fallback));
        return to;
    }

    private record Shape(Constructor<?> create, Field[] fields) {
        static Shape of(Class<?> type) {
            try {
                Constructor<?> create = type.getDeclaredConstructor();
                create.setAccessible(true);
                List<Field> fields = new ArrayList<>();
                for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                    for (Field field : c.getDeclaredFields()) {
                        if ((field.getModifiers() & (Modifier.STATIC | Modifier.TRANSIENT)) != 0) continue;
                        if (Modifier.isFinal(field.getModifiers())) return new Shape(null, null);
                        field.setAccessible(true);
                        fields.add(field);
                    }
                }
                return new Shape(create, fields.toArray(Field[]::new));
            } catch (NoSuchMethodException | RuntimeException noSimpleShape) {
                return new Shape(null, null);
            }
        }
    }
}
