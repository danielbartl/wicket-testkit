package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.byLabel;
import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import dev.jbaby.wicket.testkit.fixtures.FormActionsPage;
import dev.jbaby.wicket.testkit.fixtures.MembershipPage;
import dev.jbaby.wicket.testkit.fixtures.MembershipPage.Country;
import dev.jbaby.wicket.testkit.fixtures.MembershipPage.Role;
import dev.jbaby.wicket.testkit.fixtures.OrderFormPage;
import dev.jbaby.wicket.testkit.fixtures.ShippingPage;
import dev.jbaby.wicket.testkit.locator.Locator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.wicket.ajax.AjaxEventBehavior;
import org.apache.wicket.ajax.form.AjaxFormComponentUpdatingBehavior;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.ajax.markup.html.form.AjaxButton;
import org.apache.wicket.ajax.markup.html.form.AjaxSubmitLink;
import org.apache.wicket.markup.Markup;
import org.apache.wicket.markup.html.form.Button;
import org.apache.wicket.markup.html.form.CheckBox;
import org.apache.wicket.markup.html.form.CheckBoxMultipleChoice;
import org.apache.wicket.markup.html.form.ChoiceRenderer;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.ListMultipleChoice;
import org.apache.wicket.markup.html.form.RadioGroup;
import org.apache.wicket.markup.html.form.SubmitLink;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.util.ListModel;
import org.apache.wicket.util.string.StringValue;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests fill in the forms of a rendered `OrderFormPage`, whose Javadoc shows its component tree.
@SuppressWarnings("rawtypes")
class FormHelperTests {

    static final Locator<Form> order = locate(Form.class).withId("order");
    static final Locator<TextField> customer = locate(TextField.class).withId("customer");
    static final Locator<DropDownChoice> country = locate(DropDownChoice.class).withId("country");
    static final Locator<DropDownChoice> quantity = locate(DropDownChoice.class).withId("quantity");
    static final Locator<CheckBox> giftWrap = locate(CheckBox.class).withId("giftWrap");
    static final Locator<CheckBoxMultipleChoice> extras = locate(CheckBoxMultipleChoice.class).withId("extras");

    WicketTester tester;
    WicketTestkit kit;

    @BeforeEach
    void renderOrderFormPage() {
        tester = new WicketTester();
        kit = WicketTestkit.of(tester);
        tester.startPage(OrderFormPage.class);
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    /// A call on a form helper, named for parameterized tests.
    static Arguments call(String name, Consumer<FormHelper> call, Object... more) {
        var arguments = new Object[more.length + 1];
        arguments[0] = named(name, call);
        System.arraycopy(more, 0, arguments, 1, more.length);
        return arguments(arguments);
    }

    /// The choices a multiple-choice field has selected.
    @SuppressWarnings("unchecked")
    Collection<Object> selected(Locator<CheckBoxMultipleChoice> field) {
        return (Collection<Object>) kit.one(field).getModelObject();
    }

    /// Copy the pending values so a rejected action can be checked without sending a request.
    Map<String, List<StringValue>> pendingInputs() {
        var parameters = tester.getRequest().getPostParameters();
        var inputs = new HashMap<String, List<StringValue>>();
        for (var name : parameters.getParameterNames()) {
            inputs.put(name, List.copyOf(parameters.getParameterValues(name)));
        }
        return inputs;
    }

    /// An order of another package, with the same simple name as the fixtures' `Order`.
    record Order(int id) implements java.io.Serializable {
    }

    /// Two numeric choice fields whose third option is disabled by the component.
    void renderNumericChoices() {
        var page = new OrderFormPage();
        var choices = List.of(1, 2, 3);
        page.get("order:quantity").replaceWith(new DropDownChoice<>("quantity", Model.of(1), choices) {
            @Override
            protected boolean isDisabled(Integer choice, int index, String selected) {
                return choice == 3 && index == 2 && "0".equals(selected);
            }
        });
        page.get("order:extras").replaceWith(new CheckBoxMultipleChoice<Integer>("extras",
                new ListModel<>(new ArrayList<>()), choices) {
            @Override
            protected boolean isDisabled(Integer choice, int index, String selected) {
                return choice == 3;
            }
        });
        tester.startPage(page);
    }

    static Stream<Arguments> disabledChoices() {
        return Stream.of(
            call("choose", form -> form.choose(quantity, 3)),
            call("choose by predicate", form -> form.choose("quantity", Integer.class, n -> n == 3, "is three")),
            call("chooseMultiple", form -> form.chooseMultiple("extras", 1, 3)),
            call("chooseMultiple by predicate",
                form -> form.chooseMultiple(extras, Integer.class, n -> n % 2 == 1, "is odd")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("disabledChoices")
    @DisplayName("R4.37 a disabled option is rejected before the selection changes")
    void givenDisabledOptions_whenChoosingOne_thenThePreviousSelectionSurvives(Consumer<FormHelper> select) {
        // given
        renderNumericChoices();
        var form = kit.form(order).choose(quantity, 2).chooseMultiple(extras, 2);
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> select.accept(form));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageEndingWith("): the choice 3 is disabled");
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    static class CountingRenderer extends ChoiceRenderer<Integer> {
        int calls;

        @Override
        public String getIdValue(Integer object, int index) {
            calls++;
            return super.getIdValue(object, index);
        }
    }

    CountingRenderer renderPreselectedExtras(List<Integer> choices) {
        var page = new OrderFormPage();
        var renderer = new CountingRenderer();
        page.get("order:extras").replaceWith(new CheckBoxMultipleChoice<Integer>("extras",
            new ListModel<>(new ArrayList<>(choices)), choices, renderer));
        tester.startPage(page);
        kit.form(order);
        renderer.calls = 0;
        return renderer;
    }

    @Test
    @DisplayName("R4.17 clearing a multiple choice field skips reading the old selection")
    void givenOneHundredSelectedChoices_whenClearing_thenNoChoiceIdsAreRendered() {
        // given
        var choices = IntStream.rangeClosed(1, 100).boxed().toList();
        var renderer = renderPreselectedExtras(choices);

        // when
        var form = kit.form(order).chooseMultiple("extras");

        // then
        assertThat(renderer.calls).isZero();
        form.submit();
        assertThat(selected(extras)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R4.37 checking disabled choices reads the current selection at most once")
    void givenAPreselectedList_whenChoosingAll_thenTheRendererRunsAtMostTwicePerChoice(boolean byPredicate) {
        // given
        var choices = IntStream.rangeClosed(1, 100).boxed().toList();
        var renderer = renderPreselectedExtras(choices);
        var form = kit.form(order);

        // when
        if (byPredicate) {
            form.chooseMultiple(extras, Integer.class, number -> true, "any number");
        } else {
            form.chooseMultiple(extras, choices.toArray());
        }

        // then
        // One pass over the existing selection, one for FormTester to set the new input.
        assertThat(renderer.calls).isLessThanOrEqualTo(2 * choices.size());
    }

    @Test
    @DisplayName("R4.38 choose accepts a primitive type for a predicate on its wrapper type")
    void givenIntegerChoices_whenChoosingWithAnIntPredicate_thenTheMatchingIntegerIsSubmitted() {
        // given
        renderNumericChoices();
        var form = kit.form("order");

        // when
        form.choose("quantity", int.class, n -> n == 2, "is two").submit();

        // then
        tester.assertModelValue("order:quantity", 2);
    }

    @Test
    @DisplayName("R4.38 chooseMultiple accepts a primitive type for a predicate on its wrapper type")
    void givenIntegerChoices_whenChoosingSeveralWithAnIntPredicate_thenAllMatchingIntegersAreSubmitted() {
        // given
        renderNumericChoices();
        var form = kit.form("order");

        // when
        form.chooseMultiple("extras", int.class, n -> n < 3, "is below three").submit();

        // then
        assertThat(selected(extras)).containsExactlyInAnyOrder(1, 2);
    }

    @Test
    @DisplayName("R4.1 form returns a helper that starts from the form's current values")
    void givenAFormWithInitialValues_whenSubmittingItUnchanged_thenTheInitialValuesAreSubmitted() {
        // given
        var form = kit.form(order);

        // when
        form.submit();

        // then
        tester.assertLabel("result", "ACME from Austria via form");
    }

    @Test
    @DisplayName("R4.2 the form helper locates fields among the form's descendants only")
    void givenAFieldOfAnotherForm_whenSettingIt_thenItIsNotFound() {
        // given
        var form = kit.form(order);
        var query = locate(TextField.class).withId("query");

        // when
        var failure = catchThrowable(() -> form.set(query, "Globex"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageStartingWith(
                "Expected exactly one match for a TextField with id \"query\" in Form \"order\", but found none.");
    }

    @Test
    @DisplayName("R4.2 the form helper locates fields at any depth inside the form")
    void givenAFieldInsideAContainerOfTheForm_whenChoosingFromIt_thenItIsSubmitted() {
        // given
        var form = kit.form(order);

        // when
        form.choose(country, "Switzerland").submit();

        // then
        tester.assertLabel("result", "ACME from Switzerland via form");
    }

    @Test
    @DisplayName("R4.3 set sets the field's input as FormTester.setValue does")
    void givenTheCustomerField_whenSettingGlobexAndSubmitting_thenTheCustomerIsGlobex() {
        // given
        var form = kit.form(order);

        // when
        form.set(customer, "Globex").submit();

        // then
        tester.assertModelValue("order:customer", "Globex");
    }

    static Stream<Arguments> settingButtons() {
        return Stream.of(
            call("by id", form -> form.set("save", "placeholder")),
            call("by locator", form -> form.set(locate(Button.class).withId("save"), "placeholder")),
            call("Ajax button", form -> form.set("saveAjax", "placeholder")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("settingButtons")
    @DisplayName("R4.39 set cannot mark a button as the submitter")
    void givenAButton_whenSettingItAsAField_thenTheIntendedSubmitterStillWorks(Consumer<FormHelper> set) {
        // given
        var page = new OrderFormPage();
        page.get("order:send").replaceWith(new SubmitLink("send"));
        tester.startPage(page);
        var form = kit.form(order).set("customer", "Alice");
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> set.accept(form));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("order:save").hasMessageContaining("submit");
        assertThat(pendingInputs()).isEqualTo(previous);
        form.submit("send");
        tester.assertLabel("result", "Alice from Austria via send");
    }

    @Test
    @DisplayName("R4.5 submit without a button submits the form with the values set so far")
    void givenACustomerAndACountrySet_whenSubmitting_thenBothAreSubmitted() {
        // given
        var form = kit.form(order).set(customer, "Globex").choose(country, "Germany");

        // when
        form.submit();

        // then
        tester.assertLabel("result", "Globex from Germany via form");
    }

    @Test
    @DisplayName("R4.6 submit with a button submits the form through that button")
    void givenACustomerSet_whenSubmittingThroughTheSaveButton_thenTheFormIsSubmittedViaSave() {
        // given
        var form = kit.form(order).set(customer, "Globex");

        // when
        form.submit(locate(Button.class).withId("save"));

        // then
        tester.assertLabel("result", "Globex from Austria via save");
    }

    @Test
    @DisplayName("R4.35 submit rejects a field locator without overwriting its input")
    void givenACustomerSet_whenSubmittingThroughTheField_thenTheInputSurvivesTheFailure() {
        // given
        var form = kit.form(order).set(customer, "Globex");
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> form.submit(customer));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a TextField with id \"customer\" (at order:customer): the component does not submit a form");
        tester.assertLabel("result", "not submitted");
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    static Stream<Arguments> submittingAnotherForm() {
        return Stream.of(
            call("submit link by id", form -> form.submit("send"), false),
            call("Ajax submit link by locator", form -> form.submit(locate(AjaxSubmitLink.class).withId("send")), true),
            call("Ajax button by id", form -> form.submit("saveAjax"), false),
            call("Ajax click", form -> form.ajax("saveAjax", "click"), false));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("submittingAnotherForm")
    @DisplayName("R4.40 a submitter targeting another form fails before either form changes")
    void givenAButtonBoundToSearch_whenSubmittingOrder_thenNeitherFormChanges(Consumer<FormHelper> submit,
            boolean ajaxLink) {
        // given
        var page = pageWithSearchInput("customer");
        var search = (Form<?>) page.get("search");
        page.get("order:send").replaceWith(ajaxLink
            ? new AjaxSubmitLink("send", search) {} : new SubmitLink("send", search));
        page.get("order:saveAjax").replaceWith(new AjaxButton("saveAjax", search) {});
        tester.startPage(page);
        var form = kit.form(order).set("customer", "Alice");
        var request = tester.getRequest();
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> submit.accept(form));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("order:").hasMessageContaining("search");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
        tester.assertLabel("result", "not submitted");
        tester.assertModelValue("search:query", "Bob");
        form.submit("save");
        tester.assertLabel("result", "Alice from Austria via save");
    }

    @Test
    @DisplayName("R4.7 an AjaxButton submits the form through Ajax with the values set so far")
    void givenACustomerSet_whenSubmittingThroughAnAjaxButton_thenTheResultIsSentByAjax() {
        // given
        var form = kit.form(order).set(customer, "Globex");

        // when
        form.submit(locate(AjaxButton.class).withId("saveAjax"));

        // then
        tester.assertLabel("result", "Globex from Austria via saveAjax");
        tester.assertComponentOnAjaxResponse("result");
    }

    @Test
    @DisplayName("R4.7 an AjaxSubmitLink submits the form through Ajax with the values set so far")
    void givenACustomerSet_whenSubmittingThroughAnAjaxSubmitLink_thenTheResultIsSentByAjax() {
        // given
        var form = kit.form(order).set(customer, "Initech");

        // when
        form.submit(locate(AjaxSubmitLink.class).withId("send"));

        // then
        tester.assertLabel("result", "Initech from Austria via send");
        tester.assertComponentOnAjaxResponse("result");
    }

    @Test
    @DisplayName("R4.8 submit with a button fails on a button that is not enabled in hierarchy")
    void givenAButtonInADisabledContainer_whenSubmittingThroughIt_thenItFailsAndNothingIsSubmitted() {
        // given
        var form = kit.form(order);
        var restore = locate(Button.class).withId("restore");

        // when
        var failure = catchThrowable(() -> form.submit(restore));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a Button with id \"restore\" (at order:archived:restore): "
                + "the component is not enabled in hierarchy");
        tester.assertLabel("result", "not submitted");
    }

    static Stream<Arguments> callsOnDisabledFields() {
        var region = locate(DropDownChoice.class).withId("region");
        var insured = locate(CheckBox.class).withId("insured");
        return Stream.of(
            call("set", form -> form.set(locate(TextField.class).withId("note"), "fragile")),
            call("setAndAjax", form -> form.setAndAjax("note", "fragile", "blur")),
            call("chooseAndAjax", form -> form.chooseAndAjax(region, "Germany", "change")),
            call("choose", form -> form.choose(region, "Germany")),
            call("choose by predicate", form -> form.choose(region, String.class, "Germany"::equals, "is Germany")),
            call("chooseMultiple",
                form -> form.chooseMultiple(locate(ListMultipleChoice.class).withId("services"), "tracking")),
            call("chooseMultiple by predicate",
                form -> form.chooseMultiple("services", String.class, "tracking"::equals, "is tracking")),
            call("check", form -> form.check(insured)),
            call("uncheck", form -> form.uncheck(insured)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("callsOnDisabledFields")
    @DisplayName("R4.8 input methods fail on a field that is not enabled in hierarchy")
    void givenAFieldInADisabledContainer_whenFillingItIn_thenTheFailureSaysItIsNotEnabled(Consumer<FormHelper> call) {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> call.accept(form));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageEndingWith("): the component is not enabled in hierarchy");
    }

    @Test
    @DisplayName("R4.9 form returns the same helper until the tester handles another request")
    void givenACustomerSetThroughOneFormCall_whenSubmittingThroughAnother_thenTheCustomerIsSubmitted() {
        // given
        kit.form(order).set(customer, "Globex");

        // when
        kit.form(order).submit();

        // then
        tester.assertLabel("result", "Globex from Austria via form");
    }

    @Test
    @DisplayName("R4.9 wrappers of one tester share the helper for the same form")
    void givenTwoWrappers_whenOpeningTheSameForm_thenTheyReturnTheSameHelper() {
        // given
        var first = kit.form(order);
        var other = WicketTestkit.of(tester);

        // when
        var second = other.form("order");

        // then
        assertThat(second).isSameAs(first);
    }

    @Test
    @DisplayName("R4.9 page objects wrapping one tester share the pending form input")
    void givenInputSetThroughOneWrapper_whenSubmittingThroughAnother_thenTheInputIsPreserved() {
        // given
        kit.form(order).set(customer, "Globex");
        var other = WicketTestkit.of(tester);

        // when
        other.form("order").submit();

        // then
        tester.assertLabel("result", "Globex from Austria via form");
    }

    /// The search field can share an input name with a field or submitter of the order form.
    OrderFormPage pageWithSearchInput(String inputName) {
        var page = new OrderFormPage();
        page.get("search:query").replaceWith(new TextField<>("query", Model.of("Bob")) {
            @Override
            public String getInputName() {
                return inputName;
            }
        });
        return page;
    }

    static Stream<Arguments> lateEdits() {
        return Stream.of(
            call("set", helper -> helper.set("customer", "Alice"), "customer"),
            call("choose", helper -> helper.choose("quantity", 2), "quantity"),
            call("choose by predicate", helper ->
                helper.choose("quantity", Integer.class, i -> i == 2, "two"), "quantity"),
            call("check", helper -> helper.check("giftWrap"), "giftWrap"),
            call("uncheck", helper -> helper.uncheck("giftWrap"), "giftWrap"),
            call("choose multiple", helper -> helper.chooseMultiple("extras", "insurance"), "extras"));
    }

    @ParameterizedTest
    @MethodSource("lateEdits")
    @DisplayName("R4.44 an edit checks the current input name before overwriting another form's value")
    void givenAFieldHiddenAtOpen_whenEditingItAfterAnotherForm_thenTheOtherFormKeepsItsValue(
            Consumer<FormHelper> edit, String name) {
        // given
        var page = tester.startPage(pageWithSearchInput(name));
        var field = page.get("order:" + name);
        field.setVisible(false);
        var helper = kit.form("order");
        var search = kit.form("search").set("query", "SearchText");
        field.setVisible(true);
        var before = pendingInputs();

        // when
        var failure = catchThrowable(() -> edit.accept(helper));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("order:" + name).hasMessageContaining("search:query");
        assertThat(pendingInputs()).isEqualTo(before);
        search.submit();
        tester.assertModelValue("search:query", "SearchText");
    }

    @Test
    @DisplayName("R4.44 an edit reserves a newly enabled field for the rest of the request")
    void givenAFieldDisabledAtOpen_whenEditedBeforeAnotherHelperOpens_thenItsInputIsReserved() {
        // given
        var page = tester.startPage(FormActionsPage.class);
        var field = page.get("order:customer");
        field.setEnabled(false);
        var helper = kit.form("order");
        field.setEnabled(true);
        helper.set("customer", "Alice");
        var before = pendingInputs();

        // when
        var failure = catchThrowable(() -> kit.form("search"));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("order:customer").hasMessageContaining("search:customer");
        assertThat(pendingInputs()).isEqualTo(before);
        helper.submit();
        tester.assertModelValue("order:customer", "Alice");
    }

    static Stream<Named<Consumer<WicketTestkit>>> searchActions() {
        var find = locate(AjaxSubmitLink.class).withId("find");
        var searchCustomer = customer.inside(locate(Form.class).withId("search"));
        return Stream.of(
            named("submit link", kit -> kit.click(locate(SubmitLink.class))),
            named("Ajax submit link", kit -> kit.click(find)),
            named("Ajax click behavior", kit -> kit.click(locate(AjaxLink.class))),
            named("Ajax submit", kit -> kit.ajax(find, "click")),
            named("field update", kit -> kit.ajax(searchCustomer, "change")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("searchActions")
    @DisplayName("R3.5 page actions cannot send one form's input to another form")
    void givenTwoCustomerFields_whenActingOnSearch_thenThePendingOrderIsUntouched(Consumer<WicketTestkit> action) {
        // given
        tester.startPage(FormActionsPage.class);
        var form = kit.form("order").set("customer", "Alice");
        var previous = pendingInputs();
        var request = tester.getRequest();
        var other = WicketTestkit.of(tester);

        // when
        var failure = catchThrowable(() -> action.accept(other));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("order:customer").hasMessageContaining("search:customer");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
        tester.assertModelValue("search:customer", "Bob");
        form.submit();
        tester.assertModelValue("order:customer", "Alice");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.5 page actions on the prepared form still receive its input")
    void givenPendingSearchInput_whenActingOnSearch_thenTheSearchModelChanges(boolean ajax) {
        // given
        tester.startPage(FormActionsPage.class);
        kit.form("search").set("customer", "Carol");

        // when
        if (ajax) {
            kit.ajax(locate(AjaxSubmitLink.class), "click");
        } else {
            kit.click(locate(SubmitLink.class));
        }

        // then
        tester.assertModelValue("search:customer", "Carol");
        tester.assertModelValue("order:customer", "ACME");
    }

    @Test
    @DisplayName("R3.5 a page event on a prepared field sends the field's pending input")
    void givenAPendingCountry_whenFiringPageAjax_thenTheCountryChanges() {
        // given
        kit.form(order).choose(country, "Germany");

        // when
        kit.ajax(country, "change");

        // then
        tester.assertModelValue("order:details:country", "Germany");
    }

    @Test
    @DisplayName("R3.5 an external submit link can submit a disjoint form")
    void givenPendingOrderInput_whenClickingADisjointSearchLink_thenTheSearchKeepsItsOwnInput() {
        // given
        var page = pageWithSearchInput("query");
        page.get("shipping").replaceWith(new SubmitLink("shipping", (Form<?>) page.get("search")));
        tester.startPage(page);
        kit.form(order).set(customer, "Alice");

        // when
        kit.click(locate(SubmitLink.class).withId("shipping"));

        // then
        tester.assertModelValue("search:query", "Bob");
        tester.assertModelValue("order:customer", "ACME");
    }

    @ParameterizedTest
    @CsvSource({"shipping, false", "shipping.x, false", "shipping, true", "shipping.x, true"})
    @DisplayName("R4.41 an external link and a field cannot share a submit marker in one form")
    void givenAFieldNamedLikeALinkMarker_whenOpeningOrSubmittingItsForm_thenNeitherWritesInput(
            String name, boolean click) {
        // given
        var page = pageWithSearchInput(name);
        page.get("shipping").replaceWith(new SubmitLink("shipping", (Form<?>) page.get("search")));
        tester.startPage(page);
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> {
            if (click) {
                kit.click(locate(SubmitLink.class).withId("shipping"));
            } else {
                kit.form("search");
            }
        });

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining(name).hasMessageContaining("search:query").hasMessageContaining("shipping");
        assertThat(pendingInputs()).isEqualTo(previous);
        kit.form("order").submit();
        tester.assertLabel("result", "ACME from Austria via form");
    }

    @Test
    @DisplayName("R4.41 two fields of a form cannot share an input name")
    void givenTwoFieldsWithOneInputName_whenOpeningTheirForm_thenNeitherWritesInput() {
        // given
        tester.startPage(pageWithSearchInput("terms"));
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> kit.form("search"));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("search:query").hasMessageContaining("search:terms");
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.41 a submitter's name cannot be another submitter's image coordinate")
    void givenOverlappingSubmitters_whenOpeningTheForm_thenNeitherWritesInput() {
        // given
        var page = new OrderFormPage();
        page.get("order:send").replaceWith(new SubmitLink("send") {
            @Override
            public String getInputName() {
                return "save.x";
            }
        });
        tester.startPage(page);
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> kit.form(order));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("save.x").hasMessageContaining("order:save").hasMessageContaining("order:send");
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.5 submitting a nested form without a button fails before processing the parent")
    void givenANestedForm_whenSubmittingWithoutAButton_thenTheParentIsUntouchedAndTheButtonStillWorks() {
        // given
        var submitted = Model.of(false);
        var root = new Form<Void>("root") {
            @Override
            protected void onSubmit() {
                submitted.setObject(true);
            }
        };
        root.add(new TextField<>("user", Model.of("Alice")), new CheckBox("notify", Model.of(true)));
        root.add(new Form<Void>("nested").add(new TextField<>("city", Model.of("Bonn")), new Button("save")));
        tester.startComponentInPage(root, Markup.of("""
            <form wicket:id="root"><input wicket:id="user"><input type="checkbox" wicket:id="notify">
              <div wicket:id="nested"><input wicket:id="city"><button wicket:id="save">Save</button></div>
            </form>"""));
        var nested = kit.form("nested").set("city", "Graz");
        var request = tester.getRequest();
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(nested::submit);

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("root:nested").hasMessageContaining("root form at root").hasMessageContaining("button");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
        nested.submit("save");
        assertThat(submitted.getObject()).isFalse();
        tester.assertModelValue("root:user", "Alice");
        tester.assertModelValue("root:notify", true);
        tester.assertModelValue("root:nested:city", "Graz");
    }

    @ParameterizedTest
    @ValueSource(strings = {"customer", "send", "save.x", "send.x", "saveAjax.x"})
    @DisplayName("R4.34 a second form with the same input name fails before it can change the pending input")
    void givenFormsSharingAnInputName_whenStartingTheSecond_thenTheFirstKeepsItsInput(String inputName) {
        // given
        tester.startPage(pageWithSearchInput(inputName));
        kit.form("order").set("customer", "Alice");
        var previous = pendingInputs();
        var other = WicketTestkit.of(tester);

        // when
        var failure = catchThrowable(() -> other.form("search"));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a Form with id \"search\" (at search): ")
            .hasMessageContaining(inputName).hasMessageContaining("order");
        assertThat(pendingInputs()).isEqualTo(previous);
        kit.form("order").submit();
        tester.assertLabel("result", "Alice from Austria via form");
    }

    @ParameterizedTest
    @CsvSource({"shipping, order, search", "shipping.x, order, search",
        "shipping, search, order", "shipping.x, search, order"})
    @DisplayName("R4.34 a submit link outside its form reserves both submit markers in either order")
    void givenAnExternalSubmitLink_whenOpeningEitherFormSecond_thenItsMarkerCannotBeOverwritten(
            String inputName, String first, String second) {
        // given
        var page = pageWithSearchInput(inputName);
        page.get("shipping").replaceWith(new SubmitLink("shipping", (Form<?>) page.get("order")));
        tester.startPage(page);
        kit.form(first);
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> kit.form(second));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining(inputName).hasMessageContaining(first).hasMessageContaining(second);
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @ParameterizedTest
    @ValueSource(strings = {"customer", "send"})
    @DisplayName("R4.34 another form can use the same input name on the next request")
    void givenTheFirstFormWasSubmitted_whenSubmittingTheSecond_thenItUsesItsOwnInput(String inputName) {
        // given
        tester.startPage(pageWithSearchInput(inputName));
        kit.form("order").set("customer", "Alice").submit();

        // when
        kit.form("search").set("query", "Carol").submit();

        // then
        tester.assertLabel("result", "Alice from Austria via form");
        tester.assertModelValue("search:query", "Carol");
    }

    @Test
    @DisplayName("R4.34 forms with different input names can share a request")
    void givenTwoFormsFilledWithDifferentInputs_whenSubmittingTheFirst_thenItKeepsItsInput() {
        // given
        var first = kit.form("order").set("customer", "Alice");
        kit.form("search").set("query", "Bob");

        // when
        first.submit();

        // then
        tester.assertModelValue("order:customer", "Alice");
    }

    @Test
    @DisplayName("R4.34 disjoint nested forms can share their root's submit markers")
    void givenTwoNestedForms_whenSubmittingOneThroughItsButton_thenOnlyThatFormUpdates() {
        // given
        var root = new Form<Void>("root");
        for (var id : List.of("billing", "shipping")) {
            root.add(new Form<Void>(id).add(new TextField<>("city", Model.of("Vienna")), new Button("save")));
        }
        tester.startComponentInPage(root, Markup.of("""
            <form wicket:id="root">
              <div wicket:id="billing"><input wicket:id="city"><button wicket:id="save">Save</button></div>
              <div wicket:id="shipping"><input wicket:id="city"><button wicket:id="save">Save</button></div>
            </form>"""));
        var billing = kit.form("billing").set("city", "Graz");

        // when
        kit.form("shipping").set("city", "Salzburg");
        billing.submit("save");

        // then
        tester.assertModelValue("root:billing:city", "Graz");
        tester.assertModelValue("root:shipping:city", "Vienna");
    }

    @Test
    @DisplayName("R4.9 after another request, form returns a new helper that works")
    void givenAFormSubmittedByAjax_whenFillingItInAgain_thenTheNewValuesAreSubmitted() {
        // given
        kit.form(order).set(customer, "Globex").submit(locate(AjaxButton.class).withId("saveAjax"));

        // when
        kit.form(order).set(customer, "Initech").submit();

        // then
        tester.assertLabel("result", "Initech from Austria via form");
    }

    @Test
    @DisplayName("R4.10 a form helper fails once the tester has handled another request")
    void givenAHelperWhoseFormWasSubmitted_whenSettingAValueThroughIt_thenTheFailureSaysCallFormAgain() {
        // given
        var form = kit.form(order);
        form.set(customer, "Globex").submit(locate(AjaxButton.class).withId("saveAjax"));

        // when
        var failure = catchThrowable(() -> form.set(customer, "Initech"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a Form with id \"order\" (at order): "
                + "the tester has handled a request since this form helper was created; call form again");
    }

    static Stream<Arguments> selectionsOfAFieldThatSubmitsOnChange() {
        var speed = locate(DropDownChoice.class).withId("speed");
        return Stream.of(
            call("choose", form -> form.choose(speed, "express")),
            call("choose by predicate", form -> form.choose(speed, String.class, "express"::equals, "is express")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("selectionsOfAFieldThatSubmitsOnChange")
    @DisplayName("R4.11 choose fails on a field with a FormComponentUpdatingBehavior")
    void givenAFieldThatSubmitsOnChange_whenSelectingAChoice_thenTheFailureSuggestsFormTester(
            Consumer<FormHelper> call) {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> call.accept(form));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a DropDownChoice with id \"speed\" (at order:speed): the component has a "
                + "FormComponentUpdatingBehavior, which FormTester would run at once, losing the values set so far;"
                + " use formTester() to select it anyway");
    }

    @Test
    @DisplayName("R4.42 setAndAjax resolves the field once and sends the new input")
    void givenALabelledField_whenSettingAndFiringBlur_thenTheSameFieldReceivesTheInput() {
        // given
        var page = new OrderFormPage();
        page.get("order:customer").add(AjaxFormComponentUpdatingBehavior.onUpdate("blur", target -> {}));
        tester.startPage(page);
        var seen = new ArrayList<String>();
        var field = byLabel("Customer").matching(c -> seen.add(c.getId()), "is recorded");
        var form = kit.form("order");

        // when
        form.setAndAjax(field, "Globex", "blur");

        // then
        assertThat(seen).containsExactly("customer");
        tester.assertModelValue("order:customer", "Globex");
    }

    @Test
    @DisplayName("R4.42 setAndAjax by id uses the field in the helper's form")
    void givenTwoCustomerFields_whenUpdatingSearchById_thenOnlyItsCustomerChanges() {
        // given
        tester.startPage(FormActionsPage.class);
        var search = kit.form("search");

        // when
        search.setAndAjax("customer", "Alice", "change");

        // then
        tester.assertModelValue("search:customer", "Alice");
        tester.assertModelValue("order:customer", "ACME");
    }

    static Stream<Arguments> chooseGermanyAndAjax() {
        return Stream.of(
            call("by id", form -> form.chooseAndAjax("country", "Germany", "change")),
            call("by locator", form -> form.chooseAndAjax(country, "Germany", "change")),
            call("predicate by id", form -> form.chooseAndAjax("country", String.class,
                c -> c.startsWith("G"), "starts with G", "change")),
            call("predicate by locator", form -> form.chooseAndAjax(country, String.class,
                c -> c.startsWith("G"), "starts with G", "change")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("chooseGermanyAndAjax")
    @DisplayName("R4.42 chooseAndAjax updates shipping with the selected country")
    void givenAnOrder_whenChoosingAndFiringChange_thenShippingUpdates(Consumer<FormHelper> choose) {
        // given
        var form = kit.form("order");

        // when
        choose.accept(form);

        // then
        tester.assertLabel("shipping", "Shipping to Germany");
        tester.assertComponentOnAjaxResponse("shipping");
    }

    @Test
    @DisplayName("R4.10 a combined Ajax call ends the helper's lifetime")
    void givenAHelperUsedForChooseAndAjax_whenReusingItForSetAndAjax_thenItFailsBeforeLookingUpTheField() {
        // given
        var form = kit.form("order");
        form.chooseAndAjax("country", "Germany", "change");

        // when
        var failure = catchThrowable(() -> form.setAndAjax("missing", "Alice", "blur"));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("call form again");
    }

    @Test
    @DisplayName("R4.42 an ambiguous choice sends no Ajax request")
    void givenSeveralMatchingChoices_whenChoosingAndFiringChange_thenTheInputStaysIntact() {
        // given
        var form = kit.form(order).choose(country, "Germany");
        var previous = pendingInputs();
        var request = tester.getRequest();

        // when
        var failure = catchThrowable(() -> form.chooseAndAjax(country, String.class, c -> true, "any", "change"));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("3 choices");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.43 a missing event leaves the previous selection intact")
    void givenAPendingSelection_whenChoosingWithAnUnknownEvent_thenNoInputChanges() {
        // given
        var form = kit.form("order").choose("country", "Germany");
        var previous = pendingInputs();
        var request = tester.getRequest();

        // when
        var failure = catchThrowable(() -> form.chooseAndAjax("country", "Switzerland", "blur"));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("no Ajax behavior");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.43 ambiguous Ajax events leave pending text intact")
    void givenTwoChangeBehaviors_whenSettingAndFiringChange_thenNoInputChanges() {
        // given
        var page = new OrderFormPage();
        page.get("order:customer").add(AjaxEventBehavior.onEvent("change", target -> {}),
            AjaxFormComponentUpdatingBehavior.onUpdate("change", target -> {}));
        tester.startPage(page);
        var form = kit.form("order").set("customer", "Globex");
        var previous = pendingInputs();
        var request = tester.getRequest();

        // when
        var failure = catchThrowable(() -> form.setAndAjax("customer", "Alice", "change"));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("2 Ajax behaviors");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.43 an event targeting another form fails before writing input")
    void givenASearchSubmitOnTheOrder_whenSettingAndSubmittingByAjax_thenNoInputChanges() {
        // given
        var page = new OrderFormPage();
        page.get("order:customer").add(new AjaxFormSubmitBehavior((Form<?>) page.get("search"), "blur") {});
        tester.startPage(page);
        var form = kit.form(order).set(customer, "Globex");
        var previous = pendingInputs();
        var request = tester.getRequest();

        // when
        var failure = catchThrowable(() -> form.setAndAjax(customer, "Alice", "blur"));

        // then
        assertThat(failure).isInstanceOf(AssertionError.class).hasMessageContaining("targets the form at search");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.12 the form helper's ajax fires the event with the values set so far")
    void givenGermanySelected_whenFiringChangeOnTheCountry_thenShippingShowsGermanyByAjax() {
        // given
        var form = kit.form(order).choose(country, "Germany");

        // when
        form.ajax(country, "change");

        // then
        tester.assertLabel("shipping", "Shipping to Germany");
        tester.assertComponentOnAjaxResponse("shipping");
    }

    @Test
    @DisplayName("R4.36 the form helper refuses multiple behaviors before any consumes the input")
    void givenTwoChangeBehaviors_whenFiringChange_thenNoRequestIsSent() {
        // given
        var page = new OrderFormPage();
        page.get("order:customer").add(AjaxEventBehavior.onEvent("change", target -> {}),
            AjaxFormComponentUpdatingBehavior.onUpdate("change", target -> {}));
        tester.startPage(page);
        var form = kit.form(order).set(customer, "Globex");
        var request = tester.getRequest();
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> form.ajax("customer", "change"));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a TextField with id \"customer\" (at order:customer): ")
            .hasMessageContaining("2 Ajax behaviors").hasMessageContaining("change");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.36 an ambiguous Ajax submit fails before marking the button")
    void givenAnAjaxButtonWithAnotherClickBehavior_whenSubmitting_thenTheButtonIsNotMarked() {
        // given
        var page = new OrderFormPage();
        page.get("order:saveAjax").add(AjaxEventBehavior.onEvent("click", target -> {}));
        tester.startPage(page);
        var form = kit.form(order).set(customer, "Globex");
        var request = tester.getRequest();
        var previous = pendingInputs();

        // when
        var failure = catchThrowable(() -> form.submit("saveAjax"));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("2 Ajax behaviors").hasMessageContaining("click");
        assertThat(tester.getRequest()).isSameAs(request);
        assertThat(pendingInputs()).isEqualTo(previous);
    }

    @Test
    @DisplayName("R4.13 formTester returns the FormTester with the values set so far")
    void givenACustomerSetThroughTheHelper_whenSubmittingThroughItsFormTester_thenTheCustomerIsSubmitted() {
        // given
        var form = kit.form(order).set(customer, "Globex");

        // when
        form.formTester().submit();

        // then
        tester.assertLabel("result", "Globex from Austria via form");
    }

    @Test
    @DisplayName("R4.14 choose selects the choice that equals the given one")
    void givenTheCountryField_whenChoosingSwitzerlandAndSubmitting_thenTheCountryIsSwitzerland() {
        // given
        var form = kit.form(order);

        // when
        form.choose(country, "Switzerland").submit();

        // then
        tester.assertModelValue("order:details:country", "Switzerland");
    }

    @Test
    @DisplayName("R4.14 choose compares choices of any type with equals")
    void givenTheQuantityField_whenChoosingTwelveAndSubmitting_thenTheQuantityIsTwelve() {
        // given
        var form = kit.form(order);

        // when
        form.choose(quantity, 12).submit();

        // then
        tester.assertModelValue("order:quantity", 12);
    }

    @Test
    @DisplayName("R4.15 choose fails on a choice the field doesn't have, and lists the choices it has")
    void givenACountryTheFieldDoesNotHave_whenChoosingIt_thenTheFailureListsTheCountriesItHas() {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> form.choose(country, "France"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a DropDownChoice with id \"country\" (at order:details:country): the component has no "
                + "choice \"France\"; its choices are \"Austria\", \"Germany\", \"Switzerland\"");
    }

    static Stream<Arguments> unknownChoices() {
        return Stream.of(
            call("a quantity above the twelve choices", form -> form.choose(quantity, 13),
                "): the component has no choice 13; its choices are 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, and 2 more"),
            call("a field without choices", form -> form.choose(locate(DropDownChoice.class).withId("slot"), "morning"),
                "): the component has no choice \"morning\"; its choices are none"),
            call("chooseMultiple with one unknown choice", form -> form.chooseMultiple(extras, "tracking", "gift card"),
                "): the component has no choice \"gift card\"; its choices are \"insurance\", \"tracking\", \"signature\""));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unknownChoices")
    @DisplayName("R4.15 choose and chooseMultiple list at most 10 choices, or say there are none")
    void givenAChoiceTheFieldDoesNotHave_whenChoosingIt_thenTheFailureListsTheChoices(Consumer<FormHelper> call,
            String expectedEnding) {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> call.accept(form));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessageEndingWith(expectedEnding);
    }

    @Test
    @DisplayName("R4.16 chooseMultiple replaces the selection with exactly the given choices")
    void givenTrackingSelected_whenChoosingSignatureAndInsurance_thenOnlyThoseTwoAreSelected() {
        // given
        var form = kit.form(order);

        // when
        form.chooseMultiple(extras, "signature", "insurance").submit();

        // then
        assertThat(selected(extras)).containsExactlyInAnyOrder("insurance", "signature");
    }

    @Test
    @DisplayName("R4.17 chooseMultiple without choices clears the selection")
    void givenTrackingSelected_whenChoosingNothing_thenNothingIsSelected() {
        // given
        var form = kit.form(order);

        // when
        form.chooseMultiple(extras).submit();

        // then
        assertThat(selected(extras)).isEmpty();
    }

    @Test
    @DisplayName("R4.18 check checks the check box")
    void givenAnUncheckedGiftWrap_whenCheckingItAndSubmitting_thenGiftWrapIsTrue() {
        // given
        var form = kit.form(order);

        // when
        form.check(giftWrap).submit();

        // then
        tester.assertModelValue("order:giftWrap", true);
    }

    @Test
    @DisplayName("R4.19 uncheck unchecks the check box")
    void givenACheckedGiftWrap_whenUncheckingItAndSubmitting_thenGiftWrapIsFalse() {
        // given
        kit.form(order).check(giftWrap).submit();

        // when
        kit.form(order).uncheck(giftWrap).submit();

        // then
        tester.assertModelValue("order:giftWrap", false);
    }

    @Test
    @DisplayName("R4.20 when no choice is of the given choice's class, the message names the classes")
    void givenIntegerQuantities_whenChoosingALong_thenTheFailureNamesBothClasses() {
        // given
        var form = kit.form(order);
        var twelveAsLong = 12L;

        // when
        var failure = catchThrowable(() -> form.choose(quantity, twelveAsLong));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageEndingWith("): the component has no choice 12 of type Long; its choices, of type Integer, are "
                + "1, 2, 3, 4, 5, 6, 7, 8, 9, 10, and 2 more");
    }

    @Test
    @DisplayName("R4.21 classes with the same simple name appear by their full names")
    void givenTwoOrderClassesOfDifferentPackages_whenChoosingTheWrongOne_thenTheFailureNamesBothByFullName() {
        // given
        var form = kit.form(order);
        var reorder = locate(DropDownChoice.class).withId("reorder");
        var otherOrder = new Order(41);

        // when
        var failure = catchThrowable(() -> form.choose(reorder, otherOrder));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining(" of type dev.jbaby.wicket.testkit.FormHelperTests.Order; its choices, of type "
                + "dev.jbaby.wicket.testkit.fixtures.Order, are ");
    }

    @Test
    @DisplayName("R4.22 form takes the form's wicket:id")
    void givenTheOrderFormsId_whenSubmittingTheFormUnchanged_thenTheInitialValuesAreSubmitted() {
        // given
        var form = kit.form("order");

        // when
        form.submit();

        // then
        tester.assertLabel("result", "ACME from Austria via form");
    }

    @Test
    @DisplayName("R4.22 form by wicket:id fails as form with the locator for that id does")
    void givenTheIdOfAHiddenForm_whenFillingItIn_thenTheFailureSaysItIsNotVisible() {
        // given
        var hidden = "hidden";

        // when
        var failure = catchThrowable(() -> kit.form(hidden));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a Form with id \"hidden\" (at hidden): the component is not visible in hierarchy");
    }

    @Test
    @DisplayName("R4.22 set takes the field's wicket:id")
    void givenTheCustomerFieldsId_whenSettingGlobexAndSubmitting_thenTheCustomerIsGlobex() {
        // given
        var form = kit.form("order");

        // when
        form.set("customer", "Globex").submit();

        // then
        tester.assertModelValue("order:customer", "Globex");
    }

    @Test
    @DisplayName("R4.22 choose takes the field's wicket:id")
    void givenTheCountryFieldsId_whenChoosingSwitzerlandAndSubmitting_thenTheCountryIsSwitzerland() {
        // given
        var form = kit.form("order");

        // when
        form.choose("country", "Switzerland").submit();

        // then
        tester.assertModelValue("order:details:country", "Switzerland");
    }

    @Test
    @DisplayName("R4.22 chooseMultiple takes the field's wicket:id")
    void givenTheExtrasFieldsId_whenChoosingSignatureAndInsurance_thenOnlyThoseTwoAreSelected() {
        // given
        var form = kit.form("order");

        // when
        form.chooseMultiple("extras", "signature", "insurance").submit();

        // then
        assertThat(selected(extras)).containsExactlyInAnyOrder("insurance", "signature");
    }

    @Test
    @DisplayName("R4.22 check takes the check box's wicket:id")
    void givenTheGiftWrapCheckBoxsId_whenCheckingItAndSubmitting_thenGiftWrapIsTrue() {
        // given
        var form = kit.form("order");

        // when
        form.check("giftWrap").submit();

        // then
        tester.assertModelValue("order:giftWrap", true);
    }

    @Test
    @DisplayName("R4.22 uncheck takes the check box's wicket:id")
    void givenACheckedGiftWrap_whenUncheckingItByIdAndSubmitting_thenGiftWrapIsFalse() {
        // given
        kit.form("order").check("giftWrap").submit();

        // when
        kit.form("order").uncheck("giftWrap").submit();

        // then
        tester.assertModelValue("order:giftWrap", false);
    }

    @Test
    @DisplayName("R4.22 submit takes the button's wicket:id")
    void givenACustomerSet_whenSubmittingThroughTheSaveButtonsId_thenTheFormIsSubmittedViaSave() {
        // given
        var form = kit.form("order").set("customer", "Globex");

        // when
        form.submit("save");

        // then
        tester.assertLabel("result", "Globex from Austria via save");
    }

    @Test
    @DisplayName("R4.22 submit takes the wicket:id of an AjaxSubmitLink and submits through Ajax")
    void givenACustomerSet_whenSubmittingThroughTheSendLinksId_thenTheResultIsSentByAjax() {
        // given
        var form = kit.form("order").set("customer", "Initech");

        // when
        form.submit("send");

        // then
        tester.assertLabel("result", "Initech from Austria via send");
        tester.assertComponentOnAjaxResponse("result");
    }

    @Test
    @DisplayName("R4.22 the form helper's ajax takes the component's wicket:id")
    void givenGermanySelected_whenFiringChangeOnTheCountrysId_thenShippingShowsGermanyByAjax() {
        // given
        var form = kit.form("order").choose("country", "Germany");

        // when
        form.ajax("country", "change");

        // then
        tester.assertLabel("shipping", "Shipping to Germany");
        tester.assertComponentOnAjaxResponse("shipping");
    }

    @Test
    @DisplayName("R4.22 a wicket:id of a component of another kind fails with the locator's near misses")
    void givenTheIdOfATextField_whenCheckingIt_thenTheFailureSaysItIsATextField() {
        // given
        var form = kit.form("order");

        // when
        var failure = catchThrowable(() -> form.check("customer"));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage("""
            Expected exactly one match for a CheckBox with id "customer" in Form "order", but found none.
            Near misses (all criteria but one):
              - customer (is a TextField)
              - giftWrap (has id "giftWrap")
              - archived:insured (has id "insured")
              - extra:fragile (has id "fragile")""");
    }

    @Test
    @DisplayName("R4.22 submit by wicket:id fails on a component that doesn't submit a form")
    void givenTheIdOfATextField_whenSubmittingThroughIt_thenTheFailureSaysItDoesNotSubmitAForm() {
        // given
        var form = kit.form("order");

        // when
        var failure = catchThrowable(() -> form.submit("customer"));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage("""
            Expected exactly one match for a Component with id "customer" that submits a form in Form "order", \
            but found none.
            Near misses (all criteria but one):
              - customer (does not match "submits a form")""");
    }

    @Test
    @DisplayName("R4.23 choose with a predicate selects the one choice of the type that it accepts")
    void givenCountriesThatEqualOnlyThemselves_whenChoosingTheOneWithCodeDE_thenGermanyIsSubmitted() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form(locate(Form.class).withId("member"));

        // when
        form.choose(locate(DropDownChoice.class).withId("country"), Country.class,
            country -> country.code().equals("DE"), "has code DE").submit();

        // then
        tester.assertLabel("result", "DE as nobody");
    }

    @Test
    @DisplayName("R4.23 choose with a predicate takes the field's wicket:id")
    void givenCountriesThatEqualOnlyThemselves_whenChoosingByIdTheOneWithCodeDK_thenDenmarkIsSubmitted() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");

        // when
        form.choose("country", Country.class, country -> country.code().equals("DK"), "has code DK").submit();

        // then
        tester.assertLabel("result", "DK as nobody");
    }

    @Test
    @DisplayName("R4.24 choose fails if its predicate accepts no choice, and lists the choices")
    void givenNoCountryWithCodeFR_whenChoosingIt_thenTheFailureListsTheCountries() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");

        // when
        var failure = catchThrowable(
            () -> form.choose("country", Country.class, country -> country.code().equals("FR"), "has code FR"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a DropDownChoice with id \"country\" (at member:country): the component has no choice "
                + "that is a Country that has code FR; its choices are Country[AT], Country[DE], Country[DK]");
    }

    @Test
    @DisplayName("R4.24 choose fails if its predicate accepts several choices, and lists those")
    void givenTwoCountriesWithCodesStartingWithD_whenChoosingOneByThat_thenTheFailureListsBoth() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");

        // when
        var failure = catchThrowable(() -> form.choose("country", Country.class,
            country -> country.code().startsWith("D"), "has a code starting with D"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a DropDownChoice with id \"country\" (at member:country): the component has 2 choices "
                + "that are a Country that has a code starting with D: Country[DE], Country[DK]");
    }

    @Test
    @DisplayName("R4.24 choose with a predicate only considers the choices of the given type")
    void givenCountryChoices_whenChoosingAStringByPredicate_thenNoChoiceIsAccepted() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");

        // when
        var failure = catchThrowable(() -> form.choose("country", String.class, code -> true, "is anything"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageEndingWith("the component has no choice that is a String that is anything; "
                + "its choices are Country[AT], Country[DE], Country[DK]");
    }

    @Test
    @DisplayName("R4.25 chooseMultiple with a predicate selects exactly the choices that it accepts")
    void givenRolesThatEqualOnlyThemselves_whenChoosingAllThatCanEdit_thenAdminAndEditorAreSubmitted() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");

        // when
        form.chooseMultiple("roles", Role.class, role -> !role.name().equals("viewer"), "can edit").submit();

        // then
        tester.assertLabel("result", "nowhere as admin, editor");
    }

    @Test
    @DisplayName("R4.25 chooseMultiple with a predicate replaces the selection")
    void givenAdminAndEditorSelected_whenChoosingAllViewers_thenOnlyTheViewerIsSubmitted() {
        // given
        tester.startPage(MembershipPage.class);
        kit.form("member")
            .chooseMultiple("roles", Role.class, role -> !role.name().equals("viewer"), "can edit")
            .submit();

        // when
        kit.form("member").chooseMultiple(locate(CheckBoxMultipleChoice.class).withId("roles"), Role.class,
            role -> role.name().equals("viewer"), "is the viewer").submit();

        // then
        tester.assertLabel("result", "nowhere as viewer");
    }

    @Test
    @DisplayName("R4.26 chooseMultiple fails if its predicate accepts no choice, and lists the choices")
    void givenNoOwnerRole_whenChoosingAllOwners_thenTheFailureListsTheRoles() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");

        // when
        var failure = catchThrowable(
            () -> form.chooseMultiple("roles", Role.class, role -> role.name().equals("owner"), "is the owner"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a CheckBoxMultipleChoice with id \"roles\" (at member:roles): the component has no choice "
                + "that is a Role that is the owner; its choices are Role[admin], Role[editor], Role[viewer]");
    }

    @Test
    @DisplayName("R4.27 choose says when a choice shows the same as the given one but isn't equal")
    void givenACountryOfTheTestsOwn_whenChoosingIt_thenTheFailureSaysCountryMayNotImplementEquals() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");
        var germany = new Country("DE");

        // when
        var failure = catchThrowable(() -> form.choose("country", germany));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a DropDownChoice with id \"country\" (at member:country): the component has no choice "
                + "Country[DE]; its choices are Country[AT], Country[DE], Country[DK]; one of them shows the same "
                + "but isn't equal, so Country may not implement equals; choose by a predicate instead");
    }

    @Test
    @DisplayName("R4.27 chooseMultiple says when a choice shows the same as a given one but isn't equal")
    void givenARoleOfTheTestsOwn_whenChoosingItAmongTheRoles_thenTheFailureSaysRoleMayNotImplementEquals() {
        // given
        tester.startPage(MembershipPage.class);
        var form = kit.form("member");
        var admin = new Role("admin");

        // when
        var failure = catchThrowable(() -> form.chooseMultiple("roles", admin));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageEndingWith("the component has no choice Role[admin]; its choices are Role[admin], "
                + "Role[editor], Role[viewer]; one of them shows the same but isn't equal, so Role may not implement "
                + "equals; choose by a predicate instead");
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"", "  "})
    @DisplayName("R4.28 choose with a blank description throws an IllegalArgumentException")
    void givenABlankDescription_whenChoosingByPredicate_thenAnIllegalArgumentExceptionIsThrown(String blank) {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> form.choose(country, String.class, "Germany"::equals, blank));

        // then
        assertThat(failure).isExactlyInstanceOf(IllegalArgumentException.class)
            .hasMessage("description must not be blank");
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"", "  "})
    @DisplayName("R4.28 chooseMultiple with a blank description throws an IllegalArgumentException")
    void givenABlankDescription_whenChoosingMultipleByPredicate_thenAnIllegalArgumentExceptionIsThrown(String blank) {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> form.chooseMultiple(extras, String.class, "tracking"::equals, blank));

        // then
        assertThat(failure).isExactlyInstanceOf(IllegalArgumentException.class)
            .hasMessage("description must not be blank");
    }

    @Test
    @DisplayName("R4.29 choose selects the radio of a RadioGroup whose model object is the choice")
    void givenARadioGroupWithAHiddenRadioAndAGroupInside_whenChoosingExpress_thenExpressIsSubmitted() {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        form.choose("speed", "express").submit();

        // then
        tester.assertLabel("result", "express with nothing");
    }

    @Test
    @DisplayName("R4.29 choose takes a locator of a RadioGroup")
    void givenALocatorOfTheSpeedGroup_whenChoosingStandard_thenStandardIsSubmitted() {
        // given
        tester.startPage(ShippingPage.class);
        var speed = locate(RadioGroup.class).withId("speed");

        // when
        kit.form("shipping").choose(speed, "standard").submit();

        // then
        tester.assertLabel("result", "standard with nothing");
    }

    @Test
    @DisplayName("R4.29 choose with a predicate selects the radio whose model object it accepts")
    void givenTheSpeedGroup_whenChoosingTheSpeedStartingWithExp_thenExpressIsSubmitted() {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        form.choose("speed", String.class, speed -> speed.startsWith("exp"), "starts with exp").submit();

        // then
        tester.assertLabel("result", "express with nothing");
    }

    @Test
    @DisplayName("R4.29 the radios of a group inside are not choices of the outer group")
    void givenTheGiftGroupInsideTheSpeedGroup_whenChoosingWrappedAsSpeed_thenTheFailureListsOnlyTheSpeeds() {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        var failure = catchThrowable(() -> form.choose("speed", "wrapped"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a RadioGroup with id \"speed\" (at shipping:speed): the component has no choice "
                + "\"wrapped\"; its choices are \"drone\", \"standard\", \"express\", \"night\"");
    }

    @Test
    @DisplayName("R4.30 chooseMultiple checks the checks of a CheckGroup whose model objects are the choices")
    void givenTheExtrasGroup_whenChoosingTrackingAndInsurance_thenBothAreSubmitted() {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        form.chooseMultiple("extras", "tracking", "insurance").submit();

        // then
        tester.assertLabel("result", "no speed with insurance, tracking");
    }

    @Test
    @DisplayName("R4.30 chooseMultiple replaces the selection of a CheckGroup")
    void givenTrackingChecked_whenChoosingOnlyInsurance_thenOnlyInsuranceIsSubmitted() {
        // given
        tester.startPage(ShippingPage.class);
        kit.form("shipping").chooseMultiple("extras", "tracking").submit();

        // when
        kit.form("shipping").chooseMultiple("extras", "insurance").submit();

        // then
        tester.assertLabel("result", "no speed with insurance");
    }

    @Test
    @DisplayName("R4.30 chooseMultiple without choices clears the selection of a CheckGroup")
    void givenTrackingChecked_whenChoosingNothing_thenNothingIsSubmitted() {
        // given
        tester.startPage(ShippingPage.class);
        kit.form("shipping").chooseMultiple("extras", "tracking").submit();

        // when
        kit.form("shipping").chooseMultiple("extras").submit();

        // then
        tester.assertLabel("result", "no speed with nothing");
    }

    @Test
    @DisplayName("R4.31 choose fails on a radio that is not visible in hierarchy")
    void givenTheHiddenDroneRadio_whenChoosingDrone_thenTheFailureSaysItIsNotVisible() {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        var failure = catchThrowable(() -> form.choose("speed", "drone"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a RadioGroup with id \"speed\" (at shipping:speed): "
                + "the choice \"drone\" (at shipping:speed:drone) is not visible in hierarchy");
    }

    @Test
    @DisplayName("R4.31 choose fails on a radio that is not enabled in hierarchy")
    void givenTheDisabledNightRadio_whenChoosingNight_thenTheFailureSaysItIsNotEnabled() {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        var failure = catchThrowable(() -> form.choose("speed", "night"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a RadioGroup with id \"speed\" (at shipping:speed): "
                + "the choice \"night\" (at shipping:speed:night) is not enabled in hierarchy");
    }

    @Test
    @DisplayName("R4.31 chooseMultiple fails on a check that is not enabled in hierarchy")
    void givenTheDisabledSignatureCheck_whenChoosingTrackingAndSignature_thenTheFailureSaysItIsNotEnabled() {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        var failure = catchThrowable(() -> form.chooseMultiple("extras", "tracking", "signature"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a CheckGroup with id \"extras\" (at shipping:extras): "
                + "the choice \"signature\" (at shipping:extras:signature) is not enabled in hierarchy");
    }

    static Stream<Arguments> callsOnFieldsWithoutChoices() {
        return Stream.of(
            call("choose on a TextField", form -> form.choose("note", "fragile"),
                "a TextField with id \"note\" (at shipping:note): the component has no choices; "
                    + "choose works on an AbstractChoice or a RadioGroup"),
            call("choose on a CheckGroup", form -> form.choose("extras", "tracking"),
                "a CheckGroup with id \"extras\" (at shipping:extras): the component has no choices; "
                    + "choose works on an AbstractChoice or a RadioGroup"),
            call("chooseMultiple on a RadioGroup", form -> form.chooseMultiple("speed", "express"),
                "a RadioGroup with id \"speed\" (at shipping:speed): the component has no choices; "
                    + "chooseMultiple works on a ListMultipleChoice or a CheckGroup"),
            call("chooseMultiple by predicate on a TextField",
                form -> form.chooseMultiple("note", String.class, note -> true, "is any note"),
                "a TextField with id \"note\" (at shipping:note): the component has no choices; "
                    + "chooseMultiple works on a ListMultipleChoice or a CheckGroup"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("callsOnFieldsWithoutChoices")
    @DisplayName("R4.32 choose and chooseMultiple fail on a component without choices of their kind")
    void givenAComponentWithoutChoicesOfTheRightKind_whenChoosing_thenTheFailureSaysWhatItWorksOn(
            Consumer<FormHelper> call, String expectedMessage) {
        // given
        tester.startPage(ShippingPage.class);
        var form = kit.form("shipping");

        // when
        var failure = catchThrowable(() -> call.accept(form));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(expectedMessage);
    }

    @Test
    @DisplayName("R4.33 a failure of a field given by wicket:id names the field's class")
    void givenACountryTheFieldDoesNotHave_whenChoosingItById_thenThePrefixNamesTheDropDownChoice() {
        // given
        var form = kit.form("order");

        // when
        var failure = catchThrowable(() -> form.choose("country", "France"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageStartingWith("a DropDownChoice with id \"country\" (at order:details:country): "
                + "the component has no choice \"France\"");
    }

    @Test
    @DisplayName("R4.33 a failure of a button given by wicket:id names the button's class")
    void givenAButtonInADisabledContainer_whenSubmittingThroughItsId_thenThePrefixNamesTheButton() {
        // given
        var form = kit.form("order");

        // when
        var failure = catchThrowable(() -> form.submit("restore"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a Button with id \"restore\" (at order:archived:restore): "
                + "the component is not enabled in hierarchy");
    }

    @Test
    @DisplayName("R4.33 a form given by wicket:id of an anonymous class is named by its named superclass")
    void givenAHelperOfAnAnonymousFormWhoseRequestIsOver_whenSettingAValue_thenThePrefixNamesItAsAForm() {
        // given
        var form = kit.form("order");
        form.submit();

        // when
        var failure = catchThrowable(() -> form.set("customer", "Globex"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a Form with id \"order\" (at order): "
                + "the tester has handled a request since this form helper was created; call form again");
    }

    @Test
    @DisplayName("R3.4 the form helper's ajax fails if the component has no Ajax behavior for the event")
    void givenAFieldWithoutAChangeBehavior_whenFiringChange_thenTheFailureSaysSo() {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> form.ajax(customer, "change"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a TextField with id \"customer\" (at order:customer): "
                + "the component has no Ajax behavior for the event \"change\"");
    }

    static Stream<Arguments> callsWithNull() {
        Locator<TextField> noLocator = null;
        String noId = null;
        return Stream.of(
            call("setAndAjax(null, value, event)", form -> form.setAndAjax(noLocator, "Alice", "blur"), "field"),
            call("setAndAjax(id, null, event)", form -> form.setAndAjax("customer", null, "blur"), "value"),
            call("setAndAjax(field, value, null)", form -> form.setAndAjax(customer, "Alice", null), "event"),
            call("chooseAndAjax(id, null, event)", form -> form.chooseAndAjax("country", null, "change"), "choice"),
            call("chooseAndAjax(field, choice, null)", form -> form.chooseAndAjax(country, "Germany", null), "event"),
            call("chooseAndAjax with null predicate",
                form -> form.chooseAndAjax("country", String.class, null, "any", "change"), "predicate"),
            call("set(null locator, value)", form -> form.set(noLocator, "Globex"), "field"),
            call("set(null id, value)", form -> form.set(noId, "Globex"), "field"),
            call("set(field, null)", form -> form.set(customer, null), "value"),
            call("set(id, null)", form -> form.set("customer", null), "value"),
            call("choose(null locator, choice)", form -> form.choose((Locator<DropDownChoice>) null, "Germany"),
                "field"),
            call("choose(null id, choice)", form -> form.choose(noId, "Germany"), "field"),
            call("choose(field, null)", form -> form.choose(country, null), "choice"),
            call("choose(id, null)", form -> form.choose("country", null), "choice"),
            call("chooseMultiple(null locator, choices)",
                form -> form.chooseMultiple((Locator<CheckBoxMultipleChoice>) null, "tracking"), "field"),
            call("chooseMultiple(null id, choices)", form -> form.chooseMultiple(noId, "tracking"), "field"),
            call("chooseMultiple(field, null)", form -> form.chooseMultiple(extras, (Object[]) null), "choices"),
            call("chooseMultiple(id, null)", form -> form.chooseMultiple("extras", (Object[]) null), "choices"),
            call("chooseMultiple(field, choice, null)", form -> form.chooseMultiple(extras, "tracking", null),
                "choices"),
            call("check(null locator)", form -> form.check((Locator<CheckBox>) null), "field"),
            call("check(null id)", form -> form.check(noId), "field"),
            call("uncheck(null locator)", form -> form.uncheck((Locator<CheckBox>) null), "field"),
            call("uncheck(null id)", form -> form.uncheck(noId), "field"),
            call("submit(null locator)", form -> form.submit((Locator<Button>) null), "button"),
            call("submit(null id)", form -> form.submit(noId), "button"),
            call("ajax(null locator, event)", form -> form.ajax(noLocator, "change"), "component"),
            call("ajax(null id, event)", form -> form.ajax(noId, "change"), "component"),
            call("ajax(component, null)", form -> form.ajax(country, null), "event"),
            call("ajax(id, null)", form -> form.ajax("country", null), "event"),
            call("choose(null locator, type, predicate, description)",
                form -> form.choose((Locator<DropDownChoice>) null, String.class, "Germany"::equals, "is Germany"),
                "field"),
            call("choose(null id, type, predicate, description)",
                form -> form.choose(noId, String.class, "Germany"::equals, "is Germany"), "field"),
            call("choose(field, null, predicate, description)",
                form -> form.choose(country, null, "Germany"::equals, "is Germany"), "type"),
            call("choose(field, type, null, description)",
                form -> form.choose(country, String.class, null, "is Germany"), "predicate"),
            call("choose(field, type, predicate, null)",
                form -> form.choose("country", String.class, "Germany"::equals, null), "description"),
            call("chooseMultiple(null locator, type, predicate, description)",
                form -> form.chooseMultiple((Locator<CheckBoxMultipleChoice>) null, String.class, "tracking"::equals,
                    "is tracking"), "field"),
            call("chooseMultiple(null id, type, predicate, description)",
                form -> form.chooseMultiple(noId, String.class, "tracking"::equals, "is tracking"), "field"),
            call("chooseMultiple(field, null, predicate, description)",
                form -> form.chooseMultiple(extras, null, "tracking"::equals, "is tracking"), "type"),
            call("chooseMultiple(field, type, null, description)",
                form -> form.chooseMultiple(extras, String.class, null, "is tracking"), "predicate"),
            call("chooseMultiple(field, type, predicate, null)",
                form -> form.chooseMultiple("extras", String.class, "tracking"::equals, null), "description"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("callsWithNull")
    @DisplayName("R1.4 a null argument to the form helper throws a NullPointerException that names the parameter")
    void givenANullArgument_whenCallingTheFormHelper_thenANullPointerExceptionNamesTheParameter(
            Consumer<FormHelper> call, String parameter) {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> call.accept(form));

        // then
        assertThat(failure).isInstanceOf(NullPointerException.class).hasMessageContaining(parameter);
    }

    static Stream<Arguments> callsWithNullOnAStaleHelper() {
        return Stream.of(
            call("choose(field, null)", form -> form.choose(country, null), "choice"),
            call("chooseMultiple(field, null)", form -> form.chooseMultiple(extras, (Object[]) null), "choices"),
            call("set(field, null)", form -> form.set(customer, null), "value"),
            call("choose(null, choice)", form -> form.choose((Locator<DropDownChoice>) null, "Germany"), "field"),
            call("check(null)", form -> form.check((Locator<CheckBox>) null), "field"),
            call("ajax(component, null)", form -> form.ajax(country, null), "event"),
            call("submit(null)", form -> form.submit((Locator<Button>) null), "button"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("callsWithNullOnAStaleHelper")
    @DisplayName("R1.4 a null argument to a form helper of an earlier request throws a NullPointerException too")
    void givenAHelperOfAnEarlierRequest_whenCallingItWithNull_thenANullPointerExceptionNamesTheParameter(
            Consumer<FormHelper> call, String parameter) {
        // given
        var stale = kit.form(order);
        stale.submit();

        // when
        var failure = catchThrowable(() -> call.accept(stale));

        // then
        assertThat(failure).isInstanceOf(NullPointerException.class).hasMessageContaining(parameter);
    }

    @Test
    @DisplayName("R2.1 a form helper locator that matches no component fails with the locator's AssertionError")
    void givenNoSuchField_whenSettingIt_thenTheLocatorsFailureIsThrown() {
        // given
        var form = kit.form(order);
        var missing = locate(TextField.class).withId("missing");

        // when
        var failure = catchThrowable(() -> form.set(missing, "Globex"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageStartingWith(
                "Expected exactly one match for a TextField with id \"missing\" in Form \"order\", but found none.");
    }

    @Test
    @DisplayName("R2.1 a form helper locator that matches several components fails with the locator's AssertionError")
    void givenFourButtons_whenSubmittingThroughAnyButton_thenTheLocatorsFailureIsThrown() {
        // given
        var form = kit.form(order);
        var anyButton = locate(Button.class);

        // when
        var failure = catchThrowable(() -> form.submit(anyButton));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageStartingWith("Expected exactly one match for a Button in Form \"order\", but found 4:");
    }

    @Test
    @DisplayName("R7.3 form fails on an invisible form with a message that says so")
    void givenAHiddenForm_whenFillingItIn_thenTheFailureSaysItIsNotVisible() {
        // given
        var hidden = locate(Form.class).withId("hidden");

        // when
        var failure = catchThrowable(() -> kit.form(hidden));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a Form with id \"hidden\" (at hidden): the component is not visible in hierarchy");
    }

    static Stream<Arguments> callsOnHiddenFields() {
        var gift = locate(DropDownChoice.class).withId("gift");
        var fragile = locate(CheckBox.class).withId("fragile");
        return Stream.of(
            call("set", form -> form.set(locate(TextField.class).withId("coupon"), "SAVE10")),
            call("setAndAjax", form -> form.setAndAjax("coupon", "SAVE10", "blur")),
            call("chooseAndAjax", form -> form.chooseAndAjax(gift, "Germany", "change")),
            call("choose", form -> form.choose(gift, "Germany")),
            call("choose by predicate", form -> form.choose(gift, String.class, "Germany"::equals, "is Germany")),
            call("chooseMultiple",
                form -> form.chooseMultiple(locate(ListMultipleChoice.class).withId("addons"), "tracking")),
            call("chooseMultiple by predicate",
                form -> form.chooseMultiple("addons", String.class, "tracking"::equals, "is tracking")),
            call("check", form -> form.check(fragile)),
            call("uncheck", form -> form.uncheck(fragile)),
            call("submit", form -> form.submit(locate(Button.class).withId("apply"))),
            call("ajax", form -> form.ajax(gift, "change")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("callsOnHiddenFields")
    @DisplayName("R7.3 the form helper's methods fail on an invisible field or button with a message that says so")
    void givenAFieldInAHiddenContainer_whenFillingItIn_thenTheFailureSaysItIsNotVisible(Consumer<FormHelper> call) {
        // given
        var form = kit.form(order);

        // when
        var failure = catchThrowable(() -> call.accept(form));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessageEndingWith("): the component is not visible in hierarchy");
    }
}
