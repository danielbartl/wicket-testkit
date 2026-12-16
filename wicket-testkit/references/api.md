# wicket-testkit API (0.5.0)

Every method, what it does, and how it fails. The Javadoc of the library has an example for
each; the user guide is at https://danielbartl.github.io/wicket-testkit/guide.html.

## Contents

- [Locator](#locator)
- [WicketTestkit](#wickettestkit)
- [FormHelper](#formhelper)
- [Tables for assertRows](#tables-for-assertrows)
- [Failure messages](#failure-messages)
- [Versions](#versions)

## Locator

`dev.jbaby.wicket.testkit.locator.Locator<T extends Component>`. Each refinement returns a new locator.
The locator is immutable and uses only wicket-core, so it works on any component tree.

| Method | Matches / does |
|---|---|
| `static locate(Class<T> type)` | components of that type, subtypes included |
| `static byLabel(String text)` | shorthand for `locate(FormComponent.class).withLabel(text)`, returning `Locator<FormComponent<?>>` |
| `withId(String id)` | that `wicket:id` |
| `withLabel(String text)` | components whose label (`ILabelProvider.getLabel()`, set by `setLabel` or `<wicket:label>`) equals the text; whitespace normalized, non-breaking spaces included; matches the label as written or as text without tags or comments and with character references decoded once, preserving comparisons in plain text |
| `withModelObject(Object value)` | model object `equals` the value; `null` matches a `null` model object; an unreadable model object doesn't match |
| `withModelObject(Class<M>, Predicate<? super M>, String description)` | model object of that type that passes the predicate; `int.class` means `Integer` |
| `visible()` | visible in hierarchy (the component and every parent) |
| `enabled()` | enabled in hierarchy |
| `inside(Locator<?> ancestor)` | some ancestor matches the other locator, also at or above the root |
| `inRowOf(Object element)` | inside a `ListItem` (also `Item` of `RefreshingView`/`DataView`) whose model object `equals` the element |
| `inRowOf(Class<E>, Predicate<? super E>, String description)` | inside a row whose element is of that type and passes |
| `matching(Predicate<? super T>, String description)` | the predicate accepts the component |
| `named(String name)` | changes no match; the description becomes `<name>, <description>`; refining drops the name; inside another locator only the name shows |
| `one(MarkupContainer root)` | the one match among the root's descendants, or an `AssertionError` |
| `all(MarkupContainer root)` | every match in tree order (depth first), possibly empty |
| `existsIn(MarkupContainer root)` | whether anything matches |
| `toString()` | the description used in failure messages |

- The root itself is never a candidate, only its descendants.
- After structural checks, a locator checks row predicates, labels, model equality, model
  predicates and finally `matching` predicates. Checks of the same kind run in insertion order.
- Blank descriptions or names throw `IllegalArgumentException`; `null` arguments throw
  `NullPointerException` naming the parameter (except `withModelObject(null)`).
- Description order: `visible`/`enabled` before the type, then id, label, model object,
  `matching` descriptions, `inside`, row. Strings are quoted; other values use `String.valueOf`,
  or "an Order whose toString throws".

## WicketTestkit

`dev.jbaby.wicket.testkit.WicketTestkit`, created with `WicketTestkit.of(WicketTester)`. Every
method resolves its locator against `tester.getLastRenderedPage()` at the time of the call.

| Method | Delegates to / does |
|---|---|
| `click(Locator<?>)` | `WicketTester.clickLink`, through Ajax for Ajax links |
| `ajax(Locator<?>, String event)` | `executeAjaxEvent` uses the current request, including pending input. Fails if no Ajax behavior matches. |
| `form(Locator<? extends Form>)` | a `FormHelper` for the form, starting from its current values |
| `form(String id)` | the same for `locate(Form.class).withId(id)` |
| `assertLabel(Locator<? extends Label>, String)` | `assertLabel` |
| `assertVisible`, `assertInvisible`, `assertEnabled`, `assertDisabled` (`Locator<?>`) | their WicketTester namesakes |
| `assertModelObject(Locator<?>, Object)` | `assertModelValue`; `null` asserts no model object |
| `assertFeedback(int level, Serializable...)` | checks all messages of the only visible feedback panel at this level |
| `assertDebug`, `assertInfo`, `assertSuccess`, `assertWarning`, `assertError`, `assertFatal` | take `Serializable...` messages and use the named level on the only visible panel |
| `assertNoFeedback()` | requires exactly one visible panel with an empty filtered model |
| `assertFeedback(Locator<? extends FeedbackPanel>, int level, Serializable...)` | `assertFeedback`: the filtered panel model contains these messages, in any order, each at that level |
| `assertNoFeedback(Locator<? extends FeedbackPanel>)` | the filtered panel model is empty at every level |
| `assertFeedbackOn(Locator<?>, int level, Serializable...)` | `assertFeedbackMessages` with a `ComponentFeedbackMessageFilter`: the component has exactly these messages, any order, each at that level |
| `assertNoFeedbackOn(Locator<?>)` | the component has no messages, at any level |
| `assertOnAjaxResponse(Locator<?>)` | `assertComponentOnAjaxResponse` |
| `assertCount(Locator<?>, int)` | exactly n matches, zero included |
| `assertRows(Locator<? extends AbstractRepeater>, String table)` | the repeater's visible rows equal the table; see below |
| `all(Locator<T>)` | typed `List<T>` of all matches in tree order, possibly empty |
| `exists(Locator<?>)` | stops at the first match, including hidden components unless `visible()` is specified |
| `one(Locator<T>)` | the located component, typed |
| `pathOf(Locator<?>)` | its page-relative path, for any WicketTester method |
| `texts(Locator<?>)` | `List<String>`: the shown text of each visible match, in page order (tree order, a reusing `ListView`'s items in index order); empty for none. Shown text is the model object through the converter, unescaped, empty for none, whitespace normalized. An unreadable model fails with `<description> (at <path>): the component's model object cannot be read` and the exception as cause |
| `sameOrigin()` | returns the kit; from now on every request of the tester carries `sec-fetch-site: same-origin` unless the test set that header itself (any case), including requests resumed after an intercept page. No way to turn it off: use another tester |
| `assertStatus(int)` | the last response's status; an `AssertionFailedError` `Expected status 404 for the last response, but it was 200.` with expected and actual |
| `assertText(String)` | the last response's page text contains the text, literally. Page text: markup without comments and `head`/`script`/`style`/`template` elements; tags of inline phrasing elements (`a`, `b`, `span`, `strong`, `em`, `label`, `code`, …) and `wicket:` tags leave nothing, other tags a space; references decoded; whitespace normalized. Fails with `Expected the page to show "<text>", but it doesn't; its text: "<excerpt>"` (at most 200 chars, from 60 before the longest found run of the text's leading words) |
| `assertNoText(String)` | the opposite: `Expected the page not to show "<text>", but it does: "<excerpt>"` |

`assertStatus`, `assertText` and `assertNoText` fail with `The tester has not handled a request
yet.` before any request. `assertText` and `assertNoText` throw `IllegalArgumentException` for
blank text, and refuse an Ajax response: `The last response is an Ajax response, which shows no
page; assert on its components with assertOnAjaxResponse, or render the page again.`

- `click`, `ajax`, `form`, `assertLabel`, `assertModelObject`, `assertEnabled`, `assertDisabled`,
  `assertFeedback`, `assertNoFeedback` and `assertRows` fail on a component that is not visible
  in hierarchy, because WicketTester looks those up as visible only.
- Panel assertions include messages beyond the panel's `setMaxMessages` display limit.
  Both panel and field assertions count duplicates, reject null messages and accept displayed
  validation text. If several panels are visible, supply an explicit panel locator.
- Levels are `FeedbackMessage`'s `DEBUG`, `INFO`, `SUCCESS`, `WARNING`, `ERROR`, `FATAL`,
  compared exactly. A message at another level fails with
  `expected only INFO messages, but found ERROR "Order saved."`. Another int, or no messages,
  throws `IllegalArgumentException` (the latter naming `assertNoFeedback`/`assertNoFeedbackOn`).
- A WicketTester `AssertionError` is rethrown with the prefix `<description> (at <path>): ` and
  the original as cause. An opentest4j `AssertionFailedError` keeps its expected and actual
  values. Any other exception, such as one from the page's `onClick`, passes through unchanged.

## FormHelper

Returned by `kit.form(…)`. Fields, buttons and other components are located among the form's
descendants only, at any depth. Edits return the helper for chaining. `submit`, `ajax`,
`setAndAjax` and `chooseAndAjax` return `void` and send a request. Call `kit.form(…)`
again after any request. All wrappers of the same tester share one helper per form per request.

Pass a locator or a `wicket:id` to identify a component.

| Method | Locator for the id |
|---|---|
| `set`, `choose`, `chooseMultiple`, `setAndAjax`, `chooseAndAjax` | `locate(FormComponent.class).withId(id)` |
| `check`, `uncheck` | `locate(CheckBox.class).withId(id)` |
| `submit` | `locate(Component.class).withId(id)` that is an `IFormSubmittingComponent` ("submits a form") |
| `ajax`, `attach` | `locate(Component.class).withId(id)` |

With an id, failures are those of that locator, but the prefix names the class found:
`a DropDownChoice with id "country" (at order:details:country): …`.

| Method | Delegates to / does |
|---|---|
| `set(field, String input)` | `FormTester.setValue` |
| `choose(field, Object choice)` | `FormTester.select` with the index of the first choice that `equals` it; on a `RadioGroup`, of the radio whose model object equals it |
| `choose(field, Class<C>, Predicate<? super C>, String description)` | the same for the one choice of that type the predicate accepts |
| `chooseMultiple(field, Object... choices)` | `FormTester.selectMultiple(…, replace)`: exactly these choices; none clears; also on a `CheckGroup` |
| `chooseMultiple(field, Class<C>, Predicate<? super C>, String description)` | the same for every choice of that type the predicate accepts |
| `check(checkBox)`, `uncheck(checkBox)` | `FormTester.setValue` with `true` / `false` |
| `setAndAjax(field, String value, String event)` | sets input and fires the event on the same field |
| `chooseAndAjax(field, Object choice, String event)` | selects a choice and fires its event |
| `chooseAndAjax(field, Class<C>, Predicate<? super C>, String description, String event)` | selects one matching choice and fires its event |
| `ajax(component, String event)` | `executeAjaxEvent` with the values set so far |
| `submit()` | `FormTester.submit()` targets the root form. Use a button for a nested form. |
| `submit(button)` | `FormTester.submit(Component)`: Ajax for `AjaxButton`/`AjaxSubmitLink` |
| `attach(field, Path... files)` | `FormTester.setFile` for each file on the one `FileUploadField`/`MultiFileUploadField` that is or is inside the located component; content type from `URLConnection.getFileNameMap()`, else `application/octet-stream`; adds to earlier attachments |
| `attach(field, Path file, String contentType)` | the same with that content type |
| `formTester()` | the `FormTester`, with the values set so far, e.g. for `select(path, index)` |

- `choose` works on an `AbstractChoice` (`DropDownChoice`, `RadioChoice`, …) or a `RadioGroup`;
  `chooseMultiple` on a `ListMultipleChoice` (`CheckBoxMultipleChoice`, …) or a `CheckGroup`.
  A group's choices are the model objects of every `Radio`/`Check` below it in tree order, as
  `FormTester` counts them. A `Radio` with an explicit group placed outside the group's tree
  isn't found.
- The description completes "a Country that …". Blank descriptions throw
  `IllegalArgumentException`.

The helper checks the event before writing a combined edit. A field update checks the inner
fields processed by its behavior. Only the first behavior of a page-level event receives
pending input. The testkit checks input names up front and checks later submissions against
the values and fields left by earlier behaviors.

The following conditions raise an `AssertionError` with the locator and path.

- Input names or submit markers conflict within the receiving root form or with pending
  input. The helper checks names on opening, before each edit and before submission.
- A helper event matches zero or several behaviors, a submitter or Ajax submission targets
  another form, `submit()` targets a nested form, or `set` targets a submitter.
- A choice is disabled. The helper checks `AbstractChoice.isDisabled` and fails if module
  access prevents the check.
- A field, option or button is hidden or disabled in the hierarchy. For example,
  `the choice "night" (at shipping:speed:night) is not enabled in hierarchy`.
- `choose` encounters a `FormComponentUpdatingBehavior` that would submit immediately.
- The field has no choices or lacks the requested value. The message lists up to ten
  available choices and includes types if the requested and available types differ.
  When a choice looks identical but fails equality, try a typed predicate.
- A predicate accepts no choices or accepts multiple choices for `choose`.
- The tester has handled another request since the helper was created.
- `attach` finds no file upload field (`the component has no file upload field; attach works
  on a FileUploadField or a MultiFileUploadField, or a component that contains one`), several
  (`the component contains 2 file upload fields: <paths>`), or a hidden or disabled one
  (`the file upload field (at <path>) is not visible in hierarchy`).

`attach` throws `IllegalArgumentException` before anything is attached for no files
(`attach needs at least one file`), a path that isn't an existing regular file
(`Can't attach <path>: it isn't an existing regular file`) or a blank content type.

## Tables for assertRows

```
| customer | status  |     header: wicket:ids, one per column
| ACME     | open    |     one line per visible row, in order
| Globex   | shipped |
```

- Lines are trimmed; blank lines are ignored. Each line must start and end with `|`. A `|` inside
  a cell is `\|` (in a Java text block `\\|`).
- A cell's text: the model object of the row's single component with that id (searched at any
  depth inside the row), converted by its converter as Wicket renders it but without escaping
  markup; whitespace collapsed to single spaces, non-breaking spaces included. A hidden component
  is an empty cell; a hidden row is left out.
- Rows are direct children of the located repeater. A `ListView` follows item index order,
  including reused items. Other repeaters follow component tree order. A `DataTable` has the same id
  `cell` for every cell, so its columns cannot be distinguished.
- A malformed table throws `IllegalArgumentException` naming the line (no header, a line not
  delimited by `|`, a blank id, a row with another number of cells).
- A row without exactly one component for a column fails:
  `row 2 (at orders:1) has no component with id "status"` or `has 2 components with id "tag"`.
  A model object that can't be read fails with `… whose model object cannot be read`.
- Different rows throw an opentest4j `AssertionFailedError`: message
  `<prefix>the rows differ`, then `expected:` and the table, then `but was:` and the actual table.
  Both tables are padded to the same column widths and are the error's expected and actual
  values.

## Failure messages

No match, with at least two criteria (the type counts as one):

```
Expected exactly one match for a Label with id "customr" in the row of Order[id=42] in OrdersPage, but found none.
Near misses (all criteria but one):
  - orders:1:customer (has id "customer")
  - orders:1:status (has id "status")
```

Near misses are ordered by the missed criterion (type, visible, enabled, inside, row, model
object, matching, id, label), then tree order; at most 5. What each says:

| Missed | Says |
|---|---|
| type | `is a NoOpLink` / `is an AjaxLink` |
| visible / enabled | `is not visible` / `is not enabled` |
| inside | `is not inside a Panel with id "address"` |
| row | `is not in the row of Order[id=42]` |
| model object | `has model object "ACME"`, `has a model object that cannot be read` |
| matching | `does not match "is required"` |
| id | `has id "status"` |
| label | `has label "Customer"`, `has no label`, `has a label that cannot be read` |

No near miss: `Components of type Label:` and up to 5 components of the type, fewest misses first,
each with every difference, separated by `; `. Nothing of that type at all:
`There is no Form in OrdersPage.`

Several matches: `… but found 3:` then up to 10 paths, then hints if any apply:

```
Expected exactly one match for a FeedbackPanel in OrdersPage, but found 2:
  - feedback
  - vault:vaultFeedback
To pick one, add:
  - .visible() for feedback, the only visible one
  - .inside(locate(WebMarkupContainer.class)) for vault:vaultFeedback
```

Hints, in this order: `.visible() for <path>, the only visible one` when exactly one match is
visible; for each of at most 5 matches, `.inside(locate(X.class)) for <path>`, or
`.inside(locate(X.class).withId("id")) for <path>`, by the highest ancestor that holds no other
match (ids that are numbers skipped), only if it picks exactly that match;
`.inRowOf(<element>) for the row you mean; each match is in a row of ListView "orders"` when
each match is in its own row of one repeater, the elements are readable, distinct and
non-null, and the locator has no `inRowOf`. The testkit checks `inside` suggestions against
the original matches without rerunning predicates.

`assertCount`: `Expected 2 matches for … in OrdersPage, but found 3:` and the paths, without
hints.

## Versions

For 0.4.0, use these alternatives.

| 0.5.0 | In 0.4.0 |
|---|---|
| `WicketTestkit.of(tester).sameOrigin()` | `tester.addRequestHeader("sec-fetch-site", "same-origin")` before each request; a request resumed after an intercept page still fails |
| `kit.assertStatus(404)` | `assertThat(tester.getLastResponse().getStatus()).isEqualTo(404)` |
| `kit.assertText("Plumbing (inactive)")` | search `tester.getLastResponseAsString()` yourself; `assertContains` takes a regular expression over markup |
| `kit.texts(locator)` | `kit.all(locator)` and each component's `getDefaultModelObjectAsString()` |
| `form.attach(byLabel("Images"), path)` | `form.formTester().setFile("images:input", new org.apache.wicket.util.file.File(path.toFile()), "image/png")` |

For 0.3.0 on Wicket 11 and Java 21, use these alternatives.

| 0.4.0 | In 0.3.0 |
|---|---|
| `kit.all(locator)` and `kit.exists(locator)` | `locator.all(tester.getLastRenderedPage())` and `locator.existsIn(tester.getLastRenderedPage())` |
| `byLabel("Customer")` | `locate(TextField.class).withLabel("Customer")` |
| `kit.assertInfo("Saved.")` or `kit.assertFeedback(INFO, "Saved.")` | `kit.assertFeedback(panel, INFO, "Saved.")` |
| `kit.assertNoFeedback()` | `kit.assertNoFeedback(panel)` |
| `form.setAndAjax(field, value, event)` | `form.set(field, value).ajax(field, event)` |
| `form.chooseAndAjax(field, choice, event)` | `form.choose(field, choice).ajax(field, event)` |

On 0.3.0, share one kit across page objects, put label and model checks before dependent
`matching` predicates, and use wrapper classes for choice predicates. Reused `ListView`
items follow tree order in that version.

0.2.0 (the version for Wicket 10 on Java 17) differs; write these there:

| 0.3.0 | In 0.2.0 |
|---|---|
| `assertFeedback(panel, INFO, "msg")` | `assertFeedback(panel, "msg")`, level not checked |
| `assertFeedbackOn(field, ERROR, "msg")` | `assertFeedbackOn(field, "msg")` |
| `assertNoFeedback(panel)` | `assertFeedback(panel)` with no messages |
| `assertNoFeedbackOn(field)` | `assertFeedbackOn(field)` with no messages |
| `chooseMultiple(field, …)` | `chooseAll(field, …)` |
| `kit.form("order")`, `.set("customer", …)` and other ids | locators: `kit.form(locate(Form.class).withId("order"))`, `.set(locate(TextField.class).withId("customer"), …)` |
| `choose(field, Country.class, p, "…")` | `select(field, index)` with the index of the matching choice |
| `choose` on a `RadioGroup`, `chooseMultiple` on a `CheckGroup` | `select(field, index)` / `formTester().selectMultiple(path, replace, indexes…)`, counting every radio or check below the group, hidden ones included |
| `To pick one, add:` hints | not shown; only the paths |

0.1.0 lacks these as well; use the alternatives there:

| 0.2.0 | In 0.1.0 |
|---|---|
| `withLabel("Customer")` | `withId(…)`, or `matching(c -> c instanceof FormComponent<?> f && f.getLabel() != null && "Customer".equals(f.getLabel().getObject()), "is labelled Customer")` |
| `withModelObject(Order.class, p, "…")` | `matching(c -> c.getDefaultModelObject() instanceof Order o && p.test(o), "…")` |
| `named(…)` | none; the plain description |
| `choose(field, value)` | `select(field, index)` |
| `chooseAll`, `check`, `uncheck` | `formTester().selectMultiple(…)`, `formTester().setValue(path, true)` with the form-relative path |
| `assertFeedbackOn(field, …)` | `tester.assertFeedbackMessages(new ComponentFeedbackMessageFilter(kit.one(field)), …)` |
| `assertRows(repeater, table)` | one `assertLabel(… .inRowOf(element), …)` per cell |
| "Components of type …" / "There is no …" lines | not shown; only near misses |
