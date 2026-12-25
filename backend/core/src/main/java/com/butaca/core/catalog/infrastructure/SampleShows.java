package com.butaca.core.catalog.infrastructure;

import com.butaca.core.catalog.application.LoadSampleShows;
import com.butaca.core.catalog.application.NewShow;
import com.butaca.core.catalog.application.NewShow.NewGeneralAdmissionSection;
import com.butaca.core.catalog.application.NewShow.NewNumberedSection;
import com.butaca.core.catalog.application.NewShow.NewSeatRow;
import com.butaca.core.catalog.application.SalesPolicy;
import com.butaca.shared.Money;
import com.butaca.shared.OrganizerId;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/** Fictional shows to try the website. Their dates move with today, and there are enough for two pages. */
@Component
@ConditionalOnBooleanProperty("butaca.catalog.sample-data")
class SampleShows implements ApplicationRunner {

    /** The organizer of the local environment, in infra/keycloak/butaca-realm.json. */
    private static final OrganizerId ORGANIZER =
            new OrganizerId(UUID.fromString("9c2d1b7a-3e4f-4a86-8b1e-2d7c9e5f7a02"));

    private static final Currency EURO = Currency.getInstance("EUR");
    private static final int TICKETS_PER_BUYER = 4;
    private static final LocalTime EVENING = LocalTime.of(20, 0);
    private static final LocalTime SALES_OPENING = LocalTime.of(10, 0);

    private static final Venue THEATRE =
            new Venue("Teatro Almirante", List.of(seats("Stalls", 42, 14, 22), seats("Balcony", 24, 5, 18)), List.of());
    private static final Venue CLUB = new Venue("Sala Pontón", List.of(), List.of(floor(18, 260)));
    private static final Venue ARENA =
            new Venue("Palacio del Puerto", List.of(seats("Circle", 64, 8, 40)), List.of(floor(38, 900)));
    private static final Venue LONG_NAME = new Venue(
            "Auditorio Municipal Compositora Remedios Castellanos de la Ribera", THEATRE.numberedSections(), List.of());
    /** Sold out with one purchase. */
    private static final Venue ONE_PLACE = new Venue("Sala Pontón", List.of(), List.of(floor(12, 1)));

    private static final List<Venue> VENUES = List.of(THEATRE, CLUB, ARENA);

    private static final List<String> OTHER_TITLES = List.of(
            "Marta Quiroga, jazz trio",
            "The Understudy",
            "Nine Winters",
            "Orquesta del Norte: Brahms",
            "Two Chairs and a Goat",
            "Low Tide Choir",
            "The Clockmaker Lies",
            "Bruno Salas: stand-up",
            "Paper Boats",
            "Hermanas Ledo, jazz and fado",
            "The Inspector Is Late",
            "Tin Roof Sessions",
            "A House by the Quarry",
            "Coro de Cámara de Lugo",
            "The Second Violin",
            "Rooftop Jazz with Olga Neira");

    private final LoadSampleShows loadSampleShows;

    SampleShows(LoadSampleShows loadSampleShows) {
        this.loadSampleShows = loadSampleShows;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        loadSampleShows.load(ORGANIZER, startingAfter(LocalDate.now(ZoneOffset.UTC)));
    }

    private static List<NewShow> startingAfter(LocalDate today) {
        var onSale = today.minusDays(5);
        var shows = new ArrayList<>(List.of(
                show("Eleven Doors", THEATRE, today.plusDays(4), onSale),
                show("Irene Valcárcel Quartet plays jazz standards", CLUB, today.plusDays(6), onSale),
                show("Los Faroles: the farewell concert", ARENA, today.plusDays(9), onSale),
                show("Salt and Iron", THEATRE, today.plusDays(10), onSale),
                show(
                        "The Complete and Mostly Accurate History of the Lighthouse Keepers of Cape Finisterre, "
                                + "Told by Their Neighbours in Two Acts and One Very Long Interval",
                        LONG_NAME,
                        today.plusDays(11),
                        onSale),
                show("Slow Train to Ourense", CLUB, today.plusDays(12), onSale),
                show("Weather for Ships", THEATRE, today.plusDays(57), today.plusDays(11)),
                show("A Concert for One", ONE_PLACE, today.plusDays(13), onSale)));
        for (int index = 0; index < OTHER_TITLES.size(); index++) {
            var venue = VENUES.get(index % VENUES.size());
            shows.add(show(OTHER_TITLES.get(index), venue, today.plusDays(16 + 2L * index), onSale));
        }
        return shows;
    }

    private static NewShow show(String title, Venue venue, LocalDate day, LocalDate salesOpen) {
        return new NewShow(
                title,
                venue.name(),
                day.atTime(EVENING).toInstant(ZoneOffset.UTC),
                SalesPolicy.first(salesOpen.atTime(SALES_OPENING).toInstant(ZoneOffset.UTC), TICKETS_PER_BUYER),
                venue.numberedSections(),
                venue.generalAdmissionSections());
    }

    private static NewNumberedSection seats(String name, int euros, int rows, int seatsInRow) {
        return new NewNumberedSection(
                name,
                euros(euros),
                IntStream.range(0, rows)
                        .mapToObj(row -> new NewSeatRow(String.valueOf((char) ('A' + row)), seatsInRow))
                        .toList());
    }

    private static NewGeneralAdmissionSection floor(int euros, int capacity) {
        return new NewGeneralAdmissionSection("Floor", euros(euros), capacity);
    }

    private static Money euros(int amount) {
        return new Money(amount * 100L, EURO);
    }

    private record Venue(
            String name,
            List<NewNumberedSection> numberedSections,
            List<NewGeneralAdmissionSection> generalAdmissionSections) {}
}
