package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.apache.wicket.feedback.FeedbackMessage.INFO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import dev.jbaby.wicket.testkit.fixtures.CounterPanel;
import dev.jbaby.wicket.testkit.fixtures.Order;
import dev.jbaby.wicket.testkit.fixtures.OrderPage;
import dev.jbaby.wicket.testkit.fixtures.OrderTablePage;
import dev.jbaby.wicket.testkit.fixtures.OrdersPage;
import dev.jbaby.wicket.testkit.locator.Locator;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.apache.wicket.Component;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.panel.FeedbackPanel;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.opentest4j.AssertionFailedError;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// Most tests act on a rendered `OrdersPage`, whose Javadoc shows its component tree.
class WicketTestkitTests {

    WicketTester tester;
    WicketTestkit kit;

    @BeforeEach
    void renderOrdersPage() {
        tester = new WicketTester();
        kit = WicketTestkit.of(tester);
        tester.startPage(OrdersPage.class);
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    /// A call on a testkit, named for parameterized tests.
    static Arguments call(String name, Consumer<WicketTestkit> call, Object... more) {
        var arguments = new Object[more.length + 1];
        arguments[0] = named(name, call);
        System.arraycopy(more, 0, arguments, 1, more.length);
        return arguments(arguments);
    }

    @Nested
    @DisplayName("R1 wrap a tester")
    class WrapATester {

        @Test
        @DisplayName("R1.1 locators are resolved against the page the tester rendered last")
        void givenTheTesterMovedToAnotherPage_whenLocating_thenTheNewPageIsSearched() {
            // given
            tester.clickLink("orders:1:details");

            // when
            var path = kit.pathOf(locate(Label.class).withId("customer"));

            // then
            assertThat(path).isEqualTo("customer");
        }

        @Test
        @DisplayName("R1.2 the testkit locates descendants of a component started on its own")
        void givenACounterPanelStartedOnItsOwn_whenLocatingItsCount_thenThePathIncludesThePanel() {
            // given
            tester.startComponentInPage(new CounterPanel("counter"));
            var count = locate(Label.class).withId("count");

            // when
            var path = kit.pathOf(count);

            // then
            assertThat(path).isEqualTo("counter:count");
        }

        @Test
        @DisplayName("R1.2 the testkit clicks a link inside a component started on its own")
        void givenACounterPanelStartedOnItsOwn_whenClickingItsIncrementLink_thenItsCountIsOne() {
            // given
            tester.startComponentInPage(new CounterPanel("counter"));
            var increment = locate(AjaxLink.class).withId("increment");

            // when
            kit.click(increment);

            // then
            tester.assertLabel("counter:count", "1");
        }

        @Test
        @DisplayName("R1.2 a started instance can be located and asserted by its own path")
        void givenAStartedInstance_whenLocatingThePanelItself_thenItsPathWorks() {
            // given
            var panel = tester.startComponentInPage(new CounterPanel("counter"));
            var locator = locate(CounterPanel.class);

            // when
            var found = kit.one(locator);

            // then
            assertThat(found).isSameAs(panel);
            kit.assertVisible(locator);
            kit.assertLabel(locate(Label.class).withId("count"), "0");
        }

        @Test
        @DisplayName("R1.2 a component started by class can be located even though its own path is prefixed")
        void givenAPanelStartedByClass_whenLocatingIt_thenTheInstanceAndDescendantsAreAvailable() {
            // given
            var panel = tester.startComponentInPage(CounterPanel.class);
            var locator = locate(CounterPanel.class);

            // when
            var found = kit.one(locator);

            // then
            assertThat(found).isSameAs(panel);
            kit.assertLabel(locate(Label.class).withId("count"), "0");
            assertThat(catchThrowable(() -> kit.assertVisible(locator))).isInstanceOf(AssertionError.class)
                .hasMessageContaining(panel.getId() + ":" + panel.getId());
        }

        static Stream<Arguments> callsThatNeedAPage() {
            return Stream.of(
                call("pathOf", kit -> kit.pathOf(locate(Label.class))),
                call("assertCount", kit -> kit.assertCount(locate(Label.class), 0)),
                call("all", kit -> kit.all(locate(Label.class))),
                call("exists", kit -> kit.exists(locate(Label.class))),
                call("assertInfo", kit -> kit.assertInfo("Shipped")),
                call("assertNoFeedback", WicketTestkit::assertNoFeedback),
                call("one", kit -> kit.one(locate(Label.class))));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("callsThatNeedAPage")
        @DisplayName("R1.3 without a rendered page, the testkit throws an AssertionError that says so")
        void givenATesterThatHasRenderedNothing_whenLocating_thenTheFailureSaysThereIsNoPage(
                Consumer<WicketTestkit> call) {
            // given
            tester.destroy();
            tester = new WicketTester();
            var freshKit = WicketTestkit.of(tester);

            // when
            var failure = catchThrowable(() -> call.accept(freshKit));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("The tester has not rendered a page yet.");
        }

        @SuppressWarnings("rawtypes")
        static Stream<Arguments> callsWithNull() {
            Locator<Label> label = locate(Label.class);
            Locator<FeedbackPanel> feedback = locate(FeedbackPanel.class);
            return Stream.of(
                call("WicketTestkit.of(null)", kit -> WicketTestkit.of(null), "tester"),
                call("click(null)", kit -> kit.click(null), "link"),
                call("ajax(null, event)", kit -> kit.ajax(null, "click"), "component"),
                call("ajax(component, null)", kit -> kit.ajax(label, null), "event"),
                call("form(null locator)", kit -> kit.form((Locator<Form>) null), "form"),
                call("form(null id)", kit -> kit.form((String) null), "form"),
                call("assertLabel(null, text)", kit -> kit.assertLabel(null, "Orders"), "label"),
                call("assertLabel(label, null)", kit -> kit.assertLabel(label, null), "expectedText"),
                call("assertVisible(null)", kit -> kit.assertVisible(null), "component"),
                call("assertInvisible(null)", kit -> kit.assertInvisible(null), "component"),
                call("assertEnabled(null)", kit -> kit.assertEnabled(null), "component"),
                call("assertDisabled(null)", kit -> kit.assertDisabled(null), "component"),
                call("assertModelObject(null, expected)", kit -> kit.assertModelObject(null, "Orders"), "component"),
                call("assertFeedback(null, level, messages)", kit -> kit.assertFeedback(null, INFO, "Shipped"),
                    "panel"),
                call("assertFeedback(panel, level, null)",
                    kit -> kit.assertFeedback(feedback, INFO, (Serializable[]) null), "expectedMessages"),
                call("assertFeedback with a null message",
                    kit -> kit.assertFeedback(feedback, INFO, "Shipped", null), "expectedMessages"),
                call("assertFeedbackOn(null, level, messages)", kit -> kit.assertFeedbackOn(null, INFO, "Shipped"),
                    "component"),
                call("assertFeedbackOn(component, level, null)",
                    kit -> kit.assertFeedbackOn(label, INFO, (Serializable[]) null), "expectedMessages"),
                call("assertFeedbackOn with a null message",
                    kit -> kit.assertFeedbackOn(label, INFO, (Serializable) null), "expectedMessages"),
                call("assertNoFeedback(null)", kit -> kit.assertNoFeedback(null), "panel"),
                call("assertNoFeedbackOn(null)", kit -> kit.assertNoFeedbackOn(null), "component"),
                call("assertOnAjaxResponse(null)", kit -> kit.assertOnAjaxResponse(null), "component"),
                call("assertCount(null, n)", kit -> kit.assertCount(null, 1), "locator"),
                call("pathOf(null)", kit -> kit.pathOf(null), "locator"),
                call("all(null)", kit -> kit.all(null), "locator"),
                call("exists(null)", kit -> kit.exists(null), "locator"),
                call("texts(null)", kit -> kit.texts(null), "locator"),
                call("assertText(null)", kit -> kit.assertText(null), "text"),
                call("assertNoText(null)", kit -> kit.assertNoText(null), "text"),
                call("assertError(null)", kit -> kit.assertError((Serializable[]) null), "expectedMessages"),
                call("assertFeedback(level, null)", kit -> kit.assertFeedback(INFO, (Serializable) null),
                    "expectedMessages"),
                call("one(null)", kit -> kit.one(null), "locator"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("callsWithNull")
        @DisplayName("R1.4 a null argument throws a NullPointerException that names the parameter")
        void givenANullArgument_whenCalling_thenANullPointerExceptionNamesTheParameter(Consumer<WicketTestkit> call,
                String parameter) {
            // given
            var callWithNull = call;

            // when
            var failure = catchThrowable(() -> callWithNull.accept(kit));

            // then
            assertThat(failure).isInstanceOf(NullPointerException.class).hasMessageContaining(parameter);
        }
    }

    @Nested
    @DisplayName("R2 exactly one")
    class ExactlyOne {

        @Test
        @DisplayName("R2.1 a locator that matches no component fails with the locator's AssertionError")
        void givenNoMatchingLink_whenClicking_thenTheLocatorsFailureIsThrown() {
            // given
            var missing = locate(Link.class).withId("missing");

            // when
            var failure = catchThrowable(() -> kit.click(missing));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessageStartingWith(
                    "Expected exactly one match for a Link with id \"missing\" in OrdersPage, but found none.");
        }

        @Test
        @DisplayName("R2.1 a locator that matches several components fails with the locator's AssertionError")
        void givenThreeCustomerLabels_whenAssertingOne_thenTheLocatorsFailureIsThrown() {
            // given
            var customers = locate(Label.class).withId("customer");

            // when
            var failure = catchThrowable(() -> kit.assertLabel(customers, "ACME"));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessageStartingWith(
                    "Expected exactly one match for a Label with id \"customer\" in OrdersPage, but found 3:");
        }
    }

    @Nested
    @DisplayName("R3 act")
    class Act {

        @Test
        @DisplayName("R3.1 click clicks a link as WicketTester.clickLink does")
        void givenTheDetailsLinkOfAnOrder_whenClickingIt_thenTheOrderPageShowsThatOrder() {
            // given
            var details = locate(Link.class).withId("details").inRowOf(Order.GLOBEX_42);

            // when
            kit.click(details);

            // then
            tester.assertRenderedPage(OrderPage.class);
            tester.assertLabel("customer", "Globex");
        }

        @Test
        @DisplayName("R3.2 click clicks an Ajax link through Ajax as WicketTester.clickLink does")
        void givenTheShipLinkOfAnOrder_whenClickingIt_thenItsStatusIsShippedAndSentByAjax() {
            // given
            var ship = locate(AjaxLink.class).withId("ship").inRowOf(Order.GLOBEX_42);

            // when
            kit.click(ship);

            // then
            tester.assertLabel("orders:1:status", "shipped");
            tester.assertComponentOnAjaxResponse("orders:1:status");
        }

        @Test
        @DisplayName("R3.3 ajax fires the event on the component as WicketTester.executeAjaxEvent does")
        void givenAContainerWithADoubleClickBehavior_whenFiringDoubleClick_thenTheCounterIsOneAndSentByAjax() {
            // given
            var bump = locate(WebMarkupContainer.class).withId("bump");

            // when
            kit.ajax(bump, "dblclick");

            // then
            tester.assertLabel("bumps", "1");
            tester.assertComponentOnAjaxResponse("bumps");
        }

        @Test
        @DisplayName("R3.4 ajax fails if the component has no Ajax behavior for the event")
        void givenAContainerWithoutAClickBehavior_whenFiringClick_thenTheFailureSaysSo() {
            // given
            var bump = locate(WebMarkupContainer.class).withId("bump");

            // when
            var failure = catchThrowable(() -> kit.ajax(bump, "click"));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("a WebMarkupContainer with id \"bump\" (at bump): "
                    + "the component has no Ajax behavior for the event \"click\"");
        }
    }

    @Nested
    @DisplayName("R5 assert about one component")
    class AssertAboutOneComponent {

        final Locator<Label> globex = locate(Label.class).withId("customer").inRowOf(Order.GLOBEX_42);
        final Locator<Label> title = locate(Label.class).withId("title");
        final Locator<Label> secret = locate(Label.class).withId("secret");
        final Locator<Link> boom = locate(Link.class).withId("boom");
        final Locator<Link> frozen = locate(Link.class).withId("frozen");

        @Test
        @DisplayName("R5.1 assertLabel passes for the label's text")
        void givenTheCustomerLabelOfGlobex_whenAssertingGlobex_thenItPasses() {
            // given
            var customer = globex;

            // when
            var failure = catchThrowable(() -> kit.assertLabel(customer, "Globex"));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.1 assertLabel fails for another text, as WicketTester.assertLabel does")
        void givenTheCustomerLabelOfGlobex_whenAssertingACME_thenItFails() {
            // given
            var customer = globex;

            // when
            var failure = catchThrowable(() -> kit.assertLabel(customer, "ACME"));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.2 assertVisible passes for a component visible in hierarchy")
        void givenTheVisibleTitle_whenAssertingVisible_thenItPasses() {
            // given
            var visible = title;

            // when
            var failure = catchThrowable(() -> kit.assertVisible(visible));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.2 assertVisible fails for a component that is not visible in hierarchy")
        void givenASecretInAHiddenVault_whenAssertingVisible_thenItFails() {
            // given
            var hidden = secret;

            // when
            var failure = catchThrowable(() -> kit.assertVisible(hidden));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.3 assertInvisible passes for a component that is not visible in hierarchy")
        void givenASecretInAHiddenVault_whenAssertingInvisible_thenItPasses() {
            // given
            var hidden = secret;

            // when
            var failure = catchThrowable(() -> kit.assertInvisible(hidden));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.3 assertInvisible fails for a component visible in hierarchy")
        void givenTheVisibleTitle_whenAssertingInvisible_thenItFails() {
            // given
            var visible = title;

            // when
            var failure = catchThrowable(() -> kit.assertInvisible(visible));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.4 assertEnabled passes for a component enabled in hierarchy")
        void givenAnEnabledLink_whenAssertingEnabled_thenItPasses() {
            // given
            var enabled = boom;

            // when
            var failure = catchThrowable(() -> kit.assertEnabled(enabled));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.4 assertEnabled fails for a component that is not enabled in hierarchy")
        void givenADisabledLink_whenAssertingEnabled_thenItFails() {
            // given
            var disabled = frozen;

            // when
            var failure = catchThrowable(() -> kit.assertEnabled(disabled));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.5 assertDisabled passes for a component that is not enabled in hierarchy")
        void givenADisabledLink_whenAssertingDisabled_thenItPasses() {
            // given
            var disabled = frozen;

            // when
            var failure = catchThrowable(() -> kit.assertDisabled(disabled));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.5 assertDisabled fails for a component enabled in hierarchy")
        void givenAnEnabledLink_whenAssertingDisabled_thenItFails() {
            // given
            var enabled = boom;

            // when
            var failure = catchThrowable(() -> kit.assertDisabled(enabled));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.6 assertModelObject passes for the model object, as WicketTester.assertModelValue does")
        void givenTheTitleShowingOrders_whenAssertingItsModelObjectIsOrders_thenItPasses() {
            // given
            var orders = "Orders";

            // when
            var failure = catchThrowable(() -> kit.assertModelObject(title, orders));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.6 assertModelObject fails for another model object")
        void givenTheTitleShowingOrders_whenAssertingItsModelObjectIsShop_thenItFails() {
            // given
            var shop = "Shop";

            // when
            var failure = catchThrowable(() -> kit.assertModelObject(title, shop));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.8 assertOnAjaxResponse passes for a component the last Ajax response rendered")
        void givenAnOrderShippedByAjax_whenAssertingItsStatusWasOnTheResponse_thenItPasses() {
            // given
            kit.click(locate(AjaxLink.class).withId("ship").inRowOf(Order.GLOBEX_42));
            var status = locate(Label.class).withId("status").inRowOf(Order.GLOBEX_42);

            // when
            var failure = catchThrowable(() -> kit.assertOnAjaxResponse(status));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.8 assertOnAjaxResponse fails for a component the last Ajax response didn't render")
        void givenAnOrderShippedByAjax_whenAssertingAnotherOrdersStatusWasOnTheResponse_thenItFails() {
            // given
            kit.click(locate(AjaxLink.class).withId("ship").inRowOf(Order.GLOBEX_42));
            var otherStatus = locate(Label.class).withId("status").inRowOf(Order.ACME_41);

            // when
            var failure = catchThrowable(() -> kit.assertOnAjaxResponse(otherStatus));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.9 assertModelObject with null passes for a component without model object")
        void givenAContainerWithoutModelObject_whenAssertingNull_thenItPasses() {
            // given
            var bump = locate(WebMarkupContainer.class).withId("bump");

            // when
            var failure = catchThrowable(() -> kit.assertModelObject(bump, null));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R5.9 assertModelObject with null fails for a component with a model object")
        void givenTheTitleShowingOrders_whenAssertingNull_thenItFails() {
            // given
            var orders = title;

            // when
            var failure = catchThrowable(() -> kit.assertModelObject(orders, null));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
        }
    }

    @Nested
    @DisplayName("R6 count")
    class Count {

        @Test
        @DisplayName("R6.1 assertCount passes when exactly that many components match")
        void givenThreeCustomerLabels_whenAssertingACountOfThree_thenItPasses() {
            // given
            var customers = locate(Label.class).withId("customer");

            // when
            var failure = catchThrowable(() -> kit.assertCount(customers, 3));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R6.1 assertCount passes for zero when nothing matches")
        void givenNoMatchingLabel_whenAssertingACountOfZero_thenItPasses() {
            // given
            var missing = locate(Label.class).withId("missing");

            // when
            var failure = catchThrowable(() -> kit.assertCount(missing, 0));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R6.1 assertCount of zero visible components passes for a hidden one")
        void givenALinkInAHiddenVault_whenAssertingNoVisibleOne_thenItPasses() {
            // given
            var visibleOpen = locate(Link.class).withId("open").visible();

            // when
            var failure = catchThrowable(() -> kit.assertCount(visibleOpen, 0));

            // then
            assertThat(failure).isNull();
        }

        @Test
        @DisplayName("R6.2 assertCount fails on another number, listing the matches")
        void givenThreeCustomerLabels_whenAssertingACountOfTwo_thenTheFailureListsAllThree() {
            // given
            var customers = locate(Label.class).withId("customer");

            // when
            var failure = catchThrowable(() -> kit.assertCount(customers, 2));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("""
                    Expected 2 matches for a Label with id "customer" in OrdersPage, but found 3:
                      - orders:0:customer
                      - orders:1:customer
                      - orders:2:customer""");
        }

        @Test
        @DisplayName("R6.2 assertCount of one fails with 'match' and 'none' when nothing matches")
        void givenNoMatchingLabel_whenAssertingACountOfOne_thenTheFailureSaysNone() {
            // given
            var missing = locate(Label.class).withId("missing");

            // when
            var failure = catchThrowable(() -> kit.assertCount(missing, 1));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("Expected 1 match for a Label with id \"missing\" in OrdersPage, but found none.");
        }

        @Test
        @DisplayName("R6.2 assertCount lists at most 10 matches, as the locator does")
        void givenManyComponents_whenAssertingACountOfOne_thenTheFailureListsTenAndCountsTheRest() {
            // given
            var everyComponent = locate(Component.class);

            // when
            var failure = catchThrowable(() -> kit.assertCount(everyComponent, 1));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class);
            assertThat(failure.getMessage().lines()).hasSize(12).last().asString().matches("  - and \\d+ more");
        }
    }

    @Nested
    @DisplayName("R7 failure messages")
    class FailureMessages {

        final Locator<Label> globex = locate(Label.class).withId("customer").inRowOf(Order.GLOBEX_42);

        @Test
        @DisplayName("R7.1 a WicketTester failure gets the locator's description and path in front, and stays the cause")
        void givenTheCustomerLabelOfGlobex_whenAssertingACME_thenTheFailureStartsWithTheLocatorAndPath() {
            // given
            var customer = globex;

            // when
            var failure = catchThrowable(() -> kit.assertLabel(customer, "ACME"));

            // then
            assertThat(failure)
                .isInstanceOf(AssertionError.class)
                .hasMessage("a Label with id \"customer\" in the row of Order[id=42, customer=Globex]"
                    + " (at orders:1:customer): expected: <ACME> but was: <Globex>")
                .cause().isInstanceOf(AssertionError.class).hasMessage("expected: <ACME> but was: <Globex>");
        }

        @Test
        @DisplayName("R7.1 a WicketTester failure from an action gets the prefix as well")
        void givenADisabledLink_whenClickingIt_thenWicketTestersFailureGetsThePrefix() {
            // given
            var disabled = locate(Link.class).withId("frozen");

            // when
            var failure = catchThrowable(() -> kit.click(disabled));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessageStartingWith("a Link with id \"frozen\" (at frozen): The component is currently not enabled")
                .cause().isInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R7.2 any other exception passes through unchanged")
        void givenALinkThatThrows_whenClickingIt_thenItsExceptionPassesThrough() {
            // given
            var boom = locate(Link.class).withId("boom");

            // when
            var failure = catchThrowable(() -> kit.click(boom));

            // then
            assertThat(failure).isNotInstanceOf(AssertionError.class);
            assertThat(innermost(failure)).isExactlyInstanceOf(IllegalStateException.class).hasMessage("boom");
        }

        /// The throwable's innermost cause, or the throwable itself without one, whether or not
        /// Wicket wrapped it.
        static Throwable innermost(Throwable thrown) {
            var cause = thrown;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            return cause;
        }

        @Test
        @DisplayName("R7.3 acting on or asserting about an invisible component fails with a message that says so")
        void givenASecretInAHiddenVault_whenAssertingItsLabel_thenTheFailureSaysItIsNotVisible() {
            // given
            var secret = locate(Label.class).withId("secret");

            // when
            var failure = catchThrowable(() -> kit.assertLabel(secret, "42"));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("a Label with id \"secret\" (at vault:secret): the component is not visible in hierarchy");
        }

        static Stream<Arguments> callsOnHiddenComponents() {
            var secret = locate(Label.class).withId("secret");
            var open = locate(Link.class).withId("open");
            var vaultFeedback = locate(FeedbackPanel.class).withId("vaultFeedback");
            return Stream.of(
                call("click", kit -> kit.click(open)),
                call("ajax", kit -> kit.ajax(open, "click")),
                call("assertModelObject", kit -> kit.assertModelObject(secret, "42")),
                call("assertEnabled", kit -> kit.assertEnabled(open)),
                call("assertDisabled", kit -> kit.assertDisabled(open)),
                call("assertFeedback", kit -> kit.assertFeedback(vaultFeedback, INFO, "Opened")),
                call("assertNoFeedback", kit -> kit.assertNoFeedback(vaultFeedback)));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("callsOnHiddenComponents")
        @DisplayName("R7.3 every action and assertion that needs a visible component fails the same way")
        void givenAComponentInAHiddenVault_whenActingOnIt_thenTheFailureSaysItIsNotVisible(
                Consumer<WicketTestkit> call) {
            // given
            var onHiddenComponent = call;

            // when
            var failure = catchThrowable(() -> onHiddenComponent.accept(kit));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessageEndingWith("): the component is not visible in hierarchy");
        }

        @Test
        @DisplayName("R7.4 an AssertionFailedError from WicketTester comes back as one, with its expected and actual values")
        void givenTheCustomerLabelOfGlobex_whenAssertingACME_thenExpectedAndActualAreKept() {
            // given
            var customer = globex;

            // when
            var failure = catchThrowableOfType(AssertionFailedError.class, () -> kit.assertLabel(customer, "ACME"));

            // then
            assertThat(failure).hasMessageStartingWith("a Label with id \"customer\"");
            assertThat(failure.getExpected().getEphemeralValue()).isEqualTo("ACME");
            assertThat(failure.getActual().getEphemeralValue()).isEqualTo("Globex");
        }
    }

    @Nested
    @DisplayName("R8 hand over to code the testkit doesn't wrap")
    class HandOver {

        @Test
        @DisplayName("R8.1 pathOf returns the page-relative path, which the tester's own methods accept")
        void givenTheCustomerLabelOfGlobex_whenAskingForItsPath_thenTheTesterAcceptsIt() {
            // given
            var customer = locate(Label.class).withId("customer").inRowOf(Order.GLOBEX_42);

            // when
            var path = kit.pathOf(customer);

            // then
            assertThat(path).isEqualTo("orders:1:customer");
            tester.assertLabel(path, "Globex");
        }

        @Test
        @DisplayName("R8.3 all returns typed matches in tree order")
        void givenRepeatedCustomers_whenAskingForAll_thenTheLabelsAreInTreeOrder() {
            // given
            var customers = locate(Label.class).withId("customer");

            // when
            List<Label> labels = kit.all(customers);

            // then
            assertThat(labels).extracting(Component::getPageRelativePath)
                .containsExactly("orders:0:customer", "orders:1:customer", "orders:2:customer");
        }

        @Test
        @DisplayName("R8.3 all can return no matches on the next page")
        void givenNavigationToAnOrder_whenAskingForAllShipLinks_thenTheListIsEmpty() {
            // given
            var ship = locate(AjaxLink.class).withId("ship");
            tester.clickLink("orders:1:details");

            // when
            var links = kit.all(ship);

            // then
            assertThat(links).isEmpty();
        }

        @Test
        @DisplayName("R8.4 exists stops as soon as one component matches")
        void givenThreeCustomers_whenTestingExistence_thenOnlyTheFirstIsRead() {
            // given
            var seen = new ArrayList<Label>();
            var customers = locate(Label.class).withId("customer").matching(seen::add, "is recorded");

            // when
            boolean found = kit.exists(customers);

            // then
            assertThat(found).isTrue();
            assertThat(seen).hasSize(1);
        }

        @Test
        @DisplayName("R8.4 exists respects explicit visibility")
        void givenAHiddenLabel_whenLookingForAVisibleOne_thenItDoesNotExist() {
            // given
            var secret = locate(Label.class).withId("secret").visible();

            // when
            boolean found = kit.exists(secret);

            // then
            assertThat(found).isFalse();
        }

        @Test
        @DisplayName("R8.5 texts returns what the matches show, through their converters and without escaping")
        void givenAListOfOrders_whenAskingForTheTextsOfTheirNumbersAndCustomers_thenTheyReadAsShown() {
            // given
            tester.startPage(OrderTablePage.class);
            var orders = locate(ListView.class).withId("orders");
            var some = locate(ListView.class).withId("some");

            // when
            var numbers = kit.texts(locate(Label.class).withId("number").inside(orders));
            var customers = kit.texts(locate(Label.class).withId("customer").inside(some));

            // then
            assertThat(numbers).containsExactly("41", "42", "44");
            assertThat(customers).containsExactly("ACME", "O'Brien & Sons");
        }

        @Test
        @DisplayName("R8.5 texts leaves out hidden matches and shows whitespace as a browser does")
        void givenLabelsHiddenInSomeRowsAndARemarkWithLineBreaks_whenAskingForTheirTexts_thenOnlyShownTextIsReturned() {
            // given
            tester.startPage(OrderTablePage.class);
            var orders = locate(ListView.class).withId("orders");

            // when
            var vips = kit.texts(locate(Label.class).withId("vip").inside(orders));
            var remarks = kit.texts(locate(Label.class).withId("remark").inside(orders));

            // then
            assertThat(vips).containsExactly("VIP");
            assertThat(remarks).containsExactly("Call first", "", "");
        }

        @Test
        @DisplayName("R8.5 texts returns an empty list when nothing matches")
        void givenAPageWithoutShipLinks_whenAskingForTheirTexts_thenTheListIsEmpty() {
            // given
            tester.startPage(OrderTablePage.class);

            // when
            var texts = kit.texts(locate(Label.class).withId("ship"));

            // then
            assertThat(texts).isEmpty();
        }

        @Test
        @DisplayName("R8.5 texts follows the order of the page for a ListView that reuses its items")
        void givenReusedRowsAfterMovingBackOneItem_whenAskingForTheNumbers_thenTheyComeInIndexOrder() {
            // given
            var page = new OrderTablePage();
            var list = (ListView<?>) page.get("orders");
            list.setReuseItems(true).setViewSize(2).setStartIndex(1);
            tester.startPage(page);
            list.setStartIndex(0);
            tester.startPage(page);

            // when
            var numbers = kit.texts(locate(Label.class).withId("number"));

            // then
            assertThat(numbers).containsExactly("41", "42");
            assertThat(kit.all(locate(Label.class).withId("number"))).extracting(Label::getDefaultModelObjectAsString)
                .containsExactly("42", "41");
        }

        @Test
        @DisplayName("R8.6 a match whose model object cannot be read fails with a message that says so")
        void givenAContainerWhoseModelThrows_whenAskingForItsTexts_thenTheFailureNamesTheMatch() {
            // given
            tester.startPage(OrderTablePage.class);
            var boxes = locate(WebMarkupContainer.class).withId("box");

            // when
            var failure = catchThrowable(() -> kit.texts(boxes));

            // then
            assertThat(failure)
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("a WebMarkupContainer with id \"box\" (at some:0:box): the component's model object cannot be read")
                .hasRootCauseInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("R8.2 one returns the located component, typed as the locator's type")
        void givenTheTitle_whenAskingForTheComponent_thenTheLabelItselfIsReturned() {
            // given
            var title = locate(Label.class).withId("title");

            // when
            Label located = kit.one(title);

            // then
            assertThat(located).isSameAs(tester.getComponentFromLastRenderedPage("title"));
        }
    }
}
