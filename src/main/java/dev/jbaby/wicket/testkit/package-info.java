/// # Testing with locators
/// > Act on and assert about the components that locators find, through the test's own
/// > WicketTester.
///
/// `WicketTestkit` wraps a `WicketTester` that the test already has, for example one from
/// `@WicketTest`, and leaves it usable as before. Each action and assertion resolves its locator
/// against the last rendered page to exactly one component, then passes that component, or its
/// path, to the WicketTester or FormTester method its requirement names. The testkit never
/// re-implements what those methods do. Locators come from `dev.jbaby.wicket.testkit.locator`.
/// `sameOrigin` sets up the requests the tester sends, and `assertStatus`, `assertText` and
/// `assertNoText` assert about the last response as a whole, without a locator.
///
/// ```java
/// WicketTestkit kit = WicketTestkit.of(tester);
/// kit.click(locate(AjaxLink.class).withId("ship").inRowOf(order));
/// kit.assertLabel(locate(Label.class).withId("status").inRowOf(order), "shipped");
/// ```
///
/// ## Operations
/// - `wrap`: wrap a WicketTester (`WicketTestkit.of`)
/// - `click`: click a link (`WicketTestkit.click`)
/// - `fire-ajax-event`: fire an Ajax event on a component (`WicketTestkit.ajax`)
/// - `fill-in-form`: set field values, choose choices, check check boxes, fire Ajax events with
///   them and submit a form (`WicketTestkit.form`, `FormHelper.set`, `FormHelper.choose`,
///   `FormHelper.chooseMultiple`, `FormHelper.check`, `FormHelper.uncheck`, `FormHelper.ajax`,
///   `FormHelper.setAndAjax`, `FormHelper.chooseAndAjax`, `FormHelper.attach`, `FormHelper.submit`, and
///   `FormHelper.formTester` for anything else),
///   finding the form and its components by locator or by `wicket:id`
/// - `assert`: assert about one component (`WicketTestkit.assertLabel`, `assertVisible`,
///   `assertInvisible`, `assertEnabled`, `assertDisabled`, `assertModelObject`,
///   `assertFeedback`, `assertFeedbackOn`, `assertNoFeedback`, `assertNoFeedbackOn`,
///   `assertDebug`, `assertInfo`, `assertSuccess`, `assertWarning`, `assertError`, `assertFatal`,
///   `assertOnAjaxResponse`)
/// - `count`: assert how many components match (`WicketTestkit.assertCount`)
/// - `assert-rows`: compare a repeater's rows with an example table (`WicketTestkit.assertRows`)
/// - `get-path`: the page-relative path, for any WicketTester method the testkit doesn't wrap
///   (`WicketTestkit.pathOf`)
/// - `get-component`: one match, all matches, whether any component matches, or the texts the
///   matches show (`WicketTestkit.one`, `WicketTestkit.all`, `WicketTestkit.exists`,
///   `WicketTestkit.texts`)
/// - `assert-response`: assert about the last response (`WicketTestkit.assertStatus`,
///   `assertText`, `assertNoText`)
/// - `same-origin`: make every request the tester sends look like one from the application's
///   own pages (`WicketTestkit.sameOrigin`)
///
/// ## Terms
/// - **located component**: the one component that a locator matches in the last rendered
///   page, or for the form helper's methods, inside the form.
/// - **last response**: the response to the last request the tester handled, after the
///   redirects it followed, as `WicketTester.getLastResponse` returns it.
/// - **page text**: the text of the last response as a reader sees it: its markup without
///   comments and without the `head`, `script`, `style` and `template` elements and their
///   content. The tags of the phrasing elements `a`, `abbr`, `b`, `bdi`, `bdo`, `cite`, `code`,
///   `data`, `dfn`, `em`, `i`, `kbd`, `label`, `mark`, `q`, `s`, `samp`, `small`, `span`,
///   `strong`, `sub`, `sup`, `time`, `u`, `var` and `wbr`, and of Wicket's own `wicket:`
///   elements, leave nothing; every other tag, doctype and processing instruction leaves a space.
///   Character references are decoded as the locator decodes a label's text, and whitespace is
///   as in shown text.
/// - **excerpt**: at most 200 characters of the page text, starting 60 characters before a given
///   place or at its start, with `…` where it leaves out text before or after.
/// - **prefix**: `<description> (at <path>): `, made of the locator's description and the
///   located component's page-relative path.
/// - **choice field**: a form component a user picks from: an `AbstractChoice`, such as a
///   `DropDownChoice`, a `RadioChoice` or a `ListMultipleChoice`, or a `RadioGroup` or a
///   `CheckGroup`.
/// - **choice**: what a user can pick in a choice field: for an `AbstractChoice`, an element of
///   its list of choices (`getChoices()`); for a `RadioGroup`, the model object of one of its
///   radios, the `Radio` components below it whose nearest `RadioGroup` it is; for a
///   `CheckGroup`, the model object of one of its checks, the `Check` components below it
///   whose nearest `CheckGroup` it is.
/// - **table**: text whose lines, blank ones aside, are rows of cells between `|` characters,
///   `| ACME | open |`. The first row, the header, holds `wicket:id`s; every other row the cell
///   texts of one row of a repeater. `\|` stands for a `|` inside a cell.
/// - **shown text**: a component's model object converted to text by the component's converter,
///   as Wicket renders it but without escaping markup, and empty for none. Without whitespace at
///   either end, and with every run of whitespace, non-breaking spaces included, as one space, as
///   a browser shows it.
/// - **cell text**: for a table, a cell's content, its whitespace as in shown text; for a
///   repeater's row, the shown text of the row's component with the column's `wicket:id`.
/// - **page order**: the order in which Wicket renders components: tree order, except that the
///   items of a `ListView` that reuses its items come in index order, at any depth.
/// - **row**, for `assertRows`: a direct child of the located repeater, such as a `ListItem` of
///   a `ListView` or a child of a `RepeatingView`.
/// - **file upload field**: a `FileUploadField` or a `MultiFileUploadField`.
/// - **level**: a feedback message's level, one of `FeedbackMessage.DEBUG`, `INFO`, `SUCCESS`,
///   `WARNING`, `ERROR` and `FATAL`, compared exactly, as `ExactLevelFeedbackMessageFilter`
///   does: `ERROR` doesn't include `FATAL`.
/// - **panel messages**: the filtered messages in `FeedbackPanel.getFeedbackMessagesModel()`,
///   as `WicketTester.assertFeedback` reads them. A `FencedFeedbackPanel` applies its fence
///   to this model. The display limit set by `setMaxMessages` applies only to the list view.
/// - **exact feedback**: every occurrence of each expected message counts, in any order.
///   A `ValidationErrorFeedback` counts as its displayed text, as in
///   `WicketTester.assertFeedbackMessages`. Other messages keep their own equality.
///
/// Description, path, root and the failure messages of a locator are defined in
/// `dev.jbaby.wicket.testkit.locator`.
///
/// ## Requirements
/// ### R1: Wrap a tester
/// - R1.1 — The testkit shall resolve every locator against the page that the tester rendered
///   last at the time of the call.
///   _(why: a click or a submit can render another page)_
/// - R1.2 — While the tester renders a single component (`startComponentInPage`), the testkit
///   shall locate and act on that component's descendants as on those of any page. The
///   testkit shall also return the started component itself from `one` when it matches uniquely.
/// - R1.3 — If no page has been rendered yet, then the testkit shall throw an `AssertionError`
///   that says so.
/// - R1.4 — If any method of the testkit or of the form helper is given `null`, other than the
///   expected model object of `assertModelObject`, then it shall throw a `NullPointerException`
///   that names the parameter.
///
/// ### R2: Exactly one
/// - R2.1 — If the locator of an action, a form helper method or an assertion other than
///   `assertCount` matches no component or several, then the testkit shall throw the
///   locator's `AssertionError`.
///
/// ### R3: Act
/// - R3.1 — When `click` is called for a link, the testkit shall click it as
///   `WicketTester.clickLink` does.
/// - R3.2 — When `click` is called for an Ajax link, the testkit shall click it through Ajax as
///   `WicketTester.clickLink` does.
/// - R3.3 — When `ajax` is called with an event, the testkit shall fire that event on the
///   located component as `WicketTester.executeAjaxEvent` does.
/// - R3.4 — If the located component has no Ajax behavior for the event, then `ajax`, of the
///   testkit or of the form helper, shall throw an `AssertionError` whose message is the prefix
///   followed by
///   `the component has no Ajax behavior for the event "<event>"`.
///   _(why: `WicketTester.executeAjaxEvent` silently does nothing then)_
/// - R3.5 — If a page-level `click` or `ajax` would submit a form or update a field using
///   an input name reserved by another component, the testkit shall throw an `AssertionError`
///   naming both paths before changing the request. The same field may use its pending input.
///   _(why: WicketTester uses the current request even without a helper for the target form)_
/// - R3.6 — An Ajax field update shall check pending input for the field and the inner
///   components visited by its behavior. A combined edit shall include the proposed
///   input in this check before writing it. A behavior that updates only the field shall
///   check only that field. The testkit shall consult the protected inner-update hook
///   only when a descendant has a conflicting input name.
/// - R3.7 — Before submitting, the testkit shall check the receiving root form's current
///   inputs, even for a nested form or one with an open helper. An Ajax submit link click
///   shall use the target of its first click behavior.
///   _(why: the root reads input even for fields outside the submitted nested form)_
/// - R3.8 — For several Ajax behaviors, the testkit shall check pending input only for the
///   first behavior and check all receiving forms for input name collisions before sending
///   any request. For each later submission it shall recheck the names and evaluate the
///   field values just before dispatch, after the preceding behaviors have run.
///   _(why: WicketTester sends a separate request per behavior)_
/// - R3.9 — An Ajax submission shall check the marker named by
///   `Form.getRootFormRelativeId` of the action against the receiving inputs and applicable
///   pending input before dispatch, even if the action is not a submitting component.
///   A field triggering its own submission shall fail if WicketTester would supply the
///   marker in place of its missing value.
///
/// ### R4: Fill in a form
/// - R4.1 — When `form` is called, the testkit shall return a form helper for the located form
///   that starts from the form's current values, as `WicketTester.newFormTester` does.
/// - R4.2 — The form helper shall locate fields, buttons and other components among the form's
///   descendants only, at any depth.
/// - R4.3 — When `set` is called on a field that does not submit a form, the form helper
///   shall set the field's input as `FormTester.setValue` does.
/// - R4.5 — When `submit` is called without a button on a root form, the helper shall submit
///   it with the values set so far as `FormTester.submit` does. For a nested form the helper
///   shall throw an `AssertionError` naming the root form before sending a request.
///   _(why: without a button Wicket processes the root form with missing parent input)_
/// - R4.6 — When `submit` is called with a button targeting this form, the form helper shall
///   submit the form through the located button as `FormTester.submit` does.
/// - R4.7 — Where the located button is an `AjaxButton` or an `AjaxSubmitLink`, the form helper
///   shall submit the form through Ajax with the values set so far.
/// - R4.8 — If the located field or button is not enabled in hierarchy, then `set`,
///   `choose`, `chooseMultiple`, `check`, `uncheck`, `attach` and `submit` with a button shall throw an
///   `AssertionError` whose message is the prefix followed by
///   `the component is not enabled in hierarchy`.
///   _(why: Wicket ignores the input of a disabled field, so the value would be lost without
///   a word, and nobody can click a disabled button, though FormTester submits through it)_
/// - R4.9 — When `form` is called again for the same form before the tester has handled
///   another request, the testkit shall return the same form helper, with the values set so far,
///   across all wrappers of that tester.
///   _(why: a second FormTester would add the form's current values to the request again, and
///   which value wins would be left to chance)_
/// - R4.10 — If the tester has handled a request since the form helper was created, then the
///   form helper's methods shall throw an `AssertionError` whose message is the form's prefix
///   followed by
///   `the tester has handled a request since this form helper was created; call form again`.
///   _(why: the values a FormTester set are gone after a request, also after an Ajax submit)_
/// - R4.11 — If the located field has a `FormComponentUpdatingBehavior`, then `choose` shall
///   throw an `AssertionError` whose message is the prefix followed by
///   `the component has a FormComponentUpdatingBehavior, which FormTester would run at once,
///   losing the values set so far; use formTester() to select it anyway`.
///   _(why: `FormTester.select` sends a request of its own for that behavior)_
/// - R4.12 — When `ajax` is called on the form helper with an event matching one behavior, the
///   form helper shall fire that event on the located component with the values set so far, as
///   `WicketTester.executeAjaxEvent` does.
///   _(why: an `AjaxFormComponentUpdatingBehavior` reads the field's input from the request)_
/// - R4.13 — When `formTester` is called, the form helper shall return its `FormTester`, with
///   the values set so far.
/// - R4.14 — When `choose` is called with a choice, the form helper shall select the first of
///   the located field's choices that equals it, as `FormTester.select` does with that
///   choice's index.
///   _(why: an index silently selects another choice once the choices are reordered)_
/// - R4.15 — If a choice given to `choose` or `chooseMultiple` equals none of the located field's
///   choices, then the form helper shall throw an `AssertionError` whose message is the prefix
///   followed by `the component has no choice <value>; its choices are <choices>`. `<choices>`
///   is the field's choices separated by `, `, at most 10 followed by `, and <k> more`, or
///   `none` if it has none. Values appear as a locator's description shows them.
/// - R4.16 — When `chooseMultiple` is called with choices, the form helper shall replace the
///   located field's selection with exactly those choices, as `FormTester.selectMultiple` does
///   with their indexes and `replace` set.
/// - R4.17 — When `chooseMultiple` is called without choices, the form helper shall clear the
///   located field's selection without computing the previous selection's option ids.
/// - R4.18 — When `check` is called, the form helper shall check the located check box, as
///   `FormTester.setValue` does with `true`.
/// - R4.19 — When `uncheck` is called, the form helper shall uncheck the located check box, as
///   `FormTester.setValue` does with `false`.
/// - R4.20 — If no choice of the located field is of the given choice's class, then the message
///   of R4.15 shall name the classes:
///   `the component has no choice <value> of type <class name>; its choices, of type <class names>, are <choices>`.
///   _(why: `12L` and `12` look alike, though a `Long` never equals an `Integer`)_
/// - R4.21 — Where classes in the message of R4.20 have the same simple name, the form helper
///   shall name them by their full names.
/// - R4.22 — Where `form` or a form helper method is given a `wicket:id` instead of a locator,
///   it shall do what it does with the locator that the table below gives for that method,
///   failure messages included, but with the prefix of R4.33.
///   _(why: inside a form, the method already says what kind of component it acts on, and the
///   form's few ids rarely repeat; the test then reads like the form)_
///
/// | Method | Locator for the `wicket:id` |
/// |---|---|
/// | `form` | `locate(Form.class).withId(id)` |
/// | `set`, `choose`, `chooseMultiple`, `setAndAjax`, `chooseAndAjax` | `locate(FormComponent.class).withId(id)` |
/// | `check`, `uncheck` | `locate(CheckBox.class).withId(id)` |
/// | `submit` | `locate(Component.class).withId(id).matching(c -> c instanceof IFormSubmittingComponent, "submits a form")` |
/// | the form helper's `ajax`, `attach` | `locate(Component.class).withId(id)` |
///
/// The form of the README's example, by `wicket:id`:
///
/// ```java
/// kit.form("order")
///     .set("customer", "Globex")
///     .choose("country", "Germany")
///     .check("giftWrap")
///     .submit("save");
/// ```
///
/// And a failure, for a `wicket:id` of a component of another type:
///
/// ```
/// Expected exactly one match for a CheckBox with id "customer" in Form "order", but found none.
/// Near misses (all criteria but one):
///   - customer (is a TextField)
///   - giftWrap (has id "giftWrap")
/// ```
///
/// - R4.23 — When `choose` is called with a type, a predicate and a description, the form
///   helper shall select the one choice of the located field that is of that type and that the
///   predicate accepts, as `FormTester.select` does with that choice's index.
///   _(why: entities that are loaded again for every request often equal only themselves, so
///   `choose` with a choice of the test's own can't find them, as for the locator's R2.12)_
/// - R4.24 — If the predicate of R4.23 accepts none of the choices of that type, or several,
///   then `choose` shall throw an `AssertionError` whose message is the prefix followed by
///   `the component has no choice that is <a or an> <class name> that <description>; its choices are <choices>`
///   or by
///   `the component has <n> choices that are <a or an> <class name> that <description>: <accepted choices>`,
///   with choices listed as in R4.15.
///   _(why: a predicate matches more easily than `equals` does, and picking the first of several
///   would pass by chance)_
/// - R4.25 — When `chooseMultiple` is called with a type, a predicate and a description, the form
///   helper shall replace the located field's selection with exactly the choices that are of
///   that type and that the predicate accepts, as `FormTester.selectMultiple` does with their
///   indexes and `replace` set.
/// - R4.26 — If the predicate of R4.25 accepts none of the choices, then `chooseMultiple` shall
///   throw an `AssertionError` whose message is the prefix followed by
///   `the component has no choice that is <a or an> <class name> that <description>; its choices are <choices>`,
///   with choices listed as in R4.15.
///   _(why: `chooseMultiple` without choices clears a selection; a predicate that accepts nothing
///   is more likely a mistake)_
/// - R4.27 — Where a choice given to `choose` or `chooseMultiple` equals none of the field's
///   choices, but one of them is of its class and shows as the same value, the message of R4.15
///   shall end with `; one of them shows the same but isn't equal, so <class name> may not implement equals; choose by a predicate instead`.
///   _(why: a message that says there is no choice `Country[DE]` and then lists `Country[DE]`
///   leaves the reader puzzled)_
/// - R4.28 — If `choose` or `chooseMultiple` is given a blank description, then it shall throw an
///   `IllegalArgumentException`.
///   _(why: the description is what failure messages show, as for the locator's R4.5)_
///
/// Choosing an entity, and the message when the predicate accepts two:
///
/// ```java
/// kit.form("order").choose("country", Country.class, c -> c.code().startsWith("D"), "has a code starting with D");
/// ```
///
/// ```
/// a DropDownChoice with id "country" (at order:details:country): the component has 2 choices that are a Country that has a code starting with D: Country[DE], Country[DK]
/// ```
///
/// And for a choice of the test's own, of a class that doesn't implement `equals`:
///
/// ```
/// a DropDownChoice with id "country" (at order:details:country): the component has no choice Country[DE]; its choices are Country[AT], Country[DE]; one of them shows the same but isn't equal, so Country may not implement equals; choose by a predicate instead
/// ```
///
/// - R4.29 — Where the located field of `choose` is a `RadioGroup`, the form helper shall select
///   the chosen radio as `FormTester.select` does with that radio's index, counting every
///   `Radio` below the group in tree order, as `FormTester` counts them.
///   _(why: `FormTester` counts hidden radios and those of a group inside too, so an index a
///   test author counts on the page can pick another radio)_
/// - R4.30 — Where the located field of `chooseMultiple` is a `CheckGroup`, the form helper shall
///   replace its selection with the chosen checks as `FormTester.selectMultiple` does with
///   their indexes and `replace` set, counting every `Check` below the group in tree order, or
///   without checks as `FormTester.setValue` does with `null`.
///   _(why: `selectMultiple` sends an empty value then, which a `CheckGroup` rejects as no check
///   of its own; a browser sends no value at all)_
/// - R4.31 — If a radio or check that `choose` or `chooseMultiple` chooses is not visible in
///   hierarchy, or not enabled in hierarchy, then it shall throw an `AssertionError` whose
///   message is the prefix followed by
///   `the choice <value> (at <path>) is not visible in hierarchy` or
///   `the choice <value> (at <path>) is not enabled in hierarchy`, where `<path>` is the radio's
///   or check's page-relative path.
///   _(why: no user can pick it, though `FormTester` would)_
/// - R4.32 — If the located component of `choose` is not an `AbstractChoice` or a `RadioGroup`,
///   or that of `chooseMultiple` not a `ListMultipleChoice` or a `CheckGroup`, then it shall throw
///   an `AssertionError` whose message is the prefix followed by
///   `the component has no choices; choose works on an AbstractChoice or a RadioGroup` or
///   `the component has no choices; chooseMultiple works on a ListMultipleChoice or a CheckGroup`.
///   _(why: `choose` and `chooseMultiple` take any form component, so that their `wicket:id`
///   forms find radio and check groups too)_
/// - R4.33 — Where `form` or a form helper method is given a `wicket:id`, the prefix shall
///   describe the located component as `<a or an> <class name> with id "<id>"`, by the located
///   component's class, as the locator's R6.1 names classes.
///   _(why: the locator for a `wicket:id` names the kind of component the method needs, such as
///   a `FormComponent` for `choose`; the class that was found says which component it is)_
/// - R4.34 — If two forms share an input name in the same request, `form` shall reject the
///   second helper with an `AssertionError` naming both forms and the input, before changing
///   the pending values. Input names include both submit markers (`name` and `name.x`) for
///   each submitter targeting the root form or a nested form, even from outside the form.
///   _(why: even creating a `FormTester` writes to the shared request)_
/// - R4.35 — If the component located by `submit` does not implement `IFormSubmittingComponent`,
///   the form helper shall throw an `AssertionError` before setting any submit marker.
/// - R4.36 — If multiple Ajax behaviors match the form helper's event or an Ajax submit's click,
///   the form helper shall throw an `AssertionError` before sending any request.
///   _(why: WicketTester sends a request per behavior, and only the first receives the input)_
/// - R4.37 — If `AbstractChoice.isDisabled` disables a requested choice, then `choose` and
///   `chooseMultiple` shall throw an `AssertionError` naming the choice before changing the input.
///   Each call shall read the current selection at most once for these checks.
/// - R4.38 — Where `choose` or `chooseMultiple` is given a primitive type for a predicate, the
///   form helper shall use its wrapper type.
/// - R4.39 — If the field located by `set` implements `IFormSubmittingComponent`, the helper
///   shall throw an `AssertionError` before changing the input.
///   _(why: setting a button marks it as the submitter even if the test later presses another)_
/// - R4.40 — If a button passed to `submit` or an Ajax form submission triggered by the helper
///   targets a different form, the helper shall throw an `AssertionError` naming the target
///   before changing the input or sending a request.
///   _(why: a submit link inside one form can submit another form with the first form's input)_
/// - R4.41 — If two distinct components of one form share an input name or submit marker
///   as defined in R4.34, opening a helper or submitting the form through a page action shall
///   fail with an `AssertionError` naming the input and both paths before writing any input.
///   _(why: the presence of a field value can count as a click on a submit link)_
/// - R4.42 — When `setAndAjax` or `chooseAndAjax` is called, the helper shall apply the rules
///   of `set` or `choose` respectively, then fire the event once on that same field as in R4.12.
///   It shall resolve the field locator once. The request ends the helper's lifetime (R4.10).
/// - R4.43 — If the event matches no behavior, matches several or submits another form,
///   `setAndAjax` and `chooseAndAjax` shall fail before changing input or sending a request.
/// - R4.44 — Before each edit the helper shall reserve the field's current input name.
///   If another component owns the name, the edit shall fail with an `AssertionError`
///   naming both paths and leave the pending input unchanged.
///
/// - R4.45 — When `attach` is called with files, the form helper shall add each file, in the
///   given order, to the one file upload field that is the located component or below it, as
///   `FormTester.setFile` does, keeping the files attached before.
///   _(why: a component library wraps its file input in a panel, whose inner `wicket:id` a test
///   shouldn't need to know, and `FormTester` takes Wicket's own `File` type)_
/// - R4.46 — The form helper shall send each file with the content type given, or else with the
///   one that `URLConnection.getFileNameMap` gives for the file's name, or else with
///   `application/octet-stream`.
///   _(why: a browser, not the application, chooses the type by the file's name; the tester's
///   mock servlet context knows only a few types)_
/// - R4.47 — If neither the located component nor any component below it is a file upload field,
///   or several are, then `attach` shall throw an `AssertionError` whose message is the prefix
///   followed by
///   `the component has no file upload field; attach works on a FileUploadField or a MultiFileUploadField, or a component that contains one`
///   or by `the component contains <n> file upload fields: <paths>`, with their page-relative
///   paths separated by `, `.
/// - R4.48 — If the file upload field below the located component is not visible in hierarchy,
///   or not enabled in hierarchy, then `attach` shall throw an `AssertionError` whose message is
///   the prefix followed by `the file upload field (at <path>) is not visible in hierarchy` or
///   `the file upload field (at <path>) is not enabled in hierarchy`.
///   _(why: Wicket ignores the input of a hidden or disabled field, so the file would be lost
///   without a word)_
/// - R4.49 — If `attach` is given no files, a path that isn't an existing regular file, or a blank
///   content type, then it shall throw an `IllegalArgumentException` that names the path or the
///   content type, before it attaches any file.
///
/// Attaching two photos to a field of a component library, found by its label:
///
/// ```java
/// kit.form("ticket")
///     .set(byLabel("Title"), "Kitchen sink leaking")
///     .attach(byLabel("Images"), Path.of("sink.png"), Path.of("floor.jpg"))
///     .submit("save");
/// ```
///
/// Choosing from a radio group whose radios a `ListView` renders, one per shipping speed:
///
/// ```java
/// kit.form("order").choose("speed", Speed.EXPRESS).submit();
/// ```
///
/// ### R5: Assert about one component
/// - R5.1 — When `assertLabel` is called, the testkit shall check the located label's text as
///   `WicketTester.assertLabel` does.
/// - R5.2 — When `assertVisible` is called, the testkit shall check that the located component
///   is visible in hierarchy, as `WicketTester.assertVisible` does.
/// - R5.3 — When `assertInvisible` is called, the testkit shall check that the located
///   component is not visible in hierarchy, as `WicketTester.assertInvisible` does.
/// - R5.4 — When `assertEnabled` is called, the testkit shall check that the located component
///   is enabled in hierarchy, as `WicketTester.assertEnabled` does.
/// - R5.5 — When `assertDisabled` is called, the testkit shall check that the located component
///   is not enabled in hierarchy, as `WicketTester.assertDisabled` does.
/// - R5.6 — When `assertModelObject` is called, the testkit shall check the located component's
///   model object as `WicketTester.assertModelValue` does.
/// - R5.7 — When `assertFeedback` is called with a level and messages, the testkit shall check
///   the located panel's messages with `WicketTester.assertFeedback`, require
///   exact feedback and check that each message has the given level.
///   _(why: a message at the wrong level is a different message to the user; "Order saved."
///   shown as an error must fail)_
/// - R5.8 — When `assertOnAjaxResponse` is called, the testkit shall check that the last Ajax
///   response rendered the located component, as `WicketTester.assertComponentOnAjaxResponse`
///   does.
/// - R5.9 — When `assertModelObject` is given `null`, the testkit shall check that the located
///   component's model object is `null`.
///   _(why: a test can then assert that a field was cleared)_
/// - R5.10 — When `assertFeedbackOn` is called with a level and messages, the testkit shall
///   check the located component's messages with `WicketTester.assertFeedbackMessages` and a
///   `ComponentFeedbackMessageFilter`, require exact feedback and check that each message has
///   the given level.
/// - R5.11 — When `assertNoFeedbackOn` is called, the testkit shall check that the located
///   component has no feedback messages, at any level.
/// - R5.12 — When `assertNoFeedback` is called, the testkit shall check that the located
///   panel's filtered model has no messages at any level.
/// - R5.13 — If `assertFeedback` or `assertFeedbackOn` is given a level that is not one of the
///   levels, then it shall throw an `IllegalArgumentException` that names the levels.
/// - R5.14 — If `assertFeedback` or `assertFeedbackOn` is given no messages, then it shall throw
///   an `IllegalArgumentException` that names `assertNoFeedback` or `assertNoFeedbackOn`.
///   _(why: no messages are the same at every level, so asking for none at one level would
///   mislead)_
/// - R5.15 — Without a panel locator, `assertFeedback` and `assertNoFeedback` shall use
///   `locate(FeedbackPanel.class).visible()`, requiring exactly one visible panel even
///   when expecting no messages. The same rules for its filtered model apply.
/// - R5.16 — `assertDebug`, `assertInfo`, `assertSuccess`, `assertWarning`, `assertError` and
///   `assertFatal` shall call the panel-free overload of `assertFeedback` with the corresponding
///   level and all the expected messages.
///
/// ### R6: Count
/// - R6.1 — When `assertCount` is called and exactly the given number of components match, the
///   testkit shall pass, for zero as well.
/// - R6.2 — If a different number of components match, then `assertCount` shall throw an
///   `AssertionError` whose message starts with
///   `Expected <n> matches for <description> in <root>, but found <m>:` (`match` for one,
///   `but found none.` for zero), followed by the list of matches as the locator lists them.
///
/// ### R7: Failure messages
/// - R7.1 — If a WicketTester or FormTester method throws an `AssertionError` for the located
///   component, then the testkit shall throw an `AssertionError` whose message is the prefix
///   followed by that error's message, with that error as its cause.
/// - R7.2 — If a WicketTester or FormTester method throws any other exception, then the testkit
///   shall let it through unchanged.
///   _(why: an exception from the application under test is not a failed assertion)_
/// - R7.3 — If the located component is not visible in hierarchy, then `click`, `ajax`, `form`,
///   `set`, `choose`, `chooseMultiple`, `check`, `uncheck`, `attach`, the form helper's `ajax`,
///   `submit` with a button, `assertRows`, `assertLabel`,
///   `assertModelObject`, `assertEnabled`, `assertDisabled`, `assertFeedback` and
///   `assertNoFeedback` shall throw an
///   `AssertionError` whose message is the prefix followed by
///   `the component is not visible in hierarchy`.
///   _(why: WicketTester looks these components up as visible only, and fails with a
///   `NullPointerException` or "does not exist" otherwise)_
/// - R7.4 — Where the WicketTester or FormTester error is an opentest4j `AssertionFailedError`,
///   the testkit shall throw an `AssertionFailedError` with the message of R7.1 and the same
///   expected and actual values.
///   _(why: IDEs then offer their expected/actual diff; opentest4j comes with wicket-tester)_
/// - R7.5 — If `assertFeedback` or `assertFeedbackOn` finds exactly the given messages but some
///   of them at another level, then it shall throw an `AssertionError` whose message is the
///   prefix followed by `expected only <level> messages, but found ` and, separated by `, `,
///   each such message as `<level> <message>`, with levels as `FeedbackMessage.getLevelAsString()`
///   names them and messages written as the locator writes values (its R6.3).
///   _(why: the texts are compared first, as WicketTester does, so a different text fails with
///   WicketTester's own message and R7.4 keeps its diff)_
///
/// ### R8: Hand over to code the testkit doesn't wrap
/// - R8.1 — When `pathOf` is called, the testkit shall return the located component's
///   page-relative path, which the tester's own methods accept.
/// - R8.2 — When `one` is called, the testkit shall return the located component, typed as the
///   locator's type.
/// - R8.3 — When `all` is called, the testkit shall return every match in tree order as
///   `Locator.all` does, including an empty list for no matches.
/// - R8.4 — When `exists` is called, the testkit shall return whether anything matches,
///   stopping at the first match as `Locator.existsIn` does.
/// - R8.5 — When `texts` is called, the testkit shall return the shown text of every match that
///   is visible in hierarchy, in page order, including an empty list for no matches.
///   _(why: a test can then check that a list shows a name without spelling out the whole table;
///   a hidden component shows nothing)_
/// - R8.6 — If reading the model object of a match, or converting it to text, throws, then `texts`
///   shall throw an `AssertionError` whose message is the prefix of that match followed by
///   `the component's model object cannot be read`, with that exception as its cause.
///
/// The customers a list shows, whatever else it shows:
///
/// ```java
/// assertThat(kit.texts(locate(Label.class).withId("customer"))).contains("Globex");
/// ```
///
/// A complete message, for a label whose text differs:
///
/// ```
/// a Label with id "customer" in the row of Order[id=42] (at orders:0:customer): expected: <ACME> but was: <Acme Inc.>
/// ```
///
/// ### R9: Compare rows with a table
/// - R9.1 — When `assertRows` is called with a table, the testkit shall pass if the located
///   repeater's rows have exactly the table's rows of cell texts in the columns of the
///   header's ids. A `ListView` shall use item index order. Other repeaters use tree order.
///   _(why: a `ListView` renders by index, and reused items can precede earlier rows in the tree)_
/// - R9.2 — If the rows differ from the table, then `assertRows` shall throw an opentest4j
///   `AssertionFailedError` whose message is the prefix followed by `the rows differ`, then the
///   line `expected:` and the expected table, then the line `but was:` and the rows as a table,
///   and whose expected and actual values are these two tables.
///   _(why: IDEs then show the two tables side by side, row by row)_
/// - R9.3 — The testkit shall write both tables as one line per row, `| <cell> | <cell> |`, the
///   header first, with every column padded with spaces to its widest cell in either table and a
///   `|` inside a cell written as `\|`.
///   _(why: with equal widths, the rows that match are equal lines in the diff)_
/// - R9.4 — Where a row's component for a column is not visible in hierarchy, the testkit shall
///   take its cell text as empty.
///   _(why: the table shows what a user sees)_
/// - R9.5 — If a row has no component with a column's id, or several, then `assertRows` shall
///   throw an `AssertionError` whose message is the prefix followed by
///   `row <n> (at <path>) has no component with id "<id>"` or
///   `row <n> (at <path>) has <k> components with id "<id>"`, counting the compared rows from 1.
/// - R9.6 — If the table has no header, a line that doesn't start and end with `|`, a blank id,
///   or a row with another number of cells than the header, then `assertRows` shall throw an
///   `IllegalArgumentException` whose message names the line, counting the table's lines from 1.
///   _(why: a malformed table is a mistake in the test, not a failed assertion)_
/// - R9.7 — The testkit shall leave out the rows that are not visible in hierarchy.
///   _(why: the table shows what a user sees)_
/// - R9.8 — The testkit shall compare cell texts without escaping markup.
///   _(why: a table then says `O'Brien & Sons`, as a user reads it, not `O&#039;Brien &amp; Sons`)_
/// - R9.9 — If reading the model object of a row's component for a column throws, or converting
///   it to text, then `assertRows` shall throw an `AssertionError` whose message is the prefix
///   followed by `row <n> (at <path>) has a component with id "<id>" whose model object cannot be read`,
///   with that exception as its cause.
///   _(why: a component without a model of its own in a `PropertyListView` row gets one for a
///   property that may not exist)_
///
/// A table and the message when one row differs:
///
/// ```java
/// kit.assertRows(locate(ListView.class).withId("orders"), """
///     | customer | status  |
///     | ACME     | open    |
///     | Globex   | shipped |
///     """);
/// ```
///
/// ```
/// a ListView with id "orders" (at orders): the rows differ
/// expected:
/// | customer | status  |
/// | ACME     | open    |
/// | Globex   | shipped |
/// but was:
/// | customer | status  |
/// | ACME     | open    |
/// | Globex   | open    |
/// ```
///
/// ### R10: Requests from the application's own pages
/// - R10.1 — After `sameOrigin` is called, every request the tester sends shall carry the header
///   `sec-fetch-site: same-origin` before any request cycle listener sees it: page starts,
///   clicks, submits, Ajax requests and the redirects the tester follows, whether they go through
///   the testkit or straight through the tester.
///   _(why: Wicket's `ResourceIsolationRequestCycleListener` refuses a request that says nothing
///   about where it comes from, and reads its headers as early as `onBeginRequest`)_
/// - R10.2 — Where a request already carries a `sec-fetch-site` header, its name in any case,
///   the testkit shall leave it as it is.
///   _(why: a test can still send a cross-site request, to see the application refuse it)_
/// - R10.3 — `sameOrigin` shall apply to the tester, through every wrapper of it, until the tester
///   is discarded. Calling it again shall change nothing. It shall return the testkit it was
///   called on.
///   _(why: the testkit is a light wrapper, and page objects often make their own)_
///
/// A test whose application installs `ResourceIsolationRequestCycleListener`:
///
/// ```java
/// WicketTestkit kit = WicketTestkit.of(tester).sameOrigin();
/// ```
///
/// ### R11: Status of the last response
/// - R11.1 — When `assertStatus` is called and the last response has the given status, the
///   testkit shall pass.
/// - R11.2 — If the last response has another status, then `assertStatus` shall throw an
///   opentest4j `AssertionFailedError` whose message is
///   `Expected status <n> for the last response, but it was <m>.`, with the two statuses as its
///   expected and actual values.
/// - R11.3 — If the tester has not handled a request yet, then `assertStatus`, `assertText` and
///   `assertNoText` shall throw an `AssertionError` whose message is
///   `The tester has not handled a request yet.`
///
/// WicketTester throws a page's exceptions by default. To see the status the application's
/// exception mapper answers with, as a browser would, the test turns that off first:
///
/// ```java
/// tester.setExposeExceptions(false);
/// tester.startPage(OrderPage.class, new PageParameters().set("id", 9999));
/// kit.assertStatus(404);
/// ```
///
/// ### R12: Text on the page
/// - R12.1 — When `assertText` is called and the page text contains the given text, its
///   whitespace as in shown text, the testkit shall pass. The text is compared literally, case
///   included.
///   _(why: `WicketTester.assertContains` takes a regular expression and searches the markup, so
///   `Plumbing (inactive)` fails on a page that shows exactly that)_
/// - R12.2 — If the page text doesn't contain the text, then `assertText` shall throw an
///   `AssertionError` whose message is
///   `Expected the page to show "<text>", but it doesn't; its text: "<excerpt>"`. The excerpt
///   starts at the longest run of the text's leading words that the page text contains, or at the
///   start of the page text if it doesn't contain the first word.
///   _(why: the reader sees the text where it was expected to differ, such as `Plumbing (Inactive)`)_
/// - R12.3 — When `assertNoText` is called, the testkit shall pass if the page text doesn't
///   contain the given text, and otherwise throw an `AssertionError` whose message is
///   `Expected the page not to show "<text>", but it does: "<excerpt>"`, the excerpt starting at
///   the first place the page text contains it.
/// - R12.4 — If `assertText` or `assertNoText` is given a blank text, then it shall throw an
///   `IllegalArgumentException`.
///   _(why: every page contains an empty text)_
/// - R12.5 — If the last request was an Ajax request, then `assertText` and `assertNoText` shall
///   throw an `AssertionError` whose message is
///   `The last response is an Ajax response, which shows no page; assert on its components with assertOnAjaxResponse, or render the page again.`
///   _(why: an Ajax response holds a few components' markup, not what the page shows)_
///
/// A select that offers a category no longer in use, and the message when it says otherwise:
///
/// ```java
/// kit.assertText("Plumbing (inactive)");
/// ```
///
/// ```
/// Expected the page to show "Plumbing (inactive)", but it doesn't; its text: "Category Plumbing (Inactive) Electrical Save"
/// ```
///
/// ## Out of scope
/// - a root other than the last rendered page: narrow a locator with `inside` instead
/// - path-based assertions on the started component itself after `startComponentInPage(Class)`
///   because WicketTester prefixes its id. Pass an instance or use `one` to inspect it directly.
/// - a method for every WicketTester method: pass `pathOf` to the tester instead
/// - a `wicket:id` instead of a locator for the testkit's own actions and assertions, such as
///   `click` or `assertLabel`: on a whole page ids repeat, in rows, panels and dialogs, and these
///   methods don't say what kind of component they act on; a locator says what the test means
/// - selecting a choice by its index: an index picks another choice once the choices are
///   reordered, and for a radio group it counts hidden radios too; use `choose`, or
///   `formTester().select(...)` if an index is really meant
/// - a `Radio` or `Check` given its group in its constructor but placed outside the group in
///   the component tree: `FormTester` can't select it either
/// - choosing a choice by the text it shows: `choose` takes the choice itself
/// - comparing a `DataTable` with a table: its cells all have the id `cell`, so a header can't
///   name them
/// - a base class for page objects; the README shows page objects built on locators
/// - Spring and `@WicketTest` integration: the Wicket Spring Boot starter's test module,
///   `dev.jbaby:wicket-spring-boot-starter-test`, from 0.4.0 on for Wicket 11
/// - markup or HTML assertions beyond WicketTester's own: `assertText` and `assertNoText` compare
///   what a reader sees, not markup. For a regular expression, use `WicketTester.assertContains`.
/// - browser testing
package dev.jbaby.wicket.testkit;
