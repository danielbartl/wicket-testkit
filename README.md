# wicket-testkit

[![Build](https://github.com/danielbartl/wicket-testkit/actions/workflows/build.yml/badge.svg)](https://github.com/danielbartl/wicket-testkit/actions/workflows/build.yml)
[![Maven Central](https://img.shields.io/maven-central/v/dev.jbaby/wicket-testkit)](https://central.sonatype.com/artifact/dev.jbaby/wicket-testkit)

**[Website](https://danielbartl.github.io/wicket-testkit/)** &middot; **[User guide](https://danielbartl.github.io/wicket-testkit/guide.html)**

Readable, refactoring-proof [Apache Wicket](https://wicket.apache.org/) tests.

`WicketTester` addresses components by string paths such as `"orders:1:customer"`. Those paths
break as soon as a component gets wrapped in a container or a list changes order, and they tell
the reader nothing about intent. wicket-testkit *locates* a component by what it is: its type,
`wicket:id`, model object, visibility, or position inside another component. It then acts and
asserts on that component through your normal `WicketTester`.

```java
// before
tester.assertLabel("orders:1:customer", "Globex");
tester.clickLink("orders:1:ship");

// after
kit.assertLabel(locate(Label.class).withId("customer").inRowOf(order), "Globex");
kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order));
```

## Installation

Add it in test scope. It works with Wicket 11 on Java 21 or newer, and uses the `wicket-core` and
`wicket-tester` your project already has, so your Wicket version wins. For Wicket 10 on Java 17,
use 0.2.0.

```xml
<dependency>
    <groupId>dev.jbaby</groupId>
    <artifactId>wicket-testkit</artifactId>
    <version>0.5.0</version>
    <scope>test</scope>
</dependency>
```

Gradle: `testImplementation("dev.jbaby:wicket-testkit:0.5.0")`

See [what changed in 0.5.0](docs/releases/v0.5.0.md): everything from 0.4.0 works as before.
From 0.3.0, see [how to upgrade](#upgrading-from-030). The [bundled skill](wicket-testkit/SKILL.md)
includes examples for writing Wicket tests with Claude Code.

## Locating components

A `Locator` starts with a type and is narrowed down step by step. A component matches when it
meets every criterion.

```java
import static dev.jbaby.wicket.testkit.locator.Locator.locate;

locate(Label.class)                                    // every Label, subclasses included
    .withId("customer")                                // with this wicket:id
    .withModelObject("ACME")                           // whose model object equals this
    .visible()                                         // visible in hierarchy
    .enabled()                                         // enabled in hierarchy
    .inside(locate(Panel.class).withId("details"))     // with a matching ancestor
    .inRowOf(order)                                    // in the ListView or DataView row of this element
    .matching(label -> label.getDefaultModelObjectAsString().startsWith("A"), "starts with A");  // anything else
```

Form fields can be found by their label, and model objects without a useful `equals`, such as
entities, by a check:

```java
locate(TextField.class).withLabel("Customer")                                   // setLabel or <wicket:label>
locate(OrderPanel.class).withModelObject(Order.class, o -> o.id() == 42, "has id 42")
locate(Label.class).withId("total").inRowOf(Order.class, o -> o.id() == 42, "has id 42")
```

Locators are immutable. Every step returns a new locator, so you can keep a base locator and
refine it. A locator finds components among the descendants of a page or any other container:

```java
Label customer = locate(Label.class).withId("customer").inRowOf(order).one(page);  // exactly one, or AssertionError
List<Label> all = locate(Label.class).withId("customer").all(page);                // every match, in tree order
boolean any = locate(Link.class).withId("next").existsIn(page);
```

A locator doesn't filter by visibility unless you call `visible()`. That way the same locator
works for asserting that something is invisible.

A locator checks row predicates, labels, model equality, model predicates and then
`matching` after the structural checks. Multiple `matching` predicates run in the order you
added them.

Give a locator a name in your domain's words, and its failure messages start with that name:

```java
locate(AjaxLink.class).withId("ship").inRowOf(order).named("the Ship button of order 42")
```

```
Expected exactly one match for the Ship button of order 42, an AjaxLink with id "ship" in the row of Order[id=42, customer=Globex] in OrdersPage, but found none.
```

Refining a named locator returns one without the name, because the name no longer fits it.

The locating layer (`dev.jbaby.wicket.testkit.locator`) uses nothing from wicket-tester, so it
works on any component tree.

## Acting and asserting

`WicketTestkit` wraps the `WicketTester` you already have. Actions and single-component
assertions require exactly one match on the last rendered page. The comments below name
the corresponding `WicketTester` methods.

```java
WicketTestkit kit = WicketTestkit.of(tester);
tester.startPage(OrdersPage.class);

kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order));                  // clickLink
kit.ajax(locate(WebMarkupContainer.class).withId("row").inRowOf(order), "dblclick");  // executeAjaxEvent

kit.assertLabel(locate(Label.class).withId("status").inRowOf(order), "shipped");  // assertLabel
kit.assertOnAjaxResponse(locate(Label.class).withId("status").inRowOf(order));    // assertComponentOnAjaxResponse
kit.assertVisible(locate(Link.class).withId("details").inRowOf(order));           // assertVisible
kit.assertInvisible(locate(Label.class).withId("secret"));                        // assertInvisible
kit.assertEnabled(locate(Button.class).withId("save"));                           // assertEnabled
kit.assertDisabled(locate(Link.class).withId("archive"));                         // assertDisabled
kit.assertModelObject(locate(TextField.class).withId("customer"), "ACME");        // assertModelValue
kit.assertFeedback(locate(FeedbackPanel.class).visible(), INFO, "Shipped order 42");  // assertFeedback
kit.assertFeedbackOn(locate(TextField.class).withId("customer"), ERROR, "'Customer' is required.");  // assertFeedbackMessages
kit.assertNoFeedback(locate(FeedbackPanel.class).visible());
kit.assertCount(locate(Link.class).withId("ship").visible(), 0);
```

The feedback assertions take the level the messages must have: `FeedbackMessage.INFO`,
`ERROR` or any other, statically imported here, and compared exactly. "Order saved." shown as an
error is a different message to the user, so it fails:

```
a visible FeedbackPanel (at feedback): expected only INFO messages, but found ERROR "Order saved."
```

`assertFeedback` and `assertNoFeedback` check the panel's filtered message model.
A fence restricts that model. A display limit such as `setMaxMessages(1)` only affects the
list view. To check which messages a standard panel displays, use
[`assertRows` on its message list](https://danielbartl.github.io/wicket-testkit/guide.html#feedback).

Both feedback assertions accept messages in any order. They count each occurrence
and accept validation errors as displayed text on both panels and fields.

**Feedback shortcuts.** When exactly one feedback panel is visible, you can omit
its locator. These two assertions check the same messages at the same level.

```java
kit.assertFeedback(ERROR, "Payment failed.", "Customer is blocked.");
kit.assertError("Payment failed.", "Customer is blocked.");
```

The other levels have `assertDebug`, `assertInfo`, `assertSuccess`, `assertWarning` and
`assertFatal`. Use `kit.assertNoFeedback()` for an empty panel. All these shortcuts fail
if there are zero or multiple visible panels. Pass a panel locator to `assertFeedback`
or `assertNoFeedback` to select a specific panel.

**Status.** `assertStatus` checks the HTTP status of the last response, after the redirects
the tester followed. WicketTester throws a page's exceptions by default, so a page that fails
never answers with a status. To see the status the application's exception mapper answers with,
as a browser would, turn that off first:

```java
tester.setExposeExceptions(false);
tester.startPage(OrderPage.class, new PageParameters().set("id", 9999));
kit.assertStatus(404);
```

Any other status fails with `Expected status 404 for the last response, but it was 200.`
Keep exceptions exposed in every other test, so that an unexpected one fails with its stack
trace instead of answering 500.

**Text on the page.** `WicketTester.assertContains` takes a regular expression and searches the
markup, so `assertContains("Plumbing (inactive)")` fails on a page that shows exactly that.
`assertText` and `assertNoText` compare a text literally, case included, with the page's text as a
reader sees it: no comments, scripts, styles or `head`, inline tags such as `<b>` left out, other
tags as spaces, character references decoded and whitespace as one space.

```java
kit.assertText("Plumbing (inactive)");
kit.assertNoText("Gardening");
```

A missing text fails with the page's text from where the text's first words are:

```
Expected the page to show "Plumbing (inactive)", but it doesn't; its text: "Category Plumbing (Inactive) Electrical Save"
```

For any `WicketTester` method without a counterpart here, `pathOf` gives you the path, and for any
other check, `one` gives you the component:

```java
tester.assertComponent(kit.pathOf(locate(Panel.class).withId("details")), DetailsPanel.class);
assertThat(kit.one(locate(TextField.class).withId("customer")).isRequired()).isTrue();
```

`kit.all` returns the matches in component tree order, including an empty list
if none match. `kit.exists` stops at the first match. Both use the last rendered page
and include hidden components unless the locator specifies `visible()`.

```java
List<Label> customers = kit.all(locate(Label.class).withId("customer"));
boolean canContinue = kit.exists(locate(Link.class).withId("next").visible().enabled());
```

`kit.texts` returns what the visible matches show, in the order of the page, so a test can check
that a list shows a name without spelling out the whole table. Each text is read as `assertRows`
reads a cell: the model object as the component's converter writes it, unescaped, with whitespace
as a browser shows it.

```java
assertThat(kit.texts(locate(Label.class).withId("customer"))).contains("Globex");
```

### Applications that check where requests come from

An application that installs Wicket's `ResourceIsolationRequestCycleListener`, as many do beside
Spring Security and as the Wicket Spring Boot starter 0.4.0 does for them, refuses every click,
submit and Ajax request of a plain `WicketTester` with 403: the tester's requests say nothing
about where they come from. `sameOrigin` makes them say what a browser says on the application's
own pages, `sec-fetch-site: same-origin`:

```java
WicketTestkit kit = WicketTestkit.of(tester).sameOrigin();
```

The setting belongs to the tester. It holds for every request from then on, including page
starts, redirects and the tester's own methods, and for every wrapper of the tester. There is
no way to turn it off. A request that has a `sec-fetch-site` header of its own keeps it, so a
test can still check that the application refuses a cross-site request:

```java
tester.getRequest().setHeader("sec-fetch-site", "cross-site");
kit.click(locate(Link.class).withId("delete"));
```

Write the header's name in lower case. Unlike a servlet container, the tester's mock request
matches header names case-sensitively, and Wicket asks for this one in lower case.

### Forms

`form` wraps a `FormTester` for the located form. Fields and buttons are located inside that
form only. Each method says what kind of component it acts on, so a `wicket:id` is enough:

```java
kit.form("order")
    .set("customer", "Globex")
    .choose("country", "Germany")
    .chooseMultiple("extras", "insurance", "tracking")
    .check("giftWrap")
    .submit("save");
```

Every method takes a locator as well, for a field you find by its label or a button in one row:

```java
kit.form("order").set(locate(TextField.class).withLabel("Customer"), "Globex");
```

Use `byLabel` when the field's label identifies it within the form.
It returns a `Locator<FormComponent<?>>`. Keep the typed locator when the type
matters, for example `locate(CheckBox.class).withLabel("Gift wrap")` for `check`.

```java
import static dev.jbaby.wicket.testkit.locator.Locator.byLabel;

kit.form("order").set(byLabel("Customer"), "Globex").submit("save");
```

`choose` selects the choice that equals the one you give, so the test keeps working when the
choices are reordered; if the field has no such choice, the failure lists the ones it has. It
works on a `DropDownChoice`, a `RadioChoice` and any other choice field, and on a `RadioGroup`,
whose choices are its radios' model objects. `chooseMultiple` replaces the selection of a
`ListMultipleChoice`, a `CheckBoxMultipleChoice` or a `CheckGroup`, and `check` and `uncheck`
set check boxes.

Entities that a `LoadableDetachableModel` loads again for every request often equal only
themselves. Choose them with a check instead:

```java
kit.form("order").choose("country", Country.class, c -> c.code().equals("DE"), "has code DE");
```

If you pass your own entity anyway, the failure says that one of the choices shows the same but
isn't equal, so `Country` may not implement `equals`, and suggests choosing by a predicate.

Use `submit()` for a root form. For a nested form, use a button targeting that form, such as
`kit.form("billing").submit("save")`. Without a button Wicket can process the parent with
missing input, so the helper rejects that call. `submit(button)` requires an
`IFormSubmittingComponent` targeting this form and uses Ajax for an `AjaxButton` or
`AjaxSubmitLink`. Calling `set` on a button fails because Wicket would treat it as a click.

For an `AjaxFormComponentUpdatingBehavior` on the field you edit, use `setAndAjax` or
`chooseAndAjax`. They check the event before changing pending input. Each call sends
one request, so get a fresh helper for the next field. Pass a locator or an id and put
the event last.

```java
kit.form("order").setAndAjax(byLabel("Customer"), "Globex", "blur");
kit.form("order").chooseAndAjax("country", "Germany", "change");
```

For an entity, use the predicate overload of `chooseAndAjax` with the same arguments
as `choose` followed by the event. Use `form.ajax(component, event)` to fire an event
on a different component with the values prepared so far. `kit.ajax` uses the current
request. Without prepared input, a field update can empty the field.

A form helper lives for one request. Page objects that call `WicketTestkit.of(tester)` separately
share the same helper for a given form. If two forms share an input name, finish the first
request before opening the second helper. This includes names Wicket treats as button presses,
such as `save` and `save.x`, even for a submit link outside the form. The testkit
checks input names when opening a helper and before each edit, including edits to newly
visible fields. Before submission it checks the whole receiving root form, even for nested
forms. For Ajax submissions it follows the behavior's target and checks the extra marker
WicketTester writes. For example, an empty check group cannot submit itself by Ajax if
it would read that marker as a selection.

An Ajax field update checks the field and the inner fields the behavior processes.
`setAndAjax` and `chooseAndAjax` include the proposed edit in this check before writing it.
Only the first behavior for a page event receives pending input. The testkit checks input
names for all submissions up front. Just before each later submission it rechecks the names
and uses the values left by earlier behaviors to check for a missing selection. If a conflict
appears, earlier changes stand and the later request stops.
After any request, call `kit.form(...)` again.

**Files.** `attach` sends files with the form. It takes the file field, or a component that
wraps it, such as a component library's panel around a `FileUploadField`, and finds the one
`FileUploadField` or `MultiFileUploadField` inside, so the test needs neither the input's
`wicket:id` nor Wicket's own `File` type:

```java
kit.form("ticket")
    .attach(byLabel("Images"), Path.of("sink.png"), Path.of("floor.jpg"))
    .attach("invoice", Path.of("invoice.scan"), "application/pdf")
    .submit("save");
```

Each file goes with the content type its name stands for in the JDK's file name map, or
`application/octet-stream`, unless you pass one.

For anything the helper doesn't offer, `formTester()` returns the `FormTester` behind it.

### Example tables

`assertRows` compares the rows of a repeater with a table, the way a specification gives
examples. The header names the `wicket:id`s to read in every row:

```java
kit.assertRows(locate(ListView.class).withId("orders"), """
    | customer | status  |
    | ACME     | open    |
    | Globex   | shipped |
    """);
```

`assertRows` checks a `ListView` in item index order even if `setReuseItems(true)`
leaves the children in a different order. Other repeaters follow component tree order.

A cell holds the component's model object as Wicket renders it, without escaping, so
`O'Brien & Sons` is written as it reads. Hidden rows are left out, hidden components count as
empty, and whitespace counts as a browser shows it. When the rows differ, the failure carries
both tables, padded alike, as expected and actual values, so your IDE shows them side by side:

```
a ListView with id "orders" (at orders): the rows differ
expected:
| customer | status  |
| ACME     | open    |
| Globex   | shipped |
but was:
| customer | status  |
| ACME     | open    |
| Globex   | open    |
```

### Failure messages

Every failure is an `AssertionError` that says what was searched for and what was found.

A locator that matches nothing lists its *near misses*: components that meet every criterion but
one. A component of another type or a hidden one comes first.

```
Expected exactly one match for a Label with id "customr" in the row of Order[id=42, customer=Globex] in OrdersPage, but found none.
Near misses (all criteria but one):
  - orders:1:customer (has id "customer")
  - orders:1:status (has id "status")
```

When no component comes that close, the message lists the components of the locator's type,
closest first, with everything that differs:

```
Expected exactly one match for a Label with id "customer" in the row of Order[id=99] in OrdersPage, but found none.
Components of type Label:
  - orders:0:customerName (is not in the row of Order[id=99]; has id "customerName")
  - orders:1:customerName (is not in the row of Order[id=99]; has id "customerName")
```

A locator that matches several components lists them and suggests refinements that would
pick one. The testkit checks `.inside(...)` suggestions against the original
matches without calling your predicates again.

```
Expected exactly one match for an AjaxLink with id "ship" in OrdersPage, but found 3:
  - orders:0:ship
  - orders:1:ship
  - orders:2:ship
To pick one, add:
  - .inRowOf(<element>) for the row you mean; each match is in a row of ListView "orders"
```

```
Expected exactly one match for a FeedbackPanel in OrdersPage, but found 2:
  - feedback
  - vault:vaultFeedback
To pick one, add:
  - .visible() for feedback, the only visible one
  - .inside(locate(WebMarkupContainer.class)) for vault:vaultFeedback
```

When a `WicketTester` check fails, the locator and the component's path go in front of its
message. Expected and actual values are kept, so your IDE still offers its diff:

```
a Label with id "customer" in the row of Order[id=42, customer=Globex] (at orders:1:customer): expected: <ACME> but was: <Globex>
```

## Page objects

Wrap locators in a page object, and your tests read in the words of your domain:

```java
class OrdersPageObject {

    private final WicketTestkit kit;

    OrdersPageObject(WicketTestkit kit) {
        this.kit = kit;
    }

    Row rowOf(Order order) {
        return new Row(order);
    }

    class Row {

        private final Order order;

        Row(Order order) {
            this.order = order;
        }

        void ship() {
            kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order));
        }

        void assertStatus(String status) {
            kit.assertLabel(locate(Label.class).withId("status").inRowOf(order), status);
        }
    }
}
```

```java
@Test
void givenAnOpenOrder_whenShippingIt_thenItsStatusIsShipped() {
    // given
    tester.startPage(OrdersPage.class);
    var ordersPage = new OrdersPageObject(WicketTestkit.of(tester));

    // when
    ordersPage.rowOf(order).ship();

    // then
    ordersPage.rowOf(order).assertStatus("shipped");
}
```

This exact page object runs as a test in
[`src/test/java/dev/jbaby/wicket/testkit/examples`](src/test/java/dev/jbaby/wicket/testkit/examples).

Name the locators in a page object with `named`, and failures speak the domain's words as well.

## Limits

- **Test scope only.** Production code that has to walk the component tree should use Wicket's
  own `visitChildren`.
- **Exactly one by default.** Actions and single-component assertions need exactly one match.
  Narrow it with `visible()`, `withId`, `inside` or `inRowOf`, and use `assertCount` for "none".
- **Always the last rendered page.** Locators are resolved against the page the tester rendered
  last. To search a part of the page, use `inside`.
- **The component under test itself.** Both overloads of `startComponentInPage` support
  `kit.one` on the component itself and assertions on its descendants. Pass an instance for
  path-based assertions on the component itself. With the class overload WicketTester
  prefixes the component's own path with its id.
- **Rows are `ListItem`s.** `inRowOf` covers `ListView` (including `PropertyListView` and
  `PageableListView`), `RefreshingView` and `DataView`, whose `Item` extends `ListItem`.
  `Loop` items and plain `RepeatingView` children are not rows; use `inside` or `matching`
  for them.
- **Fields that submit on change.** `choose` fails on a field with a
  `FormComponentUpdatingBehavior`, because `FormTester` would send a request for it at once and
  lose the values set so far. Select it through `formTester()` if you mean it.
- **Several Ajax behaviors for one event.** WicketTester sends one request per behavior, and
  only the first receives the pending input. The form helper rejects ambiguous events and Ajax
  submit clicks before sending a request.
- **Composite field updates.** The testkit checks Wicket's protected
  `AjaxFormComponentUpdatingBehavior.updateInnerComponents` hook only when an inner field
  conflicts with pending input. If module access prevents the check, the update fails
  before sending a request. Ordinary radio options need no access to this hook.
- **Disabled choices.** `choose` and `chooseMultiple` check Wicket's protected
  `AbstractChoice.isDisabled` hook. If module access prevents this check, selection fails.
  The helper cannot detect options disabled only in custom markup or JavaScript.
- **Radios belong to their group's tree.** `choose` finds the radios below a `RadioGroup`. A
  `Radio` given its group in its constructor but placed elsewhere can't be chosen, as with
  `FormTester`.
- **Labels.** `withLabel` sees a label set by `setLabel` or by a `<wicket:label>` in the markup.
  A plain `<label wicket:for>` sets none. Decimal and hexadecimal character
  references also match supplementary Unicode characters.
- **Example tables name columns by `wicket:id`.** So `assertRows` can't compare a `DataTable`,
  whose cells all have the id `cell`.
- **Ajax fallback buttons.** `AjaxFallbackButton` extends `Button`, so `FormTester`, and with it
  `submit(button)`, submits through it without Ajax.
- **`WicketTester`, not `BaseWicketTester`.** The assertions exist only on `WicketTester`.
- **Plain articles.** Descriptions put `an` before any vowel letter, so a `UserPanel` comes out as
  `an UserPanel`.
- **Wicket 11.** For Wicket 10, use 0.2.0. Wicket 9 and older are not supported.

## Upgrading from 0.3.0

Keep Wicket 11 and Java 21 or newer. The existing public methods are still available.
Review these cases if a test changes behavior after the upgrade.

- **Forms.** Helpers for the same tester share pending input. Finish a request before
  preparing another form with overlapping input names. For a nested form, pass a button
  that submits it. Use one matching Ajax behavior per form helper event.
- **Feedback.** Expect each message as many times as it occurs. Use the displayed validation
  text for both panels and fields. For an empty panel use `assertNoFeedback`.
- **Rows.** Write expected `ListView` rows in item index order, even when Wicket reuses items.
- **Locators.** Label and model checks run before `matching` predicates. Keep predicates
  independent of side effects. Include comparison signs when matching labels such as `Age < 18 or > 65`.

## Upgrading from 0.2.0

- **Wicket 11 and Java 21.** Projects on Wicket 10 stay on 0.2.0.
- **Feedback assertions take a level:** `assertFeedback(panel, INFO, "Saved.")` and
  `assertFeedbackOn(field, ERROR, "…")`. To assert that there is none, use `assertNoFeedback` and
  `assertNoFeedbackOn`.
- **`chooseAll` is now `chooseMultiple`.**
- **`select(field, index)` is gone.** Use `choose(field, choice)`, which now also sets a
  `RadioGroup`, or `formTester().select(…)` if you really mean an index.

## Building

The Javadoc is written as `///` Markdown, which needs JDK 23 or newer to render. The project
compiles with `--release 21`, as Wicket 11 does, and builds on JDK 25:

```sh
./mvnw verify
```

Each package's spec lives in its `package-info.java`, as EARS requirements with ids like `R2.3`.
`SpecTraceabilityTests` compares the ids with the `@DisplayName` prefixes of compiled test
methods in the same package and fails the build on any gap.

## Credits

wicket-testkit builds on the idea of
[otto-de/enhanced-wickettester](https://github.com/otto-de/enhanced-wickettester) (Apache 2.0),
which selected Wicket components by matchers instead of paths, back in Wicket 7. wicket-testkit is a
from-scratch rewrite, begun on Wicket 10 and now on Wicket 11, and shares no code with it. It
wraps `WicketTester` instead of subclassing it, needs no TestNG, Hamcrest or commons-lang, and
adds the row shortcut and the failure messages. Wicket's own `WicketTester` finds components by path, by markup tag, and by
`wicket:id`, the last only after `startComponentInPage`.

The word "locator" is borrowed from [Playwright](https://playwright.dev/).

## License

[Apache License 2.0](LICENSE)
