package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.WicketTestkit.delegate;
import static dev.jbaby.wicket.testkit.WicketTestkit.notNull;
import static dev.jbaby.wicket.testkit.WicketTestkit.prefix;
import static dev.jbaby.wicket.testkit.WicketTestkit.requireAjaxBehaviors;
import static dev.jbaby.wicket.testkit.WicketTestkit.requireVisible;
import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static java.util.stream.Collectors.joining;

import dev.jbaby.wicket.testkit.locator.Locator;
import dev.jbaby.wicket.testkit.locator.Words;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.apache.wicket.Component;
import org.apache.wicket.MarkupContainer;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.ajax.markup.html.form.AjaxButton;
import org.apache.wicket.ajax.markup.html.form.AjaxSubmitLink;
import org.apache.wicket.markup.html.form.AbstractChoice;
import org.apache.wicket.markup.html.form.Check;
import org.apache.wicket.markup.html.form.CheckBox;
import org.apache.wicket.markup.html.form.CheckGroup;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.FormComponent;
import org.apache.wicket.markup.html.form.FormComponentUpdatingBehavior;
import org.apache.wicket.markup.html.form.IFormSubmittingComponent;
import org.apache.wicket.markup.html.form.ListMultipleChoice;
import org.apache.wicket.markup.html.form.Radio;
import org.apache.wicket.markup.html.form.RadioGroup;
import org.apache.wicket.markup.html.form.upload.FileUploadField;
import org.apache.wicket.markup.html.form.upload.MultiFileUploadField;
import org.apache.wicket.util.tester.FormTester;
import org.apache.wicket.util.tester.WicketTester;
import org.apache.wicket.util.visit.IVisit;

/// Fills in and submits one form through a `FormTester`, with fields and buttons found by
/// locators inside that form. [WicketTestkit#form(Locator)] creates it.
///
/// ```java
/// kit.form(locate(Form.class).withId("order"))
///     .set(locate(TextField.class).withId("customer"), "ACME")
///     .choose(locate(DropDownChoice.class).withId("country"), "Switzerland")
///     .check(locate(CheckBox.class).withId("giftWrap"))
///     .submit(locate(AjaxButton.class).withId("save"));
/// ```
///
/// Each method also takes a `wicket:id` instead of a locator, for the component of the kind the
/// method acts on, such as a `CheckBox` for `check`:
///
/// ```java
/// kit.form("order").set("customer", "ACME").choose("country", "Switzerland").check("giftWrap").submit("save");
/// ```
///
/// A form helper lives for one request. Until the tester handles another one, `form` returns the
/// same helper for the same form across all wrappers of the tester. Forms that share input
/// names need separate requests. Before each edit the helper checks the field's current
/// input name and fails with an `AssertionError` if another component owns it. After a
/// submit, an Ajax event or any other request, call `form` again.
///
/// For an `AbstractChoice`, `choose` and `chooseMultiple` check the protected `isDisabled`
/// method and fail if it is inaccessible. They cannot detect options disabled only in custom
/// markup or JavaScript.
public final class FormHelper {

    /// How many choices a failure message lists.
    private static final int MAX_CHOICES = 10;

    private final WicketTester tester;
    @SuppressWarnings("rawtypes")
    private final Locator<? extends Form> formLocator;
    private final Form<?> form;
    private final FormTester formTester;
    private final Object request;

    FormHelper(WicketTester tester, @SuppressWarnings("rawtypes") Locator<? extends Form> formLocator,
            Form<?> form, FormTester formTester) {
        this.tester = tester;
        this.formLocator = formLocator;
        this.form = form;
        this.formTester = formTester;
        this.request = tester.getRequest();
    }

    /// Sets a field's input, as `FormTester.setValue` does.
    ///
    /// ```java
    /// form.set(locate(TextField.class).withId("customer"), "ACME");
    /// ```
    ///
    /// @param field the locator of the field, inside this form
    /// @param value the input, as a user would type it
    /// @return this helper
    /// @throws AssertionError also if the field is not enabled in hierarchy or is a submitter
    public FormHelper set(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            String value) {
        notNull(field, "field");
        notNull(value, "value");
        requireCurrent();
        setInput(field, locateUsable(field), value);
        return this;
    }

    private void writeInput(Locator<?> field, Component located, Runnable write) {
        PendingForms.of(tester).reserveInput(field, form, (FormComponent<?>) located);
        delegate(field, located, write);
    }

    private void setInput(Locator<?> field, Component located, String value) {
        if (located instanceof IFormSubmittingComponent) {
            throw new AssertionError(prefix(field, located)
                + "setting this component would mark it as the submitter. Use submit instead.");
        }
        writeInput(field, located, () -> formTester.setValue(located, value));
    }

    /// Sets the input of the field with a `wicket:id`, as [#set(Locator, String)] does with
    /// `locate(FormComponent.class).withId(field)`.
    ///
    /// ```java
    /// form.set("customer", "ACME");
    /// ```
    ///
    /// @param field the `wicket:id` of the field, inside this form
    /// @param value the input, as a user would type it
    /// @return this helper
    /// @throws AssertionError if no field or several have the id, or as [#set(Locator, String)]
    public FormHelper set(String field, String value) {
        notNull(value, "value");
        return set(byId(locate(FormComponent.class), field, "field"), value);
    }

    /// Attaches files to the file upload field that is, or is inside, the located component, as
    /// `FormTester.setFile` does with each of them, in order. Files attached before stay attached.
    /// Each goes with the content type a browser would choose by its name, as the JDK's file name
    /// map (`URLConnection.getFileNameMap`) gives it, or `application/octet-stream`.
    ///
    /// ```java
    /// form.attach(byLabel("Images"), Path.of("sink.png"), Path.of("floor.jpg"));
    /// ```
    ///
    /// A component library's field usually wraps its `FileUploadField` in a panel. The field
    /// or the panel will do: the helper finds the one `FileUploadField` or `MultiFileUploadField`
    /// in it, so the test needs neither the input's `wicket:id` nor Wicket's own `File` type.
    ///
    /// @param field the locator of the field, or of a component that contains it, inside this form
    /// @param files the files to attach, at least one
    /// @return this helper
    /// @throws AssertionError if the component holds no file upload field or several, or the field
    ///     is not visible or not enabled in hierarchy
    /// @throws IllegalArgumentException if no files are given, or one isn't an existing regular
    ///     file; then nothing is attached
    public FormHelper attach(Locator<?> field, Path... files) {
        notNull(field, "field");
        var attached = existing(files);
        requireCurrent();
        attachFiles(field, attached, null);
        return this;
    }

    /// Attaches a file with the given content type, as [#attach(Locator, Path...)] does.
    ///
    /// ```java
    /// form.attach(byLabel("Invoice"), Path.of("invoice"), "application/pdf");
    /// ```
    ///
    /// @param field the locator of the field, or of a component that contains it, inside this form
    /// @param file the file to attach
    /// @param contentType the content type to send it with
    /// @return this helper
    /// @throws AssertionError as [#attach(Locator, Path...)]
    /// @throws IllegalArgumentException if the file isn't an existing regular file, or the content
    ///     type is blank
    public FormHelper attach(Locator<?> field, Path file, String contentType) {
        notNull(field, "field");
        notNull(file, "file");
        var type = contentType(contentType);
        var attached = existing(file);
        requireCurrent();
        attachFiles(field, attached, type);
        return this;
    }

    /// Attaches files to the file upload field that is, or is inside, the component with a
    /// `wicket:id`, as [#attach(Locator, Path...)] does with `locate(Component.class).withId(field)`.
    ///
    /// ```java
    /// form.attach("images", Path.of("sink.png"));
    /// ```
    ///
    /// @param field the `wicket:id` of the field, or of a component that contains it, inside this form
    /// @param files the files to attach, at least one
    /// @return this helper
    /// @throws AssertionError if no component or several have the id, or as [#attach(Locator, Path...)]
    /// @throws IllegalArgumentException as [#attach(Locator, Path...)]
    public FormHelper attach(String field, Path... files) {
        notNull(field, "field");
        existing(files);
        return attach(byId(locate(Component.class), field, "field"), files);
    }

    /// Attaches a file with the given content type to the file upload field that is, or is inside,
    /// the component with a `wicket:id`, as [#attach(Locator, Path, String)] does with
    /// `locate(Component.class).withId(field)`.
    ///
    /// ```java
    /// form.attach("invoice", Path.of("invoice"), "application/pdf");
    /// ```
    ///
    /// @param field the `wicket:id` of the field, or of a component that contains it, inside this form
    /// @param file the file to attach
    /// @param contentType the content type to send it with
    /// @return this helper
    /// @throws AssertionError if no component or several have the id, or as [#attach(Locator, Path...)]
    /// @throws IllegalArgumentException as [#attach(Locator, Path, String)]
    public FormHelper attach(String field, Path file, String contentType) {
        notNull(field, "field");
        notNull(file, "file");
        contentType(contentType);
        return attach(byId(locate(Component.class), field, "field"), file, contentType);
    }

    /// The files, each an existing regular file, checked before any is attached.
    private static List<Path> existing(Path... files) {
        notNull(files, "files");
        if (files.length == 0) {
            throw new IllegalArgumentException("attach needs at least one file");
        }
        for (var file : files) {
            notNull(file, "files");
            if (!Files.isRegularFile(file)) {
                throw new IllegalArgumentException("Can't attach " + file + ": it isn't an existing regular file");
            }
        }
        return List.of(files);
    }

    private static String contentType(String contentType) {
        notNull(contentType, "contentType");
        if (contentType.isBlank()) {
            throw new IllegalArgumentException("The content type is blank: \"" + contentType + "\"");
        }
        return contentType;
    }

    /// Adds the files to the file upload field the locator leads to, with the content type, or
    /// with the one each file's name stands for.
    private void attachFiles(Locator<?> locator, List<Path> files, String contentType) {
        var located = locateUsable(locator);
        var field = uploadField(locator, located);
        for (var file : files) {
            var type = contentType != null ? contentType : contentTypeOf(file);
            var upload = new org.apache.wicket.util.file.File(file.toFile());
            writeInput(locator, field, () -> formTester.setFile(formRelativePath(field), upload, type));
        }
    }

    /// The one file upload field that is the located component or below it, visible and enabled.
    private static FormComponent<?> uploadField(Locator<?> locator, Component located) {
        var fields = new ArrayList<FormComponent<?>>();
        if (isUploadField(located)) {
            fields.add((FormComponent<?>) located);
        } else if (located instanceof MarkupContainer container) {
            container.visitChildren(FormComponent.class, (FormComponent<?> component, IVisit<Void> visit) -> {
                if (isUploadField(component)) {
                    fields.add(component);
                    visit.dontGoDeeper();
                }
            });
        }
        if (fields.isEmpty()) {
            throw new AssertionError(prefix(locator, located) + "the component has no file upload field; attach works"
                + " on a FileUploadField or a MultiFileUploadField, or a component that contains one");
        }
        if (fields.size() > 1) {
            throw new AssertionError(prefix(locator, located) + "the component contains " + fields.size()
                + " file upload fields: " + fields.stream().map(Component::getPageRelativePath).collect(joining(", ")));
        }
        var field = fields.get(0);
        if (!field.isVisibleInHierarchy() || !field.isEnabledInHierarchy()) {
            throw new AssertionError(prefix(locator, located) + "the file upload field (at " + field.getPageRelativePath()
                + ") is not " + (field.isVisibleInHierarchy() ? "enabled" : "visible") + " in hierarchy");
        }
        return field;
    }

    private static boolean isUploadField(Component component) {
        return component instanceof FileUploadField || component instanceof MultiFileUploadField;
    }

    /// The content type a browser would send a file with, chosen by its name.
    private static String contentTypeOf(Path file) {
        var type = URLConnection.getFileNameMap().getContentTypeFor(file.getFileName().toString());
        return type != null ? type : "application/octet-stream";
    }


    /// Selects a choice of a choice field: of a `DropDownChoice`, a `RadioChoice` or any other
    /// `AbstractChoice`, the first of its choices that equals the given one; of a `RadioGroup`,
    /// the radio whose model object equals it. It selects as `FormTester.select` does with the
    /// choice's index, so it still selects the right choice once the choices are reordered.
    ///
    /// ```java
    /// form.choose(locate(DropDownChoice.class).withId("country"), "Switzerland");
    /// ```
    ///
    /// It fails on a field with a `FormComponentUpdatingBehavior`, because `FormTester` would send
    /// a request for it at once and lose the values set so far; use [#formTester()] then. For
    /// choices that equal only themselves, such as entities, use
    /// [#choose(Locator, Class, Predicate, String)].
    ///
    /// @param field the locator of the choice field, inside this form
    /// @param choice the choice, compared with `equals`
    /// @return this helper
    /// @throws AssertionError also if the field has no such choice, the message listing the
    ///     choices it has, if the choice is disabled, or if its radio is not visible in hierarchy
    public FormHelper choose(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            Object choice) {
        notNull(field, "field");
        notNull(choice, "choice");
        requireCurrent();
        chooseValue(field, locateUsable(field), choice);
        return this;
    }

    private void chooseValue(Locator<?> field, Component located, Object choice) {
        var choices = singleChoiceField(field, located);
        requireNoUpdatingBehavior(field, located);
        var index = choices.formTesterIndex(field, located, indexOf(field, located, choices.choices(), choice));
        writeInput(field, located, () -> formTester.select(formRelativePath(located), index));
    }

    /// Selects a choice of the choice field with a `wicket:id`, as [#choose(Locator, Object)]
    /// does with `locate(FormComponent.class).withId(field)`.
    ///
    /// ```java
    /// form.choose("country", "Switzerland");
    /// ```
    ///
    /// @param field the `wicket:id` of the choice field, inside this form
    /// @param choice the choice, compared with `equals`
    /// @return this helper
    /// @throws AssertionError if no form component or several have the id, or as
    ///     [#choose(Locator, Object)]
    public FormHelper choose(String field, Object choice) {
        notNull(choice, "choice");
        return choose(byId(locate(FormComponent.class), field, "field"), choice);
    }

    /// Selects the one choice of a type that a predicate accepts, of a choice field as
    /// [#choose(Locator, Object)] describes them. Use it for choices that don't equal each other
    /// across requests, such as entities a `LoadableDetachableModel` loads again. The description
    /// says what the predicate checks.
    ///
    /// ```java
    /// form.choose(locate(DropDownChoice.class).withId("country"), Country.class,
    ///     country -> country.code().equals("DE"), "has code DE");
    /// ```
    ///
    /// @param field the locator of the choice field, inside this form
    /// @param type the type the choice has to be of
    /// @param predicate the check the choice has to pass
    /// @param description what the predicate checks, completing "a Country that …"
    /// @param <C> the type of the choice
    /// @return this helper
    /// @throws AssertionError also if the predicate accepts no choice or several, the message
    ///     listing them, or as [#choose(Locator, Object)]
    /// @throws IllegalArgumentException if the description is blank
    public <C> FormHelper choose(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            Class<C> type, Predicate<? super C> predicate, String description) {
        notNull(field, "field");
        var accepts = accepting(type, predicate, description);
        requireCurrent();
        chooseMatching(field, locateUsable(field), accepts);
        return this;
    }

    private void chooseMatching(Locator<?> field, Component located, Accepting accepts) {
        var choices = singleChoiceField(field, located);
        requireNoUpdatingBehavior(field, located);
        var indexes = indexesOf(field, located, choices.choices(), accepts);
        if (indexes.size() > 1) {
            throw new AssertionError(prefix(field, located) + "the component has " + indexes.size()
                + " choices that are " + accepts.phrase() + ": "
                + listed(indexes.stream().map(choices.choices()::get).toList()));
        }
        var index = choices.formTesterIndex(field, located, indexes.get(0));
        writeInput(field, located, () -> formTester.select(formRelativePath(located), index));
    }

    /// Selects the one choice of a type that a predicate accepts, of the choice field with a
    /// `wicket:id`, as [#choose(Locator, Class, Predicate, String)] does with
    /// `locate(FormComponent.class).withId(field)`.
    ///
    /// ```java
    /// form.choose("country", Country.class, country -> country.code().equals("DE"), "has code DE");
    /// ```
    ///
    /// @param field the `wicket:id` of the choice field, inside this form
    /// @param type the type the choice has to be of
    /// @param predicate the check the choice has to pass
    /// @param description what the predicate checks, completing "a Country that …"
    /// @param <C> the type of the choice
    /// @return this helper
    /// @throws AssertionError if no form component or several have the id, or as
    ///     [#choose(Locator, Class, Predicate, String)]
    /// @throws IllegalArgumentException if the description is blank
    public <C> FormHelper choose(String field, Class<C> type, Predicate<? super C> predicate, String description) {
        accepting(type, predicate, description);
        return choose(byId(locate(FormComponent.class), field, "field"), type, predicate, description);
    }

    /// Replaces the selection of a multiple-choice field with exactly the given choices: of a
    /// `ListMultipleChoice`, such as a `CheckBoxMultipleChoice`, the choices that equal them; of a
    /// `CheckGroup`, the checks whose model objects equal them. It selects as
    /// `FormTester.selectMultiple` does with their indexes. Without choices, it clears the
    /// selection.
    ///
    /// ```java
    /// form.chooseMultiple(locate(CheckBoxMultipleChoice.class).withId("extras"), "insurance", "tracking");
    /// ```
    ///
    /// @param field the locator of the multiple-choice field, inside this form
    /// @param choices the choices to select, compared with `equals`
    /// @return this helper
    /// @throws AssertionError also if the field lacks one of the choices, the message listing the
    ///     choices it has, if a choice is disabled, or if a check is not visible in hierarchy
    public FormHelper chooseMultiple(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            Object... choices) {
        notNull(field, "field");
        Stream.of(notNull(choices, "choices")).forEach(choice -> notNull(choice, "choices"));
        requireCurrent();
        var located = locateUsable(field);
        // Clearing needs no option lookup or disabled checks. In particular, avoid rebuilding
        // a ListMultipleChoice's old value, which searches the list for every selected option.
        if (choices.length == 0 && (located instanceof ListMultipleChoice<?> || located instanceof CheckGroup<?>)) {
            selectAll(field, located, new int[0]);
            return this;
        }
        var available = multipleChoiceField(field, located);
        var indexes = Stream.of(choices)
            .mapToInt(choice -> available.formTesterIndex(field, located,
                indexOf(field, located, available.choices(), choice)))
            .toArray();
        selectAll(field, located, indexes);
        return this;
    }

    /// Replaces the selection of the multiple-choice field with a `wicket:id`, as
    /// [#chooseMultiple(Locator, Object...)] does with `locate(FormComponent.class).withId(field)`.
    ///
    /// ```java
    /// form.chooseMultiple("extras", "insurance", "tracking");
    /// ```
    ///
    /// @param field the `wicket:id` of the multiple-choice field, inside this form
    /// @param choices the choices to select, compared with `equals`
    /// @return this helper
    /// @throws AssertionError if no form component or several have the id, or as
    ///     [#chooseMultiple(Locator, Object...)]
    public FormHelper chooseMultiple(String field, Object... choices) {
        Stream.of(notNull(choices, "choices")).forEach(choice -> notNull(choice, "choices"));
        return chooseMultiple(byId(locate(FormComponent.class), field, "field"), choices);
    }

    /// Replaces the selection of a multiple-choice field, as [#chooseMultiple(Locator, Object...)]
    /// describes them, with exactly the choices of a type that a predicate accepts. Use it for
    /// choices that don't equal each other across requests, such as entities a
    /// `LoadableDetachableModel` loads again. The description says what the predicate checks.
    ///
    /// ```java
    /// form.chooseMultiple(locate(CheckBoxMultipleChoice.class).withId("roles"), Role.class,
    ///     role -> role.canEdit(), "can edit");
    /// ```
    ///
    /// @param field the locator of the multiple-choice field, inside this form
    /// @param type the type the choices have to be of
    /// @param predicate the check the choices have to pass
    /// @param description what the predicate checks, completing "a Role that …"
    /// @param <C> the type of the choices
    /// @return this helper
    /// @throws AssertionError also if the predicate accepts no choice, the message listing the
    ///     choices, or as [#chooseMultiple(Locator, Object...)]
    /// @throws IllegalArgumentException if the description is blank
    public <C> FormHelper chooseMultiple(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            Class<C> type, Predicate<? super C> predicate, String description) {
        notNull(field, "field");
        var accepts = accepting(type, predicate, description);
        requireCurrent();
        var located = locateUsable(field);
        var available = multipleChoiceField(field, located);
        var indexes = indexesOf(field, located, available.choices(), accepts).stream()
            .mapToInt(index -> available.formTesterIndex(field, located, index))
            .toArray();
        selectAll(field, located, indexes);
        return this;
    }

    /// Replaces the selection of the multiple-choice field with a `wicket:id` with the choices of a
    /// type that a predicate accepts, as [#chooseMultiple(Locator, Class, Predicate, String)] does with
    /// `locate(FormComponent.class).withId(field)`.
    ///
    /// ```java
    /// form.chooseMultiple("roles", Role.class, role -> role.canEdit(), "can edit");
    /// ```
    ///
    /// @param field the `wicket:id` of the multiple-choice field, inside this form
    /// @param type the type the choices have to be of
    /// @param predicate the check the choices have to pass
    /// @param description what the predicate checks, completing "a Role that …"
    /// @param <C> the type of the choices
    /// @return this helper
    /// @throws AssertionError if no form component or several have the id, or as
    ///     [#chooseMultiple(Locator, Class, Predicate, String)]
    /// @throws IllegalArgumentException if the description is blank
    public <C> FormHelper chooseMultiple(String field, Class<C> type, Predicate<? super C> predicate,
            String description) {
        accepting(type, predicate, description);
        return chooseMultiple(byId(locate(FormComponent.class), field, "field"), type, predicate, description);
    }

    /// Checks a check box, as `FormTester.setValue` does with `true`.
    ///
    /// ```java
    /// form.check(locate(CheckBox.class).withId("giftWrap"));
    /// ```
    ///
    /// @param field the locator of the check box, inside this form
    /// @return this helper
    /// @throws AssertionError also if the check box is not enabled in hierarchy
    public FormHelper check(Locator<? extends CheckBox> field) {
        return setChecked(field, true);
    }

    /// Checks the check box with a `wicket:id`, as [#check(Locator)] does with
    /// `locate(CheckBox.class).withId(field)`.
    ///
    /// ```java
    /// form.check("giftWrap");
    /// ```
    ///
    /// @param field the `wicket:id` of the check box, inside this form
    /// @return this helper
    /// @throws AssertionError if no check box or several have the id, or as [#check(Locator)]
    public FormHelper check(String field) {
        return check(byId(locate(CheckBox.class), field, "field"));
    }

    /// Unchecks a check box, as `FormTester.setValue` does with `false`.
    ///
    /// ```java
    /// form.uncheck(locate(CheckBox.class).withId("giftWrap"));
    /// ```
    ///
    /// @param field the locator of the check box, inside this form
    /// @return this helper
    /// @throws AssertionError also if the check box is not enabled in hierarchy
    public FormHelper uncheck(Locator<? extends CheckBox> field) {
        return setChecked(field, false);
    }

    /// Unchecks the check box with a `wicket:id`, as [#uncheck(Locator)] does with
    /// `locate(CheckBox.class).withId(field)`.
    ///
    /// ```java
    /// form.uncheck("giftWrap");
    /// ```
    ///
    /// @param field the `wicket:id` of the check box, inside this form
    /// @return this helper
    /// @throws AssertionError if no check box or several have the id, or as [#uncheck(Locator)]
    public FormHelper uncheck(String field) {
        return uncheck(byId(locate(CheckBox.class), field, "field"));
    }

    private FormHelper setChecked(Locator<? extends CheckBox> field, boolean checked) {
        notNull(field, "field");
        requireCurrent();
        var located = locateUsable(field);
        writeInput(field, located, () -> formTester.setValue(located, Boolean.toString(checked)));
        return this;
    }

    /// Sets a field as in [#set(Locator, String)], then fires [#ajax(Locator, String)] on that
    /// same field. Checks the event before changing input. Call `form` again after the request.
    ///
    /// ```java
    /// kit.form("order").setAndAjax(byLabel("Customer"), "Globex", "blur");
    /// ```
    ///
    /// @param field the field locator inside this form
    /// @param value the input to send
    /// @param event the event to fire
    public void setAndAjax(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            String value, String event) {
        notNull(value, "value");
        inputAndAjax(field, event, located -> setInput(field, located, value));
    }

    /// Calls [#setAndAjax(Locator, String, String)] on the field with this `wicket:id`.
    ///
    /// ```java
    /// kit.form("order").setAndAjax("customer", "Globex", "blur");
    /// ```
    ///
    /// @param field the field's `wicket:id`
    /// @param value the input to send
    /// @param event the event to fire
    public void setAndAjax(String field, String value, String event) {
        notNull(value, "value");
        notNull(event, "event");
        setAndAjax(byId(locate(FormComponent.class), field, "field"), value, event);
    }

    /// Selects a choice as in [#choose(Locator, Object)], then fires [#ajax(Locator, String)]
    /// on the same field. Checks the event before changing input. Call `form` again afterwards.
    ///
    /// ```java
    /// kit.form("order").chooseAndAjax(byLabel("Country"), "Germany", "change");
    /// ```
    ///
    /// @param field the choice field locator inside this form
    /// @param choice the choice, compared with `equals`
    /// @param event the event to fire
    public void chooseAndAjax(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            Object choice, String event) {
        notNull(choice, "choice");
        inputAndAjax(field, event, located -> chooseValue(field, located, choice));
    }

    /// Calls [#chooseAndAjax(Locator, Object, String)] on the field with this `wicket:id`.
    ///
    /// ```java
    /// kit.form("order").chooseAndAjax("country", "Germany", "change");
    /// ```
    ///
    /// @param field the field's `wicket:id`
    /// @param choice the choice, compared with `equals`
    /// @param event the event to fire
    public void chooseAndAjax(String field, Object choice, String event) {
        notNull(choice, "choice");
        notNull(event, "event");
        chooseAndAjax(byId(locate(FormComponent.class), field, "field"), choice, event);
    }

    /// Selects the unique choice as in [#choose(Locator, Class, Predicate, String)] and
    /// fires the event on the same field, as in [#chooseAndAjax(Locator, Object, String)].
    ///
    /// ```java
    /// form.chooseAndAjax(byLabel("Country"), Country.class, c -> c.code().equals("DE"), "has code DE", "change");
    /// ```
    ///
    /// @param field the choice field locator inside this form
    /// @param type the type of the choice
    /// @param predicate the check the choice has to pass
    /// @param description the check in words, completing "a Country that …"
    /// @param event the event to fire
    /// @param <C> the type of the choice
    public <C> void chooseAndAjax(@SuppressWarnings("rawtypes") Locator<? extends FormComponent> field,
            Class<C> type, Predicate<? super C> predicate, String description, String event) {
        var accepts = accepting(type, predicate, description);
        inputAndAjax(field, event, located -> chooseMatching(field, located, accepts));
    }

    /// Calls [#chooseAndAjax(Locator, Class, Predicate, String, String)] by `wicket:id`.
    ///
    /// ```java
    /// form.chooseAndAjax("country", Country.class, c -> c.code().equals("DE"), "has code DE", "change");
    /// ```
    ///
    /// @param field the field's `wicket:id`
    /// @param type the type of the choice
    /// @param predicate the check the choice has to pass
    /// @param description the check in words, completing "a Country that …"
    /// @param event the event to fire
    /// @param <C> the type of the choice
    public <C> void chooseAndAjax(String field, Class<C> type, Predicate<? super C> predicate,
            String description, String event) {
        accepting(type, predicate, description);
        notNull(event, "event");
        chooseAndAjax(byId(locate(FormComponent.class), field, "field"), type, predicate, description, event);
    }

    /// A failed event check must leave earlier input intact. Keep the resolved field so
    /// a predicate cannot pick another component or fail on a second lookup after the edit.
    private void inputAndAjax(Locator<?> field, String event, Consumer<Component> input) {
        notNull(field, "field");
        notNull(event, "event");
        requireCurrent();
        var located = locateUsable(field);
        requireSingleAjaxBehavior(field, located, event, PendingForms.Input.AFTER_EDIT);
        input.accept(located);
        delegate(field, located, () -> tester.executeAjaxEvent(located, event));
    }

    /// Fires an Ajax event on a component inside the form, sending the values set so far, as
    /// `WicketTester.executeAjaxEvent` does. An `AjaxFormComponentUpdatingBehavior` then sees the
    /// field's new input. This sends a request, so call `form` again afterwards.
    ///
    /// ```java
    /// kit.form(locate(Form.class).withId("order"))
    ///     .choose(locate(DropDownChoice.class).withId("country"), "Germany")
    ///     .ajax(locate(DropDownChoice.class).withId("country"), "change");
    /// ```
    ///
    /// @param component the locator of the component, inside this form
    /// @param event the event, such as `change` or `blur`
    /// @throws AssertionError also if the event matches no Ajax behavior or several, or submits another form
    public void ajax(Locator<?> component, String event) {
        notNull(component, "component");
        notNull(event, "event");
        requireCurrent();
        var located = requireVisible(component, component.one(form));
        requireSingleAjaxBehavior(component, located, event, PendingForms.Input.CURRENT);
        delegate(component, located, () -> tester.executeAjaxEvent(located, event));
    }

    /// Fires an Ajax event on the component with a `wicket:id` inside the form, as
    /// [#ajax(Locator, String)] does with `locate(Component.class).withId(component)`.
    ///
    /// ```java
    /// kit.form("order").choose("country", "Germany").ajax("country", "change");
    /// ```
    ///
    /// @param component the `wicket:id` of the component, inside this form
    /// @param event the event, such as `change` or `blur`
    /// @throws AssertionError if no component or several have the id, or as
    ///     [#ajax(Locator, String)]
    public void ajax(String component, String event) {
        notNull(event, "event");
        ajax(byId(locate(Component.class), component, "component"), event);
    }

    /// Submits a root form with the values set so far, as `FormTester.submit()` does.
    /// For a nested form, use [#submit(String)] or [#submit(Locator)] with a button targeting it.
    ///
    /// ```java
    /// form.set(locate(TextField.class).withId("customer"), "ACME").submit();
    /// ```
    ///
    /// @throws AssertionError if the form is nested or the current inputs conflict
    public void submit() {
        requireCurrent();
        if (!form.isRootForm()) {
            throw new AssertionError(prefix(formLocator, form) + "submitting without a button would submit "
                + "the root form at " + form.getRootForm().getPageRelativePath()
                + ". Use a button targeting this nested form.");
        }
        PendingForms.of(tester).checkSubmit(formLocator, form, form);
        delegate(formLocator, form, formTester::submit);
    }

    /// Submits the form through a button with the values set so far, as
    /// `FormTester.submit(Component)` does: through Ajax if the button is an `AjaxButton` or an
    /// `AjaxSubmitLink`.
    ///
    /// ```java
    /// form.set(locate(TextField.class).withId("customer"), "ACME")
    ///     .submit(locate(Button.class).withId("save"));
    /// ```
    ///
    /// @param button the locator of the button, inside this form
    /// @throws AssertionError also if the component is not an enabled `IFormSubmittingComponent`
    ///     targeting this form, an Ajax button has multiple click behaviors or the receiving
    ///     root form's inputs conflict
    public void submit(Locator<?> button) {
        notNull(button, "button");
        requireCurrent();
        var located = locateUsable(button);
        if (!(located instanceof IFormSubmittingComponent submitter)) {
            throw new AssertionError(prefix(button, located) + "the component does not submit a form");
        }
        requireTargetForm(button, located, submitter.getForm());
        if (located instanceof AjaxButton || located instanceof AjaxSubmitLink) {
            requireSingleAjaxBehavior(button, located, "click", PendingForms.Input.CURRENT);
        } else {
            PendingForms.of(tester).checkSubmit(button, located, form);
        }
        delegate(button, located, () -> formTester.submit(located));
    }

    /// Submits the form through the button with a `wicket:id`, as [#submit(Locator)] does with a
    /// locator for the component with that id that submits a form (an `IFormSubmittingComponent`,
    /// such as a `Button`, an `AjaxButton` or a `SubmitLink`).
    ///
    /// ```java
    /// form.set("customer", "ACME").submit("save");
    /// ```
    ///
    /// @param button the `wicket:id` of the button, inside this form
    /// @throws AssertionError if no button or several have the id, or as [#submit(Locator)]
    public void submit(String button) {
        submit(byId(locate(Component.class).matching(component -> component instanceof IFormSubmittingComponent,
            "submits a form"), button, "button"));
    }

    /// Returns the `FormTester` behind this helper, with the values set so far, for what the
    /// helper doesn't offer, such as selecting a choice by its index.
    ///
    /// ```java
    /// kit.form(locate(Form.class).withId("order")).formTester().select("country", 2);
    /// ```
    ///
    /// @return the form tester
    public FormTester formTester() {
        requireCurrent();
        return formTester;
    }

    /// A locator for the one component inside the form with the id that the searched locator,
    /// refined with that id, finds: by the class of that component, so that failure messages name
    /// it (R4.33). If the searched locator doesn't find exactly one, its failure is thrown.
    private <T extends Component> Locator<T> byId(Locator<T> searched, String id, String parameter) {
        notNull(id, parameter);
        requireCurrent();
        var located = searched.withId(id).one(form);
        @SuppressWarnings("unchecked") // the named class of a T is a T: an anonymous class extends a named one
        var type = (Class<T>) Words.namedClass(located.getClass());
        return locate(type).withId(id);
    }

    private void requireCurrent() {
        if (tester.getRequest() != request) {
            throw new AssertionError(prefix(formLocator, form)
                + "the tester has handled a request since this form helper was created; call form again");
        }
    }

    /// A button or Ajax behavior can target a form other than its parent.
    private void requireTargetForm(Locator<?> locator, Component component, Form<?> target) {
        if (target != form) {
            var actual = target == null ? "no form" : "the form at " + target.getPageRelativePath();
            throw new AssertionError(prefix(locator, component) + "the component targets " + actual
                + " instead of the form at " + form.getPageRelativePath());
        }
    }

    /// WicketTester sends a request per matching behavior. Only the first gets the form input.
    private void requireSingleAjaxBehavior(Locator<?> locator, Component component, String event,
            PendingForms.Input input) {
        var behaviors = requireAjaxBehaviors(locator, component, event);
        if (behaviors.size() > 1) {
            throw new AssertionError(prefix(locator, component) + "the component has " + behaviors.size()
                + " Ajax behaviors for the event " + Words.value(event)
                + ". Only the first would receive the form input.");
        }
        if (behaviors.getFirst() instanceof AjaxFormSubmitBehavior submit) {
            requireTargetForm(locator, component, submit.getForm());
        }
        PendingForms.of(tester).checkAjax(locator, component, behaviors.getFirst(), input);
    }

    /// Fails if the field has a `FormComponentUpdatingBehavior`, which `FormTester.select` would
    /// run at once.
    private static void requireNoUpdatingBehavior(Locator<?> field, Component located) {
        if (!located.getBehaviors(FormComponentUpdatingBehavior.class).isEmpty()) {
            throw new AssertionError(prefix(field, located) + "the component has a "
                + "FormComponentUpdatingBehavior, which FormTester would run at once, losing the values set so far;"
                + " use formTester() to select it anyway");
        }
    }

    /// The choices of a choice field, and for a radio or check group the components a user picks
    /// them with, its own radios or checks, among all those that `FormTester` counts.
    private record ChoiceField(List<?> choices, List<Component> options, List<Component> counted, String selected) {

        /// As in AbstractChoice rendering, every option sees the same selected value.
        /// ListMultipleChoice builds it by looking up every selected choice in the list.
        static ChoiceField of(AbstractChoice<?, ?> field) {
            return new ChoiceField(field.getChoices(), null, null, field.getValue());
        }

        /// The model objects of the group's own options: those whose nearest group of its kind it
        /// is. `FormTester` counts every option below the group, in tree order.
        static ChoiceField ofGroup(MarkupContainer group, Class<? extends Component> optionType) {
            var counted = new ArrayList<Component>();
            group.visitChildren(optionType, (option, visit) -> counted.add(option));
            var options = counted.stream().filter(option -> nearestGroup(option, group) == group).toList();
            return new ChoiceField(options.stream().map(Component::getDefaultModelObject).toList(),
                options, counted, null);
        }

        /// The nearest ancestor of the option that is a group of the same kind as the given one.
        private static MarkupContainer nearestGroup(Component option, MarkupContainer group) {
            var kind = group instanceof RadioGroup ? RadioGroup.class : CheckGroup.class;
            for (var parent = option.getParent(); parent != null; parent = parent.getParent()) {
                if (kind.isInstance(parent)) {
                    return parent;
                }
            }
            return null;
        }

        /// The index `FormTester` takes for the choice, once it is available to the user.
        int formTesterIndex(Locator<?> field, Component located, int index) {
            if (located instanceof AbstractChoice<?, ?> choice) {
                DisabledCheck.INSTANCE.requireEnabled(field, choice, choices.get(index), index, selected);
                return index;
            }
            var option = options.get(index);
            var choice = "the choice " + Words.value(choices.get(index)) + " (at " + option.getPageRelativePath() + ")";
            if (!option.isVisibleInHierarchy()) {
                throw new AssertionError(prefix(field, located) + choice + " is not visible in hierarchy");
            }
            if (!option.isEnabledInHierarchy()) {
                throw new AssertionError(prefix(field, located) + choice + " is not enabled in hierarchy");
            }
            return counted.indexOf(option);
        }
    }

    /// Resolve Wicket's protected hook once. If module access prevents lookup, report the
    /// cause on the affected choice without breaking unrelated fields or group selections.
    private record DisabledCheck(MethodHandle isDisabled, ReflectiveOperationException lookupFailure) {
        static final DisabledCheck INSTANCE = lookup();

        private static DisabledCheck lookup() {
            try {
                var lookup = MethodHandles.privateLookupIn(AbstractChoice.class, MethodHandles.lookup());
                var signature = MethodType.methodType(boolean.class, Object.class, int.class, String.class);
                return new DisabledCheck(lookup.findVirtual(AbstractChoice.class, "isDisabled", signature), null);
            } catch (ReflectiveOperationException failure) {
                return new DisabledCheck(null, failure);
            }
        }

        void requireEnabled(Locator<?> locator, AbstractChoice<?, ?> field, Object choice, int index, String selected) {
            try {
                if (lookupFailure != null) {
                    throw lookupFailure;
                }
                if ((boolean) isDisabled.invokeExact(field, choice, index, selected)) {
                    throw new AssertionError(prefix(locator, field) + "the choice " + Words.value(choice)
                        + " is disabled");
                }
            } catch (RuntimeException | Error failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new AssertionError(prefix(locator, field)
                    + "cannot check AbstractChoice.isDisabled for " + Words.value(choice), failure);
            }
        }
    }

    /// Replaces the field's selection as `FormTester.selectMultiple` does with the indexes. A
    /// `CheckGroup` without any check chosen gets `null` as its value, which it reads as no check,
    /// as a browser sends it: `selectMultiple` would send an empty value, which the group rejects.
    private void selectAll(Locator<?> field, Component located, int[] indexes) {
        if (located instanceof CheckGroup<?> && indexes.length == 0) {
            writeInput(field, located, () -> formTester.setValue(located, null));
        } else {
            writeInput(field, located, () -> formTester.selectMultiple(formRelativePath(located), indexes, true));
        }
    }

    /// The choices of a field that `choose` works on.
    private static ChoiceField singleChoiceField(Locator<?> field, Component located) {
        if (located instanceof AbstractChoice<?, ?> choice) {
            return ChoiceField.of(choice);
        }
        if (located instanceof RadioGroup<?> group) {
            return ChoiceField.ofGroup(group, Radio.class);
        }
        throw new AssertionError(prefix(field, located)
            + "the component has no choices; choose works on an AbstractChoice or a RadioGroup");
    }

    /// The choices of a field that `chooseMultiple` works on.
    private static ChoiceField multipleChoiceField(Locator<?> field, Component located) {
        if (located instanceof ListMultipleChoice<?> choice) {
            return ChoiceField.of(choice);
        }
        if (located instanceof CheckGroup<?> group) {
            return ChoiceField.ofGroup(group, Check.class);
        }
        throw new AssertionError(prefix(field, located)
            + "the component has no choices; chooseMultiple works on a ListMultipleChoice or a CheckGroup");
    }

    /// The index of the first of the field's choices that equals the choice.
    private static int indexOf(Locator<?> field, Component located, List<?> choices, Object choice) {
        for (var index = 0; index < choices.size(); index++) {
            if (choice.equals(choices.get(index))) {
                return index;
            }
        }
        throw new AssertionError(prefix(field, located) + "the component has no choice " + Words.value(choice)
            + typesIfDifferent(choice, choices) + listed(choices) + lookAlike(choice, choices));
    }

    /// The choices of a type that a predicate accepts, in the words of failure messages.
    private record Accepting(Class<?> type, Predicate<Object> predicate, String description) {

        boolean test(Object choice) {
            return type.isInstance(choice) && predicate.test(choice);
        }

        /// `a Country that has code DE`
        String phrase() {
            return Words.withArticle(Words.className(type)) + " that " + description;
        }
    }

    @SuppressWarnings("unchecked") // Accepting applies the predicate to choices of type C only
    private static <C> Accepting accepting(Class<C> type, Predicate<? super C> predicate, String description) {
        notNull(type, "type");
        notNull(predicate, "predicate");
        if (notNull(description, "description").isBlank()) {
            throw new IllegalArgumentException("description must not be blank");
        }
        return new Accepting(Words.boxed(type), (Predicate<Object>) predicate, description);
    }

    /// The indexes of the choices accepted, at least one.
    private static List<Integer> indexesOf(Locator<?> field, Component located, List<?> choices,
            Accepting accepts) {
        var indexes = new ArrayList<Integer>();
        for (var index = 0; index < choices.size(); index++) {
            if (accepts.test(choices.get(index))) {
                indexes.add(index);
            }
        }
        if (indexes.isEmpty()) {
            throw new AssertionError(prefix(field, located) + "the component has no choice that is "
                + accepts.phrase() + "; its choices are " + listed(choices));
        }
        return indexes;
    }

    /// `; one of them shows the same …`, if a choice of the given choice's class shows as it does.
    private static String lookAlike(Object choice, List<?> choices) {
        var type = Words.namedClass(choice.getClass());
        var shown = Words.value(choice);
        var alike = choices.stream()
            .anyMatch(each -> each != null && Words.namedClass(each.getClass()) == type && Words.value(each).equals(shown));
        return alike ? "; one of them shows the same but isn't equal, so " + Words.className(type)
            + " may not implement equals; choose by a predicate instead" : "";
    }

    /// `; its choices are `, or with the classes in between if none of the choices is of the
    /// choice's class: by their simple names, or by their full names if two simple names are alike.
    private static String typesIfDifferent(Object choice, List<?> choices) {
        var type = Words.namedClass(choice.getClass());
        var types = choices.stream().filter(Objects::nonNull).map(each -> Words.namedClass(each.getClass()))
            .distinct().toList();
        if (types.isEmpty() || types.contains(type)) {
            return "; its choices are ";
        }
        var all = Stream.concat(Stream.of(type), types.stream()).toList();
        Function<Class<?>, String> name = all.stream().map(Class::getSimpleName).distinct().count() < all.size()
            ? FormHelper::fullName : Class::getSimpleName;
        return " of type " + name.apply(type) + "; its choices, of type "
            + types.stream().map(name).collect(joining(", ")) + ", are ";
    }

    private static String fullName(Class<?> type) {
        return type.getCanonicalName() != null ? type.getCanonicalName() : type.getName();
    }

    /// The choices separated by commas, at most `MAX_CHOICES` of them, or `none`.
    private static String listed(List<?> choices) {
        if (choices.isEmpty()) {
            return "none";
        }
        var shown = choices.stream().limit(MAX_CHOICES).map(Words::value).collect(joining(", "));
        return choices.size() > MAX_CHOICES ? shown + ", and " + (choices.size() - MAX_CHOICES) + " more" : shown;
    }

    /// The component's path relative to the form, as `FormTester` takes it.
    private String formRelativePath(Component component) {
        return component.getPageRelativePath().substring(form.getPageRelativePath().length() + 1);
    }

    /// The one component the locator matches inside the form, which has to be visible and enabled
    /// in hierarchy: Wicket ignores the input of any other field, and nobody can click a disabled
    /// button.
    private Component locateUsable(Locator<?> locator) {
        var located = requireVisible(locator, locator.one(form));
        if (!located.isEnabledInHierarchy()) {
            throw new AssertionError(prefix(locator, located) + "the component is not enabled in hierarchy");
        }
        return located;
    }
}
