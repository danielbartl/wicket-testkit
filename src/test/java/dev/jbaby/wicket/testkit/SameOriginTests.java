package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Named.named;

import dev.jbaby.wicket.testkit.fixtures.IsolatedApplication;
import dev.jbaby.wicket.testkit.fixtures.ShipmentPage;
import dev.jbaby.wicket.testkit.fixtures.SignInPage;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests run the `IsolatedApplication`, which refuses requests from unknown origins with 403,
/// and its `ShipmentPage`, which shows the `sec-fetch-site` header of the last request.
@DisplayName("R10 requests from the application's own pages")
class SameOriginTests {

    WicketTester tester;

    @BeforeEach
    void createTester() {
        tester = new WicketTester(new IsolatedApplication());
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    static Stream<Named<Consumer<WicketTester>>> requests() {
        return Stream.of(
            named("a page start", tester -> tester.startPage(ShipmentPage.class)),
            named("a click through the testkit",
                tester -> WicketTestkit.of(tester).click(locate(Link.class).withId("refresh"))),
            named("a click straight through the tester", tester -> tester.clickLink("refresh")),
            named("an Ajax click", tester -> WicketTestkit.of(tester).click(locate(AjaxLink.class).withId("recheck"))),
            named("a submit through the testkit", tester -> WicketTestkit.of(tester).form("note").submit()),
            named("a submit straight through the tester", tester -> tester.newFormTester("note").submit()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("requests")
    @DisplayName("R10.1 every request the tester sends says it comes from the application's own pages")
    void givenSameOrigin_whenTheTesterSendsARequest_thenItCarriesTheHeaderAndIsAllowed(Consumer<WicketTester> request) {
        // given
        var kit = WicketTestkit.of(tester).sameOrigin();
        tester.startPage(ShipmentPage.class);

        // when
        request.accept(tester);

        // then
        assertThat(tester.getLastResponse().getStatus()).isEqualTo(200);
        kit.assertLabel(locate(Label.class).withId("seen"), "same-origin");
    }

    @Test
    @DisplayName("R10.1 the tester's first request says so too, though the tester prepared it before sameOrigin")
    void givenSameOriginOnANewTester_whenStartingTheFirstPage_thenItsRequestCarriesTheHeader() {
        // given
        var kit = WicketTestkit.of(tester).sameOrigin();

        // when
        tester.startPage(ShipmentPage.class);

        // then
        kit.assertLabel(locate(Label.class).withId("seen"), "same-origin");
    }

    @Test
    @DisplayName("R10.1 a request resumed after signing in is judged by the request that was interrupted")
    void givenAClickInterruptedBySigningIn_whenSigningIn_thenTheResumedClickIsAllowed() {
        // given
        var kit = WicketTestkit.of(tester).sameOrigin();
        tester.startPage(ShipmentPage.class);
        kit.click(locate(Link.class).withId("ship"));

        // when
        kit.form("signIn").submit();

        // then
        assertThat(tester.getLastResponse().getStatus()).isEqualTo(200);
        kit.assertLabel(locate(Label.class).withId("seen"), "shipped");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"sec-fetch-site", "Sec-Fetch-Site"})
    @DisplayName("R10.2 a request that already says where it comes from keeps its own header")
    void givenACrossSiteHeaderSetByTheTest_whenClicking_thenTheApplicationRefusesTheClick(String name) {
        // given
        var kit = WicketTestkit.of(tester).sameOrigin();
        tester.startPage(ShipmentPage.class);
        tester.getRequest().setHeader(name, "cross-site");

        // when
        kit.click(locate(Link.class).withId("refresh"));

        // then
        assertThat(tester.getLastResponse().getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("R10.3 the setting holds for every wrapper of the tester, however often it is made")
    void givenSameOriginOnTwoWrappers_whenAThirdWrapperClicks_thenTheClickIsAllowed() {
        // given
        WicketTestkit.of(tester).sameOrigin();
        WicketTestkit.of(tester).sameOrigin();
        tester.startPage(ShipmentPage.class);
        var kit = WicketTestkit.of(tester);

        // when
        kit.click(locate(Link.class).withId("refresh"));

        // then
        assertThat(tester.getLastResponse().getStatus()).isEqualTo(200);
        kit.assertLabel(locate(Label.class).withId("seen"), "same-origin");
    }

    @Test
    @DisplayName("R10.3 sameOrigin returns a testkit for the same tester")
    void givenTheTestkitSameOriginReturns_whenItClicks_thenTheTestersPageChanges() {
        // given
        var kit = WicketTestkit.of(tester).sameOrigin();
        tester.startPage(ShipmentPage.class);

        // when
        kit.click(locate(Link.class).withId("ship"));

        // then
        tester.assertRenderedPage(SignInPage.class);
    }
}
