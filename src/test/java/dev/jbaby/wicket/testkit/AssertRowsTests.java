package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import dev.jbaby.wicket.testkit.fixtures.Order;
import dev.jbaby.wicket.testkit.fixtures.OrderTablePage;
import dev.jbaby.wicket.testkit.locator.Locator;
import java.util.stream.Stream;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.opentest4j.AssertionFailedError;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests compare the rows of a rendered `OrderTablePage`, whose Javadoc shows its component tree.
@SuppressWarnings("rawtypes")
class AssertRowsTests {

    final Locator<ListView> orders = locate(ListView.class).withId("orders");
    final Locator<ListView> some = locate(ListView.class).withId("some");

    WicketTester tester;
    WicketTestkit kit;

    @BeforeEach
    void renderOrderTablePage() {
        tester = new WicketTester();
        kit = WicketTestkit.of(tester);
        tester.startPage(OrderTablePage.class);
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    @Test
    @DisplayName("R9.1 assertRows passes when the rows have exactly the table's cell texts, in order")
    void givenThreeOrders_whenComparingThemWithTheirTable_thenItPasses() {
        // given
        var table = """
            | customer      | number |
            | ACME          | 41     |
            | Globex        | 42     |
            | Wayne \\| Sons | 44     |
            """;

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, table));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R9.1 a ListView with reused items is compared in index order after scrolling back")
    void givenReusedRows_whenMovingBackOneItem_thenTheTableFollowsTheRenderedOrder() {
        // given
        var page = new OrderTablePage();
        var list = (ListView<?>) page.get("orders");
        list.setReuseItems(true).setViewSize(2).setStartIndex(1);
        tester.startPage(page);
        kit.assertRows(orders, "| number |\n| 42 |\n| 44 |");
        list.setStartIndex(0);
        tester.startPage(page);

        // when
        kit.assertRows(orders, "| number |\n| 41 |\n| 42 |");
        var backwards = catchThrowable(() -> kit.assertRows(orders, "| number |\n| 42 |\n| 41 |"));

        // then
        assertThat(tester.getLastResponseAsString()).containsSubsequence(">41<", ">42<");
        assertThat(backwards).isInstanceOf(AssertionFailedError.class);
        assertThat(list.iterator().next().getId()).isEqualTo("1");
    }

    @Test
    @DisplayName("R9.1 columns can come in any order, blank lines don't count and whitespace counts as one space")
    void givenATableWithBlankLinesAndExtraSpaces_whenComparingTheRows_thenItPasses() {
        // given
        var table = """
            | number |   remark    |

            | 41     | Call   first |
            | 42     |             |
            | 44     |             |
            """;

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, table));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R9.1 a repeater inside a row of another repeater can be compared")
    void givenTagsInTheRowOfAnOrder_whenComparingThem_thenItPasses() {
        // given
        var tagsOf42 = locate(ListView.class).withId("tags").inRowOf(Order.GLOBEX_42);
        var table = """
            | tag  |
            | new  |
            | rush |
            """;

        // when
        var failure = catchThrowable(() -> kit.assertRows(tagsOf42, table));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R9.1 a repeater without rows matches a table that is only a header")
    void givenARepeaterWithoutRows_whenComparingItWithAHeaderOnly_thenItPasses() {
        // given
        var nothing = locate(ListView.class).withId("nothing");

        // when
        var failure = catchThrowable(() -> kit.assertRows(nothing, "| customer |"));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R9.1 cell texts are the model objects as the component's converter writes them")
    void givenAmountsWithAConverter_whenComparingThem_thenTheConvertedTextsMatch() {
        // given
        var table = """
            | amount |
            | 1 234  |
            | 56     |
            """;

        // when
        var failure = catchThrowable(() -> kit.assertRows(some, table));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R9.1 the rows have to come in the table's order")
    void givenRowsInAnotherOrder_whenComparing_thenItFails() {
        // given
        var table = """
            | number |
            | 42     |
            | 41     |
            | 44     |
            """;

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, table));

        // then
        assertThat(failure).isInstanceOf(AssertionFailedError.class);
    }

    @Test
    @DisplayName("R9.1 every row has to be in the table")
    void givenATableWithoutRows_whenComparingARepeaterWithRows_thenItFails() {
        // given
        var headerOnly = "| number |";

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, headerOnly));

        // then
        assertThat(failure).isInstanceOf(AssertionFailedError.class);
    }

    @Test
    @DisplayName("R9.2 different rows fail with both tables in the message and as expected and actual values")
    void givenTheVipInTheWrongRow_whenComparing_thenTheFailureShowsBothTables() {
        // given
        var table = """
            | customer      | vip |
            | ACME          |     |
            | Globex        |     |
            | Wayne \\| Sons | VIP |
            """;

        // when
        var failure = catchThrowableOfType(AssertionFailedError.class, () -> kit.assertRows(orders, table));

        // then
        assertThat(failure.getMessage()).isEqualTo("""
            a ListView with id "orders" (at orders): the rows differ
            expected:
            | customer      | vip |
            | ACME          |     |
            | Globex        |     |
            | Wayne \\| Sons | VIP |
            but was:
            | customer      | vip |
            | ACME          |     |
            | Globex        | VIP |
            | Wayne \\| Sons |     |""");
        assertThat(failure.getExpected().getEphemeralValue()).isEqualTo("""
            | customer      | vip |
            | ACME          |     |
            | Globex        |     |
            | Wayne \\| Sons | VIP |""");
        assertThat(failure.getActual().getEphemeralValue()).isEqualTo("""
            | customer      | vip |
            | ACME          |     |
            | Globex        | VIP |
            | Wayne \\| Sons |     |""");
    }

    @Test
    @DisplayName("R9.3 both tables are written with every column as wide as its widest cell in either")
    void givenATableWrittenWithoutSpaces_whenComparing_thenBothTablesShareTheColumnWidths() {
        // given
        var table = """
            |customer|number|
            |ACME|41|
            """;

        // when
        var failure = catchThrowableOfType(AssertionFailedError.class, () -> kit.assertRows(orders, table));

        // then
        assertThat(failure.getExpected().getEphemeralValue()).isEqualTo("""
            | customer      | number |
            | ACME          | 41     |""");
        assertThat(failure.getActual().getEphemeralValue()).isEqualTo("""
            | customer      | number |
            | ACME          | 41     |
            | Globex        | 42     |
            | Wayne \\| Sons | 44     |""");
    }

    @Test
    @DisplayName("R9.4 a component that is not visible in hierarchy has an empty cell text")
    void givenAVipLabelHiddenInTwoRows_whenComparing_thenThoseCellsAreEmpty() {
        // given
        var table = """
            | number | vip |
            | 41     |     |
            | 42     | VIP |
            | 44     |     |
            """;

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, table));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R9.5 a row without a component for a column fails with a message that says so")
    void givenAColumnNoRowHas_whenComparing_thenTheFailureNamesTheRowAndTheId() {
        // given
        var table = "| customer | status |";

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, table));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a ListView with id \"orders\" (at orders): row 1 (at orders:0) has no component with id \"status\"");
    }

    @Test
    @DisplayName("R9.5 a row with several components for a column fails with a message that says so")
    void givenAColumnARowHasTwice_whenComparing_thenTheFailureNamesTheRowAndCountsThem() {
        // given
        var table = "| tag |";

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, table));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a ListView with id \"orders\" (at orders): row 1 (at orders:0) has 2 components with id \"tag\"");
    }

    static Stream<Arguments> malformedTables() {
        return Stream.of(
            arguments(named("only whitespace", " \n  "), "the table has no header"),
            arguments(named("a line without its leading |", "| customer |\nACME |"),
                "line 2 of the table doesn't start and end with |"),
            arguments(named("a line ending in an escaped |", "| customer |\n| ACME \\|"),
                "line 2 of the table doesn't start and end with |"),
            arguments(named("a blank id in the header", "| customer |  |"),
                "line 1 of the table has a blank id"),
            arguments(named("a row with fewer cells than the header", "| customer | number |\n\n| ACME |"),
                "line 3 of the table has 1 cell, but the header has 2"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("malformedTables")
    @DisplayName("R9.6 a malformed table throws an IllegalArgumentException that names the line")
    void givenAMalformedTable_whenComparing_thenAnIllegalArgumentExceptionNamesTheLine(String table,
            String expectedMessage) {
        // given
        var malformed = table;

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, malformed));

        // then
        assertThat(failure).isInstanceOf(IllegalArgumentException.class).hasMessage(expectedMessage);
    }

    @Test
    @DisplayName("R9.7 rows that are not visible in hierarchy are left out")
    void givenAHiddenRow_whenComparing_thenItIsLeftOut() {
        // given
        var table = """
            | customer       |
            | ACME           |
            | O'Brien & Sons |
            """;

        // when
        var failure = catchThrowable(() -> kit.assertRows(some, table));

        // then
        assertThat(failure).isNull();
    }

    @Test
    @DisplayName("R9.8 cell texts are compared without escaping markup")
    void givenACustomerWithAnApostropheAndAnAmpersand_whenComparing_thenTheActualTableShowsThemUnescaped() {
        // given
        var headerOnly = "| customer |";

        // when
        var failure = catchThrowableOfType(AssertionFailedError.class, () -> kit.assertRows(some, headerOnly));

        // then
        assertThat(failure.getActual().getEphemeralValue()).isEqualTo("""
            | customer       |
            | ACME           |
            | O'Brien & Sons |""");
    }

    @Test
    @DisplayName("R9.9 a component whose model object cannot be read fails with a message that says so")
    void givenAComponentWhoseModelObjectCannotBeRead_whenComparing_thenTheFailureSaysSo() {
        // given
        var table = "| box |";

        // when
        var failure = catchThrowable(() -> kit.assertRows(some, table));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a ListView with id \"some\" (at some): row 1 (at some:0) has a component with id \"box\""
                + " whose model object cannot be read")
            .hasRootCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("R7.3 assertRows fails on an invisible repeater with a message that says so")
    void givenAHiddenRepeater_whenComparingItsRows_thenTheFailureSaysItIsNotVisible() {
        // given
        var hidden = locate(ListView.class).withId("hidden");

        // when
        var failure = catchThrowable(() -> kit.assertRows(hidden, "| customer |"));

        // then
        assertThat(failure)
            .isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a ListView with id \"hidden\" (at hidden): the component is not visible in hierarchy");
    }

    @Test
    @DisplayName("R1.4 a null repeater locator throws a NullPointerException that names it")
    void givenANullRepeater_whenComparing_thenANullPointerExceptionNamesIt() {
        // given
        Locator<ListView> noRepeater = null;

        // when
        var failure = catchThrowable(() -> kit.assertRows(noRepeater, "| customer |"));

        // then
        assertThat(failure).isInstanceOf(NullPointerException.class).hasMessageContaining("repeater");
    }

    @Test
    @DisplayName("R1.4 a null table throws a NullPointerException that names it")
    void givenANullTable_whenComparing_thenANullPointerExceptionNamesIt() {
        // given
        String noTable = null;

        // when
        var failure = catchThrowable(() -> kit.assertRows(orders, noTable));

        // then
        assertThat(failure).isInstanceOf(NullPointerException.class).hasMessageContaining("expectedTable");
    }
}
