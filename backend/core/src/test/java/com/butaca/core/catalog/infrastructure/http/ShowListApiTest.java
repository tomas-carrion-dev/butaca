package com.butaca.core.catalog.infrastructure.http;

import static com.butaca.core.catalog.CatalogScenario.json;
import static com.butaca.core.catalog.ShowJson.aShow;
import static com.butaca.core.catalog.ShowJson.inDays;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.butaca.core.OpenApiSnapshot;
import com.butaca.core.catalog.CatalogScenario;
import com.butaca.core.catalog.CatalogTest;
import com.butaca.core.catalog.ShowJson;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** Each test has its own venue and looks for it, so it never sees the shows of another one. */
@CatalogTest
class ShowListApiTest {

    private final OpenApiSnapshot snapshot = new OpenApiSnapshot();
    private final String venue = "Hall " + UUID.randomUUID();

    @Autowired
    private CatalogScenario scenario;

    @Test
    void showsWhatAPersonNeedsToChoose() throws Exception {
        var start = inDays(30);
        var opening = inDays(2);
        var show = scenario.published(here().startsAt(start)
                .salesOpenAt(opening)
                .numbered("Stalls", 4500, 2, 3)
                .generalAdmission("Floor", 3000, 500)
                .generalAdmission("Terrace", 3500, 50));

        var page = page(list(venue));

        assertThat(page.has("nextCursor")).isFalse();
        assertThat(page.at("/items")).hasSize(1);
        var item = page.at("/items/0");
        assertThat(item.at("/showId").asString()).isEqualTo(show.toString());
        assertThat(item.at("/title").asString()).isEqualTo("Example Show");
        assertThat(item.at("/venue").asString()).isEqualTo(venue);
        assertThat(item.at("/startsAt").asString()).isEqualTo(start.toString());
        assertThat(item.at("/salesOpenAt").asString()).isEqualTo(opening.toString());
        assertThat(item.at("/lowestPrice/minorUnits").asInt()).isEqualTo(3000);
        assertThat(item.at("/lowestPrice/currency").asString()).isEqualTo("EUR");
    }

    /** Most of them start at the same time, so only their id gives them an order. */
    @Test
    void walksThroughThePagesWithoutRepeatingOrSkipping() throws Exception {
        var same = inDays(20);
        var expected = new ArrayList<String>();
        for (int show = 0; show < 6; show++) {
            expected.add(scenario.published(here().startsAt(same)).toString());
        }
        // The ids do not sort like the dates
        expected.addFirst(scenario.published(here().startsAt(inDays(10))).toString());

        var found = new ArrayList<String>();
        var sizes = new ArrayList<Integer>();
        JsonNode page = page(list(venue).param("limit", "2"));
        while (page.has("nextCursor")) {
            sizes.add(page.at("/items").size());
            found.addAll(idsOf(page));
            page = page(list(venue)
                    .param("limit", "2")
                    .param("cursor", page.at("/nextCursor").asString()));
        }
        sizes.add(page.at("/items").size());
        found.addAll(idsOf(page));

        assertThat(sizes).containsExactly(2, 2, 2, 1);
        assertThat(found).containsExactlyElementsOf(expected);
    }

    @Test
    void leavesOutDraftsAndShowsThatStarted() throws Exception {
        var upcoming = scenario.published(here());
        scenario.draft(here());
        scenario.startNow(scenario.published(here()));

        assertThat(idsOf(page(list(venue)))).containsExactly(upcoming.toString());
    }

    @Test
    void withoutASearchItListsEveryShow() throws Exception {
        scenario.published(here());

        assertThat(page(get("/api/v1/shows")).at("/items")).isNotEmpty();
        assertThat(page(list(" ")).at("/items")).isNotEmpty();
    }

    @Test
    void searchesInTheTitleAndTheVenueWithoutAccentsOrCapitals() throws Exception {
        String word = "Valcárcel" + UUID.randomUUID();
        var inTitle = scenario.published(here().title("The " + word + " Quartet"));
        var inVenue = scenario.published(aShow().venue("Teatro " + word).startsAt(inDays(40)));
        String plain = word.replace('á', 'a');

        for (String search : List.of(word, plain, plain.toUpperCase(Locale.ROOT), "  " + plain + "\0 ")) {
            assertThat(idsOf(page(list(search)))).as(search).containsExactly(inTitle.toString(), inVenue.toString());
        }
    }

    @Test
    void theEndOfATitleAndTheStartOfAVenueAreNotOneText() throws Exception {
        scenario.published(here());

        assertThat(page(list("Show " + venue)).at("/items")).isEmpty();
    }

    @Test
    void theWildcardsOfSqlAreText() throws Exception {
        String code = UUID.randomUUID().toString();
        var percent = scenario.published(aShow().title(code + " 100% jazz"));
        var underscore = scenario.published(aShow().title(code + " a_b"));
        var backslash = scenario.published(aShow().title(code + " c\\d"));
        scenario.published(aShow().title(code + " 100 jazz aXb cd"));

        assertThat(idsOf(page(list(code + " 100%")))).containsExactly(percent.toString());
        assertThat(idsOf(page(list(code + " a_b")))).containsExactly(underscore.toString());
        assertThat(idsOf(page(list(code + " c\\d")))).containsExactly(backslash.toString());
        assertThat(page(list(code + "%jazz")).at("/items")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 100})
    void needsOneQueryForAnyNumberOfShows(int shows) throws Exception {
        for (int show = 0; show < shows; show++) {
            scenario.published(here());
        }

        assertThat(page(list(venue).param("limit", "100")).at("/items")).hasSize(shows);
        assertThat(HibernateQueries.count(() -> scenario.send(list(venue).param("limit", "100"))))
                .isEqualTo(1);
    }

    static Stream<String> textsThatAreNotCursors() {
        return Stream.of("", "next", "!", "x".repeat(32) + "AAAA", encoded(new byte[23]), encoded(new byte[] {-1}));
    }

    @ParameterizedTest
    @MethodSource("textsThatAreNotCursors")
    void rejectsACursorThatIsNotOne(String cursor) throws Exception {
        assertInvalid(scenario.send(list(venue).param("cursor", cursor)), "cursor");
    }

    /** PostgreSQL cannot read a date that old. */
    @Test
    void rejectsACursorWithAnImpossibleDate() throws Exception {
        var bytes = new byte[24];
        bytes[0] = Byte.MIN_VALUE;

        assertInvalid(scenario.send(list(venue).param("cursor", encoded(bytes))), "cursor");
    }

    @Test
    void acceptsACursorWithTheLastPossibleDate() throws Exception {
        var bytes = new byte[24];
        Arrays.fill(bytes, (byte) -1);
        bytes[0] = Byte.MAX_VALUE;

        assertThat(page(list(venue).param("cursor", encoded(bytes))).at("/items"))
                .isEmpty();
    }

    @Test
    void limitsAPage() throws Exception {
        assertInvalid(scenario.send(list(venue).param("limit", "101")), "limit");
        assertInvalid(scenario.send(list(venue).param("limit", "0")), "limit");
        assertInvalid(scenario.send(list("x".repeat(101))), "search");
    }

    private ShowJson here() {
        return aShow().venue(venue);
    }

    private static MockHttpServletRequestBuilder list(String search) {
        return get("/api/v1/shows").param("search", search);
    }

    private JsonNode page(MockHttpServletRequestBuilder request) throws Exception {
        var response = scenario.send(request);
        assertThat(response.getStatus()).isEqualTo(200);
        var page = json(response);
        snapshot.assertDescribes("ShowPage", page);
        assertThat(page.at("/items").findValuesAsString("startsAt").stream().map(Instant::parse))
                .isSorted();
        return page;
    }

    private void assertInvalid(MockHttpServletResponse response, String field) throws Exception {
        assertThat(response.getStatus()).isEqualTo(422);
        var problem = json(response);
        snapshot.assertDescribesProblem("ValidationProblem", problem);
        assertThat(problem.at("/errors").findValuesAsString("field")).containsExactly(field);
    }

    private static List<String> idsOf(JsonNode page) {
        return page.at("/items").findValuesAsString("showId");
    }

    private static String encoded(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
