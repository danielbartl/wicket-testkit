package dev.jbaby.wicket.testkit.locator;

import static dev.jbaby.wicket.testkit.locator.Locator.locate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.wicket.Component;
import org.apache.wicket.MarkupContainer;
import org.apache.wicket.markup.html.list.ListItem;

/// The refinements that would pick one of a locator's several matches, as the failure message
/// of [Locator#one(MarkupContainer)] suggests them (R7.9 to R7.13).
final class Hints {

    /// Above this many matches, hints per match would make the message long and help little.
    static final int MAX_MATCHES_FOR_INSIDE = 5;

    private Hints() {
    }

    /// The hints, in the order of R7.10 to R7.12; empty if none applies.
    static List<String> of(Locator<?> locator, MarkupContainer root, List<? extends Component> matches) {
        var hints = new ArrayList<String>();
        visible(root, matches).ifPresent(hints::add);
        if (matches.size() <= MAX_MATCHES_FOR_INSIDE) {
            for (var match : matches) {
                inside(root, matches, match).ifPresent(hints::add);
            }
        }
        inRowOf(locator, root, matches).ifPresent(hints::add);
        return hints;
    }

    /// `.visible()`, if exactly one match is visible in hierarchy.
    private static Optional<String> visible(MarkupContainer root, List<? extends Component> matches) {
        try {
            var visible = matches.stream().filter(Component::isVisibleInHierarchy).toList();
            return visible.size() == 1
                ? Optional.of(".visible() for " + FailureMessage.path(visible.get(0), root) + ", the only visible one")
                : Optional.empty();
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /// `.inside(...)` with the match's distinguishing ancestor, by its type alone if that picks the
    /// match, else by its type and id if that does.
    private static Optional<String> inside(MarkupContainer root,
            List<? extends Component> matches, Component match) {
        var ancestor = distinguishingAncestor(root, matches, match);
        if (ancestor.isEmpty()) {
            return Optional.empty();
        }
        @SuppressWarnings("unchecked") // the named class of a component's class is a component class
        var type = (Class<? extends Component>) Words.namedClass(ancestor.get().getClass());
        var byType = locate(type);
        var byTypeAndId = byType.withId(ancestor.get().getId());
        var code = "locate(" + Words.className(type) + ".class)";
        var codeWithId = code + ".withId(" + Words.value(ancestor.get().getId()) + ")";
        try {
            String picked = picks(byType, matches, match) ? code
                : picks(byTypeAndId, matches, match) ? codeWithId
                : null;
            return Optional.ofNullable(picked)
                .map(ancestorCode -> ".inside(" + ancestorCode + ") for " + FailureMessage.path(match, root));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /// An inside refinement can only narrow the original matches. Test just the ancestor
    /// condition so that computing hints never runs the caller's predicate again.
    private static boolean picks(Locator<?> ancestor, List<? extends Component> matches, Component match) {
        var inside = new Criterion.Inside(ancestor);
        return inside.test(match) && matches.stream().noneMatch(other -> other != match && inside.test(other));
    }

    /// The match's highest ancestor below the root that holds no other match; if that one's id is
    /// a number, the highest ancestor below it, and above the match, whose id isn't.
    private static Optional<MarkupContainer> distinguishingAncestor(MarkupContainer root,
            List<? extends Component> matches, Component match) {
        var ancestors = new ArrayList<MarkupContainer>(); // from the root down to the match's parent
        for (var parent = match.getParent(); parent != root; parent = parent.getParent()) {
            ancestors.add(0, parent);
        }
        var start = 0;
        while (start < ancestors.size() && holdsAnotherMatch(ancestors.get(start), matches, match)) {
            start++;
        }
        return ancestors.subList(start, ancestors.size()).stream()
            .filter(ancestor -> !isNumber(ancestor.getId()))
            .findFirst();
    }

    private static boolean holdsAnotherMatch(MarkupContainer ancestor, List<? extends Component> matches,
            Component match) {
        return matches.stream().anyMatch(other -> other != match && ancestor.contains(other, true));
    }

    private static boolean isNumber(String id) {
        return !id.isEmpty() && id.chars().allMatch(Character::isDigit);
    }

    /// `.inRowOf(<element>)`, if the locator has no `inRowOf` and every match is in a row of its
    /// own, all of the same repeater, and the elements distinguish the rows.
    private static Optional<String> inRowOf(Locator<?> locator, MarkupContainer root,
            List<? extends Component> matches) {
        if (locator.isInRowOf()) {
            return Optional.empty();
        }
        var rows = new HashSet<ListItem<?>>();
        var repeaters = new HashSet<MarkupContainer>();
        for (var match : matches) {
            var row = rowOf(match);
            if (row == null || !rows.add(row)) {
                return Optional.empty();
            }
            repeaters.add(row.getParent());
        }
        if (repeaters.size() != 1) {
            return Optional.empty();
        }
        var repeater = repeaters.iterator().next();
        if (!distinctElements(rows, repeater)) {
            return Optional.empty();
        }
        var name = Words.className(repeater.getClass());
        return Optional.of(".inRowOf(<element>) for the row you mean; each match is in a row of "
            + (repeater == root ? name : name + " " + Words.value(FailureMessage.path(repeater, root))));
    }

    /// inRowOf compares elements by equality and also matches rows enclosing the repeater.
    private static boolean distinctElements(Set<ListItem<?>> rows, MarkupContainer repeater) {
        var elements = new HashSet<>();
        try {
            for (var row : rows) {
                var element = row.getDefaultModelObject();
                if (element == null || !elements.add(element) || new Criterion.InRowOf(element).test(repeater)) {
                    return false;
                }
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /// The nearest row the component is in, or `null`.
    private static ListItem<?> rowOf(Component component) {
        for (var parent = component.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof ListItem<?> row) {
                return row;
            }
        }
        return null;
    }
}
