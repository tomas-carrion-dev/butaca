package com.butaca.core.catalog.infrastructure;

import com.butaca.core.catalog.application.NewShow;
import java.text.Normalizer;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** How the title and the venue are compared with what a person looks for. */
final class SearchText {

    /** No search can have it, so none finds the end of a title next to the start of a venue. */
    private static final String SEPARATOR = "\n";

    private SearchText() {}

    static String of(NewShow show) {
        return normalized(show.title()) + SEPARATOR + normalized(show.venue());
    }

    /** For LIKE, with its default escape character. Null if there is nothing to look for. */
    static @Nullable String patternOf(String search) {
        String text = normalized(search);
        return text.isEmpty() ? null : "%" + text.replaceAll("[\\\\%_]", "\\\\$0") + "%";
    }

    /** In lower case, without accents and with one space between words. */
    private static String normalized(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                // PostgreSQL rejects the character zero, which anyone can send in a search
                .replaceAll("[\\s\\p{Cntrl}]+", " ")
                .strip();
    }
}
