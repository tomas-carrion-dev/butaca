package com.butaca.core;

import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;

/**
 * Leaves Payments out of a test that pays. The test gives its answers, and the real module would give
 * its own to the same orders. Spring compares the filters to share a context, so they must be equal.
 */
public class WithoutPayments extends TypeExcludeFilter {

    private static final String PAYMENTS = "com.butaca.core.payments.";

    @Override
    public boolean match(MetadataReader reader, MetadataReaderFactory factory) {
        return reader.getClassMetadata().getClassName().startsWith(PAYMENTS);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof WithoutPayments;
    }

    @Override
    public int hashCode() {
        return WithoutPayments.class.hashCode();
    }
}
