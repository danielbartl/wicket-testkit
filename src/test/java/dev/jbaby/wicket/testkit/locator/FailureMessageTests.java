package dev.jbaby.wicket.testkit.locator;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import dev.jbaby.wicket.testkit.fixtures.NoOpLink;
import dev.jbaby.wicket.testkit.fixtures.Order;
import dev.jbaby.wicket.testkit.fixtures.OrderFormPage;
import dev.jbaby.wicket.testkit.fixtures.ShopPage;
import dev.jbaby.wicket.testkit.fixtures.UserPanel;
import java.util.stream.Stream;
import org.apache.wicket.Component;
import org.apache.wicket.MarkupContainer;
import org.apache.wicket.Page;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.model.IModel;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests search a rendered `ShopPage`, whose Javadoc shows its component tree.
class FailureMessageTests {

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

    /// The shop page's container with the id.
    MarkupContainer container(String id) {
        return (MarkupContainer) page.get(id);
    }

    @Test
    @DisplayName("R7.1 no match: the message names the criteria and the page")
    void givenNoFormOnThePage_whenLocatingOne_thenTheMessageNamesTheTypeAndThePage() {
        // given
        var form = locate(Form.class);

        // when
        var failure = catchThrowable(() -> form.one(page));

        // then
        assertThat(failure).hasMessage("Expected exactly one match for a Form in ShopPage, but found none.");
    }

    @Test
    @DisplayName("R7.1 no match inside a container: the message names the container by its type and path")
    void givenNoLinkInAContainer_whenLocatingOneInIt_thenTheMessageNamesTheContainer() {
        // given
        var link = locate(Link.class);
        var closed = container("closed");

        // when
        var failure = catchThrowable(() -> link.one(closed));

        // then
        assertThat(failure)
            .hasMessage("Expected exactly one match for a Link in WebMarkupContainer \"closed\", but found none.");
    }

    @Test
    @DisplayName("R7.1 no match inside an anonymous container: the message names its named superclass")
    void givenAnAnonymousListView_whenLocatingNothingInIt_thenTheMessageNamesItAsListView() {
        // given
        var link = locate(Link.class);
        var orders = container("orders");

        // when
        var failure = catchThrowable(() -> link.one(orders));

        // then
        assertThat(failure).hasMessage("Expected exactly one match for a Link in ListView \"orders\", but found none.");
    }

    @Test
    @DisplayName("R7.2 several matches: the message lists their paths")
    void givenSixCustomerLabels_whenLocatingOne_thenTheMessageListsAllSix() {
        // given
        var customer = locate(Label.class).withId("customer");

        // when
        var failure = catchThrowable(() -> customer.one(page));

        // then
        assertThat(failure).hasMessage("""
            Expected exactly one match for a Label with id "customer" in ShopPage, but found 6:
              - orders:0:customer
              - orders:1:customer
              - orders:2:customer
              - table:1:customer
              - table:2:customer
              - table:3:customer""");
    }

    @Test
    @DisplayName("R7.2 several matches inside a container: the paths are relative to it")
    void givenThreeCustomerLabelsInAListView_whenLocatingOneInIt_thenThePathsAreRelativeToIt() {
        // given
        var customer = locate(Label.class).withId("customer");
        var orders = container("orders");

        // when
        var failure = catchThrowable(() -> customer.one(orders));

        // then
        assertThat(failure).hasMessage("""
            Expected exactly one match for a Label with id "customer" in ListView "orders", but found 3:
              - 0:customer
              - 1:customer
              - 2:customer""");
    }

    @Test
    @DisplayName("R7.3 more than 10 matches: the message lists the first 10 and how many more")
    void givenMoreThanTenMatches_whenLocatingOne_thenTheMessageListsTenAndCountsTheRest() {
        // given
        var everyComponent = locate(Component.class);
        var paths = everyComponent.all(page).stream().map(Component::getPageRelativePath).toList();

        // when
        var failure = catchThrowable(() -> everyComponent.one(page));

        // then
        var lines = failure.getMessage().lines().toList();
        assertThat(lines.get(0))
            .isEqualTo("Expected exactly one match for a Component in ShopPage, but found " + paths.size() + ":");
        assertThat(lines.subList(1, 11))
            .containsExactlyElementsOf(paths.subList(0, 10).stream().map(path -> "  - " + path).toList());
        assertThat(lines.subList(11, lines.size())).containsExactly("  - and " + (paths.size() - 10) + " more");
    }

    @Test
    @DisplayName("R7.4 no match with two or more criteria: the message lists the near misses")
    void givenAWrongIdInARow_whenLocatingOne_thenTheMessageListsTheNearMisses() {
        // given
        var client = locate(Label.class).withId("client").inRowOf(Order.GLOBEX_42);

        // when
        var failure = catchThrowable(() -> client.one(page));

        // then
        assertThat(failure).hasMessage("""
            Expected exactly one match for a Label with id "client" in the row of Order[id=42, customer=Globex] \
            in ShopPage, but found none.
            Near misses (all criteria but one):
              - orders:1:customer (has id "customer")
              - orders:1:number (has id "number")
              - table:2:customer (has id "customer")""");
    }

    @Test
    @DisplayName("R7.4 the near misses are ordered by the missed criterion, at most 5")
    void givenManyNearMisses_whenLocatingOne_thenTheMessageListsFiveOrderedByTheMissedCriterion() {
        // given
        var refresh = locate(Label.class).withId("refresh");

        // when
        var failure = catchThrowable(() -> refresh.one(page));

        // then
        assertThat(failure).hasMessage("""
            Expected exactly one match for a Label with id "refresh" in ShopPage, but found none.
            Near misses (all criteria but one):
              - refresh (is a NoOpLink)
              - title (has id "title")
              - headline (has id "headline")
              - note (has id "note")
              - closed:reason (has id "reason")
              - and 11 more""");
    }

    static Stream<Arguments> nearMissesByCriterion() {
        return Stream.of(
            arguments(named("type", locate(Label.class).withId("user")),
                "user (is an UserPanel)"),
            arguments(named("visible", locate(Label.class).withId("reason").visible()),
                "closed:reason (is not visible)"),
            arguments(named("enabled", locate(NoOpLink.class).withId("archive").enabled()),
                "archive (is not enabled)"),
            arguments(named("inside", locate(Label.class).withId("hint").inside(locate(UserPanel.class))),
                "locked:hint (is not inside an UserPanel)"),
            arguments(named("inRowOf an element", locate(Label.class).withId("title").inRowOf(Order.GLOBEX_42)),
                "title (is not in the row of Order[id=42, customer=Globex])"),
            arguments(named("inRowOf a predicate", locate(Label.class).withId("title")
                    .inRowOf(Order.class, order -> order.id() == 42, "has id 42")),
                "title (is not in the row of an Order that has id 42)"),
            arguments(named("withModelObject", locate(Label.class).withId("title").withModelObject("Bazaar")),
                "title (has model object \"Shop\")"),
            arguments(named("matching", locate(Label.class).withId("title").matching(label -> false, "is bold")),
                "title (does not match \"is bold\")"),
            arguments(named("withModelObject and a predicate", locate(Label.class).withId("number")
                    .withModelObject(Integer.class, number -> number > 50, "is above 50")),
                "orders:0:number (has model object 41)"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nearMissesByCriterion")
    @DisplayName("R7.5 each near miss says what differs, per missed criterion")
    void givenALocatorMissingOneCriterion_whenLocatingOne_thenTheNearMissSaysWhatDiffers(Locator<?> locator,
            String nearMiss) {
        // given
        var root = page;

        // when
        var failure = catchThrowable(() -> locator.one(root));

        // then
        assertThat(failure.getMessage()).contains("\n  - " + nearMiss);
    }

    @Test
    @DisplayName("R7.5 a near miss of withLabel names the label the component has")
    void givenAFieldWithAnotherLabel_whenLocatingItByLabel_thenTheNearMissNamesItsLabel() {
        // given
        tester.startPage(OrderFormPage.class);
        var client = locate(TextField.class).withId("customer").withLabel("Client");

        // when
        var failure = catchThrowable(() -> client.one(tester.getLastRenderedPage()));

        // then
        assertThat(failure.getMessage()).endsWith("\n  - order:customer (has label \"Customer\")");
    }

    @Test
    @DisplayName("R7.5 a near miss of withLabel names a label from <wicket:label> as well")
    void givenAFieldLabelledInTheMarkup_whenLocatingItByAnotherLabel_thenTheNearMissNamesItsLabel() {
        // given
        tester.startPage(OrderFormPage.class);
        var query = locate(TextField.class).withId("query").withLabel("Query");

        // when
        var failure = catchThrowable(() -> query.one(tester.getLastRenderedPage()));

        // then
        assertThat(failure.getMessage()).endsWith("\n  - search:query (has label \"Search term\")");
    }

    @Test
    @DisplayName("R7.5 a near miss of withLabel says that the component has no label")
    void givenAFieldWithoutLabel_whenLocatingItByLabel_thenTheNearMissSaysItHasNone() {
        // given
        tester.startPage(OrderFormPage.class);
        var note = locate(TextField.class).withId("note").withLabel("Note");

        // when
        var failure = catchThrowable(() -> note.one(tester.getLastRenderedPage()));

        // then
        assertThat(failure.getMessage()).endsWith("\n  - order:archived:note (has no label)");
    }

    @Test
    @DisplayName("R7.5 a near miss of withLabel says that the label cannot be read")
    void givenAFieldWhoseLabelThrows_whenLocatingItByLabel_thenTheNearMissSaysItCannotBeRead() {
        // given
        IModel<String> failingLabel = () -> {
            throw new IllegalStateException("this label must not be read");
        };
        var root = new WebMarkupContainer("root");
        root.add(new TextField<String>("broken").setLabel(failingLabel));
        var broken = locate(TextField.class).withId("broken").withLabel("Broken");

        // when
        var failure = catchThrowable(() -> broken.one(root));

        // then
        assertThat(failure.getMessage()).endsWith("\n  - broken (has a label that cannot be read)");
    }

    @Test
    @DisplayName("R7.6 a criterion that throws while near misses are looked for counts as missed")
    void givenACriterionThatThrows_whenLookingForNearMisses_thenItCountsAsMissed() {
        // given
        var exploding = locate(UserPanel.class).matching(panel -> {
            throw new IllegalStateException("must not escape");
        }, "explodes");
        var missing = locate(Label.class).withId("missing").inside(exploding);

        // when
        var failure = catchThrowable(() -> missing.one(page));

        // then
        assertThat(failure.getMessage())
            .startsWith("Expected exactly one match for a Label with id \"missing\" inside an UserPanel that explodes");
    }

    @Test
    @DisplayName("R7.6 a criterion that throws while components of the type are listed counts as missed")
    void givenACriterionThatThrows_whenListingComponentsOfTheType_thenItCountsAsMissed() {
        // given
        var exploding = locate(UserPanel.class).matching(panel -> {
            throw new IllegalStateException("must not escape");
        }, "explodes");
        var missing = locate(Label.class).withId("missing").inside(exploding);
        var user = container("user");

        // when
        var failure = catchThrowable(() -> missing.one(user));

        // then
        assertThat(failure.getMessage())
            .endsWith("\nComponents of type Label:\n  - name (is not inside an UserPanel that explodes; has id \"name\")");
    }

    @Test
    @DisplayName("R7.7 no near misses: the message lists the components of the locator's type, fewest misses first")
    void givenNoNearMisses_whenLocatingOne_thenTheMessageListsTheComponentsOfTheTypeFewestMissesFirst() {
        // given
        var client = locate(Label.class).withId("client").visible().inside(locate(Form.class));

        // when
        var failure = catchThrowable(() -> client.one(page));

        // then
        assertThat(failure)
            .as("note and closed:reason are invisible too, so they come last")
            .hasMessage("""
                Expected exactly one match for a visible Label with id "client" inside a Form in ShopPage, \
                but found none.
                Components of type Label:
                  - title (is not inside a Form; has id "title")
                  - headline (is not inside a Form; has id "headline")
                  - locked:hint (is not inside a Form; has id "hint")
                  - user:name (is not inside a Form; has id "name")
                  - orders:0:customer (is not inside a Form; has id "customer")
                  - and 10 more""");
    }

    @Test
    @DisplayName("R7.7 the model object is not read for a component that misses other criteria")
    void givenAComponentMissingOtherCriteria_whenListingIt_thenItsModelObjectIsNotNamed() {
        // given
        var acme = locate(Label.class).withId("client").inside(locate(Form.class)).withModelObject("ACME");

        // when
        var failure = catchThrowable(() -> acme.one(page));

        // then
        assertThat(failure.getMessage()).contains("\n  - title (is not inside a Form; has id \"title\")\n");
    }

    @Test
    @DisplayName("R7.7 criteria the locator didn't evaluate count as missed when ordering")
    void givenComponentsWithUntestedCriteria_whenListingThem_thenTheUntestedCriteriaCountAsMissed() {
        // given
        var root = new WebMarkupContainer("root");
        for (var number = 0; number < 5; number++) {
            root.add(new Label("number" + number, String.valueOf(number)));
        }
        root.add(new Label("customer", "Globex"));
        var acme = locate(Label.class).withId("customer").withModelObject("ACME").matching(label -> true, "is shown");

        // when
        var failure = catchThrowable(() -> acme.one(root));

        // then
        assertThat(failure.getMessage())
            .as("customer misses its model object only, the numbers their id and then the rest")
            .contains("\nComponents of type Label:\n  - customer (has model object \"Globex\")\n  - number0 (has id ");
    }

    @Test
    @DisplayName("R7.8 nothing of the locator's type: the message says so")
    void givenNoFormOnThePage_whenLocatingOneById_thenTheMessageSaysThereIsNoForm() {
        // given
        var order = locate(Form.class).withId("order");

        // when
        var failure = catchThrowable(() -> order.one(page));

        // then
        assertThat(failure).hasMessage("""
            Expected exactly one match for a Form with id "order" in ShopPage, but found none.
            There is no Form in ShopPage.""");
    }

    @Test
    @DisplayName("R7.8 nothing of the locator's type inside a container: the message names the container")
    void givenNoLinkInAContainer_whenLocatingOneByIdInIt_thenTheMessageSaysThereIsNoLinkInIt() {
        // given
        var open = locate(Link.class).withId("open");
        var closed = container("closed");

        // when
        var failure = catchThrowable(() -> open.one(closed));

        // then
        assertThat(failure.getMessage()).endsWith("\nThere is no Link in WebMarkupContainer \"closed\".");
    }

    @Test
    @DisplayName("R7.8 a locator with its type as its only criterion doesn't add that there is none")
    void givenOnlyATypeCriterion_whenNothingMatches_thenTheMessageDoesNotRepeatThatThereIsNone() {
        // given
        var form = locate(Form.class);

        // when
        var failure = catchThrowable(() -> form.one(page));

        // then
        assertThat(failure).hasMessage("Expected exactly one match for a Form in ShopPage, but found none.");
    }
}
