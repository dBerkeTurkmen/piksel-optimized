package com.pikselblok.pikselagent.packets;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Accessible instance fields per class, superclass fields first. Cached in a ClassValue because the same few hundred
 * packet classes are reflected thousands of times per second; ClassValue is thread-safe and lets classes unload.
 */
final class ReflectedFieldCache {
    private static final ClassValue<List<Field>> INSTANCE_FIELDS_BY_CLASS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            return collectInstanceFields(type);
        }
    };

    private ReflectedFieldCache() {}

    static List<Field> instanceFieldsOf(Class<?> type) {
        return INSTANCE_FIELDS_BY_CLASS.get(type);
    }

    private static List<Field> collectInstanceFields(Class<?> type) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> current = type;
                current != null && current != Object.class && current != Record.class && current != Enum.class;
                current = current.getSuperclass()) {
            hierarchy.addFirst(current);
        }
        List<Field> fields = new ArrayList<>();
        for (Class<?> current : hierarchy) {
            for (Field field : current.getDeclaredFields()) {
                // trySetAccessible fails only for classes in named modules that do not open their package.
                if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic() && field.trySetAccessible()) {
                    fields.add(field);
                }
            }
        }
        return List.copyOf(fields);
    }
}
