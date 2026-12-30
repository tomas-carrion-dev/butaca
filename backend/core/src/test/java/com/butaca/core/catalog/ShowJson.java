package com.butaca.core.catalog;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import tools.jackson.databind.json.JsonMapper;

/** The request that creates a show, with valid defaults. Without sections, it gets one. */
public final class ShowJson {

    private final List<Object> numbered = new ArrayList<>();
    private final List<Object> generalAdmission = new ArrayList<>();
    private String title = "Example Show";
    private String venue = "Example Hall";
    private Instant startsAt = inDays(30);
    private Instant salesOpenAt = inDays(-1);

    private ShowJson() {}

    public static ShowJson aShow() {
        return new ShowJson();
    }

    /** In whole milliseconds, so the text has always the same length. */
    public static Instant inDays(int days) {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS).plus(days, ChronoUnit.DAYS);
    }

    public ShowJson title(String newTitle) {
        title = newTitle;
        return this;
    }

    public ShowJson venue(String newVenue) {
        venue = newVenue;
        return this;
    }

    public ShowJson startsAt(Instant newStart) {
        startsAt = newStart;
        return this;
    }

    public ShowJson salesOpenAt(Instant newOpening) {
        salesOpenAt = newOpening;
        return this;
    }

    public ShowJson numbered(String name, int price, int rows, int seats) {
        return numbered(
                name,
                price,
                IntStream.rangeClosed(1, rows).mapToObj(row -> "R" + row).toList(),
                seats);
    }

    public ShowJson numbered(String name, int price, List<String> rows, int seats) {
        numbered.add(Map.of(
                "name",
                name,
                "priceMinorUnits",
                price,
                "rows",
                rows.stream()
                        .map(label -> Map.of("label", label, "seatCount", seats))
                        .toList()));
        return this;
    }

    public ShowJson generalAdmission(String name, int price, int capacity) {
        generalAdmission.add(Map.of("name", name, "priceMinorUnits", price, "capacity", capacity));
        return this;
    }

    public String build() {
        if (numbered.isEmpty() && generalAdmission.isEmpty()) {
            generalAdmission("Floor", 3000, 100);
        }
        return JsonMapper.shared()
                .writeValueAsString(Map.of(
                        "title", title,
                        "venue", venue,
                        "startsAt", startsAt.toString(),
                        "currency", "EUR",
                        "salesPolicy", Map.of("salesOpenAt", salesOpenAt.toString(), "maxTicketsPerBuyer", 4),
                        "numberedSections", numbered,
                        "generalAdmissionSections", generalAdmission));
    }
}
