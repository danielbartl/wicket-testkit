---
name: wicket-testkit
description: Write, fix and refactor tests for Apache Wicket pages, panels and forms with wicket-testkit, which locates components by type, wicket:id, label, model object and row instead of WicketTester string paths such as "orders:1:customer". Use it whenever you write or change a WicketTester test, a page test, an @WicketTest test in Spring Boot or a page object for a Wicket application, whenever a test breaks because a component path changed, and whenever you convert path-based tests, even if the user never mentions wicket-testkit. Also use it to read wicket-testkit failure messages (near misses, "Components of type …") and to turn examples from a specification into assertRows tables.
---

# wicket-testkit

wicket-testkit (`dev.jbaby:wicket-testkit`, test scope, Wicket 11 on Java 21+) wraps the
`WicketTester` a test already has. A `Locator` describes a component by what it is. Actions
and single-component assertions require exactly one match on the last rendered page.

Prefer it over string paths for every new Wicket test. A path like `"form:items:1:name"`
encodes the whole tree on the way to the component: wrap a container around the list or sort the
rows, and the test breaks or, worse, checks the wrong row.

This skill targets **0.5.0**. Check the project's build file before choosing an API. On
0.4.0, `sameOrigin`, `assertStatus`, `assertText`, `assertNoText`, `texts` and `attach` don't
exist yet. For 0.3.0, use explicit panel locators, typed field locators and separate edit and
Ajax calls.
Wicket 10 projects use 0.2.0. See the [version guide](references/api.md#versions) for
alternatives on each older release.

## Setup

```xml
<dependency>
    <groupId>dev.jbaby</groupId>
    <artifactId>wicket-testkit</artifactId>
    <version>0.5.0</version>
    <scope>test</scope>
</dependency>
```

It brings no dependencies of its own and uses the project's `wicket-core` and
`org.apache.wicket:wicket-tester`, which must be on the test classpath.

**Clicks and submits answer 403?** The application checks where requests come from with
Wicket's `ResourceIsolationRequestCycleListener`, which the Wicket Spring Boot starter 0.4.0
installs whenever Spring Security is present. Use `WicketTestkit.of(tester).sameOrigin()`:
every request of that tester then says `sec-fetch-site: same-origin`, as a browser does on the
application's own pages. A header the test sets itself still wins.

```java
import static dev.jbaby.wicket.testkit.locator.Locator.byLabel;
import static dev.jbaby.wicket.testkit.locator.Locator.locate;

import dev.jbaby.wicket.testkit.WicketTestkit;

WicketTester tester = new WicketTester(new MyApplication());   // or the one @WicketTest hands you
WicketTestkit kit = WicketTestkit.of(tester);

tester.startPage(OrdersPage.class);                            // start pages with the tester, as always
kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order));
kit.assertLabel(locate(Label.class).withId("status").inRowOf(order), "shipped");
```

## Choosing a locator

Start with the most specific type you know, then add the fewest criteria that make the match
unique and say what the test means:

| To find | Write |
|---|---|
| a component by `wicket:id` | `locate(Label.class).withId("total")` |
| a form field by its label | `byLabel("Customer")` |
| a field of a specific type | `locate(CheckBox.class).withLabel("Gift wrap")` |
| the component in a row of a `ListView`/`DataView` | `.withId("status").inRowOf(order)` |
| a row whose element has no value-based `equals` (entities) | `.inRowOf(Order.class, o -> o.getId() == 42, "has id 42")` |
| a component inside a panel, dialog or form | `.inside(locate(Panel.class).withId("address"))` |
| the shown one of two (one hidden) | `.visible()` |
| by its model object | `.withModelObject("ACME")`, or `.withModelObject(Order.class, o -> …, "…")` |
| anything else | `.matching(FormComponent::isRequired, "is required")` |

- **Rows, not indexes.** Never encode a row index (`orders:1:…`); use `inRowOf(element)`. It
  compares the row's model object with `equals`, so records and value objects work directly.
- **Labels need Wicket to know them.** `withLabel` sees labels set with `setLabel` or a
  `<wicket:label>` in the markup. A plain `<label wicket:for="x">Name</label>` sets none; use
  `withId` there.
- Use `byLabel` for a unique field label. It returns a `Locator<FormComponent<?>>`.
  Use `locate(CheckBox.class).withLabel(…)` for `check` and `uncheck`.
- **Visibility is not filtered** unless you call `visible()`, so the same locator also serves
  `assertInvisible`.
- **Descriptions are required** for `matching` and the predicate forms. They appear in failure
  messages and complete sentences like "a TextField that …" or "in the row of an Order that …".
- **Locators are immutable values.** Keep base locators in fields of a page object and refine
  them per use. Give them domain names with `named("the Ship button of order 42")`, and failure
  messages start with that name. Refining a named locator drops the name.

## Acting and asserting

| Instead of WicketTester's | Use |
|---|---|
| `tester.clickLink("…")` | `kit.click(locator)` |
| `tester.executeAjaxEvent("…", "dblclick")` | `kit.ajax(locator, "dblclick")` |
| `tester.assertLabel("…", "text")` | `kit.assertLabel(labelLocator, "text")` |
| `assertVisible` / `assertInvisible` / `assertEnabled` / `assertDisabled` | the same names on `kit` |
| `tester.assertModelValue("…", value)` | `kit.assertModelObject(locator, value)` |
| checking the only visible feedback panel | `kit.assertInfo("Saved.")` or `kit.assertError("Payment failed.")` |
| `tester.assertFeedback("panel", "msg")` | `kit.assertFeedback(panelLocator, INFO, "msg")` |
| feedback messages of one field | `kit.assertFeedbackOn(fieldLocator, ERROR, "'Customer' is required.")` |
| no feedback, at any level | `kit.assertNoFeedback(panelLocator)`, `kit.assertNoFeedbackOn(fieldLocator)` |
| `tester.assertComponentOnAjaxResponse("…")` | `kit.assertOnAjaxResponse(locator)` |
| all matches on the last rendered page | `kit.all(locator)` returns a typed list in tree order |
| whether anything matches | `kit.exists(locator)` stops at the first match |
| counting matches, or "none" | `kit.assertCount(locator, n)` |
| any other `WicketTester` method | `tester.someMethod(kit.pathOf(locator), …)` |
| your own check on the component | `kit.one(locator)` returns it, typed |
| what a list shows, without spelling out every row | `kit.texts(locator)` returns the shown texts of the visible matches, in page order |
| `tester.assertContains("…")` for text a user reads | `kit.assertText("Plumbing (inactive)")`, `kit.assertNoText("Archived")` |
| the HTTP status of the last response | `kit.assertStatus(404)` |

`assertText` and `assertNoText` compare literally, not as a regular expression, with the page
text a reader sees: tags, comments, `head`, `script`, `style` and `template` don't count, an
inline tag such as `<b>` joins the words around it, and character references are decoded. They
need a full page response; after an Ajax request, use `assertOnAjaxResponse` or render the page
again. `assertStatus` checks what the application answered: for an error page with its status,
call `tester.setExposeExceptions(false)` first, or the tester throws the exception instead.

Use `kit.assertCount(locator, 0)` for absence. `assertInvisible` needs an existing hidden
component. For a conditional check use `kit.exists(locator.visible())` if only visible
matches count.

With exactly one visible feedback panel, use `kit.assertFeedback(ERROR, messages)` or the
level shortcut `assertDebug`, `assertInfo`, `assertSuccess`, `assertWarning`, `assertError`
or `assertFatal`. Pass the complete set of messages, including duplicates. For an empty
panel use `kit.assertNoFeedback()`. Specify a panel locator when several are visible.

The feedback level is one of `FeedbackMessage`'s `DEBUG`, `INFO`, `SUCCESS`, `WARNING`, `ERROR`
and `FATAL` (import them statically), and every message must have exactly that level: a
validation error is `ERROR`, an `info(…)` from the page is `INFO`. `assertFeedback` without
messages throws. Use `assertNoFeedback` for an empty filtered model. Both panel assertions
include messages beyond `setMaxMessages`. To check the displayed rows on a standard panel,
use `assertRows` on `locate(ListView.class).withId("messages").inside(panelLocator)`
with a `message` column.

## Forms

```java
kit.form("order")
    .set("customer", "Globex")
    .choose("country", "Germany")
    .chooseMultiple("extras", "insurance", "tracking")
    .check("giftWrap")
    .submit("save");
```

- Fields and buttons are located **inside that form**, at any depth; no form-relative paths.
- Prefer a `wicket:id` for a unique field or button. Use a locator when an id repeats or
  a label explains the intent better, as in `kit.form("order").set(byLabel("Street"), "Main St")`.
  For repeated forms, scope the locator with `inside`.
- `choose(field, choice)` selects the choice that `equals` the given one, so it survives
  reordered choices. It works on a `DropDownChoice`, a `RadioChoice` and a **`RadioGroup`**
  (choices are its radios' model objects); `chooseMultiple` works on a `ListMultipleChoice`, a
  `CheckBoxMultipleChoice` and a **`CheckGroup`**. Never select by index: `FormTester` counts
  hidden radios and nested groups' radios too. There is no `select`; `formTester().select(…)`
  remains for the rare case.
- **Entities** loaded by a `LoadableDetachableModel` often equal only themselves. Use a predicate
  such as `.choose("country", Country.class, c -> c.code().equals("DE"), "has code DE")`.
  `choose` needs exactly one accepted choice; `chooseMultiple` takes every accepted one.
- `submit(button)` goes through Ajax for an `AjaxButton` or `AjaxSubmitLink`; `submit()` submits
  a root form without a button. Use a button targeting the nested form for nested submissions.
  `AjaxFallbackButton` extends `Button`, so it submits without Ajax.
- **Ajax on a field.** Use `kit.form("order").chooseAndAjax("country", "Germany", "change")`
  or `kit.form("order").setAndAjax(byLabel("Customer"), "Globex", "blur")`. For entities,
  append the event to the predicate form of `choose`. These calls return `void`. Use
  `form.ajax(component, event)` when another component handles the event. The helper
  requires exactly one matching behavior. A page-level `kit.ajax` uses the current request
  and can empty an unprepared field.
- **One helper per form and request.** Page objects wrapping the same tester share pending
  values. Finish a request before preparing another form with overlapping input names.
  Use a submitter targeting the helper's form. After any request call `kit.form(…)` again.
- Disabled or hidden fields, radios and checks fail instead of silently dropping the value.
  Disabled choices also fail. `choose` fails on a field with a `FormComponentUpdatingBehavior`, which FormTester would submit
  at once; go through `formTester()` if that is really what you want.
- **Files.** `form.attach(byLabel("Images"), Path.of("sink.png"))` finds the one
  `FileUploadField` or `MultiFileUploadField` that is, or is inside, the located component, so
  a component library's file field (a panel around the input) works by its label or the panel's
  id. The content type comes from the file name (JDK file name map, else
  `application/octet-stream`); pass one with `attach(field, path, "image/heic")`. Attaching
  again adds files. Don't use `formTester().setFile` with an inner path such as `images:input`.

## Example tables

When a requirement or the user gives examples as a table, assert them as a table. The header
names the `wicket:id`s to read in every row of a repeater; each further line is one row, in order:

```java
kit.assertRows(locate(ListView.class).withId("orders"), """
    | customer | status  |
    | ACME     | open    |
    | Globex   | shipped |
    """);
```

Write `ListView` rows in item index order, including reused items. Other repeaters follow
component tree order. Cells hold the component's model object as Wicket renders it but unescaped (`O'Brien & Sons`),
with whitespace as a browser shows it. Hidden rows are left out and hidden components are empty
cells. A `|` inside a cell is `\\|` in a Java text block. A `DataTable` can't be compared this
way: all its cells have the id `cell`. On a mismatch, the IDE shows both tables side by side.

## Page objects

Wrap locators in a page object so tests read in the domain's words:

```java
class OrdersPageObject {

    private final WicketTestkit kit;

    OrdersPageObject(WicketTestkit kit) {
        this.kit = kit;
    }

    void ship(Order order) {
        kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order).named("the Ship button of " + order));
    }

    void assertStatus(Order order, String status) {
        kit.assertLabel(locate(Label.class).withId("status").inRowOf(order), status);
    }
}
```

A test with the page object, in given/when/then form:

```java
@Test
void givenAnOpenOrder_whenShippingIt_thenItsStatusIsShipped() {
    // given
    tester.startPage(OrdersPage.class);
    var ordersPage = new OrdersPageObject(WicketTestkit.of(tester));

    // when
    ordersPage.ship(order);

    // then
    ordersPage.assertStatus(order, "shipped");
}
```

`locate(TextField.class)` and other generic components give raw types (`Locator<TextField>`). In
a field, add `@SuppressWarnings("rawtypes")`, or declare it `Locator<?>` where the method takes
any locator.

## When a test fails

The messages say what was searched and what was found; read them before changing anything.

| Message | What to do |
|---|---|
| `… but found none.` then `Near misses (all criteria but one):` | Each line names one differing criterion (`has id "customerName"`, `is not visible`, `is an AjaxLink`). Fix that criterion in the locator, or the page if the page is wrong. |
| `Components of type X:` | No component came close; the lines list everything that differs, closest first. Usually a renamed id plus a moved component. |
| `There is no X in Page.` | Wrong type, or the component isn't rendered on this page: check that the right page is rendered and the type is right. |
| `… but found 3:` with paths, then `To pick one, add:` | Take the hint for the match you mean: `.visible()`, `.inside(locate(X.class)…)` or `.inRowOf(<element>)` with the element of that row. Without hints, add `inRowOf`, `inside` or `visible()` yourself. |
| `(at path): the component is not visible in hierarchy` | It exists but is hidden. Check the page state, or assert it with `assertInvisible`. |
| `the component is not enabled in hierarchy` | The field or button is disabled at that moment. |
| `has no Ajax behavior for the event "…"` | Wrong event name, or the component has no such behavior; for an `AjaxLink` use `click`. |
| `input … is shared` | Use distinct field and submitter names within a form. Submit forms with overlapping names in separate requests. |
| `the tester has handled a request since this form helper was created` | Call `kit.form(…)` again after a submit or Ajax event. |
| `has no choice X; its choices are …` | The value isn't among the choices; with `of type Long … of type Integer` the types differ. |
| `… one of them shows the same but isn't equal, so X may not implement equals` | Choose by a predicate: `choose(field, X.class, x -> …, "…")`. |
| `has 2 choices that are a X that …` | The predicate accepts several; make it pick one. |
| `the component has no choices; choose works on …` | The id or locator found a field that isn't a choice field; check the id. |
| `the choice "night" (at …) is not enabled in hierarchy` | That radio or check is disabled (or hidden) on the page; no user could pick it. |
| `expected only INFO messages, but found ERROR "…"` | The message exists at another level; fix the level in the test or the page. |
| `the rows differ` | Compare the expected and actual tables; only the differing rows differ. |
| `row 2 (at orders:1) has no component with id "x"` | A header id is wrong or the component sits elsewhere. |
| `The tester has not rendered a page yet.` | Start a page or component first. |
| `The tester has not handled a request yet.` | `assertStatus`, `assertText` and `assertNoText` need a request first. |
| `Expected the page to show "…", but it doesn't; its text: "…"` | The excerpt shows the page text around the closest start. Check case, punctuation and what is actually shown. |
| `The last response is an Ajax response, which shows no page; …` | Assert with `assertOnAjaxResponse`, or render the page again. |
| `Expected status 404 for the last response, but it was 500.` | The application's exception mapper doesn't answer that exception with 404; check the mapper, or the exception thrown. |
| `the component has no file upload field` / `contains 2 file upload fields` | Locate the field itself or a component holding exactly one. |
| `… the component's model object cannot be read` | From `texts`: a model failed; the cause says why. |

When WicketTester's own assertion fails, its message follows the locator and the path:
`a Label with id "total" (at summary:total): expected: <42> but was: <41>`. Expected and actual
values are kept, so the IDE's diff works.

## Limits worth knowing

- Locators always search the **last rendered page**. After either `startComponentInPage`
  overload, `kit.one` can find the panel itself. Pass an instance for path-based assertions
  on the panel itself. Descendant assertions work with both overloads.
- **Rows are `ListItem`s**: `ListView`, `PropertyListView`, `PageableListView`, `RefreshingView`,
  `DataView` and `GridView`. Children of a `RepeatingView` and `Loop` items are not rows; use
  `inside`.
- `WicketTestkit.of` takes a `WicketTester`, not a `BaseWicketTester`.
- `choose` finds the radios below a `RadioGroup`; a `Radio` given its group in its constructor
  but placed outside it can't be chosen.
- Test scope only; production code walks the tree with Wicket's `visitChildren`.

For every method and its exact behaviour, read [references/api.md](references/api.md).
