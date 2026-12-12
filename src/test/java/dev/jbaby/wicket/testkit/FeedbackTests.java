package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.apache.wicket.feedback.FeedbackMessage.DEBUG;
import static org.apache.wicket.feedback.FeedbackMessage.ERROR;
import static org.apache.wicket.feedback.FeedbackMessage.FATAL;
import static org.apache.wicket.feedback.FeedbackMessage.INFO;
import static org.apache.wicket.feedback.FeedbackMessage.SUCCESS;
import static org.apache.wicket.feedback.FeedbackMessage.UNDEFINED;
import static org.apache.wicket.feedback.FeedbackMessage.WARNING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.jbaby.wicket.testkit.fixtures.FeedbackPage;
import dev.jbaby.wicket.testkit.locator.Locator;
import java.io.Serializable;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.apache.wicket.feedback.FencedFeedbackPanel;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.panel.FeedbackPanel;
import org.apache.wicket.model.Model;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests click the links of a rendered `FeedbackPage`, whose Javadoc shows its component tree.
@SuppressWarnings("rawtypes")
class FeedbackTests {

    static final String REQUIRED_CUSTOMER = "'Customer' is required.";

    final Locator<FeedbackPanel> feedback = locate(FeedbackPanel.class).withId("feedback");
    final Locator<FencedFeedbackPanel> fenced = locate(FencedFeedbackPanel.class).withId("fenced");
    final Locator<TextField> customer = locate(TextField.class).withId("customer");

    WicketTester tester;
    WicketTestkit kit;

    @BeforeEach
    void renderFeedbackPage() {
        tester = new WicketTester();
        kit = WicketTestkit.of(tester);
        tester.startPage(FeedbackPage.class);
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    /// Clicks one of the page's links, each of which says something at some level.
    void click(String link) {
        kit.click(locate(Link.class).withId(link));
    }

    void submitWithoutRequiredCustomer() {
        TextField<?> field = kit.one(customer);
        field.setRequired(true).setLabel(Model.of("Customer"));
        kit.form("order").set("customer", "").submit();
    }

    void reportRepeatedError() {
        var field = kit.one(customer);
        field.error("Blocked");
        field.error("Unknown");
        field.error("Blocked");
    }

    @Test
    @DisplayName("R5.15 the sole visible panel retains its fence")
    void givenOnlyTheFencedPanelIsVisible_whenAssertingFeedback_thenOnlyItsMessagesCount() {
        // given
        kit.one(feedback).setVisible(false);
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(ERROR, "Customer is blocked."));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.15 assertNoFeedback checks the sole visible panel")
    void givenAnEmptyPanelAndAHiddenOne_whenAssertingNoFeedback_thenItPasses() {
        // given
        kit.one(fenced).setVisible(false);

        // when
        var failure = catchThrowable(kit::assertNoFeedback);

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.15 assertNoFeedback cannot overlook messages on the only visible panel")
    void givenAnErrorOnTheVisiblePanel_whenAssertingNoFeedback_thenItFails() {
        // given
        kit.one(fenced).setVisible(false);
        click("savedAsError");

        // when
        var failure = catchThrowable(kit::assertNoFeedback);

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("at feedback");
    }

    @Test
    @DisplayName("R5.16 assertError compares the validation text of the only visible panel")
    void givenARequiredField_whenAssertingItsValidationTextWithTheShortcut_thenItPasses() {
        // given
        kit.one(fenced).setVisible(false);
        submitWithoutRequiredCustomer();

        // when
        var failure = catchThrowable(() -> kit.assertError(REQUIRED_CUSTOMER));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.15 an absent panel cannot stand in for an empty one")
    void givenOnlyHiddenPanels_whenAssertingNoFeedback_thenItFails() {
        // given
        kit.one(feedback).setVisible(false);
        kit.one(fenced).setVisible(false);

        // when
        var failure = catchThrowable(kit::assertNoFeedback);

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("but found none");
    }

    @Test
    @DisplayName("R5.15 feedback shortcuts require exactly one visible panel before comparing messages")
    void givenTwoVisiblePanels_whenOnlyOneHasTheMessage_thenTheFailureNamesBoth() {
        // given
        click("saved");

        // when
        var failure = catchThrowable(() -> kit.assertInfo("Order saved."));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class)
            .hasMessageContaining("but found 2").hasMessageContaining("feedback").hasMessageContaining("order:fenced");
    }

    static Stream<Arguments> levelAssertions() {
        return Stream.of(
            level(DEBUG, kit -> kit.assertDebug("Message")),
            level(INFO, kit -> kit.assertInfo("Message")),
            level(SUCCESS, kit -> kit.assertSuccess("Message")),
            level(WARNING, kit -> kit.assertWarning("Message")),
            level(ERROR, kit -> kit.assertError("Message")),
            level(FATAL, kit -> kit.assertFatal("Message")));
    }

    static Arguments level(int level, Consumer<WicketTestkit> assertion) {
        return Arguments.of(level, assertion);
    }

    @ParameterizedTest
    @MethodSource("levelAssertions")
    @DisplayName("R5.16 each named assertion checks the corresponding feedback level")
    void givenAMessageAtOneLevel_whenUsingItsShortcut_thenItPasses(int level, Consumer<WicketTestkit> assertion) {
        // given
        var page = new FeedbackPage();
        page.get("order:fenced").setVisible(false);
        page.getFeedbackMessages().add(page, "Message", level);
        tester.startPage(page);

        // when
        var failure = catchThrowable(() -> assertion.accept(kit));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.16 the shortcut rejects the right text at the wrong level")
    void givenAnInfoMessage_whenAssertingAnError_thenTheFailureNamesBothLevels() {
        // given
        kit.one(fenced).setVisible(false);
        click("saved");

        // when
        var failure = catchThrowable(() -> kit.assertError("Order saved."));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("expected only ERROR")
            .hasMessageContaining("found INFO");
    }

    @Test
    @DisplayName("R5.16 repeated expectations cannot replace a different error")
    void givenTwoDifferentErrors_whenAssertingOneTwiceWithTheShortcut_thenItFails() {
        // given
        kit.one(fenced).setVisible(false);
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertError("Payment failed.", "Payment failed."));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("Customer is blocked.");
    }

    @Test
    @DisplayName("R5.16 a shortcut without messages points to assertNoFeedback before resolving a panel")
    void givenNoMessages_whenCallingAssertError_thenItSuggestsTheEmptyCheck() {
        // given
        var empty = new Serializable[0];

        // when
        var failure = catchThrowable(() -> kit.assertError(empty));

        // then
        assertThat(failure).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("assertNoFeedback()");
    }

    @Test
    @DisplayName("R5.7 assertFeedback passes for the panel's messages at their level")
    void givenOrderSavedAsInfo_whenAssertingItAsInfo_thenItPasses() {
        // given
        click("saved");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, INFO, "Order saved."));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.7 assertFeedback fails for another text")
    void givenOrderSavedAsInfo_whenAssertingAnotherText_thenItFailsNamingThePanel() {
        // given
        click("saved");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, INFO, "Order shipped."));

        // then
        assertThat(failure)
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a FeedbackPanel with id \"feedback\" (at feedback): ");
    }

    @Test
    @DisplayName("R5.7 assertFeedback fails for a message at another level")
    void givenOrderSavedAsInfo_whenAssertingItAsError_thenItFails() {
        // given
        click("saved");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, ERROR, "Order saved."));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class);
    }

    @Test
    @DisplayName("R5.7 assertFeedback fails if the panel also shows a message at another level")
    void givenOrderSavedAndPaymentFailed_whenAssertingOnlyTheInfo_thenItFails() {
        // given
        click("savedAndFailed");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, INFO, "Order saved."));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class);
    }

    @Test
    @DisplayName("R5.7 assertFeedback counts only the messages a fenced panel shows")
    void givenErrorsInsideAndOutsideTheFence_whenAssertingTheFencedPanel_thenOnlyTheInsideCounts() {
        // given
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(fenced, ERROR, "Customer is blocked."));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.7 a panel's display limit leaves the full filtered model available to assertFeedback")
    void givenALimitedPanel_whenTwoErrorsOccur_thenThePanelModelContainsBothAndTheListShowsOne() {
        // given
        kit.one(feedback).setMaxMessages(1);
        click("blocked");

        // when
        kit.assertFeedback(feedback, ERROR, "Payment failed.", "Customer is blocked.");
        var missing = catchThrowable(() -> kit.assertFeedback(feedback, ERROR, "Payment failed."));

        // then
        assertThat(missing).isInstanceOf(AssertionError.class).hasMessageContaining("actually '2'");
        kit.assertRows(locate(ListView.class).withId("messages").inside(feedback), """
            | message         |
            | Payment failed. |
            """);
    }

    @Test
    @DisplayName("R5.7 a repeated expectation cannot stand in for another error on the panel")
    void givenTwoDifferentErrors_whenExpectingOneTwice_thenTheFailureNamesTheOther() {
        // given
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, ERROR, "Payment failed.", "Payment failed."));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a FeedbackPanel with id \"feedback\" (at feedback): ")
            .hasMessageContaining("Customer is blocked.");
    }

    @Test
    @DisplayName("R5.7 a panel can show repeated messages alongside a different message")
    void givenTwoEqualMessagesOnThePanel_whenAssertingBothInAnotherOrder_thenItPasses() {
        // given
        reportRepeatedError();

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, ERROR, "Unknown", "Blocked", "Blocked"));

        // then
        assertThat(failure).isNull();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"feedback", "fenced"})
    @DisplayName("R5.7 assertFeedback accepts a validation error's displayed text")
    void givenARequiredFieldLeftEmpty_whenAssertingTheDisplayedErrorOnThePanel_thenItPasses(String panelId) {
        // given
        submitWithoutRequiredCustomer();
        var panel = locate(FeedbackPanel.class).withId(panelId);

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(panel, ERROR, REQUIRED_CUSTOMER));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.10 assertFeedbackOn accepts a validation error's displayed text")
    void givenARequiredFieldLeftEmpty_whenAssertingTheDisplayedErrorOnTheField_thenItPasses() {
        // given
        submitWithoutRequiredCustomer();

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, ERROR, REQUIRED_CUSTOMER));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.10 assertFeedbackOn accepts repeated messages in any order")
    void givenARepeatedError_whenExpectingItTwiceInAnotherOrder_thenItPasses() {
        // given
        reportRepeatedError();

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, ERROR, "Unknown", "Blocked", "Blocked"));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.10 assertFeedbackOn rejects the wrong occurrence counts")
    void givenARepeatedError_whenExpectingAnotherErrorTwice_thenItFails() {
        // given
        reportRepeatedError();

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, ERROR, "Blocked", "Unknown", "Unknown"));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a TextField with id \"customer\" (at order:customer): ")
            .hasMessageContaining("Blocked").hasMessageContaining("Unknown");
    }

    @Test
    @DisplayName("R5.10 assertFeedbackOn passes for the component's own messages at their level")
    void givenABlockedCustomer_whenAssertingItsErrorOnTheField_thenItPasses() {
        // given
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, ERROR, "Customer is blocked."));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.10 assertFeedbackOn fails for another text, naming the field and its message")
    void givenABlockedCustomer_whenAssertingAnotherText_thenItFailsNamingTheFieldAndItsMessage() {
        // given
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, ERROR, "Customer is unknown."));

        // then
        assertThat(failure)
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a TextField with id \"customer\" (at order:customer): ")
            .hasMessageContaining("Customer is blocked.");
    }

    @Test
    @DisplayName("R5.11 assertNoFeedbackOn passes for a component without messages")
    void givenNothingWasSaid_whenAssertingNoFeedbackOnTheField_thenItPasses() {
        // given
        tester.startPage(FeedbackPage.class);

        // when
        var failure = catchThrowable(() -> kit.assertNoFeedbackOn(customer));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.11 assertNoFeedbackOn fails for a component with a message, naming it")
    void givenABlockedCustomer_whenAssertingNoFeedbackOnTheField_thenItFailsNamingTheMessage() {
        // given
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertNoFeedbackOn(customer));

        // then
        assertThat(failure)
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a TextField with id \"customer\" (at order:customer): ")
            .hasMessageContaining("Customer is blocked.");
    }

    @Test
    @DisplayName("R5.12 assertNoFeedback passes for a panel without messages")
    void givenNothingWasSaid_whenAssertingNoFeedback_thenItPasses() {
        // given
        tester.startPage(FeedbackPage.class);

        // when
        var failure = catchThrowable(() -> kit.assertNoFeedback(feedback));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R5.12 assertNoFeedback fails for a panel that shows a message")
    void givenOrderSaved_whenAssertingNoFeedback_thenItFailsNamingThePanel() {
        // given
        click("saved");

        // when
        var failure = catchThrowable(() -> kit.assertNoFeedback(feedback));

        // then
        assertThat(failure)
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a FeedbackPanel with id \"feedback\" (at feedback): ");
    }

    @Test
    @DisplayName("R5.13 assertFeedback rejects an unknown level, naming the levels")
    void givenAnUnknownLevel_whenAssertingFeedback_thenItIsRejectedNamingTheLevels() {
        // given
        var unknownLevel = 42;

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, unknownLevel, "Order saved."));

        // then
        assertThat(failure)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("level must be one of FeedbackMessage's DEBUG, INFO, SUCCESS, WARNING, ERROR or FATAL,"
                + " but was 42");
    }

    @Test
    @DisplayName("R5.13 assertFeedback rejects UNDEFINED, which pages don't say")
    void givenTheUndefinedLevel_whenAssertingFeedback_thenItIsRejected() {
        // given
        var undefined = UNDEFINED;

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, undefined, "Order saved."));

        // then
        assertThat(failure).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("R5.13 assertFeedbackOn rejects an unknown level as well")
    void givenAnUnknownLevel_whenAssertingFeedbackOnAField_thenItIsRejected() {
        // given
        var unknownLevel = 42;

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, unknownLevel, "Customer is blocked."));

        // then
        assertThat(failure).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("but was 42");
    }

    @Test
    @DisplayName("R5.14 assertFeedback without messages points to assertNoFeedback")
    void givenNoMessages_whenAssertingFeedback_thenItIsRejectedPointingToAssertNoFeedback() {
        // given
        var noMessages = new Serializable[0];

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, INFO, noMessages));

        // then
        assertThat(failure)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("expectedMessages must not be empty; to assert that there are none, use assertNoFeedback(panel)");
    }

    @Test
    @DisplayName("R5.14 assertFeedbackOn without messages points to assertNoFeedbackOn")
    void givenNoMessages_whenAssertingFeedbackOnAField_thenItIsRejectedPointingToAssertNoFeedbackOn() {
        // given
        var noMessages = new Serializable[0];

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, ERROR, noMessages));

        // then
        assertThat(failure)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("expectedMessages must not be empty; to assert that there are none, "
                + "use assertNoFeedbackOn(component)");
    }

    @Test
    @DisplayName("R7.5 a message at another level fails with a message that names both levels")
    void givenOrderSavedAsError_whenAssertingItAsInfo_thenTheFailureNamesBothLevels() {
        // given
        click("savedAsError");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, INFO, "Order saved."));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a FeedbackPanel with id \"feedback\" (at feedback): "
                + "expected only INFO messages, but found ERROR \"Order saved.\"");
    }

    @Test
    @DisplayName("R7.5 a component's message at another level fails the same way")
    void givenABlockedCustomer_whenAssertingItsErrorAsWarning_thenTheFailureNamesBothLevels() {
        // given
        click("blocked");

        // when
        var failure = catchThrowable(() -> kit.assertFeedbackOn(customer, WARNING, "Customer is blocked."));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a TextField with id \"customer\" (at order:customer): "
                + "expected only WARNING messages, but found ERROR \"Customer is blocked.\"");
    }

    @Test
    @DisplayName("R7.5 every message at another level is listed")
    void givenTwoErrors_whenAssertingThemAsFatal_thenTheFailureListsBoth() {
        // given
        click("blocked");

        // when
        var failure = catchThrowable(
            () -> kit.assertFeedback(feedback, FATAL, "Payment failed.", "Customer is blocked."));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a FeedbackPanel with id \"feedback\" (at feedback): expected only FATAL messages, "
                + "but found ERROR \"Payment failed.\", ERROR \"Customer is blocked.\"");
    }

    @Test
    @DisplayName("R7.5 different texts fail with WicketTester's message, before the levels are checked")
    void givenOrderSavedAsError_whenAssertingAnotherTextAsInfo_thenWicketTestersFailureComesFirst() {
        // given
        click("savedAsError");

        // when
        var failure = catchThrowable(() -> kit.assertFeedback(feedback, INFO, "Order shipped."));

        // then
        assertThat(failure)
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a FeedbackPanel with id \"feedback\" (at feedback): ")
            .message().doesNotContain("expected only");
    }
}
