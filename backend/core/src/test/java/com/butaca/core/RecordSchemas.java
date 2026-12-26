package com.butaca.core;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.Schema;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * Marks the fields of a record as required, unless they are {@link Nullable}.
 *
 * <p>It also rejects two records with the same name. The document has one schema per name, so one of
 * them would silently take the place of the other.
 */
class RecordSchemas implements ModelConverter {

    private final Map<String, Class<?>> records = new ConcurrentHashMap<>();

    @Override
    @SuppressWarnings("rawtypes") // The interface is declared like this
    public @Nullable Schema resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> next) {
        Schema<?> schema = next.hasNext() ? next.next().resolve(type, context, next) : null;
        Class<?> javaType = Json.mapper().constructType(type.getType()).getRawClass();
        if (schema == null || !javaType.isRecord()) {
            return schema;
        }
        Class<?> known = records.putIfAbsent(javaType.getSimpleName(), javaType);
        if (known != null && known != javaType) {
            throw new IllegalStateException("Two records share one schema: " + known + " and " + javaType);
        }
        Schema<?> definition = context.getDefinedModels().getOrDefault(javaType.getSimpleName(), schema);
        definition.setRequired(requiredFields(javaType));
        return schema;
    }

    private static List<String> requiredFields(Class<?> record) {
        return Arrays.stream(record.getRecordComponents())
                .filter(component -> !component.getAnnotatedType().isAnnotationPresent(Nullable.class))
                .map(RecordComponent::getName)
                .sorted()
                .toList();
    }
}
