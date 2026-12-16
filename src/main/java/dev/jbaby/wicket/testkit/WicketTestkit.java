package dev.jbaby.wicket.testkit;

import dev.jbaby.wicket.testkit.locator.Locator;
import dev.jbaby.wicket.testkit.locator.Words;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.apache.wicket.Component;
import org.apache.wicket.MarkupContainer;
import org.apache.wicket.Page;
import org.apache.wicket.ajax.AjaxEventBehavior;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.ajax.markup.html.AjaxFallbackLink;
import org.apache.wicket.ajax.markup.html.IAjaxLink;
import org.apache.wicket.ajax.markup.html.form.AjaxSubmitLink;
import org.apache.wicket.feedback.ComponentFeedbackMessageFilter;
import org.apache.wicket.feedback.FeedbackMessage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.SubmitLink;
import org.apache.wicket.markup.html.form.ValidationErrorFeedback;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.markup.html.panel.FeedbackPanel;
import org.apache.wicket.markup.repeater.AbstractRepeater;
import org.apache.wicket.util.convert.IConverter;
import org.apache.wicket.util.tester.WicketTester;
import org.apache.wicket.util.tester.WicketTesterHelper;
import org.opentest4j.AssertionFailedError;
import org.opentest4j.ValueWrapper;

/// Acts on and asserts about the components that locators find, through a `WicketTester` the
/// test already has.
///
/// Locators search the last rendered page. Actions and single-component assertions require
/// exactly one match. Use [#all], [#exists] or [#assertCount] for any number of matches.
/// The tester stays usable as before.
///
/// ```java
/// WicketTestkit kit = WicketTestkit.of(tester);
/// tester.startPage(OrdersPage.class);
///
/// kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order));
/// kit.assertLabel(locate(Label.class).withId("status").inRowOf(order), "shipped");
/// ```
///
/// Every failure is an `AssertionError` whose message names the locator's criteria and, once a
/// component was found, its path. When a `WicketTester` assertion fails with expected and actual
/// values, they are kept, so IDEs can show their diff.
public final class WicketTestkit {

    /// How many matches a failure message lists, as the locator's own messages do.
    private static final int MAX_MATCHES = 10;

    /// The levels a feedback assertion takes, with their names as
    /// `FeedbackMessage.getLevelAsString()` gives them.
    private static final Map<Integer, String> LEVELS = levels();

    private static final Locator<FeedbackPanel> VISIBLE_PANEL = Locator.locate(FeedbackPanel.class).visible();

    private final WicketTester tester;

    private WicketTestkit(WicketTester tester) {
        this.tester = tester;
    }

    /// Wraps a tester. The testkit always works on the page the tester rendered last.
    ///
    /// ```java
    /// WicketTestkit kit = WicketTestkit.of(new WicketTester(new MyApplication()));
    /// ```
    ///
    /// @param tester the tester to act and assert through
    /// @return a testkit for that tester
    public static WicketTestkit of(WicketTester tester) {
        return new WicketTestkit(notNull(tester, "tester"));
    }

    /// Makes every request the tester sends from now on look like one from the application's own
    /// pages: it carries the Fetch Metadata header `sec-fetch-site: same-origin`, as a browser's
    /// does. An application that installs Wicket's `ResourceIsolationRequestCycleListener`
    /// otherwise refuses every click, submit and Ajax request of the tester with 403.
    ///
    /// ```java
    /// WicketTestkit kit = WicketTestkit.of(tester).sameOrigin();
    /// ```
    ///
    /// The setting belongs to the tester: it holds for page starts, redirects and the tester's
    /// own methods too, through every wrapper of the tester, until the tester is discarded. There
    /// is no way to turn it off. A request that carries a `sec-fetch-site` header already keeps
    /// it, so a test can still send a cross-site request:
    ///
    /// ```java
    /// tester.getRequest().setHeader("sec-fetch-site", "cross-site");
    /// ```
    ///
    /// Write the header's name in lower case: the tester's mock request, unlike a servlet
    /// container, matches header names case-sensitively, and Wicket asks for it in lower case.
    ///
    /// @return this testkit
    public WicketTestkit sameOrigin() {
        SameOriginRequests.install(tester);
        return this;
    }

    /// Clicks a link, through Ajax if it is an Ajax link, as `WicketTester.clickLink` does.
    ///
    /// ```java
    /// kit.click(locate(Link.class).withId("details").inRowOf(order));
    /// ```
    ///
    /// @param link the locator of the link
    /// @throws AssertionError also if the submission would mix inputs from different components
    public void click(Locator<?> link) {
        var component = locateVisible(notNull(link, "link"));
        if (component instanceof AjaxSubmitLink submit) {
            PendingForms.of(tester).checkAjaxSubmitLink(link, submit);
        } else if (component instanceof IAjaxLink || component instanceof AjaxFallbackLink<?>) {
            var behaviors = WicketTesterHelper.findAjaxEventBehaviors(component, "click");
            executeAjax(link, component, behaviors, () -> tester.clickLink(component));
            return;
        } else if (component instanceof SubmitLink submit) {
            PendingForms.of(tester).checkSubmit(link, component, submit.getForm());
        }
        delegate(link, component, () -> tester.clickLink(component));
    }

    /// Fires an Ajax event on a component, as `WicketTester.executeAjaxEvent` does.
    ///
    /// ```java
    /// kit.ajax(locate(WebMarkupContainer.class).withId("row").inRowOf(order), "dblclick");
    /// ```
    ///
    /// The event uses the current request, including pending form input. A field update
    /// without prepared input can empty the field. Use [FormHelper#ajax(Locator, String)]
    /// to prepare the input and fire the event together.
    ///
    /// Only the first matching behavior receives pending input. A field update checks the
    /// inner fields its behavior processes. Each submission checks the receiving root form
    /// and the marker WicketTester adds for the triggering component. The testkit checks
    /// input names up front. For later submissions it rechecks the names and tests for a
    /// missing value after earlier behaviors run. Their changes stand if a conflict appears.
    ///
    /// @param component the locator of the component
    /// @param event the event, such as `click` or `change`
    /// @throws AssertionError also if the component has no Ajax behavior for the event or the
    ///     event would mix inputs from different components
    public void ajax(Locator<?> component, String event) {
        notNull(event, "event");
        var located = locateVisible(notNull(component, "component"));
        var behaviors = requireAjaxBehaviors(component, located, event);
        executeAjax(component, located, behaviors, () -> tester.executeAjaxEvent(located, event));
    }

    private void executeAjax(Locator<?> locator, Component action, List<AjaxEventBehavior> behaviors,
            Runnable dispatch) {
        // Reject known conflicts before sending even the first request.
        var pending = PendingForms.of(tester);
        boolean laterSubmit = false;
        for (int i = 0; i < behaviors.size(); i++) {
            var behavior = behaviors.get(i);
            pending.checkAjax(locator, action, behavior, i == 0 ? PendingForms.Input.CURRENT : PendingForms.Input.FRESH);
            laterSubmit |= i > 0 && behavior instanceof AjaxFormSubmitBehavior;
        }
        if (!laterSubmit) {
            delegate(locator, action, dispatch);
            return;
        }

        // Follow WicketTester's dispatch order, checking each later submit against
        // the tree left by the preceding request. The locator already checked visibility.
        if (!action.isEnabledInHierarchy()) {
            throw new AssertionError(prefix(locator, action) + "the component is not enabled in hierarchy");
        }
        for (int i = 0; i < behaviors.size(); i++) {
            var behavior = behaviors.get(i);
            if (i > 0 && behavior instanceof AjaxFormSubmitBehavior) {
                PendingForms.of(tester).checkAjax(locator, action, behavior, PendingForms.Input.CURRENT);
            }
            delegate(locator, action, () -> tester.executeBehavior(behavior));
        }
    }

    /// Starts filling in a form, from its current values, as `WicketTester.newFormTester` does.
    ///
    /// ```java
    /// kit.form(locate(Form.class).withId("order"))
    ///     .set(locate(TextField.class).withId("customer"), "ACME")
    ///     .choose(locate(DropDownChoice.class).withId("country"), "Switzerland")
    ///     .submit(locate(Button.class).withId("save"));
    /// ```
    ///
    /// @param form the locator of the form
    /// @return a helper that locates fields and buttons inside that form
    /// @throws AssertionError also if an input name or submit marker conflicts with another
    ///     component in this form or with a pending form
    public FormHelper form(@SuppressWarnings("rawtypes") Locator<? extends Form> form) {
        var located = (Form<?>) locateVisible(notNull(form, "form"));
        return PendingForms.of(tester).open(form, located);
    }

    /// Starts filling in the form with a `wicket:id`, as [#form(Locator)] does with
    /// `locate(Form.class).withId(form)`.
    ///
    /// ```java
    /// kit.form("order").set("customer", "ACME").submit("save");
    /// ```
    ///
    /// @param form the `wicket:id` of the form
    /// @return a helper that locates fields and buttons inside that form
    /// @throws AssertionError if no form or several have the id, or as [#form(Locator)]
    public FormHelper form(String form) {
        var located = one(Locator.locate(Form.class).withId(notNull(form, "form")));
        @SuppressWarnings("unchecked") // the named class of a Form is a Form: an anonymous class extends a named one
        var type = (Class<? extends Form<?>>) Words.namedClass(located.getClass());
        return form(Locator.locate(type).withId(form));
    }

    /// Asserts a label's text, as `WicketTester.assertLabel` does.
    ///
    /// ```java
    /// kit.assertLabel(locate(Label.class).withId("customer").inRowOf(order), "ACME");
    /// ```
    ///
    /// @param label the locator of the label
    /// @param expectedText the text the label should show
    public void assertLabel(Locator<? extends Label> label, String expectedText) {
        notNull(expectedText, "expectedText");
        var component = locateVisible(notNull(label, "label"));
        delegate(label, component, () -> tester.assertLabel(component.getPageRelativePath(), expectedText));
    }

    /// Asserts that a component is visible in hierarchy, as `WicketTester.assertVisible` does.
    ///
    /// ```java
    /// kit.assertVisible(locate(Link.class).withId("ship").inRowOf(order));
    /// ```
    ///
    /// @param component the locator of the component
    public void assertVisible(Locator<?> component) {
        var located = locate(notNull(component, "component"));
        delegate(component, located, () -> tester.assertVisible(located.getPageRelativePath()));
    }

    /// Asserts that a component is not visible in hierarchy, as `WicketTester.assertInvisible`
    /// does. The component has to exist; to assert that nothing matches, use
    /// [#assertCount(Locator, int)] with zero.
    ///
    /// ```java
    /// kit.assertInvisible(locate(Link.class).withId("ship").inRowOf(shippedOrder));
    /// ```
    ///
    /// @param component the locator of the component
    public void assertInvisible(Locator<?> component) {
        var located = locate(notNull(component, "component"));
        delegate(component, located, () -> tester.assertInvisible(located.getPageRelativePath()));
    }

    /// Asserts that a component is enabled in hierarchy, as `WicketTester.assertEnabled` does.
    ///
    /// ```java
    /// kit.assertEnabled(locate(Button.class).withId("save"));
    /// ```
    ///
    /// @param component the locator of the component
    public void assertEnabled(Locator<?> component) {
        var located = locateVisible(notNull(component, "component"));
        delegate(component, located, () -> tester.assertEnabled(located.getPageRelativePath()));
    }

    /// Asserts that a component is not enabled in hierarchy, as `WicketTester.assertDisabled`
    /// does.
    ///
    /// ```java
    /// kit.assertDisabled(locate(Button.class).withId("save"));
    /// ```
    ///
    /// @param component the locator of the component
    public void assertDisabled(Locator<?> component) {
        var located = locateVisible(notNull(component, "component"));
        delegate(component, located, () -> tester.assertDisabled(located.getPageRelativePath()));
    }

    /// Asserts a component's model object, as `WicketTester.assertModelValue` does.
    ///
    /// ```java
    /// kit.assertModelObject(locate(TextField.class).withId("customer"), "ACME");
    /// ```
    ///
    /// @param component the locator of the component
    /// @param expected the model object it should have, compared with `equals`; `null` asserts
    ///     that it has none
    public void assertModelObject(Locator<?> component, Object expected) {
        var located = locateVisible(notNull(component, "component"));
        delegate(component, located, () -> tester.assertModelValue(located.getPageRelativePath(), expected));
    }

    /// Asserts the messages in a feedback panel's filtered model. It must contain exactly the
    /// given messages in any order, counting repeats, all at the given level. Give validation errors as
    /// their displayed text. A message at another level fails, so "Order saved." shown as an
    /// error doesn't pass as info.
    ///
    /// ```java
    /// import static org.apache.wicket.feedback.FeedbackMessage.SUCCESS;
    ///
    /// kit.assertFeedback(locate(FeedbackPanel.class), SUCCESS, "Order saved.");
    /// ```
    ///
    /// A `FencedFeedbackPanel` counts only messages inside its fence. The model includes
    /// messages beyond the panel's `setMaxMessages` display limit. To check the displayed rows
    /// of a standard feedback panel, use [#assertRows] on its `messages` list view.
    ///
    /// @param panel the locator of the feedback panel
    /// @param level the level, one of `FeedbackMessage.DEBUG`, `INFO`, `SUCCESS`, `WARNING`,
    ///     `ERROR` and `FATAL`
    /// @param expectedMessages every expected message in the filtered model, at least one
    /// @throws IllegalArgumentException if the level is none of these or there are no messages;
    ///     use [#assertNoFeedback(Locator)] to assert that there are none
    public void assertFeedback(Locator<? extends FeedbackPanel> panel, int level,
            Serializable... expectedMessages) {
        notNull(panel, "panel");
        assertPanelFeedback(panel, level, expectedFeedback(level, expectedMessages, "assertNoFeedback(panel)"));
    }

    private void assertPanelFeedback(Locator<? extends FeedbackPanel> panel, int level, Serializable[] expected) {
        var located = (FeedbackPanel) locateVisible(panel);
        var messages = located.getFeedbackMessagesModel().getObject();
        delegate(panel, located, () -> tester.assertFeedback(located.getPageRelativePath(),
            panelExpectations(expected, messages)));
        requireFeedback(panel, located, level, expected, messages);
    }

    /// Checks the filtered model of the only visible feedback panel, as
    /// [#assertFeedback(Locator, int, Serializable...)] does with `locate(FeedbackPanel.class).visible()`.
    ///
    /// ```java
    /// kit.assertFeedback(ERROR, "Payment failed.", "Customer is blocked.");
    /// ```
    ///
    /// @param level the required [FeedbackMessage] level
    /// @param expectedMessages every expected message, at least one
    /// @throws AssertionError if the page has no visible panel or several, or the messages differ
    /// @throws IllegalArgumentException if the level is unknown or no messages are given
    public void assertFeedback(int level, Serializable... expectedMessages) {
        assertPanelFeedback(VISIBLE_PANEL, level, expectedFeedback(level, expectedMessages, "assertNoFeedback()"));
    }

    /// Calls [#assertFeedback(int, Serializable...)] with `DEBUG` on the only visible panel.
    ///
    /// ```java
    /// kit.assertDebug("Cache refreshed.");
    /// ```
    ///
    /// @param expectedMessages every expected message, at least one
    public void assertDebug(Serializable... expectedMessages) {
        assertFeedback(FeedbackMessage.DEBUG, expectedMessages);
    }

    /// Calls [#assertFeedback(int, Serializable...)] with `INFO` on the only visible panel.
    ///
    /// ```java
    /// kit.assertInfo("Order received.");
    /// ```
    ///
    /// @param expectedMessages every expected message, at least one
    public void assertInfo(Serializable... expectedMessages) {
        assertFeedback(FeedbackMessage.INFO, expectedMessages);
    }

    /// Calls [#assertFeedback(int, Serializable...)] with `SUCCESS` on the only visible panel.
    ///
    /// ```java
    /// kit.assertSuccess("Order saved.");
    /// ```
    ///
    /// @param expectedMessages every expected message, at least one
    public void assertSuccess(Serializable... expectedMessages) {
        assertFeedback(FeedbackMessage.SUCCESS, expectedMessages);
    }

    /// Calls [#assertFeedback(int, Serializable...)] with `WARNING` on the only visible panel.
    ///
    /// ```java
    /// kit.assertWarning("Stock is low.");
    /// ```
    ///
    /// @param expectedMessages every expected message, at least one
    public void assertWarning(Serializable... expectedMessages) {
        assertFeedback(FeedbackMessage.WARNING, expectedMessages);
    }

    /// Calls [#assertFeedback(int, Serializable...)] with `ERROR` on the only visible panel.
    ///
    /// ```java
    /// kit.assertError("Payment failed.");
    /// ```
    ///
    /// @param expectedMessages every expected message, at least one
    public void assertError(Serializable... expectedMessages) {
        assertFeedback(FeedbackMessage.ERROR, expectedMessages);
    }

    /// Calls [#assertFeedback(int, Serializable...)] with `FATAL` on the only visible panel.
    ///
    /// ```java
    /// kit.assertFatal("Service unavailable.");
    /// ```
    ///
    /// @param expectedMessages every expected message, at least one
    public void assertFatal(Serializable... expectedMessages) {
        assertFeedback(FeedbackMessage.FATAL, expectedMessages);
    }

    /// Checks that the only visible feedback panel has an empty filtered model.
    /// If there are several visible panels, use [#assertNoFeedback(Locator)].
    ///
    /// ```java
    /// kit.assertNoFeedback();
    /// ```
    ///
    /// @throws AssertionError if the page has no visible panel or several, or the model has messages
    public void assertNoFeedback() {
        assertNoFeedback(VISIBLE_PANEL);
    }

    /// Asserts that a feedback panel's filtered model is empty at every level, regardless
    /// of the display limit, as `WicketTester.assertFeedback` does without messages.
    ///
    /// ```java
    /// kit.assertNoFeedback(locate(FeedbackPanel.class));
    /// ```
    ///
    /// @param panel the locator of the feedback panel
    public void assertNoFeedback(Locator<? extends FeedbackPanel> panel) {
        var located = locateVisible(notNull(panel, "panel"));
        delegate(panel, located, () -> tester.assertFeedback(located.getPageRelativePath()));
    }

    /// Asserts the feedback messages of one component, such as a form field, and their level:
    /// exactly the given messages, in any order, counting repeats, and every one at that level.
    /// Give validation errors as their displayed text.
    ///
    /// ```java
    /// import static org.apache.wicket.feedback.FeedbackMessage.ERROR;
    ///
    /// kit.assertFeedbackOn(locate(TextField.class).withId("customer"), ERROR, "'Customer' is required.");
    /// ```
    ///
    /// @param component the locator of the component
    /// @param level the level, one of `FeedbackMessage.DEBUG`, `INFO`, `SUCCESS`, `WARNING`,
    ///     `ERROR` and `FATAL`
    /// @param expectedMessages every message the component should have, at least one
    /// @throws IllegalArgumentException if the level is none of these or there are no messages;
    ///     use [#assertNoFeedbackOn(Locator)] to assert that there are none
    public void assertFeedbackOn(Locator<?> component, int level, Serializable... expectedMessages) {
        notNull(component, "component");
        var expected = expectedFeedback(level, expectedMessages, "assertNoFeedbackOn(component)");
        var located = locate(component);
        var filter = new ComponentFeedbackMessageFilter(located);
        delegate(component, located, () -> tester.assertFeedbackMessages(filter, expected));
        requireFeedback(component, located, level, expected, tester.getFeedbackMessages(filter));
    }

    /// Asserts that a component, such as a form field, has no feedback messages, at any level, as
    /// `WicketTester.assertFeedbackMessages` does without messages, with a
    /// `ComponentFeedbackMessageFilter` for it.
    ///
    /// ```java
    /// kit.assertNoFeedbackOn(locate(TextField.class).withId("country"));
    /// ```
    ///
    /// @param component the locator of the component
    public void assertNoFeedbackOn(Locator<?> component) {
        var located = locate(notNull(component, "component"));
        delegate(component, located,
            () -> tester.assertFeedbackMessages(new ComponentFeedbackMessageFilter(located)));
    }

    /// Asserts that the last Ajax response rendered a component, as
    /// `WicketTester.assertComponentOnAjaxResponse` does.
    ///
    /// ```java
    /// kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order));
    /// kit.assertOnAjaxResponse(locate(Label.class).withId("status").inRowOf(order));
    /// ```
    ///
    /// @param component the locator of the component
    public void assertOnAjaxResponse(Locator<?> component) {
        var located = locate(notNull(component, "component"));
        delegate(component, located, () -> tester.assertComponentOnAjaxResponse(located));
    }

    /// Asserts the status of the last response, the response to the last request the tester
    /// handled, after the redirects it followed.
    ///
    /// WicketTester throws a page's exceptions by default, so a page that fails never gets a
    /// status. To see the status the application's exception mapper answers with, as a browser
    /// would, turn that off first:
    ///
    /// ```java
    /// tester.setExposeExceptions(false);
    /// tester.startPage(OrderPage.class, new PageParameters().set("id", 9999));
    /// kit.assertStatus(404);
    /// ```
    ///
    /// @param expected the HTTP status, such as 200 or 404
    /// @throws AssertionFailedError if the last response has another status, with both as its
    ///     expected and actual values
    /// @throws AssertionError if the tester has not handled a request yet
    public void assertStatus(int expected) {
        var response = tester.getLastResponse();
        if (response == null) {
            throw new AssertionError("The tester has not handled a request yet.");
        }
        var actual = response.getStatus();
        if (actual != expected) {
            throw new AssertionFailedError(
                "Expected status " + expected + " for the last response, but it was " + actual + ".", expected, actual);
        }
    }

    /// Asserts that the last response shows a text, as a reader sees it: without tags, scripts,
    /// styles and comments, with character references decoded and every run of whitespace as one
    /// space. The text is compared literally, not as a regular expression, case included.
    ///
    /// ```java
    /// kit.assertText("Plumbing (inactive)");
    /// ```
    ///
    /// Unlike `WicketTester.assertContains`, this finds `Plumbing (inactive)` and `Tom & Jerry` as
    /// the page shows them, whatever the markup around them.
    ///
    /// @param text the text, its whitespace compared as one space
    /// @throws AssertionError if the page doesn't show it, with the page's text from where the
    ///     text's first words are; or if the last response is an Ajax response
    /// @throws IllegalArgumentException if the text is blank
    public void assertText(String text) {
        var expected = searched(text);
        var page = pageText();
        if (!page.contains(expected)) {
            throw new AssertionError("Expected the page to show \"" + expected + "\", but it doesn't; its text: \""
                + excerpt(page, whereLeadingWords(page, expected)) + "\"");
        }
    }

    /// Asserts that the last response doesn't show a text, read as [#assertText] reads it.
    ///
    /// ```java
    /// kit.assertNoText("Gardening");
    /// ```
    ///
    /// @param text the text, its whitespace compared as one space
    /// @throws AssertionError if the page shows it, with the page's text from where it is; or if
    ///     the last response is an Ajax response
    /// @throws IllegalArgumentException if the text is blank
    public void assertNoText(String text) {
        var unexpected = searched(text);
        var page = pageText();
        var at = page.indexOf(unexpected);
        if (at >= 0) {
            throw new AssertionError(
                "Expected the page not to show \"" + unexpected + "\", but it does: \"" + excerpt(page, at) + "\"");
        }
    }

    /// Asserts how many components a locator matches on the last rendered page.
    ///
    /// ```java
    /// kit.assertCount(locate(Label.class).withId("customer"), 3);
    /// kit.assertCount(locate(Link.class).withId("ship").visible(), 0);
    /// ```
    ///
    /// @param locator the locator
    /// @param expected how many components it should match, zero included
    public void assertCount(Locator<?> locator, int expected) {
        notNull(locator, "locator");
        var page = page();
        var matches = locator.all(page);
        if (matches.size() == expected) {
            return;
        }
        var message = new StringBuilder("Expected ").append(expected).append(expected == 1 ? " match" : " matches")
            .append(" for ").append(locator).append(" in ").append(Words.className(page.getClass()))
            .append(", but found ");
        if (matches.isEmpty()) {
            message.append("none.");
        } else {
            message.append(matches.size()).append(':');
            matches.stream().limit(MAX_MATCHES)
                .forEach(match -> message.append("\n  - ").append(match.getPageRelativePath()));
            if (matches.size() > MAX_MATCHES) {
                message.append("\n  - and ").append(matches.size() - MAX_MATCHES).append(" more");
            }
        }
        throw new AssertionError(message.toString());
    }

    /// Compares a repeater's rows with an example table. The header names the `wicket:id`s to
    /// read in every row. Each further line holds the expected cell texts for one row.
    /// A `ListView` follows item index order even when it reuses items. Other repeaters
    /// follow component tree order, which can differ from a custom rendering order.
    ///
    /// ```java
    /// kit.assertRows(locate(ListView.class).withId("orders"), """
    ///     | customer | status  |
    ///     | ACME     | open    |
    ///     | Globex   | shipped |
    ///     """);
    /// ```
    ///
    /// A cell's text is the component's model object as Wicket renders it, but without escaping
    /// markup, so `O'Brien & Sons` is written as it reads, and with whitespace as a browser shows
    /// it. A component that isn't visible counts as empty, and a row that isn't is left out. A
    /// `|` inside a cell is written `\|`, which is `\\|` in a Java text block. When the rows differ,
    /// the failure is an `AssertionFailedError` with both tables as its expected and actual values,
    /// so IDEs show them side by side.
    ///
    /// @param repeater the locator of the repeater, such as a `ListView` or a `DataView`
    /// @param expectedTable the table: a header of `wicket:id`s, then a line per row
    /// @throws AssertionError also if a row has no component with one of the ids, or several
    /// @throws IllegalArgumentException if the table is malformed
    public void assertRows(Locator<? extends AbstractRepeater> repeater, String expectedTable) {
        var expected = Table.parse(notNull(expectedTable, "expectedTable"));
        var located = (AbstractRepeater) locateVisible(notNull(repeater, "repeater"));
        var actual = rowsOf(repeater, located, expected.header());
        if (!actual.equals(expected)) {
            var widths = Table.widths(expected, actual);
            var expectedText = expected.written(widths);
            var actualText = actual.written(widths);
            throw new AssertionFailedError(prefix(repeater, located) + "the rows differ\nexpected:\n" + expectedText
                + "\nbut was:\n" + actualText, expectedText, actualText);
        }
    }

    /// Returns the component a locator finds, for any check this class doesn't wrap.
    ///
    /// ```java
    /// TextField<?> customer = kit.one(locate(TextField.class).withId("customer"));
    /// assertThat(customer.isRequired()).isTrue();
    /// ```
    ///
    /// @param locator the locator
    /// @param <T> the type of the component
    /// @return the component, typed as the locator's type
    public <T extends Component> T one(Locator<T> locator) {
        return notNull(locator, "locator").one(page());
    }

    /// Returns every match on the last rendered page, as [Locator#all] does.
    ///
    /// ```java
    /// List<Label> customers = kit.all(locate(Label.class).withId("customer"));
    /// ```
    ///
    /// @param locator the locator
    /// @param <T> the type of the components
    /// @return all matches in component tree order, empty if none match
    public <T extends Component> List<T> all(Locator<T> locator) {
        return notNull(locator, "locator").all(page());
    }

    /// Returns the text each match shows, in the order of the page: its model object as its
    /// converter writes it, without escaping, and with whitespace as a browser shows it, as
    /// `assertRows` reads cells. Hidden matches show nothing and are left out.
    ///
    /// ```java
    /// assertThat(kit.texts(locate(Label.class).withId("customer"))).contains("Globex");
    /// ```
    ///
    /// The order is the component tree's, except that the items of a `ListView` that reuses its
    /// items come in index order, as Wicket renders them. `all` keeps the tree's order.
    ///
    /// @param locator the locator
    /// @return the texts of the visible matches, empty if none match
    /// @throws AssertionError if a match's model object can't be read or converted to text
    public List<String> texts(Locator<?> locator) {
        notNull(locator, "locator");
        var root = page();
        var matches = Collections.newSetFromMap(new IdentityHashMap<Component, Boolean>());
        matches.addAll(locator.all(root));
        var texts = new ArrayList<String>();
        inPageOrder(root, component -> {
            if (matches.contains(component) && component.isVisibleInHierarchy()) {
                texts.add(shownText(locator, component));
            }
        });
        return texts;
    }

    /// Checks for a match on the last rendered page, stopping at the first one.
    ///
    /// ```java
    /// boolean canContinue = kit.exists(locate(Link.class).withId("next").visible().enabled());
    /// ```
    ///
    /// @param locator the locator
    /// @return whether the locator matches at least one component
    public boolean exists(Locator<?> locator) {
        return notNull(locator, "locator").existsIn(page());
    }

    /// Returns the page-relative path of the component a locator finds, for `WicketTester`
    /// methods this class doesn't wrap. After `startComponentInPage(Class)`, WicketTester
    /// prefixes the started component's own path. To inspect that component, use [#one]
    /// or start it with an instance instead.
    ///
    /// ```java
    /// tester.assertComponent(kit.pathOf(locate(Panel.class).withId("details")), DetailsPanel.class);
    /// ```
    ///
    /// @param locator the locator
    /// @return the path, as `WicketTester` takes it
    public String pathOf(Locator<?> locator) {
        return locate(notNull(locator, "locator")).getPageRelativePath();
    }

    /// A container's children in the order Wicket renders them. ListView renders by index. With
    /// item reuse, a newly added lower index can come after a higher one in the component tree.
    /// Wicket's sorted iterator works on a copy.
    private static Iterable<Component> inRenderOrder(MarkupContainer container) {
        if (container instanceof ListView<?> list && list.getReuseItems()) {
            return () -> list.iterator(Comparator.comparingInt(row -> ((ListItem<?>) row).getIndex()));
        }
        return container;
    }

    /// Visits the component and its descendants in the order Wicket renders them.
    private static void inPageOrder(Component component, Consumer<Component> visit) {
        visit.accept(component);
        if (component instanceof MarkupContainer container) {
            for (var child : inRenderOrder(container)) {
                inPageOrder(child, visit);
            }
        }
    }

    /// The text to look for, its whitespace as one space.
    private static String searched(String text) {
        var searched = Words.normalized(notNull(text, "text"));
        if (searched.isEmpty()) {
            throw new IllegalArgumentException("The text is blank, and every page shows a blank text");
        }
        return searched;
    }

    /// The text of the last response as a reader sees it.
    private String pageText() {
        if (tester.getLastResponse() == null) {
            throw new AssertionError("The tester has not handled a request yet.");
        }
        var request = tester.getLastRequest();
        if (request != null && request.getHeader("Wicket-Ajax") != null) {
            throw new AssertionError("The last response is an Ajax response, which shows no page; assert on its"
                + " components with assertOnAjaxResponse, or render the page again.");
        }
        return Words.pageText(tester.getLastResponseAsString());
    }

    /// Where the longest run of the text's leading words is on the page, or its start.
    private static int whereLeadingWords(String page, String text) {
        var words = text.split(" ");
        for (var count = words.length; count > 0; count--) {
            var at = page.indexOf(String.join(" ", Arrays.copyOf(words, count)));
            if (at >= 0) {
                return at;
            }
        }
        return 0;
    }

    /// At most 200 characters of the page text, from 60 before the place.
    private static String excerpt(String page, int at) {
        var start = Math.max(0, at - 60);
        var end = Math.min(page.length(), start + 200);
        return (start > 0 ? "…" : "") + page.substring(start, end) + (end < page.length() ? "…" : "");
    }

    /// The shown text of a match of `texts`.
    private static String shownText(Locator<?> locator, Component component) {
        try {
            return Words.normalized(text(component));
        } catch (RuntimeException e) {
            throw new AssertionError(prefix(locator, component) + "the component's model object cannot be read", e);
        }
    }

    /// The visible rows, with the cell texts of their components with the ids.
    private static Table rowsOf(Locator<?> repeater, AbstractRepeater located, List<String> ids) {
        var rows = new ArrayList<List<String>>();
        for (var row : inRenderOrder(located)) {
            if (row.isVisibleInHierarchy()) {
                var where = prefix(repeater, located) + "row " + (rows.size() + 1) + " (at " + row.getPageRelativePath()
                    + ") has ";
                var byId = componentsById(row, ids);
                rows.add(ids.stream().map(id -> cellText(where, id, byId.getOrDefault(id, List.of()))).toList());
            }
        }
        return new Table(ids, rows);
    }

    /// The row's descendants with any of the ids, by id, found in one walk.
    private static Map<String, List<Component>> componentsById(Component row, List<String> ids) {
        var byId = new HashMap<String, List<Component>>();
        if (row instanceof MarkupContainer container) {
            container.visitChildren((component, visit) -> {
                if (ids.contains(component.getId())) {
                    byId.computeIfAbsent(component.getId(), id -> new ArrayList<>()).add(component);
                }
            });
        }
        return byId;
    }

    /// The cell text of the one component with the id, empty if it isn't visible.
    private static String cellText(String where, String id, List<Component> matches) {
        if (matches.size() != 1) {
            throw new AssertionError(where + (matches.isEmpty() ? "no component" : matches.size() + " components")
                + " with id \"" + id + "\"");
        }
        var component = matches.get(0);
        if (!component.isVisibleInHierarchy()) {
            return "";
        }
        try {
            return Words.normalized(text(component));
        } catch (RuntimeException e) {
            throw new AssertionError(where + "a component with id \"" + id + "\" whose model object cannot be read", e);
        }
    }

    /// The component's model object converted to text by its converter, as Wicket renders it, but
    /// without escaping markup.
    private static String text(Component component) {
        var object = component.getDefaultModelObject();
        if (object == null) {
            return "";
        }
        @SuppressWarnings("unchecked") // the converter is for the object's own class
        var converter = (IConverter<Object>) component.getConverter(object.getClass());
        var text = converter.convertToString(object, component.getLocale());
        return text == null ? "" : text;
    }

    /// Validates the arguments before locating the component.
    private static Serializable[] expectedFeedback(int level, Serializable[] expectedMessages, String instead) {
        notNull(expectedMessages, "expectedMessages");
        for (var message : expectedMessages) {
            notNull(message, "expectedMessages");
        }
        if (!LEVELS.containsKey(level)) {
            var names = new ArrayList<>(LEVELS.values());
            var last = names.remove(names.size() - 1);
            throw new IllegalArgumentException("level must be one of FeedbackMessage's " + String.join(", ", names)
                + " or " + last + ", but was " + level);
        }
        if (expectedMessages.length == 0) {
            throw new IllegalArgumentException(
                "expectedMessages must not be empty; to assert that there are none, use " + instead);
        }
        return Arrays.stream(expectedMessages).map(WicketTestkit::feedbackValue).toArray(Serializable[]::new);
    }

    /// WicketTester.assertFeedbackMessages unwraps only validation errors.
    private static Serializable feedbackValue(Serializable message) {
        return message instanceof ValidationErrorFeedback ? message.toString() : message;
    }

    /// The panel assertion compares the original wrappers. Pass it the wrapper for each
    /// matching text and leave missing expectations intact for WicketTester's diagnostics.
    private static Serializable[] panelExpectations(Serializable[] expected, List<FeedbackMessage> messages) {
        if (messages == null) {
            return expected; // WicketTester reports a null panel model
        }
        var forPanel = new ArrayList<>(List.of(expected));
        for (var message : messages) {
            if (message.getMessage() instanceof ValidationErrorFeedback error) {
                int index = forPanel.indexOf(error.toString());
                if (index >= 0) {
                    forPanel.set(index, error);
                }
            }
        }
        return forPanel.toArray(Serializable[]::new);
    }

    /// WicketTester checks size and membership, but can match the same occurrence twice.
    /// Compare counts before checking levels.
    private static void requireFeedback(Locator<?> locator, Component component, int level,
            Serializable[] expectedMessages, List<FeedbackMessage> messages) {
        var expected = List.of(expectedMessages);
        var actual = messages.stream().map(message -> feedbackValue(message.getMessage())).toList();
        if (!occurrences(expected).equals(occurrences(actual))) {
            delegate(locator, component, () -> WicketTesterHelper.failWithVerboseMessage(expected, actual));
        }
        var others = messages.stream()
            .filter(message -> message.getLevel() != level)
            .map(message -> message.getLevelAsString() + " " + Words.value(feedbackValue(message.getMessage())))
            .toList();
        if (!others.isEmpty()) {
            throw new AssertionError(prefix(locator, component) + "expected only " + LEVELS.get(level)
                + " messages, but found " + String.join(", ", others));
        }
    }

    private static Map<Serializable, Integer> occurrences(List<Serializable> messages) {
        var counts = new HashMap<Serializable, Integer>();
        messages.forEach(message -> counts.merge(message, 1, Integer::sum));
        return counts;
    }

    /// The page the tester rendered last.
    private Page page() {
        var page = tester.getLastRenderedPage();
        if (page == null) {
            throw new AssertionError("The tester has not rendered a page yet.");
        }
        return page;
    }

    /// The one component the locator matches on the last rendered page.
    private Component locate(Locator<?> locator) {
        return locator.one(page());
    }

    /// The one component the locator matches, which has to be visible in hierarchy, because
    /// WicketTester only looks up visible components by path.
    private Component locateVisible(Locator<?> locator) {
        return requireVisible(locator, locate(locator));
    }

    /// The component, if it is visible in hierarchy.
    static Component requireVisible(Locator<?> locator, Component component) {
        if (!component.isVisibleInHierarchy()) {
            throw new AssertionError(prefix(locator, component) + "the component is not visible in hierarchy");
        }
        return component;
    }

    /// Returns the behaviors WicketTester will execute, failing if it would do nothing.
    static List<AjaxEventBehavior> requireAjaxBehaviors(Locator<?> locator, Component component, String event) {
        var behaviors = WicketTesterHelper.findAjaxEventBehaviors(component, event);
        if (behaviors.isEmpty()) {
            throw new AssertionError(prefix(locator, component)
                + "the component has no Ajax behavior for the event \"" + event + "\"");
        }
        return behaviors;
    }

    /// Runs the WicketTester or FormTester method that does the job for the component, and puts
    /// the prefix in front of its failure.
    static void delegate(Locator<?> locator, Component component, Runnable check) {
        delegateAndGet(locator, component, () -> {
            check.run();
            return null;
        });
    }

    /// Like [#delegate(Locator, Component, Runnable)], for a method that returns a result. An
    /// `AssertionFailedError` comes back as one, with its expected and actual values, so IDEs
    /// can show their diff.
    static <R> R delegateAndGet(Locator<?> locator, Component component, Supplier<R> check) {
        try {
            return check.get();
        } catch (AssertionFailedError failure) {
            var message = prefix(locator, component) + failure.getMessage();
            if (failure.isExpectedDefined() || failure.isActualDefined()) {
                throw new AssertionFailedError(message, value(failure.getExpected()), value(failure.getActual()),
                    failure);
            }
            throw new AssertionFailedError(message, failure);
        } catch (AssertionError failure) {
            throw new AssertionError(prefix(locator, component) + failure.getMessage(), failure);
        }
    }

    private static Object value(ValueWrapper wrapper) {
        return wrapper == null ? null : wrapper.getEphemeralValue();
    }

    /// The locator's description and the component's path, to start a failure message with.
    static String prefix(Locator<?> locator, Component component) {
        return locator + " (at " + component.getPageRelativePath() + "): ";
    }

    private static Map<Integer, String> levels() {
        var levels = new LinkedHashMap<Integer, String>();
        levels.put(FeedbackMessage.DEBUG, "DEBUG");
        levels.put(FeedbackMessage.INFO, "INFO");
        levels.put(FeedbackMessage.SUCCESS, "SUCCESS");
        levels.put(FeedbackMessage.WARNING, "WARNING");
        levels.put(FeedbackMessage.ERROR, "ERROR");
        levels.put(FeedbackMessage.FATAL, "FATAL");
        return Collections.unmodifiableMap(levels);
    }

    static <V> V notNull(V value, String parameter) {
        return Objects.requireNonNull(value, () -> parameter + " must not be null");
    }
}
