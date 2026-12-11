package dev.jbaby.wicket.testkit;

import dev.jbaby.wicket.testkit.locator.Locator;
import dev.jbaby.wicket.testkit.locator.Words;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.apache.wicket.Component;
import org.apache.wicket.MarkupContainer;
import org.apache.wicket.MetaDataKey;
import org.apache.wicket.Page;
import org.apache.wicket.feedback.ComponentFeedbackMessageFilter;
import org.apache.wicket.feedback.FeedbackMessage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.FormComponent;
import org.apache.wicket.markup.html.form.IFormSubmittingComponent;
import org.apache.wicket.markup.html.form.ValidationErrorFeedback;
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
/// Each method resolves its locator against the last rendered page to exactly one component,
/// then hands that component, or its path, to the matching `WicketTester` or `FormTester`
/// method. The tester stays usable as before.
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

    /// All wrappers of a tester share its pending request. WicketTester keeps earlier servlet
    /// requests in its history, so store the helpers on the short-lived request cycle.
    private static final MetaDataKey<PendingForms> FORM_HELPERS = new MetaDataKey<>() {};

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

    /// Clicks a link, through Ajax if it is an Ajax link, as `WicketTester.clickLink` does.
    ///
    /// ```java
    /// kit.click(locate(Link.class).withId("details").inRowOf(order));
    /// ```
    ///
    /// @param link the locator of the link
    public void click(Locator<?> link) {
        var component = locateVisible(notNull(link, "link"));
        delegate(link, component, () -> tester.clickLink(component));
    }

    /// Fires an Ajax event on a component, as `WicketTester.executeAjaxEvent` does.
    ///
    /// ```java
    /// kit.ajax(locate(WebMarkupContainer.class).withId("row").inRowOf(order), "dblclick");
    /// ```
    ///
    /// It sends no form input. For a form field with an `AjaxFormComponentUpdatingBehavior`, use
    /// [FormHelper#ajax(Locator, String)], which sends the field's new input; this method would
    /// leave the field's model empty.
    ///
    /// @param component the locator of the component
    /// @param event the event, such as `click` or `change`
    /// @throws AssertionError also if the component has no Ajax behavior for the event
    public void ajax(Locator<?> component, String event) {
        notNull(event, "event");
        var located = locateVisible(notNull(component, "component"));
        requireAjaxBehavior(component, located, event);
        delegate(component, located, () -> tester.executeAjaxEvent(located, event));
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
    /// @throws AssertionError also if another form in this request shares an input name
    public FormHelper form(@SuppressWarnings("rawtypes") Locator<? extends Form> form) {
        var located = (Form<?>) locateVisible(notNull(form, "form"));
        var pending = pendingForms();
        var current = pending.helpers.get(located);
        if (current != null) {
            return current;
        }
        var names = pending.checkInputs(form, located);
        var formTester = delegateAndGet(form, located, () -> tester.newFormTester(located.getPageRelativePath()));
        var helper = new FormHelper(tester, form, located, formTester);
        pending.helpers.put(located, helper);
        names.forEach(name -> pending.owners.put(name, located));
        return helper;
    }

    private PendingForms pendingForms() {
        var cycle = tester.getRequestCycle();
        var pending = cycle.getMetaData(FORM_HELPERS);
        // setRequest can replace the request within a cycle.
        if (pending == null || pending.request != tester.getRequest()) {
            pending = new PendingForms(tester.getRequest());
            cycle.setMetaData(FORM_HELPERS, pending);
        }
        return pending;
    }

    private static final class PendingForms {
        private final Object request;
        private final Map<Form<?>, FormHelper> helpers = new IdentityHashMap<>();
        private final Map<String, Form<?>> owners = new HashMap<>();

        PendingForms(Object request) {
            this.request = request;
        }

        /// FormTester immediately writes field values under names relative to the root form.
        /// Wicket also interprets a parameter named after a submit link as a button press.
        List<String> checkInputs(Locator<?> locator, Form<?> form) {
            var names = new ArrayList<String>();
            form.visitChildren((child, visit) -> {
                String name;
                if (child instanceof IFormSubmittingComponent submitter) {
                    name = submitter.getInputName();
                } else if (child instanceof FormComponent<?> field && field.isVisibleInHierarchy()
                        && field.isEnabledInHierarchy()) {
                    name = field.getInputName();
                } else {
                    return;
                }
                var other = owners.get(name);
                if (other != null) {
                    throw new AssertionError(prefix(locator, form) + "input " + Words.value(name)
                        + " is shared with the form at " + other.getPageRelativePath()
                        + ". Submit one form per request.");
                }
                names.add(name);
            });
            return names;
        }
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

    /// Asserts the messages a feedback panel shows and their level: exactly the given messages,
    /// in any order, counting repeats, and every one at that level. Give validation errors as
    /// their displayed text. A message at another level fails, so "Order saved." shown as an
    /// error doesn't pass as info.
    ///
    /// ```java
    /// import static org.apache.wicket.feedback.FeedbackMessage.SUCCESS;
    ///
    /// kit.assertFeedback(locate(FeedbackPanel.class), SUCCESS, "Order saved.");
    /// ```
    ///
    /// The panel's messages are the ones it shows, so a `FencedFeedbackPanel` counts only those
    /// inside its fence.
    ///
    /// @param panel the locator of the feedback panel
    /// @param level the level, one of `FeedbackMessage.DEBUG`, `INFO`, `SUCCESS`, `WARNING`,
    ///     `ERROR` and `FATAL`
    /// @param expectedMessages every message the panel should show, at least one
    /// @throws IllegalArgumentException if the level is none of these or there are no messages;
    ///     use [#assertNoFeedback(Locator)] to assert that there are none
    public void assertFeedback(Locator<? extends FeedbackPanel> panel, int level,
            Serializable... expectedMessages) {
        notNull(panel, "panel");
        var expected = expectedFeedback(level, expectedMessages, "assertNoFeedback(panel)");
        var located = (FeedbackPanel) locateVisible(panel);
        var messages = located.getFeedbackMessagesModel().getObject();
        delegate(panel, located, () -> tester.assertFeedback(located.getPageRelativePath(),
            panelExpectations(expected, messages)));
        requireFeedback(panel, located, level, expected, messages);
    }

    /// Asserts that a feedback panel shows no messages, at any level, as `WicketTester.assertFeedback`
    /// does without messages.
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
    /// read in every row, and each further line the texts one row should show, in the rows' order.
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

    /// Returns the page-relative path of the component a locator finds, for any `WicketTester`
    /// method this class doesn't wrap.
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

    /// The repeater's rows as a table, with the cell texts of the components with the ids.
    /// The visible rows, with the cell texts of their components with the ids.
    private static Table rowsOf(Locator<?> repeater, AbstractRepeater located, List<String> ids) {
        var rows = new ArrayList<List<String>>();
        for (var row : located) {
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

    /// Returns how many behaviors WicketTester will execute, failing if it would do nothing.
    static int requireAjaxBehavior(Locator<?> locator, Component component, String event) {
        int count = WicketTesterHelper.findAjaxEventBehaviors(component, event).size();
        if (count == 0) {
            throw new AssertionError(prefix(locator, component)
                + "the component has no Ajax behavior for the event \"" + event + "\"");
        }
        return count;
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
