package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.apache.wicket.feedback.FeedbackMessage.ERROR;
import static org.apache.wicket.feedback.FeedbackMessage.FATAL;
import static org.apache.wicket.feedback.FeedbackMessage.INFO;
import static org.apache.wicket.feedback.FeedbackMessage.UNDEFINED;
import static org.apache.wicket.feedback.FeedbackMessage.WARNING;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import dev.jbaby.wicket.testkit.fixtures.FeedbackPage;
import dev.jbaby.wicket.testkit.locator.Locator;
import org.apache.wicket.feedback.FencedFeedbackPanel;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.markup.html.panel.FeedbackPanel;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests click the links of a rendered `FeedbackPage`, whose Javadoc shows its component tree.
@SuppressWarnings("rawtypes")
class FeedbackTests {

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

    void click(String id) {
        kit.click(locate(Link.class).withId(id));
    }

    @Test
    @DisplayName("R5.7 assertFeedback checks the panel's messages and their level")
    void assertFeedbackChecksTheMessagesAndTheirLevel() {
        click("saved");

        kit.assertFeedback(feedback, INFO, "Order saved.");
        assertAll(
            () -> assertThatThrownBy(() -> kit.assertFeedback(feedback, INFO, "Order shipped."))
                .isInstanceOf(AssertionError.class)
                .hasMessageStartingWith("a FeedbackPanel with id \"feedback\" (at feedback): "),
            () -> assertThatThrownBy(() -> kit.assertFeedback(feedback, ERROR, "Order saved."))
                .isInstanceOf(AssertionError.class));
    }

    @Test
    @DisplayName("R5.7 assertFeedback fails for a message at the wrong level")
    void assertFeedbackFailsForTheWrongLevel() {
        click("savedAsError");

        kit.assertFeedback(feedback, ERROR, "Order saved.");
        assertThatThrownBy(() -> kit.assertFeedback(feedback, INFO, "Order saved."))
            .isInstanceOf(AssertionError.class);
    }

    @Test
    @DisplayName("R5.7 assertFeedback fails if the panel also shows a message at another level")
    void assertFeedbackChecksEveryShownMessage() {
        click("savedAndFailed");

        assertAll(
            () -> assertThatThrownBy(() -> kit.assertFeedback(feedback, INFO, "Order saved."))
                .isInstanceOf(AssertionError.class),
            () -> assertThatThrownBy(() -> kit.assertFeedback(feedback, ERROR, "Payment failed."))
                .isInstanceOf(AssertionError.class));
    }

    @Test
    @DisplayName("R5.7 assertFeedback checks only the messages a fenced panel shows")
    void assertFeedbackHonoursTheFence() {
        click("blocked");

        kit.assertFeedback(fenced, ERROR, "Customer is blocked.");
        assertThatThrownBy(() -> kit.assertFeedback(fenced, ERROR, "Payment failed.", "Customer is blocked."))
            .isInstanceOf(AssertionError.class);
    }

    @Test
    @DisplayName("R5.10 assertFeedbackOn checks the component's own messages and their level")
    void assertFeedbackOnChecksTheMessagesAndTheirLevel() {
        click("blocked");

        kit.assertFeedbackOn(customer, ERROR, "Customer is blocked.");
        assertAll(
            () -> assertThatThrownBy(() -> kit.assertFeedbackOn(customer, ERROR, "Customer is unknown."))
                .isInstanceOf(AssertionError.class)
                .hasMessageStartingWith("a TextField with id \"customer\" (at order:customer): ")
                .hasMessageContaining("Customer is blocked."),
            () -> assertThatThrownBy(() -> kit.assertFeedbackOn(customer, INFO, "Customer is blocked."))
                .isInstanceOf(AssertionError.class));
    }

    @Test
    @DisplayName("R5.11 assertNoFeedbackOn checks that the component has no messages")
    void assertNoFeedbackOnChecksForNone() {
        kit.assertNoFeedbackOn(customer);

        click("blocked");

        assertThatThrownBy(() -> kit.assertNoFeedbackOn(customer))
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a TextField with id \"customer\" (at order:customer): ")
            .hasMessageContaining("Customer is blocked.");
    }

    @Test
    @DisplayName("R5.12 assertNoFeedback checks that the panel shows no messages")
    void assertNoFeedbackChecksForNone() {
        kit.assertNoFeedback(feedback);

        click("saved");

        assertThatThrownBy(() -> kit.assertNoFeedback(feedback))
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a FeedbackPanel with id \"feedback\" (at feedback): ");
    }

    @Test
    @DisplayName("R5.13 assertFeedback and assertFeedbackOn reject an unknown level")
    void unknownLevelsAreRejected() {
        var levels = "DEBUG, INFO, SUCCESS, WARNING, ERROR or FATAL";

        assertAll(
            () -> assertThatIllegalArgumentException().isThrownBy(() -> kit.assertFeedback(feedback, 42, "x"))
                .withMessageContaining(levels).withMessageContaining("42"),
            () -> assertThatIllegalArgumentException()
                .isThrownBy(() -> kit.assertFeedback(feedback, UNDEFINED, "x"))
                .withMessageContaining(levels),
            () -> assertThatIllegalArgumentException().isThrownBy(() -> kit.assertFeedbackOn(customer, 42, "x"))
                .withMessageContaining(levels).withMessageContaining("42"));
    }

    @Test
    @DisplayName("R5.14 assertFeedback and assertFeedbackOn without messages point to assertNoFeedback")
    void noMessagesAreRejected() {
        assertAll(
            () -> assertThatIllegalArgumentException().isThrownBy(() -> kit.assertFeedback(feedback, INFO))
                .withMessageContaining("assertNoFeedback("),
            () -> assertThatIllegalArgumentException().isThrownBy(() -> kit.assertFeedbackOn(customer, ERROR))
                .withMessageContaining("assertNoFeedbackOn("));
    }

    @Test
    @DisplayName("R7.5 a message at another level fails with a message that names both levels")
    void wrongLevelsAreReported() {
        click("savedAsError");

        assertThatThrownBy(() -> kit.assertFeedback(feedback, INFO, "Order saved."))
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a FeedbackPanel with id \"feedback\" (at feedback): "
                + "expected only INFO messages, but found ERROR \"Order saved.\"");
    }

    @Test
    @DisplayName("R7.5 every message at another level is listed, for a component as well")
    void everyWrongLevelIsListed() {
        click("blocked");

        assertAll(
            () -> assertThatThrownBy(() -> kit.assertFeedbackOn(customer, WARNING, "Customer is blocked."))
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("a TextField with id \"customer\" (at order:customer): "
                    + "expected only WARNING messages, but found ERROR \"Customer is blocked.\""),
            () -> assertThatThrownBy(() -> kit.assertFeedback(feedback, FATAL, "Payment failed.", "Customer is blocked."))
                .isExactlyInstanceOf(AssertionError.class)
                .hasMessage("a FeedbackPanel with id \"feedback\" (at feedback): expected only FATAL messages, "
                    + "but found ERROR \"Payment failed.\", ERROR \"Customer is blocked.\""));
    }

    @Test
    @DisplayName("R7.5 different texts fail with WicketTester's message, before the levels are checked")
    void textsAreComparedFirst() {
        click("savedAsError");

        assertThatThrownBy(() -> kit.assertFeedback(feedback, INFO, "Order shipped."))
            .isInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a FeedbackPanel with id \"feedback\" (at feedback): ")
            .message().doesNotContain("expected only");
    }
}
