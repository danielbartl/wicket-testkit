package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.api.Named.named;

import dev.jbaby.wicket.testkit.fixtures.CategoryPage;
import dev.jbaby.wicket.testkit.fixtures.MappingApplication;
import dev.jbaby.wicket.testkit.fixtures.MissingOrderPage;
import dev.jbaby.wicket.testkit.fixtures.OrdersPage;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.opentest4j.AssertionFailedError;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests run the `MappingApplication`, whose exception mapper answers a missing record with 404,
/// and read the text of its `CategoryPage`, whose Javadoc shows what its markup holds.
class LastResponseTests {

    WicketTester tester;
    WicketTestkit kit;

    @BeforeEach
    void createTester() {
        tester = new WicketTester(new MappingApplication());
        kit = WicketTestkit.of(tester);
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    @Nested
    @DisplayName("R11 status of the last response")
    class Status {

        @Test
        @DisplayName("R11.1 assertStatus passes for the status the application's exception mapper answers with")
        void givenAMissingOrderAnsweredThroughTheExceptionMapper_whenAssertingStatus404_thenItPasses() {
            // given
            tester.setExposeExceptions(false);
            tester.startPage(MissingOrderPage.class);

            // when
            var failure = catchThrowable(() -> kit.assertStatus(404));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R11.1 assertStatus passes for a page that renders")
        void givenARenderedPage_whenAssertingStatus200_thenItPasses() {
            // given
            tester.startPage(OrdersPage.class);

            // when
            var failure = catchThrowable(() -> kit.assertStatus(200));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R11.2 another status fails with both statuses, as expected and actual values")
        void givenARenderedPage_whenAssertingStatus404_thenTheFailureNamesTheStatusItHad() {
            // given
            tester.startPage(OrdersPage.class);

            // when
            var failure = catchThrowableOfType(AssertionFailedError.class, () -> kit.assertStatus(404));

            // then
            assertThat(failure).hasMessage("Expected status 404 for the last response, but it was 200.");
            assertThat(failure.getExpected().getValue()).isEqualTo(404);
            assertThat(failure.getActual().getValue()).isEqualTo(200);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.jbaby.wicket.testkit.LastResponseTests#assertionsAboutTheLastResponse")
        @DisplayName("R11.3 before the tester has handled a request, an assertion about the last response says so")
        void givenANewTester_whenAssertingAboutTheLastResponse_thenTheFailureSaysNoRequestWasHandled(
                Consumer<WicketTestkit> assertion) {
            // given
            var fresh = WicketTestkit.of(tester);

            // when
            var failure = catchThrowable(() -> assertion.accept(fresh));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class)
                .hasMessage("The tester has not handled a request yet.");
        }
    }

    static Stream<Named<Consumer<WicketTestkit>>> assertionsAboutTheLastResponse() {
        return Stream.of(
            named("assertStatus", kit -> kit.assertStatus(200)),
            named("assertText", kit -> kit.assertText("Category")),
            named("assertNoText", kit -> kit.assertNoText("Category")));
    }

    @Nested
    @DisplayName("R12 text on the page")
    class Text {

        @BeforeEach
        void renderCategoryPage() {
            tester.startPage(CategoryPage.class);
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {
            "Plumbing (inactive)", "Characters", "O'Brien & Sons", "Left Right", "Tom & Jerry", "Wicket",
            "references:   O'Brien\n& Sons"})
        @DisplayName("R12.1 assertText passes for text a reader sees, matched literally")
        void givenThePage_whenAssertingTextAReaderSees_thenItPasses(String text) {
            // given
            var shown = text;

            // when
            var failure = catchThrowable(() -> kit.assertText(shown));

            // then
            assertThat(failure).isNull();
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {
            "Hidden title", "Hidden style", "Hidden script", "Hidden comment", "Hidden template", "LeftRight",
            "plumbing (inactive)", "Wicket.Ajax"})
        @DisplayName("R12.3 assertNoText passes for text only the markup has, or in another case")
        void givenThePage_whenAssertingNoTextForWhatAReaderDoesNotSee_thenItPasses(String text) {
            // given
            var hidden = text;

            // when
            var failure = catchThrowable(() -> kit.assertNoText(hidden));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R12.2 a missing text fails with the page text from where its first words are")
        void givenThePage_whenAssertingAnotherCategory_thenTheFailureShowsTheTextFromItsFirstWord() {
            // given
            var text = "plastic wrapping";

            // when
            var failure = catchThrowable(() -> kit.assertText(text));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
                "Expected the page to show \"plastic wrapping\", but it doesn't; its text: \"…. We pack fragile goods"
                    + " in recycled paper, and we never add plastic fillers to a parcel of yours.\"");
        }

        @Test
        @DisplayName("R12.2 the excerpt starts at the longest run of leading words the page shows")
        void givenThePage_whenAssertingAnActiveCategory_thenTheExcerptStartsAtItsName() {
            // given
            var text = "Plumbing (active)";

            // when
            var failure = catchThrowable(() -> kit.assertText(text));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
                "Expected the page to show \"Plumbing (active)\", but it doesn't; its text: \"Category Plumbing"
                    + " (inactive) Electrical Characters & references: O'Brien & Sons Left Right Tom & Jerry Wicket"
                    + " Refresh Every order ships within two working days. Orders placed on a weekend ship on the …\"");
        }

        @Test
        @DisplayName("R12.2 without its first word on the page, the excerpt starts at the page text's start")
        void givenThePage_whenAssertingACategoryItDoesNotShow_thenTheExcerptStartsAtTheStart() {
            // given
            var text = "Gardening";

            // when
            var failure = catchThrowable(() -> kit.assertText(text));

            // then
            assertThat(failure).hasMessageStartingWith(
                "Expected the page to show \"Gardening\", but it doesn't; its text: \"Category Plumbing (inactive)");
        }

        @Test
        @DisplayName("R12.3 a text the page shows fails assertNoText with the page text from where it is")
        void givenThePage_whenAssertingNoCustomer_thenTheFailureShowsWhereTheCustomerIs() {
            // given
            var text = "Tom   & Jerry";

            // when
            var failure = catchThrowable(() -> kit.assertNoText(text));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
                "Expected the page not to show \"Tom & Jerry\", but it does: \"…ectrical Characters & references:"
                    + " O'Brien & Sons Left Right Tom & Jerry Wicket Refresh Every order ships within two working"
                    + " days. Orders placed on a weekend ship on the next Monday. We pack fragile go…\"");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.jbaby.wicket.testkit.LastResponseTests#blankTexts")
        @DisplayName("R12.4 a blank text is a mistake in the test")
        void givenABlankText_whenAssertingIt_thenAnIllegalArgumentExceptionIsThrown(Consumer<WicketTestkit> assertion) {
            // given
            var blank = assertion;

            // when
            var failure = catchThrowable(() -> blank.accept(kit));

            // then
            assertThat(failure).isExactlyInstanceOf(IllegalArgumentException.class);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("dev.jbaby.wicket.testkit.LastResponseTests#textAssertions")
        @DisplayName("R12.5 after an Ajax request, the text assertions say the response shows no page")
        void givenAnAjaxClick_whenAssertingText_thenTheFailureSaysTheResponseShowsNoPage(
                Consumer<WicketTestkit> assertion) {
            // given
            kit.click(locate(AjaxLink.class).withId("refresh"));

            // when
            var failure = catchThrowable(() -> assertion.accept(kit));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
                "The last response is an Ajax response, which shows no page; assert on its components with"
                    + " assertOnAjaxResponse, or render the page again.");
        }
    }

    static Stream<Named<Consumer<WicketTestkit>>> blankTexts() {
        return Stream.of(
            named("assertText(\"  \")", kit -> kit.assertText("  ")),
            named("assertNoText(\"\")", kit -> kit.assertNoText("")));
    }

    static Stream<Named<Consumer<WicketTestkit>>> textAssertions() {
        return Stream.of(
            named("assertText", kit -> kit.assertText("Tom & Jerry")),
            named("assertNoText", kit -> kit.assertNoText("Gardening")));
    }
}
