package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.jbaby.wicket.testkit.fixtures.FormActionsPage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.form.AjaxFormChoiceComponentUpdatingBehavior;
import org.apache.wicket.ajax.form.AjaxFormComponentUpdatingBehavior;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.ajax.markup.html.form.AjaxSubmitLink;
import org.apache.wicket.markup.Markup;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.form.Button;
import org.apache.wicket.markup.html.form.Check;
import org.apache.wicket.markup.html.form.CheckGroup;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.FormComponent;
import org.apache.wicket.markup.html.form.Radio;
import org.apache.wicket.markup.html.form.RadioGroup;
import org.apache.wicket.markup.html.form.SubmitLink;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.model.Model;
import org.apache.wicket.protocol.http.mock.MockHttpServletRequest;
import org.apache.wicket.util.string.StringValue;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// Request isolation when Wicket reads more than the action's own input.
class PendingFormsTests {

    final WicketTester tester = new WicketTester();
    final WicketTestkit kit = WicketTestkit.of(tester);

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    record PendingInput(MockHttpServletRequest request, Map<String, List<StringValue>> values) {
    }

    PendingInput pendingInput() {
        var parameters = tester.getRequest().getPostParameters();
        var copy = new TreeMap<String, List<StringValue>>();
        for (String name : parameters.getParameterNames()) {
            copy.put(name, List.copyOf(parameters.getParameterValues(name)));
        }
        return new PendingInput(tester.getRequest(), copy);
    }

    void assertRejected(Throwable failure, PendingInput before, String firstPath, String secondPath) {
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining(firstPath).hasMessageContaining(secondPath);
        assertThat(tester.getRequest()).isSameAs(before.request());
        assertThat(pendingInput().values()).isEqualTo(before.values());
    }

    void renderComposite(AjaxFormComponentUpdatingBehavior update) {
        var order = new Form<Void>("order");
        order.add(new WebMarkupContainer("group").add(new TextField<>("customer", Model.of("ACME"))));
        var search = new Form<Void>("search");
        var group = new FormComponent<String>("group", Model.of("Search")) {};
        group.add(new TextField<>("customer", Model.of("Bob")));
        search.add(group.add(update));
        tester.startComponentInPage(new WebMarkupContainer("content").add(order, search), Markup.of("""
            <div wicket:id="content">
              <form wicket:id="order"><div wicket:id="group"><input wicket:id="customer"></div></form>
              <form wicket:id="search"><div wicket:id="group"><input wicket:id="customer"></div></form>
            </div>"""));
        kit.form("order").set("customer", "Alice");
    }

    @Test
    @DisplayName("R4.44 clearing a renamed check group cannot overwrite another field")
    void givenAPreparedGroupWithANewName_whenClearingIt_thenThePendingTextIsUnchanged() {
        // given
        var name = Model.of("options");
        var group = new CheckGroup<String>("options", new ArrayList<>()) {
            @Override
            public String getInputName() {
                return name.getObject();
            }
        };
        var form = new Form<Void>("order");
        form.add(group, new TextField<>("customer", Model.of("ACME")));
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="order"><div wicket:id="options"></div><input wicket:id="customer"></form>"""));
        var helper = kit.form("order").set("customer", "Alice");
        name.setObject("customer");
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> helper.chooseMultiple("options"));

        // then
        assertRejected(failure, before, "order:customer", "order:options");
    }

    @Test
    @DisplayName("R3.6 updating a composite field checks its inner form components")
    void givenAPendingChildName_whenUpdatingAComposite_thenTheChildCannotReadAnotherFormsValue() {
        // given
        renderComposite(AjaxFormComponentUpdatingBehavior.onUpdate("change", target -> {}));
        var group = locate(FormComponent.class).withId("group");
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> kit.ajax(group, "change"));

        // then
        assertRejected(failure, before, "order:group:customer", "search:group:customer");
        tester.assertModelValue("content:search:group:customer", "Bob");
    }

    @Test
    @DisplayName("R3.6 a field-only update ignores input names of unprocessed children")
    void givenInnerUpdatesDisabled_whenUpdatingAComposite_thenItsChildKeepsItsModel() {
        // given
        var updated = Model.of(false);
        renderComposite(new AjaxFormComponentUpdatingBehavior("change") {
            @Override
            protected boolean updateInnerComponents() {
                return false;
            }

            @Override
            protected void onUpdate(AjaxRequestTarget target) {
                updated.setObject(true);
            }
        });

        // when
        kit.ajax(locate(FormComponent.class).withId("group"), "change");

        // then
        assertThat(updated.getObject()).isTrue();
        tester.assertModelValue("content:search:group:customer", "Bob");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.6 a combined edit checks its own input against newly visible inner fields")
    void givenANewlyVisibleComposite_whenEditingAndUpdatingIt_thenOnlyProcessedChildrenCanConflict(
            boolean updateChildren) {
        // given
        var form = new Form<Void>("order");
        var group = new FormComponent<String>("group", Model.of("Outer")) {};
        var child = new TextField<>("child", Model.of("Inner")) {
            @Override
            public String getInputName() {
                return "group";
            }
        };
        group.add(child);
        group.add(new AjaxFormComponentUpdatingBehavior("change") {
            @Override
            protected boolean updateInnerComponents() {
                return updateChildren;
            }

            @Override
            protected void onUpdate(AjaxRequestTarget target) {
            }
        });
        form.add(group.setVisible(false));
        var search = new Form<Void>("search");
        search.add(new TextField<>("group", Model.of("Search")));
        tester.startComponentInPage(new WebMarkupContainer("content").add(form, search), Markup.of("""
            <div wicket:id="content">
              <form wicket:id="order"><div wicket:id="group"><input wicket:id="child"></div></form>
              <form wicket:id="search"><input wicket:id="group"></form>
            </div>"""));
        var helper = kit.form("order");
        group.setVisible(true);
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> helper.setAndAjax("group", "X", "change"));

        // then
        if (updateChildren) {
            assertRejected(failure, before, "order:group", "order:group:child");
            assertThat(group.getModelObject()).isEqualTo("Outer");
            // A rejected edit must leave the name available to another helper.
            kit.form("search").set("group", "Y");
        } else {
            assertThat(failure).isNull();
            assertThat(group.getModelObject()).isEqualTo("X");
        }
        assertThat(child.getModelObject()).isEqualTo("Inner");
    }

    @Test
    @DisplayName("R3.6 radio options require no protected hook lookup by the testkit")
    void givenARadioGroupWithOnlyOptions_whenChoosingByAjax_thenOnlyWicketCallsTheInnerUpdateHook() {
        // given
        var calls = Model.of(0);
        var form = new Form<Void>("order");
        var group = new RadioGroup<>("speed", Model.of("standard"));
        group.add(new Radio<>("express", Model.of("express")));
        group.add(new AjaxFormChoiceComponentUpdatingBehavior() {
            @Override
            protected boolean updateInnerComponents() {
                calls.setObject(calls.getObject() + 1);
                return true;
            }

            @Override
            protected void onUpdate(AjaxRequestTarget target) {
            }
        });
        form.add(group);
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="order"><div wicket:id="speed"><input wicket:id="express" type="radio"></div></form>"""));

        // when
        kit.form("order").chooseAndAjax("speed", "express", "change");

        // then
        assertThat(group.getModelObject()).isEqualTo("express");
        assertThat(calls.getObject()).isOne();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.7 a nested submit checks fields read by its root, including raw input")
    void givenAPendingOrder_whenSubmittingNestedSearch_thenTheSearchRootIsUntouched(boolean viaHelper) {
        // given
        var order = new Form<Void>("order");
        order.add(new TextField<>("customer", Model.of("ACME")));
        var search = new Form<Void>("search");
        var field = new TextField<>("customer", Model.of("Bob"));
        var nested = new Form<Void>("nested");
        nested.add(new Button("save"));
        search.add(field, nested);
        var content = new WebMarkupContainer("content");
        content.add(order, search, new SubmitLink("send", nested));
        tester.startComponentInPage(content, Markup.of("""
            <div wicket:id="content">
              <form wicket:id="order"><input wicket:id="customer"></form>
              <form wicket:id="search"><input wicket:id="customer">
                <div wicket:id="nested"><button wicket:id="save">Save</button></div>
              </form>
              <a wicket:id="send">Send</a>
            </div>"""));
        kit.form("order").set("customer", "Alice");
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> {
            if (viaHelper) {
                kit.form("nested").submit("save");
            } else {
                kit.click(locate(SubmitLink.class));
            }
        });

        // then
        assertRejected(failure, before, "order:customer", "search:customer");
        assertThat(field.getValue()).isEqualTo("Bob");
    }

    @Test
    @DisplayName("R3.7 clicking an Ajax submit link checks its behavior's actual target")
    void givenARetargetedLink_whenClickingIt_thenSearchCannotReadThePendingOrder() {
        // given
        var page = new FormActionsPage();
        var search = (Form<?>) page.get("search");
        page.get("find").replaceWith(new AjaxSubmitLink("find", (Form<?>) page.get("order")) {
            @Override
            protected AjaxFormSubmitBehavior newAjaxFormSubmitBehavior(String event) {
                return new AjaxFormSubmitBehavior(search, event) {};
            }
        });
        tester.startPage(page);
        kit.form("order").set("customer", "Alice");
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> kit.click(locate(AjaxSubmitLink.class)));

        // then
        assertRejected(failure, before, "order:customer", "search:customer");
        tester.assertModelValue("search:customer", "Bob");
    }

    @Test
    @DisplayName("R3.7 clicking an Ajax submit link ignores behaviors WicketTester will not execute")
    void givenTwoClickBehaviorsOnASubmitLink_whenClicking_thenOnlyTheFirstTargetMatters() {
        // given
        var page = new FormActionsPage();
        var search = (Form<?>) page.get("search");
        page.get("search:customer").replaceWith(new TextField<>("customer", Model.of("Bob")) {
            @Override
            public String getInputName() {
                return "send";
            }
        });
        page.get("find").replaceWith(new AjaxSubmitLink("find", (Form<?>) page.get("order")) {
            @Override
            protected void onInitialize() {
                super.onInitialize();
                add(new AjaxFormSubmitBehavior(search, "click") {});
            }
        });
        tester.startPage(page);
        kit.form("order").set("customer", "Alice");

        // when
        kit.click(locate(AjaxSubmitLink.class));

        // then
        tester.assertModelValue("order:customer", "Alice");
        tester.assertModelValue("search:customer", "Bob");
    }

    @ParameterizedTest
    @ValueSource(strings = {"click", "ajax", "helper"})
    @DisplayName("R3.7 a prepared form is checked again after another field becomes visible")
    void givenANewlyVisibleField_whenSubmittingItsPreparedForm_thenTheOtherInputIsProtected(String action) {
        // given
        var page = tester.startPage(FormActionsPage.class);
        var field = page.get("search:customer");
        field.setVisible(false);
        var search = kit.form("search");
        kit.form("order").set("customer", "Alice");
        field.setVisible(true);
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> {
            switch (action) {
                case "click" -> kit.click(locate(SubmitLink.class));
                case "ajax" -> kit.ajax(locate(AjaxSubmitLink.class), "click");
                case "helper" -> search.submit();
                default -> throw new IllegalArgumentException(action);
            }
        });

        // then
        assertRejected(failure, before, "order:customer", "search:customer");
        tester.assertModelValue("search:customer", "Bob");
    }

    @Test
    @DisplayName("R3.9 a form's synthetic Ajax submit marker cannot become a check group selection")
    void givenAnEmptyGroupNamedLikeItsForm_whenSubmittingByAjax_thenNoMarkerIsWritten() {
        // given
        var form = new Form<Void>("options");
        form.add(new CheckGroup<String>("options", new ArrayList<>()));
        form.add(new AjaxFormSubmitBehavior(form, "click") {});
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="options"><div wicket:id="options"></div></form>"""));
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> kit.ajax(locate(Form.class), "click"));

        // then
        assertRejected(failure, before, "options:options", "input \"options\"");
    }

    @Test
    @DisplayName("R3.9 a synthetic marker cannot overwrite another form's pending input")
    void givenAPendingNameMatchingAnAjaxAction_whenSubmittingByBehavior_thenThePendingInputIsProtected() {
        // given
        var page = new FormActionsPage();
        page.get("order:customer").replaceWith(new TextField<>("customer", Model.of("ACME")) {
            @Override
            public String getInputName() {
                return "refresh";
            }
        });
        tester.startPage(page);
        kit.form("order").set("customer", "Alice");
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> kit.ajax(locate(AjaxLink.class), "click"));

        // then
        assertRejected(failure, before, "refresh", "order:customer");
    }

    @Test
    @DisplayName("R3.9 the helper checks synthetic markers before writing combined Ajax input")
    void givenAFieldThatSubmitsByAjax_whenItsMarkerClashesWithAGroup_thenNoInputChanges() {
        // given
        var form = new Form<Void>("order");
        var field = new TextField<>("customer", Model.of("ACME")) {
            @Override
            public String getInputName() {
                return "name";
            }
        };
        field.add(new AjaxFormSubmitBehavior(form, "change") {});
        form.add(field, new CheckGroup<String>("options", new ArrayList<>()) {
            @Override
            public String getInputName() {
                return "customer";
            }
        });
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="order"><input wicket:id="customer"><div wicket:id="options"></div></form>"""));
        var helper = kit.form("order");
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> helper.setAndAjax("customer", "Alice", "change"));

        // then
        assertRejected(failure, before, "order:customer", "order:options");
    }

    CheckGroup<String> renderSubmittingGroup(List<String> selected) {
        var form = new Form<Void>("order");
        var group = new CheckGroup<>("options", new ArrayList<>(selected));
        group.add(new Check<>("gift", Model.of("gift")));
        group.add(new AjaxFormSubmitBehavior(form, "change") {});
        form.add(group);
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="order"><div wicket:id="options"><input wicket:id="gift" type="checkbox"></div></form>"""));
        return group;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.9 an empty check group cannot consume its own synthetic Ajax marker")
    void givenAnEmptyGroupSubmittingItself_whenFiringChange_thenNoMarkerIsWritten(boolean viaHelper) {
        // given
        var group = renderSubmittingGroup(List.of());
        var helper = viaHelper ? kit.form("order") : null;
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> {
            if (viaHelper) {
                helper.ajax("options", "change");
            } else {
                kit.ajax(locate(CheckGroup.class), "change");
            }
        });

        // then
        assertRejected(failure, before, "order:options", "input \"options\"");
        assertThat(group.getModelObject()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.9 an existing or serialized selection prevents a synthetic Ajax marker")
    void givenASelectedGroupSubmittingItself_whenFiringChange_thenTheSelectionIsUsed(boolean prepared) {
        // given
        var group = renderSubmittingGroup(prepared ? List.of() : List.of("gift"));
        if (prepared) {
            kit.form("order").chooseMultiple("options", "gift");
        }

        // when
        kit.ajax(locate(CheckGroup.class), "change");

        // then
        assertThat(group.getModelObject()).containsExactly("gift");
    }

    @Test
    @DisplayName("R3.9 a combined choice supplies its own input before the Ajax submission")
    void givenAnEmptyRadioGroupSubmittingItself_whenChoosingByAjax_thenTheNewSelectionIsUsed() {
        // given
        var form = new Form<Void>("order");
        var group = new RadioGroup<>("speed", Model.<String>of());
        group.add(new Radio<>("express", Model.of("express")));
        group.add(new AjaxFormSubmitBehavior(form, "change") {});
        form.add(group);
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="order"><div wicket:id="speed"><input wicket:id="express" type="radio"></div></form>"""));

        // when
        kit.form("order").chooseAndAjax("speed", "express", "change");

        // then
        assertThat(group.getModelObject()).isEqualTo("express");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.8 a later Ajax submit checks the selection left by the preceding update")
    void givenAnEmptyGroupWithTwoBehaviors_whenUpdatingThenSubmitting_thenTheNewSelectionDecides(
            boolean selectGift) {
        // given
        var calls = new ArrayList<String>();
        var form = new Form<Void>("order");
        var group = new CheckGroup<String>("options", new ArrayList<>());
        group.add(new Check<>("gift", Model.of("gift")));
        group.add(new AjaxFormChoiceComponentUpdatingBehavior() {
            @Override
            protected void onUpdate(AjaxRequestTarget target) {
                calls.add("update");
            }
        });
        group.add(new AjaxFormSubmitBehavior(form, "change") {
            @Override
            protected void onSubmit(AjaxRequestTarget target) {
                calls.add("submit");
            }
        });
        form.add(group);
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="order"><div wicket:id="options"><input wicket:id="gift" type="checkbox"></div></form>"""));
        var helper = kit.form("order");
        if (selectGift) {
            helper.chooseMultiple("options", "gift");
        }

        // when
        var failure = catchThrowable(() -> kit.ajax(locate(CheckGroup.class), "change"));

        // then
        if (selectGift) {
            assertThat(failure).isNull();
            assertThat(calls).containsExactly("update", "submit");
            assertThat(group.getModelObject()).containsExactly("gift");
        } else {
            assertThat(failure).isExactlyInstanceOf(AssertionError.class)
                .hasMessageContaining("order:options").hasMessageContaining("Ajax submit marker");
            assertThat(calls).containsExactly("update");
            assertThat(group.getModelObject()).isEmpty();
            assertThat(tester.getRequest().getPostParameters().getParameterNames()).isEmpty();
        }
    }

    /// AjaxLink adds its own click behavior on initialization. Attach the submit after it.
    FormActionsPage withSecondSubmit(FormActionsPage page, Model<Integer> calls) {
        var search = (Form<?>) page.get("search");
        page.get("refresh").replaceWith(new AjaxLink<Void>("refresh") {
            @Override
            protected void onInitialize() {
                super.onInitialize();
                add(new AjaxFormSubmitBehavior(search, "click") {
                    @Override
                    protected void onSubmit(AjaxRequestTarget target) {
                        calls.setObject(calls.getObject() + 1);
                    }
                });
            }

            @Override
            public void onClick(AjaxRequestTarget target) {
                calls.setObject(calls.getObject() + 1);
            }
        });
        return page;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.8 a later Ajax submit receives a fresh request and the target's own input")
    void givenAnOrdinaryClickFirst_whenSubmittingSearchSecond_thenItUsesItsOwnValues(boolean click) {
        // given
        var calls = Model.of(0);
        tester.startPage(withSecondSubmit(new FormActionsPage(), calls));
        kit.form("order").set("customer", "Alice");
        var link = locate(AjaxLink.class);

        // when
        if (click) {
            kit.click(link);
        } else {
            kit.ajax(link, "click");
        }

        // then
        assertThat(calls.getObject()).isEqualTo(2);
        tester.assertModelValue("search:customer", "Bob");
        tester.assertModelValue("order:customer", "ACME");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("R3.8 a later Ajax submit rechecks fields revealed by the first behavior")
    void givenAClickRevealingADuplicateInput_whenSubmittingSecond_thenOnlyTheClickRuns(boolean click) {
        // given
        var form = new Form<Void>("search");
        var customer = new TextField<>("customer", Model.of("Bob"));
        var alias = new TextField<>("alias", Model.of("Alice")) {
            @Override
            public String getInputName() {
                return "customer";
            }
        };
        form.add(customer, alias.setVisible(false));
        form.add(new AjaxLink<Void>("refresh") {
            @Override
            protected void onInitialize() {
                super.onInitialize();
                add(new AjaxFormSubmitBehavior(form, "click") {});
            }

            @Override
            public void onClick(AjaxRequestTarget target) {
                alias.setVisible(true);
            }
        });
        tester.startComponentInPage(form, Markup.of("""
            <form wicket:id="search"><input wicket:id="customer"><input wicket:id="alias">
              <a wicket:id="refresh">Refresh</a></form>"""));
        var link = locate(AjaxLink.class);

        // when
        var failure = catchThrowable(() -> {
            if (click) {
                kit.click(link);
            } else {
                kit.ajax(link, "click");
            }
        });

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessageContaining("search:customer").hasMessageContaining("search:alias");
        assertThat(alias.isVisible()).isTrue();
        assertThat(alias.getModelObject()).isEqualTo("Alice");
        assertThat(customer.getModelObject()).isEqualTo("Bob");
        assertThat(tester.getRequest().getPostParameters().getParameterNames()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"send", "refresh"})
    @DisplayName("R3.8 later submissions still check collisions inside the receiving form")
    void givenASubmitMarkerConflictInALaterBehavior_whenClicking_thenNoRequestIsSent(String name) {
        // given
        var calls = Model.of(0);
        var page = withSecondSubmit(new FormActionsPage(), calls);
        page.get("search:customer").replaceWith(new TextField<>("customer", Model.of("Bob")) {
            @Override
            public String getInputName() {
                return name;
            }
        });
        tester.startPage(page);
        var before = pendingInput();

        // when
        var failure = catchThrowable(() -> kit.click(locate(AjaxLink.class)));

        // then
        assertRejected(failure, before, "search:customer", name);
        assertThat(calls.getObject()).isZero();
    }
}
