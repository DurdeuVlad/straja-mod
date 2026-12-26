package com.dwurdy.straja.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwurdy.straja.domain.model.Fine;
import com.dwurdy.straja.domain.model.FineStore;
import com.dwurdy.straja.support.MemoryStore;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Stores keep live objects; what callers see must equal a trip through the saved text. */
class StoreRoundTripTest {

    /** Every repository in {@link SavedStores}, opened on {@code access} so each asks for its store. */
    static List<JsonBackedStore> repositories(StoreAccess access) {
        var all = new ArrayList<JsonBackedStore>();
        for (Class<?> type : SavedStores.class.getDeclaredClasses()) {
            if (!JsonBackedStore.class.isAssignableFrom(type)) continue;
            try {
                JsonBackedStore repository;
                try {
                    repository = (JsonBackedStore) type.getConstructor(StoreAccess.class).newInstance(access);
                } catch (NoSuchMethodException retentionToo) {
                    repository = (JsonBackedStore) type.getConstructor(StoreAccess.class,
                                    java.util.function.IntSupplier.class)
                            .newInstance(access, (java.util.function.IntSupplier) () -> 500);
                }
                repository.store();
                all.add(repository);
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(type.getName(), error);
            }
        }
        return all;
    }

    @Test
    void aCopyEqualsTheSavedTextForEveryStore() throws Exception {
        int checked = 0;
        for (JsonBackedStore repository : repositories(name -> new MemoryStore())) {
            Method read = java.util.Arrays.stream(repository.getClass().getDeclaredMethods())
                    .filter(m -> List.of("read", "entries").contains(m.getName())
                            && m.getParameterCount() == 0 && !m.isBridge())
                    .findFirst().orElseThrow(() -> new AssertionError(repository.getClass().getName()));
            var random = new Random(7);
            for (int round = 0; round < 5; round++) {
                Object value = fill(read.getGenericReturnType(), random, 0);
                String text = JsonBackedStore.GSON.toJson(value);
                Object copy = JsonBackedStore.copy(value);
                assertNotSame(value, copy);
                assertEquals(text, JsonBackedStore.GSON.toJson(copy), repository.getClass().getSimpleName());
                Object reread = JsonBackedStore.GSON.fromJson(text, read.getGenericReturnType());
                assertEquals(JsonBackedStore.GSON.toJson(reread), text, repository.getClass().getSimpleName());
            }
            checked++;
        }
        assertTrue(checked > 40, "stores checked: " + checked);
    }

    @Test
    void aReaderCannotChangeTheStoreWithoutWriting() {
        var fines = new SavedStores.Fines(shared(new MemoryStore()));
        var store = new FineStore();
        store.fines.add(new Fine());
        store.fines.get(0).id = "F1";
        fines.write(store);
        store.fines.get(0).id = "changed after the write";
        assertEquals("F1", fines.read().fines.get(0).id);
        fines.read().fines.get(0).id = "changed by a reader";
        fines.read().fines.clear();
        assertEquals("F1", fines.read().fines.get(0).id);
    }

    @Test
    void theSavedTextAlwaysIncludesTheLastWrite() {
        var memory = new MemoryStore();
        var fines = new SavedStores.Fines(shared(memory));
        var store = new FineStore();
        store.fines.add(new Fine());
        store.fines.get(0).id = "F1";
        fines.write(store);
        assertTrue(memory.raw().get("json").contains("\"F1\""));

        store.fines.get(0).id = "F2";
        fines.write(store);
        assertFalse(memory.get("json").contains("\"F1\""));
        assertEquals("F2", new SavedStores.Fines(shared(memory)).read().fines.get(0).id);

        // An edited save is read back, not hidden behind the live object.
        memory.raw().put("json", memory.raw().get("json").replace("F2", "F3"));
        assertEquals("F3", fines.read().fines.get(0).id);
    }

    private static StoreAccess shared(MemoryStore store) {
        return name -> store;
    }

    private static Object fill(Type type, Random random, int depth) throws Exception {
        if (type instanceof ParameterizedType generic) {
            Class<?> raw = (Class<?>) generic.getRawType();
            Type[] arguments = generic.getActualTypeArguments();
            int size = depth > 4 ? 0 : 1 + random.nextInt(2);
            if (Map.class.isAssignableFrom(raw)) {
                Map<Object, Object> map = new LinkedHashMap<>();
                for (int i = 0; i < size; i++) {
                    map.put(fill(arguments[0], random, depth + 1), fill(arguments[1], random, depth + 1));
                }
                return map;
            }
            var items = Set.class.isAssignableFrom(raw) ? new LinkedHashSet<>() : new ArrayList<>();
            for (int i = 0; i < size; i++) items.add(fill(arguments[0], random, depth + 1));
            return items;
        }
        Class<?> raw = (Class<?>) type;
        if (raw == String.class) return "ș" + random.nextInt(1000);
        if (raw == int.class || raw == Integer.class) return random.nextInt();
        if (raw == long.class || raw == Long.class) return random.nextLong();
        if (raw == double.class || raw == Double.class) return random.nextDouble();
        if (raw == float.class || raw == Float.class) return random.nextFloat();
        if (raw == boolean.class || raw == Boolean.class) return random.nextBoolean();
        if (raw == java.util.UUID.class) return new java.util.UUID(random.nextLong(), random.nextLong());
        if (raw.isEnum()) return raw.getEnumConstants()[random.nextInt(raw.getEnumConstants().length)];
        if (raw.isRecord()) {
            var parts = raw.getRecordComponents();
            Object[] values = new Object[parts.length];
            Class<?>[] types = new Class<?>[parts.length];
            for (int i = 0; i < parts.length; i++) {
                types[i] = parts[i].getType();
                values[i] = fill(parts[i].getGenericType(), random, depth + 1);
            }
            var create = raw.getDeclaredConstructor(types);
            create.setAccessible(true);
            return create.newInstance(values);
        }
        var create = raw.getDeclaredConstructor();
        create.setAccessible(true);
        Object value = create.newInstance();
        for (Class<?> c = raw; c != Object.class; c = c.getSuperclass()) {
            for (var field : c.getDeclaredFields()) {
                if ((field.getModifiers() & (Modifier.STATIC | Modifier.TRANSIENT | Modifier.FINAL)) != 0) continue;
                field.setAccessible(true);
                field.set(value, fill(field.getGenericType(), random, depth + 1));
            }
        }
        return value;
    }
}
