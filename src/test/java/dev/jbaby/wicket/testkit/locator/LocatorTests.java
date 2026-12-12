package dev.jbaby.wicket.testkit.locator;

import static dev.jbaby.wicket.testkit.locator.Locator.byLabel;
import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import dev.jbaby.wicket.testkit.fixtures.Headline;
import dev.jbaby.wicket.testkit.fixtures.NoOpLink;
import dev.jbaby.wicket.testkit.fixtures.Order;
import dev.jbaby.wicket.testkit.fixtures.OrderFormPage;
import dev.jbaby.wicket.testkit.fixtures.ShopPage;
import dev.jbaby.wicket.testkit.fixtures.UserPanel;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.apache.wicket.Component;
import org.apache.wicket.MarkupContainer;
import org.apache.wicket.Page;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.CheckBox;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.repeater.RepeatingView;
import org.apache.wicket.model.CompoundPropertyModel;
import org.apache.wicket.model.IModel;
import org.apache.wicket.model.Model;
import org.apache.wicket.util.tester.WicketTester;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// Most tests search a rendered `ShopPage`, whose Javadoc shows its component tree.
class LocatorTests {

    WicketTester tester;
    Page page;

    @BeforeEach
    void renderShopPage() {
        tester = new WicketTester();
        tester.startPage(ShopPage.class);
        page = tester.getLastRenderedPage();
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    static List<String> paths(List<? extends Component> components) {
        return components.stream().map(Component::getPageRelativePath).toList();
    }

    /// The shop page's container with the id.
    MarkupContainer container(String id) {
        return (MarkupContainer) page.get(id);
    }

    /// Renders an `OrderFormPage`, whose Javadoc shows its component tree, and returns it.
    Page orderFormPage() {
        tester.startPage(OrderFormPage.class);
        return tester.getLastRenderedPage();
    }

    /// A model that fails when it is read, as an entity's may outside a database session.
    static IModel<String> failingModel() {
        return () -> {
            throw new IllegalStateException("this model must not be read");
        };
    }

    /// A value whose `toString` throws, as an entity's may outside a database session.
    record Exploding() implements Serializable {

        @Override
        public String toString() {
            throw new IllegalStateException("no session");
        }
    }

    /// A bean for a `CompoundPropertyModel`: it has a `name` property and nothing else.
    public static class Customer implements Serializable {

        private final String name;

        Customer(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }

    @Nested
    @DisplayName("R1 locate by type")
    class LocateByType {

        @Test
        @DisplayName("R1.1 a locator matches every component of its type, subtypes included")
        void givenTheShopPage_whenLocatingAllLabels_thenEveryLabelMatchesAndNothingElse() {
            // given
            var labels = locate(Label.class);

            // when
            var matches = paths(labels.all(page));

            // then
            assertThat(matches)
                .contains("title", "headline", "note", "closed:reason", "user:name",
                    "orders:0:customer", "table:1:customer")
                .doesNotContain("refresh", "user", "orders", "orders:0");
        }

        @Test
        @DisplayName("R1.1 a locator of a subtype matches only components of that subtype")
        void givenAHeadlineThatIsALabel_whenLocatingAllHeadlines_thenOnlyTheHeadlineMatches() {
            // given
            var headlines = locate(Headline.class);

            // when
            var matches = paths(headlines.all(page));

            // then
            assertThat(matches).containsExactly("headline");
        }

        @Test
        @DisplayName("R1.2 the root is not a candidate")
        void givenTheUserPanelAsRoot_whenLocatingUserPanels_thenTheRootItselfDoesNotMatch() {
            // given
            var user = container("user");

            // when
            var matches = locate(UserPanel.class).all(user);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R1.2 only the root's descendants are candidates")
        void givenTheUserPanelAsRoot_whenLocatingAllComponents_thenOnlyItsDescendantsMatch() {
            // given
            var user = container("user");

            // when
            var matches = paths(locate(Component.class).all(user));

            // then
            assertThat(matches).containsExactly("user:name");
        }

        @Test
        @DisplayName("R1.2 the page, as the root, is not a candidate either")
        void givenThePageAsRoot_whenLocatingPages_thenNothingMatches() {
            // given
            var pages = locate(Page.class);

            // when
            var matches = pages.all(page);

            // then
            assertThat(matches).isEmpty();
        }
    }

    @Nested
    @DisplayName("R2 refine by the component itself")
    class RefineByTheComponentItself {

        @Test
        @DisplayName("R2.1 withId matches only components with that wicket:id")
        void givenSixCustomerLabels_whenLocatingById_thenAllSixMatch() {
            // given
            var customers = locate(Label.class).withId("customer");

            // when
            var matches = paths(customers.all(page));

            // then
            assertThat(matches).containsExactly(
                "orders:0:customer", "orders:1:customer", "orders:2:customer",
                "table:1:customer", "table:2:customer", "table:3:customer");
        }

        @Test
        @DisplayName("R2.2 withModelObject matches only components whose model object equals the argument")
        void givenLabelsShowingACME_whenLocatingByThatModelObject_thenOnlyTheyMatch() {
            // given
            var acme = locate(Label.class).withModelObject("ACME");

            // when
            var matches = paths(acme.all(page));

            // then
            assertThat(matches).containsExactly(
                "user:name", "orders:0:customer", "orders:2:customer", "table:1:customer", "table:3:customer");
        }

        @Test
        @DisplayName("R2.2 withModelObject compares model objects of any type with equals")
        void givenALabelShowingTheNumber42_whenLocatingByThatNumber_thenOnlyItMatches() {
            // given
            var fortyTwo = locate(Label.class).withModelObject(42);

            // when
            var matches = paths(fortyTwo.all(page));

            // then
            assertThat(matches).containsExactly("orders:1:number");
        }

        @Test
        @DisplayName("R2.3 visible matches only components that are visible in hierarchy")
        void givenHiddenLabels_whenLocatingVisibleLabels_thenTheHiddenOnesDoNotMatch() {
            // given
            var visibleLabels = locate(Label.class).visible();

            // when
            var matches = paths(visibleLabels.all(page));

            // then
            assertThat(matches)
                .contains("title", "locked:hint", "orders:0:customer")
                .doesNotContain("note", "closed:reason");
        }

        @Test
        @DisplayName("R2.4 without visible, visible and invisible components match alike")
        void givenHiddenLabels_whenLocatingLabelsWithoutVisible_thenTheHiddenOnesMatchToo() {
            // given
            var labels = locate(Label.class);

            // when
            var matches = paths(labels.all(page));

            // then
            assertThat(matches).contains("title", "note", "closed:reason");
        }

        @Test
        @DisplayName("R2.5 enabled matches only components that are enabled in hierarchy")
        void givenThreeLinksTwoOfThemDisabled_whenLocatingEnabledLinks_thenOnlyTheEnabledOneMatches() {
            // given
            var enabledLinks = locate(NoOpLink.class).enabled();

            // when
            var matches = paths(enabledLinks.all(page));

            // then
            assertThat(matches).containsExactly("refresh");
        }

        @Test
        @DisplayName("R2.6 matching matches only components that the predicate accepts")
        void givenAPredicate_whenLocatingWithIt_thenOnlyTheComponentsItAcceptsMatch() {
            // given
            var startsWithH = locate(Label.class)
                .matching(label -> label.getDefaultModelObjectAsString().startsWith("H"), "starts with H");

            // when
            var matches = paths(startsWithH.all(page));

            // then
            assertThat(matches).containsExactly("closed:reason");
        }

        @Test
        @DisplayName("R2.7 a component whose model object cannot be read does not match withModelObject")
        void givenAComponentWhoseModelObjectCannotBeRead_whenLocatingByModelObject_thenItDoesNotMatch() {
            // given
            var root = new WebMarkupContainer("root", new CompoundPropertyModel<>(new Customer("ACME")));
            root.add(new Label("name"));
            root.add(new WebMarkupContainer("box"));

            // when
            var matches = paths(locate(Component.class).withModelObject("ACME").all(root));

            // then
            assertThat(matches).containsExactly("name");
        }

        @Test
        @DisplayName("R2.8 withModelObject(null) matches only components whose model object is null")
        void givenAContainerWithoutModelObject_whenLocatingByNullModelObject_thenItMatches() {
            // given
            var closedWithoutModelObject = locate(WebMarkupContainer.class).withId("closed").withModelObject(null);

            // when
            var matches = paths(closedWithoutModelObject.all(page));

            // then
            assertThat(matches).containsExactly("closed");
        }

        @Test
        @DisplayName("R2.8 withModelObject(null) matches no component whose model object isn't null")
        void givenLabelsThatAllShowSomething_whenLocatingByNullModelObject_thenNoneMatches() {
            // given
            var labelsWithoutModelObject = locate(Label.class).withModelObject(null);

            // when
            var matches = labelsWithoutModelObject.all(page);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R2.8 withModelObject(null) is described as model object null")
        void givenANullModelObject_whenDescribingTheLocator_thenItSaysNull() {
            // given
            var labelsWithoutModelObject = locate(Label.class).withModelObject(null);

            // when
            var description = labelsWithoutModelObject.toString();

            // then
            assertThat(description).isEqualTo("a Label with model object null");
        }

        @Test
        @DisplayName("R2.9 withLabel matches only components whose label equals the text")
        void givenAFieldLabelledCustomer_whenLocatingByThatLabel_thenItMatches() {
            // given
            var formPage = orderFormPage();

            // when
            var matches = paths(locate(TextField.class).withLabel("Customer").all(formPage));

            // then
            assertThat(matches).containsExactly("order:customer");
        }

        @Test
        @DisplayName("R2.9 a plain <label wicket:for> sets no label")
        void givenAFieldWithAPlainHtmlLabel_whenLocatingByItsText_thenItDoesNotMatch() {
            // given
            var formPage = orderFormPage();

            // when
            var matches = locate(DropDownChoice.class).withLabel("Country").all(formPage);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R2.9 a Label has no label")
        void givenALabelShowingShop_whenLocatingByLabelShop_thenItDoesNotMatch() {
            // given
            var labelledShop = locate(Label.class).withLabel("Shop");

            // when
            var matches = labelledShop.all(page);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R2.10 a <wicket:label> spread over lines is compared with its whitespace as single spaces")
        void givenALabelSpreadOverLines_whenLocatingByItsTextOnOneLine_thenItMatches() {
            // given
            var formPage = orderFormPage();

            // when
            var matches = paths(locate(TextField.class).withLabel("Search term").all(formPage));

            // then
            assertThat(matches).containsExactly("search:query");
        }

        @Test
        @DisplayName("R2.10 the text to look for is compared with its whitespace normalized too")
        void givenATextWithExtraWhitespace_whenLocatingByLabel_thenTheWhitespaceDoesNotCount() {
            // given
            var formPage = orderFormPage();

            // when
            var matches = paths(locate(TextField.class).withLabel(" Search\t term\n").all(formPage));

            // then
            assertThat(matches).containsExactly("search:query");
        }

        @Test
        @DisplayName("R2.10 whitespace counts as one space, not as none")
        void givenATextWithoutTheSpace_whenLocatingByLabel_thenNothingMatches() {
            // given
            var formPage = orderFormPage();

            // when
            var matches = locate(TextField.class).withLabel("Searchterm").all(formPage);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R2.10 a non-breaking space counts as a space")
        void givenALabelWithANonBreakingSpace_whenLocatingByItWithASpace_thenItMatches() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("first").setLabel(Model.of("First name")));

            // when
            var matches = paths(locate(TextField.class).withLabel("First name").all(root));

            // then
            assertThat(matches).containsExactly("first");
        }

        @Test
        @DisplayName("R2.11 a component whose label cannot be read does not match withLabel")
        void givenAFieldWhoseLabelCannotBeRead_whenLocatingByLabel_thenOnlyTheOtherFieldMatches() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("broken").setLabel(failingModel()));
            root.add(new TextField<String>("customer").setLabel(Model.of("Customer")));

            // when
            var matches = paths(locate(TextField.class).withLabel("Customer").all(root));

            // then
            assertThat(matches).containsExactly("customer");
        }

        @Test
        @DisplayName("R2.12 withModelObject with a type and a predicate matches only components whose model object passes")
        void givenRowsOfOrders_whenLocatingByAnOrderPredicate_thenTheRowsOfThatOrderMatch() {
            // given
            var order42 = locate(Component.class).withModelObject(Order.class, order -> order.id() == 42, "has id 42");

            // when
            var matches = paths(order42.all(page));

            // then
            assertThat(matches).containsExactly("orders:1", "table:2");
        }

        @Test
        @DisplayName("R2.12 withModelObject with a type and a predicate skips model objects of other types")
        void givenLabelsShowingTextsAndNumbers_whenLocatingByANumberPredicate_thenOnlyTheNumbersAboveMatch() {
            // given
            var aboveFortyOne = locate(Label.class).withModelObject(Integer.class, number -> number > 41, "is above 41");

            // when
            var matches = paths(aboveFortyOne.all(page));

            // then
            assertThat(matches).containsExactly("orders:1:number", "orders:2:number");
        }

        @Test
        @DisplayName("R2.13 a label is read as text, without markup tags and with character entities decoded")
        void givenALabelWithMarkupAndEntities_whenLocatingByItsText_thenItMatches() {
            // given
            var formPage = orderFormPage();

            // when
            var matches = paths(locate(CheckBox.class).withLabel("Terms & conditions").all(formPage));

            // then
            assertThat(matches)
                .as("<wicket:label>Terms &amp; <b>conditions</b></wicket:label>")
                .containsExactly("search:terms");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "Search <!-- internal note --> term",
            "Search <!-- a > b\n<b>hidden</b> --> term",
            "Search <b @click=\"toggle\">term</b>",
            "Search <b [title]=\"a > b\">term</b>",
            "Search <b (change)='toggle()' [(ngModel)]='query'>term</b>",
            "Search <b data-id=term class='field' hidden>term</b>"
        })
        @DisplayName("R2.13 label text omits comments and tags with framework attributes")
        void givenMarkupInALabel_whenLocatingByItsText_thenTheFieldMatches(String markup) {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("query").setLabel(Model.of(markup)));

            // when
            var matches = paths(locate(TextField.class).withLabel("Search term").all(root));

            // then
            assertThat(matches).containsExactly("query");
        }

        @Test
        @DisplayName("R2.13 a plain-text label is compared as it is written")
        void givenAPlainTextLabelWithAngleBrackets_whenLocatingByIt_thenItMatches() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("age").setLabel(Model.of("Age < 18 or > 65")));

            // when
            var matches = paths(locate(TextField.class).withLabel("Age < 18 or > 65").all(root));

            // then
            assertThat(matches).containsExactly("age");
        }

        @ParameterizedTest
        @ValueSource(strings = {"&#x1F600;", "&#X1f600;", "&#128512;", "&#000128512;"})
        @DisplayName("R2.13 decimal and hexadecimal references can name supplementary Unicode characters")
        void givenASupplementaryCharacterReference_whenLocatingByText_thenTheWholeCharacterMatches(String entity) {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("query").setLabel(Model.of("A&amp;B <b>" + entity + "</b>")));

            // when
            var found = locate(TextField.class).withLabel("A&B 😀").all(root);

            // then
            assertThat(paths(found)).containsExactly("query");
        }

        @Test
        @DisplayName("R2.13 label references decode only once and out-of-range values stay literal")
        void givenEscapedAndInvalidReferences_whenDecodingText_thenTheyStayLiteral() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("query").setLabel(
                Model.of("&amp;#x1F600; &amp; &#x110000; &#999999999999999999999;")));

            // when
            var found = locate(TextField.class).withLabel("&#x1F600; & &#x110000; &#999999999999999999999;").all(root);

            // then
            assertThat(paths(found)).containsExactly("query");
        }

        @Test
        @DisplayName("R2.13 comparison signs do not turn plain text into a tag")
        void givenAComparisonInALabel_whenLocatingWithoutIt_thenNothingMatches() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("age").setLabel(Model.of("Age < 18 or > 65")));

            // when
            var matches = locate(TextField.class).withLabel("Age 65").all(root);

            // then
            assertThat(matches).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"<x + 1 and >0", "<x - y and >0", "<x && y >0", "<x * y and >0"})
        @DisplayName("R2.13 comparison expressions with operators are not markup attributes")
        void givenAnExpressionInALabel_whenMatchingItsText_thenTheExpressionIsPreserved(String expression) {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("offset").setLabel(Model.of("<b>Offset</b> " + expression)));

            // when
            var full = byLabel("Offset " + expression).all(root);
            var shortened = byLabel("Offset 0").all(root);

            // then
            assertThat(paths(full)).containsExactly("offset");
            assertThat(shortened).isEmpty();
        }

        @Test
        @DisplayName("R2.13 formatted labels keep comparison signs in their text")
        void givenATagWithAQuotedAngleBracket_whenLocatingByText_thenOnlyMarkupIsRemoved() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<String>("age").setLabel(Model.of("<b title=\"x > y\">Age</b> < 18 or &gt; 65")));

            // when
            var matches = paths(locate(TextField.class).withLabel("Age < 18 or > 65").all(root));

            // then
            assertThat(matches).containsExactly("age");
        }

        @Test
        @DisplayName("R2.15 byLabel matches a form component by its markup label and can be refined")
        void givenAFormattedLabel_whenLocatingByLabel_thenTheFieldMatches() {
            // given
            var formPage = orderFormPage();

            // when
            var field = byLabel("Terms & conditions").visible().one(formPage);

            // then
            assertThat(field).isSameAs(formPage.get("search:terms"));
        }

        @Test
        @DisplayName("R2.15 byLabel retains the form component type and reports ambiguity")
        void givenTwoCustomerFields_whenLocatingByLabel_thenTheFailureNamesBoth() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<>("first").setLabel(Model.of("Customer")));
            root.add(new TextField<>("second").setLabel(Model.of("Customer")));

            // when
            var failure = catchThrowable(() -> byLabel("Customer").one(root));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class)
                .hasMessageContaining("FormComponent").hasMessageContaining("Customer")
                .hasMessageContaining("first").hasMessageContaining("second");
        }

        @Test
        @DisplayName("R2.14 a primitive type given to withModelObject stands for its wrapper type")
        void givenThePrimitiveTypeInt_whenLocatingByModelObject_thenIntegersMatch() {
            // given
            var aboveFortyOne = locate(Label.class).withModelObject(int.class, number -> number > 41, "is above 41");

            // when
            var matches = paths(aboveFortyOne.all(page));

            // then
            assertThat(matches).containsExactly("orders:1:number", "orders:2:number");
        }

        @Test
        @DisplayName("R2.14 a primitive type given to withModelObject is described as its wrapper type")
        void givenThePrimitiveTypeInt_whenDescribingTheLocator_thenItSaysInteger() {
            // given
            var aboveFortyOne = locate(Label.class).withModelObject(int.class, number -> number > 41, "is above 41");

            // when
            var description = aboveFortyOne.toString();

            // then
            assertThat(description).isEqualTo("a Label whose model object is an Integer that is above 41");
        }

        @Test
        @DisplayName("R2.14 a primitive type given to inRowOf stands for its wrapper type")
        void givenThePrimitiveTypeInt_whenLocatingInRowOf_thenRowsOfIntegersMatch() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new ListItem<>(0, Model.of(7)).add(new Label("seven", "7")));

            // when
            var matches = paths(locate(Label.class).inRowOf(int.class, number -> number == 7, "is 7").all(root));

            // then
            assertThat(matches).containsExactly("0:seven");
        }
    }

    @Nested
    @DisplayName("R3 refine by position")
    class RefineByPosition {

        @Test
        @DisplayName("R3.1 inside matches only components with an ancestor that the other locator matches")
        void givenALabelInsideTheUserPanel_whenLocatingLabelsInsideUserPanels_thenOnlyItMatches() {
            // given
            var insideUserPanel = locate(Label.class).inside(locate(UserPanel.class));

            // when
            var matches = paths(insideUserPanel.all(page));

            // then
            assertThat(matches).containsExactly("user:name");
        }

        @Test
        @DisplayName("R3.1 the ancestor locator can have criteria of its own")
        void givenAContainerWithId_whenLocatingLabelsInsideIt_thenOnlyItsLabelMatches() {
            // given
            var insideLocked = locate(Label.class).inside(locate(WebMarkupContainer.class).withId("locked"));

            // when
            var matches = paths(insideLocked.all(page));

            // then
            assertThat(matches).containsExactly("locked:hint");
        }

        @Test
        @DisplayName("R3.1 a component is not its own ancestor")
        void givenOneUserPanel_whenLocatingUserPanelsInsideUserPanels_thenNothingMatches() {
            // given
            var nested = locate(UserPanel.class).inside(locate(UserPanel.class));

            // when
            var matches = nested.all(page);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R3.1 the ancestor can be the root")
        void givenTheUserPanelAsRoot_whenLocatingLabelsInsideUserPanels_thenItsLabelMatches() {
            // given
            var user = container("user");

            // when
            var matches = paths(locate(Label.class).inside(locate(UserPanel.class)).all(user));

            // then
            assertThat(matches).containsExactly("user:name");
        }

        @Test
        @DisplayName("R3.1 the ancestor can be above the root")
        void givenAContainerAsRoot_whenLocatingLabelsInsideThePage_thenItsLabelMatches() {
            // given
            var closed = container("closed");

            // when
            var matches = paths(locate(Label.class).inside(locate(ShopPage.class)).all(closed));

            // then
            assertThat(matches).containsExactly("closed:reason");
        }

        @Test
        @DisplayName("R3.2 inRowOf matches only components inside a ListView row whose model object equals the argument")
        void givenAListViewOfOrders_whenLocatingInTheRowOfOneOrder_thenOnlyThatRowsLabelsMatch() {
            // given
            var inRowOf42 = locate(Label.class).inRowOf(Order.GLOBEX_42);

            // when
            var matches = paths(inRowOf42.all(page));

            // then
            assertThat(matches)
                .filteredOn(path -> path.startsWith("orders:"))
                .containsExactly("orders:1:customer", "orders:1:number");
        }

        @Test
        @DisplayName("R3.2 a RepeatingView child is no row")
        void givenARepeatingViewChildWithTheModelObject_whenLocatingInRowOfIt_thenNothingMatches() {
            // given
            var root = new WebMarkupContainer("root", new CompoundPropertyModel<>(new Customer("ACME")));
            var view = new RepeatingView("view");
            view.add(new WebMarkupContainer("name").add(new Label("label", "text")));
            root.add(view);

            // when
            var matches = locate(Label.class).inRowOf("ACME").all(root);

            // then
            assertThat(matches)
                .as("a CompoundPropertyModel gives the child the model object, but it is no row")
                .isEmpty();
        }

        @Test
        @DisplayName("R3.3 inRowOf matches only components inside a RefreshingView row whose model object equals the argument")
        void givenADataViewOfOrders_whenLocatingInTheRowOfOneOrder_thenOnlyThatRowsLabelMatches() {
            // given
            var inRowOf42 = locate(Label.class).inRowOf(Order.GLOBEX_42);

            // when
            var matches = paths(inRowOf42.all(page));

            // then
            assertThat(matches).filteredOn(path -> path.startsWith("table:")).containsExactly("table:2:customer");
        }

        @Test
        @DisplayName("R3.4 inRowOf with a type and a predicate matches only components in a row whose element passes")
        void givenRowsOfOrders_whenLocatingInTheRowOfAnOrderPredicate_thenThoseRowsLabelsMatch() {
            // given
            var customerOf42 = locate(Label.class).withId("customer")
                .inRowOf(Order.class, order -> order.id() == 42, "has id 42");

            // when
            var matches = paths(customerOf42.all(page));

            // then
            assertThat(matches).containsExactly("orders:1:customer", "table:2:customer");
        }

        @Test
        @DisplayName("R3.4 inRowOf with a type matches no row whose element is of another type")
        void givenRowsOfOrders_whenLocatingInTheRowOfAString_thenNothingMatches() {
            // given
            var inRowOfAString = locate(Label.class).inRowOf(String.class, element -> true, "is anything");

            // when
            var matches = inRowOfAString.all(page);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R3.6 a row whose model object cannot be read does not match inRowOf")
        void givenARowWhoseModelObjectCannotBeRead_whenLocatingInRowOfAnOrder_thenOnlyTheOtherRowMatches() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new ListItem<>(0, failingModel()).add(new Label("customer", "ACME")));
            root.add(new ListItem<>(1, Model.of(Order.ACME_41)).add(new Label("customer", "ACME")));

            // when
            var matches = paths(locate(Label.class).inRowOf(Order.ACME_41).all(root));

            // then
            assertThat(matches).containsExactly("1:customer");
        }

        @Test
        @DisplayName("R3.6 a row whose model object cannot be read does not match inRowOf with a predicate")
        void givenARowWhoseModelObjectCannotBeRead_whenLocatingInRowOfAnyOrder_thenOnlyTheOtherRowMatches() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new ListItem<>(0, failingModel()).add(new Label("customer", "ACME")));
            root.add(new ListItem<>(1, Model.of(Order.ACME_41)).add(new Label("customer", "ACME")));

            // when
            var matches = paths(locate(Label.class).inRowOf(Order.class, order -> true, "is any order").all(root));

            // then
            assertThat(matches).containsExactly("1:customer");
        }
    }

    @Nested
    @DisplayName("R4 combine refinements")
    class CombineRefinements {

        @Test
        @DisplayName("R4.1 a locator matches only components that meet all its criteria")
        void givenAnIdAndAModelObject_whenLocating_thenOnlyComponentsWithBothMatch() {
            // given
            var acmeCustomers = locate(Label.class).withId("customer").withModelObject("ACME");

            // when
            var matches = paths(acmeCustomers.all(page));

            // then
            assertThat(matches)
                .containsExactly("orders:0:customer", "orders:2:customer", "table:1:customer", "table:3:customer");
        }

        @Test
        @DisplayName("R4.1 criteria that contradict each other match nothing")
        void givenTwoDifferentIds_whenLocating_thenNothingMatches() {
            // given
            var both = locate(Label.class).withId("customer").withId("number");

            // when
            var matches = both.all(page);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R4.2 refining leaves the original locator unchanged")
        void givenALocatorOfAllLabels_whenRefiningItById_thenTheOriginalStillMatchesAllLabels() {
            // given
            var labels = locate(Label.class);
            var before = paths(labels.all(page));

            // when
            var title = labels.withId("title");
            var refinedMatches = paths(title.all(page));
            var originalMatches = paths(labels.all(page));

            // then
            assertThat(refinedMatches).containsExactly("title");
            assertThat(originalMatches).containsExactlyElementsOf(before);
            assertThat(labels).hasToString("a Label");
        }

        @Test
        @DisplayName("R4.2 naming leaves the original locator unchanged")
        void givenALocator_whenNamingIt_thenTheOriginalKeepsItsDescription() {
            // given
            var title = locate(Label.class).withId("title");

            // when
            var named = title.named("the title");

            // then
            assertThat(named).hasToString("the title, a Label with id \"title\"");
            assertThat(title).hasToString("a Label with id \"title\"");
        }

        static Stream<Arguments> callsWithNull() {
            var labels = locate(Label.class);
            return Stream.of(
                arguments(named("locate(null)", (ThrowingCallable) () -> locate(null)), "type"),
                arguments(named("withId(null)", (ThrowingCallable) () -> labels.withId(null)), "id"),
                arguments(named("byLabel(null)", (ThrowingCallable) () -> byLabel(null)), "text"),
                arguments(named("withLabel(null)", (ThrowingCallable) () -> labels.withLabel(null)), "text"),
                arguments(named("named(null)", (ThrowingCallable) () -> labels.named(null)), "name"),
                arguments(named("withModelObject(null, predicate, description)",
                    (ThrowingCallable) () -> labels.withModelObject(null, object -> true, "is anything")),
                    "modelObjectType"),
                arguments(named("withModelObject(type, null, description)",
                    (ThrowingCallable) () -> labels.withModelObject(Order.class, null, "is anything")), "predicate"),
                arguments(named("withModelObject(type, predicate, null)",
                    (ThrowingCallable) () -> labels.withModelObject(Order.class, order -> true, null)), "description"),
                arguments(named("inside(null)", (ThrowingCallable) () -> labels.inside(null)), "ancestor"),
                arguments(named("inRowOf(null)", (ThrowingCallable) () -> labels.inRowOf(null)), "element"),
                arguments(named("inRowOf(null, predicate, description)",
                    (ThrowingCallable) () -> labels.inRowOf(null, element -> true, "is anything")), "elementType"),
                arguments(named("inRowOf(type, null, description)",
                    (ThrowingCallable) () -> labels.inRowOf(Order.class, null, "is anything")), "predicate"),
                arguments(named("inRowOf(type, predicate, null)",
                    (ThrowingCallable) () -> labels.inRowOf(Order.class, order -> true, null)), "description"),
                arguments(named("matching(null, description)",
                    (ThrowingCallable) () -> labels.matching(null, "is bold")), "predicate"),
                arguments(named("matching(predicate, null)",
                    (ThrowingCallable) () -> labels.matching(label -> true, null)), "description"),
                arguments(named("one(null)", (ThrowingCallable) () -> labels.one(null)), "root"),
                arguments(named("all(null)", (ThrowingCallable) () -> labels.all(null)), "root"),
                arguments(named("existsIn(null)", (ThrowingCallable) () -> labels.existsIn(null)), "root"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("callsWithNull")
        @DisplayName("R4.3 a null argument throws a NullPointerException that names the parameter")
        void givenANullArgument_whenCalling_thenANullPointerExceptionNamesTheParameter(ThrowingCallable call,
                String parameter) {
            // given
            var nullArgument = call;

            // when
            var failure = catchThrowable(nullArgument);

            // then
            assertThat(failure).isInstanceOf(NullPointerException.class).hasMessageContaining(parameter);
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        @DisplayName("R4.4 matching sees only the requested model object in either refinement order")
        void givenMixedModelTypes_whenCombiningMatchingAndModelEquality_thenThePredicateSeesOnlyNumbers(
                boolean matchingFirst) {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new Label("title", "Orders"), new Label("quantity", 3));
            Predicate<Label> positive = label -> (Integer) label.getDefaultModelObject() > 0;
            var labels = locate(Label.class);
            var locator = matchingFirst
                ? labels.matching(positive, "is positive").withModelObject(3)
                : labels.withModelObject(3).matching(positive, "is positive");

            // when
            var result = locator.one(root);

            // then
            assertThat(result.getId()).isEqualTo("quantity");
        }

        @Test
        @DisplayName("R4.4 matching predicates keep their order and stop at the first rejection")
        void givenMultiplePredicates_whenTheSecondRejects_thenTheThirdIsNeverCalled() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new Label("quantity", 3));
            var checked = new ArrayList<String>();
            var locator = locate(Label.class)
                .matching(c -> checked.add("first"), "passes the first check")
                .matching(c -> !checked.add("second"), "fails the second check")
                .matching(c -> checked.add("third"), "passes the third check");

            // when
            var found = locator.existsIn(root);

            // then
            assertThat(found).isFalse();
            assertThat(checked).containsExactly("first", "second");
        }

        @Test
        @DisplayName("R4.4 model predicates follow labels and equality, even while explaining a failure")
        void givenUnrelatedFields_whenLocatingByModelPredicateFirst_thenOnlyMatchingValuesAreTested() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new TextField<>("other", Model.of(3)).setLabel(Model.of("Other")));
            root.add(new TextField<>("quantity", Model.of(4)).setLabel(Model.of("Quantity")));
            var checked = new ArrayList<Integer>();
            var locator = locate(TextField.class).withModelObject(Integer.class, checked::add, "is recorded")
                .withModelObject(3).withLabel("Quantity");

            // when
            var failure = catchThrowable(() -> locator.one(root));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
            assertThat(checked).isEmpty();
        }

        @Test
        @DisplayName("R4.4 row predicates skip components with the wrong type or id even in diagnostics")
        void givenOtherChildrenInARow_whenLocatingByRowPredicateFirst_thenThePredicateIsSkipped() {
            // given
            var root = new WebMarkupContainer("root");
            var row = new ListItem<>(0, Model.of(42));
            row.add(new Label("title", "Orders"), new WebMarkupContainer("quantity"));
            root.add(row);
            var checked = new ArrayList<Integer>();
            var locator = locate(Label.class).inRowOf(Integer.class, checked::add, "is recorded").withId("quantity");

            // when
            var failure = catchThrowable(() -> locator.one(root));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
            assertThat(checked).isEmpty();
        }

        @Test
        @DisplayName("R4.4 a model object is read only once the other criteria are met, whatever order they were given in")
        void givenOtherComponentsWhoseModelsFail_whenLocatingByModelObjectGivenBeforeTheId_thenTheMatchIsFound() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new WebMarkupContainer("broken", failingModel()));
            root.add(new Label("brokenLabel", failingModel()));
            root.add(new Label("customer", "ACME"));

            // when
            var matches = paths(locate(Label.class).withModelObject("ACME").withId("customer").all(root));

            // then
            assertThat(matches).containsExactly("customer");
        }

        @Test
        @DisplayName("R4.4 a model object predicate is applied only once the other criteria are met")
        void givenOtherComponentsWhoseModelsFail_whenLocatingByAModelObjectPredicateGivenFirst_thenTheMatchIsFound() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new WebMarkupContainer("broken", failingModel()));
            root.add(new Label("brokenLabel", failingModel()));
            root.add(new Label("customer", "ACME"));

            // when
            var matches = paths(locate(Label.class).withModelObject(String.class, "ACME"::equals, "is ACME")
                .withId("customer").all(root));

            // then
            assertThat(matches).containsExactly("customer");
        }

        @Test
        @DisplayName("R4.4 a predicate given first is applied only to components that meet the other criteria")
        void givenAPredicateBeforeTheId_whenLocating_thenOnlyTheComponentWithTheIdIsChecked() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new Label("title", "Orders"));
            root.add(new Label("customer", "ACME"));
            var checked = new ArrayList<Component>();
            var recorded = locate(Label.class).matching(checked::add, "is recorded").withId("customer");

            // when
            recorded.all(root);

            // then
            assertThat(paths(checked)).containsExactly("customer");
        }

        @Test
        @DisplayName("R4.4 once the model object missed, the predicate is not applied, not even for the failure message")
        void givenAModelObjectThatMisses_whenLocatingOne_thenThePredicateIsNeverApplied() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new Label("customer", "ACME"));
            var checked = new ArrayList<Component>();
            var globex = locate(Label.class).withId("customer").withModelObject("Globex")
                .matching(checked::add, "is recorded");

            // when
            var failure = catchThrowable(() -> globex.one(root));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
            assertThat(checked).isEmpty();
        }

        @Test
        @DisplayName("R4.4 the label of a component of another type is not read")
        void givenAFieldWithALabel_whenLocatingLabelsByLabel_thenTheFieldsLabelIsNotRead() {
            // given
            var root = new WebMarkupContainer("root");
            var labelReads = new ArrayList<String>();
            IModel<String> recordedLabel = () -> {
                labelReads.add("read");
                return "Customer";
            };
            root.add(new TextField<String>("field").setLabel(recordedLabel));
            var labels = locate(Label.class).withLabel("Customer");

            // when
            var failure = catchThrowable(() -> labels.one(root));

            // then
            assertThat(failure).isInstanceOf(AssertionError.class);
            assertThat(labelReads).isEmpty();
        }

        static Stream<Arguments> callsWithABlankDescription() {
            var labels = locate(Label.class);
            return Stream.of(
                arguments(named("matching with an empty description",
                    (ThrowingCallable) () -> labels.matching(label -> true, ""))),
                arguments(named("matching with a blank description",
                    (ThrowingCallable) () -> labels.matching(label -> true, "  "))),
                arguments(named("inRowOf with a blank description",
                    (ThrowingCallable) () -> labels.inRowOf(Order.class, order -> true, " "))),
                arguments(named("withModelObject with a blank description",
                    (ThrowingCallable) () -> labels.withModelObject(Order.class, order -> true, " "))));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("callsWithABlankDescription")
        @DisplayName("R4.5 matching, inRowOf or withModelObject with a blank description throws an IllegalArgumentException")
        void givenABlankDescription_whenRefining_thenAnIllegalArgumentExceptionIsThrown(ThrowingCallable call) {
            // given
            var blankDescription = call;

            // when
            var failure = catchThrowable(blankDescription);

            // then
            assertThat(failure).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("R5 resolve")
    class Resolve {

        @Test
        @DisplayName("R5.1 one returns the component when exactly one matches")
        void givenOneTitle_whenLocatingOne_thenItIsReturned() {
            // given
            var title = locate(Label.class).withId("title");

            // when
            Label located = title.one(page);

            // then
            assertThat(located).isSameAs(page.get("title"));
        }

        @Test
        @DisplayName("R5.2 one throws an AssertionError when nothing matches")
        void givenNoMatch_whenLocatingOne_thenAnAssertionErrorIsThrown() {
            // given
            var missing = locate(Label.class).withId("missing");

            // when
            var failure = catchThrowable(() -> missing.one(page));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.3 one throws an AssertionError when several components match")
        void givenSeveralMatches_whenLocatingOne_thenAnAssertionErrorIsThrown() {
            // given
            var customers = locate(Label.class).withId("customer");

            // when
            var failure = catchThrowable(() -> customers.one(page));

            // then
            assertThat(failure).isExactlyInstanceOf(AssertionError.class);
        }

        @Test
        @DisplayName("R5.4 all returns every match in tree order")
        void givenTheShopPage_whenLocatingAllComponents_thenTheyComeInTreeOrder() {
            // given
            var everyComponent = locate(Component.class);

            // when
            var matches = paths(everyComponent.all(page));

            // then
            assertThat(matches).startsWith(
                "title", "headline", "note", "closed", "closed:reason",
                "locked", "locked:hint", "locked:unlock", "refresh");
        }

        @Test
        @DisplayName("R5.4 all returns an empty list when nothing matches")
        void givenNoMatch_whenLocatingAll_thenTheListIsEmpty() {
            // given
            var missing = locate(Label.class).withId("missing");

            // when
            var matches = missing.all(page);

            // then
            assertThat(matches).isEmpty();
        }

        @Test
        @DisplayName("R5.5 existsIn is true when several components match")
        void givenSeveralMatches_whenCheckingExistence_thenItIsTrue() {
            // given
            var customers = locate(Label.class).withId("customer");

            // when
            var exists = customers.existsIn(page);

            // then
            assertThat(exists).isTrue();
        }

        @Test
        @DisplayName("R5.5 existsIn is true when one component matches")
        void givenOneMatch_whenCheckingExistence_thenItIsTrue() {
            // given
            var title = locate(Label.class).withId("title");

            // when
            var exists = title.existsIn(page);

            // then
            assertThat(exists).isTrue();
        }

        @Test
        @DisplayName("R5.5 existsIn is false when nothing matches")
        void givenNoMatch_whenCheckingExistence_thenItIsFalse() {
            // given
            var missing = locate(Label.class).withId("missing");

            // when
            var exists = missing.existsIn(page);

            // then
            assertThat(exists).isFalse();
        }
    }

    @Nested
    @DisplayName("R6 describe")
    class Describe {

        static Stream<Arguments> typesAndDescriptions() {
            return Stream.of(
                arguments(named("a type starting with a consonant", Label.class), "a Label"),
                arguments(named("a type starting with a vowel", AjaxLink.class), "an AjaxLink"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("typesAndDescriptions")
        @DisplayName("R6.1 a locator describes itself with a or an and the class name of its type")
        void givenAType_whenDescribingItsLocator_thenTheDescriptionIsTheArticleAndTheClassName(
                Class<? extends Component> type, String expected) {
            // given
            var locator = locate(type);

            // when
            var description = locator.toString();

            // then
            assertThat(description).isEqualTo(expected);
        }

        @Test
        @DisplayName("R6.1 a locator of an anonymous class describes itself by its named superclass")
        void givenAnAnonymousLabelClass_whenDescribingItsLocator_thenItIsDescribedAsALabel() {
            // given
            var anonymousLabel = new Label("anonymous") {
            };

            // when
            var description = locate(anonymousLabel.getClass()).toString();

            // then
            assertThat(description).isEqualTo("a Label");
        }

        static Stream<Arguments> refinementsAndDescriptions() {
            return Stream.of(
                arguments(named("every refinement, given in reverse order", locate(Label.class)
                        .inRowOf(Order.GLOBEX_42)
                        .inside(locate(UserPanel.class).withId("user"))
                        .matching(label -> true, "is bold")
                        .withModelObject("ACME")
                        .withId("customer")
                        .enabled()
                        .visible()),
                    "a visible, enabled Label with id \"customer\" with model object \"ACME\" that is bold"
                        + " inside an UserPanel with id \"user\" in the row of Order[id=42, customer=Globex]"),
                arguments(named("visible alone", locate(Label.class).visible()), "a visible Label"),
                arguments(named("enabled alone", locate(NoOpLink.class).enabled()), "an enabled NoOpLink"),
                arguments(named("two predicates", locate(Label.class)
                        .matching(label -> true, "is bold").matching(label -> true, "is short")),
                    "a Label that is bold and is short"),
                arguments(named("inRowOf with a predicate", locate(Label.class)
                        .inRowOf(Order.class, order -> order.id() == 42, "has id 42")),
                    "a Label in the row of an Order that has id 42"),
                arguments(named("label and model object predicate", locate(TextField.class)
                        .withModelObject(Order.class, order -> order.id() == 42, "has id 42")
                        .withLabel("Customer")
                        .withId("customer")),
                    "a TextField with id \"customer\" with label \"Customer\" whose model object is an Order"
                        + " that has id 42"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("refinementsAndDescriptions")
        @DisplayName("R6.2 refinements appear in the table's order, whatever order they were given in")
        void givenRefinements_whenDescribingTheLocator_thenTheyAppearInTheTablesOrder(Locator<?> locator,
                String expected) {
            // given
            var refined = locator;

            // when
            var description = refined.toString();

            // then
            assertThat(description).isEqualTo(expected);
        }

        static Stream<Arguments> valuesAndDescriptions() {
            return Stream.of(
                arguments(named("a string model object", locate(Label.class).withModelObject("42")),
                    "a Label with model object \"42\""),
                arguments(named("a number model object", locate(Label.class).withModelObject(42)),
                    "a Label with model object 42"),
                arguments(named("a string row element", locate(Label.class).inRowOf("ACME")),
                    "a Label in the row of \"ACME\""));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("valuesAndDescriptions")
        @DisplayName("R6.3 strings appear in double quotes, other values as String.valueOf shows them")
        void givenAValue_whenDescribingTheLocator_thenOnlyStringsAreQuoted(Locator<?> locator, String expected) {
            // given
            var withValue = locator;

            // when
            var description = withValue.toString();

            // then
            assertThat(description).isEqualTo(expected);
        }

        @Test
        @DisplayName("R6.4 toString returns the description")
        void givenALocatorWithAnId_whenCallingToString_thenItReturnsTheDescription() {
            // given
            var title = locate(Label.class).withId("title");

            // when
            var text = title.toString();

            // then
            assertThat(text).isEqualTo("a Label with id \"title\"");
        }

        @Test
        @DisplayName("R6.5 a model object whose toString throws appears as its class name")
        void givenAModelObjectWhoseToStringThrows_whenDescribingTheLocator_thenItNamesTheClass() {
            // given
            var exploding = locate(Label.class).withModelObject(new Exploding());

            // when
            var description = exploding.toString();

            // then
            assertThat(description).isEqualTo("a Label with model object an Exploding whose toString throws");
        }

        @Test
        @DisplayName("R6.5 a row element whose toString throws appears as its class name")
        void givenARowElementWhoseToStringThrows_whenDescribingTheLocator_thenItNamesTheClass() {
            // given
            var exploding = locate(Label.class).inRowOf(new Exploding());

            // when
            var description = exploding.toString();

            // then
            assertThat(description).isEqualTo("a Label in the row of an Exploding whose toString throws");
        }

        @Test
        @DisplayName("R6.5 a near miss whose model object's toString throws names its class")
        void givenAComponentWhoseModelObjectsToStringThrows_whenItIsANearMiss_thenTheMessageNamesTheClass() {
            // given
            var root = new WebMarkupContainer("root");
            root.add(new Label("exploding", Model.of(new Exploding())));
            var acme = locate(Label.class).withId("exploding").withModelObject("ACME");

            // when
            var failure = catchThrowable(() -> acme.one(root));

            // then
            assertThat(failure.getMessage())
                .endsWith("\n  - exploding (has model object an Exploding whose toString throws)");
        }
    }

    @Nested
    @DisplayName("R8 name")
    class Name {

        @Test
        @DisplayName("R8.1 a named locator describes itself by its name, then its description")
        void givenANamedLocator_whenDescribingIt_thenTheNameComesFirst() {
            // given
            var refresh = locate(NoOpLink.class).withId("refresh").named("the Refresh link");

            // when
            var description = refresh.toString();

            // then
            assertThat(description).isEqualTo("the Refresh link, a NoOpLink with id \"refresh\"");
        }

        @Test
        @DisplayName("R8.1 a named locator's failure message starts with its name")
        void givenANamedLocatorWithoutMatch_whenLocatingOne_thenTheMessageNamesItByItsNameFirst() {
            // given
            var missing = locate(Label.class).withId("missing").named("the missing label");

            // when
            var failure = catchThrowable(() -> missing.one(page));

            // then
            assertThat(failure.getMessage()).startsWith(
                "Expected exactly one match for the missing label, a Label with id \"missing\" in ShopPage,"
                    + " but found none.");
        }

        @Test
        @DisplayName("R8.2 inside a named locator, the description shows only its name")
        void givenALocatorInsideANamedOne_whenDescribingIt_thenOnlyTheNameOfTheAncestorAppears() {
            // given
            var title = locate(Label.class).withId("title").inside(locate(UserPanel.class).named("the user panel"));

            // when
            var description = title.toString();

            // then
            assertThat(description).isEqualTo("a Label with id \"title\" inside the user panel");
        }

        @Test
        @DisplayName("R8.2 inside a named locator, what differs shows only its name")
        void givenALocatorInsideANamedOne_whenItHasNearMisses_thenTheyNameTheAncestorByItsName() {
            // given
            var title = locate(Label.class).withId("title").inside(locate(UserPanel.class).named("the user panel"));

            // when
            var failure = catchThrowable(() -> title.one(page));

            // then
            assertThat(failure.getMessage())
                .endsWith("\n  - title (is not inside the user panel)\n  - user:name (has id \"name\")");
        }

        @Test
        @DisplayName("R8.3 refining a named locator returns a locator without the name")
        void givenANamedLocator_whenRefiningIt_thenTheNameIsGone() {
            // given
            var refresh = locate(NoOpLink.class).withId("refresh").named("the Refresh link");

            // when
            var enabledRefresh = refresh.enabled();

            // then
            assertThat(enabledRefresh).hasToString("an enabled NoOpLink with id \"refresh\"");
        }

        @Test
        @DisplayName("R8.4 a named locator matches the same components as without the name")
        void givenANamedLocator_whenLocatingAll_thenItMatchesWhatTheUnnamedOneMatches() {
            // given
            var customers = locate(Label.class).withId("customer");
            var unnamedMatches = customers.all(page);
            var named = customers.named("the customers");

            // when
            var matches = named.all(page);

            // then
            assertThat(matches).containsExactlyElementsOf(unnamedMatches);
        }

        @Test
        @DisplayName("R8.4 a named locator exists where the unnamed one does")
        void givenANamedLocator_whenCheckingExistence_thenItExistsAsTheUnnamedOneDoes() {
            // given
            var customers = locate(Label.class).withId("customer").named("the customers");

            // when
            var exists = customers.existsIn(page);

            // then
            assertThat(exists).isTrue();
        }

        @ParameterizedTest(name = "\"{0}\"")
        @ValueSource(strings = {"", "  "})
        @DisplayName("R8.5 named with a blank name throws an IllegalArgumentException")
        void givenABlankName_whenNamingALocator_thenAnIllegalArgumentExceptionIsThrown(String blankName) {
            // given
            var labels = locate(Label.class);

            // when
            var failure = catchThrowable(() -> labels.named(blankName));

            // then
            assertThat(failure).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
