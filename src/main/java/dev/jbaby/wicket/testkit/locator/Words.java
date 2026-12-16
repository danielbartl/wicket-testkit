package dev.jbaby.wicket.testkit.locator;

import java.lang.invoke.MethodType;
import java.util.regex.Pattern;
import org.apache.wicket.util.string.Strings;

/// How descriptions and failure messages put types, values and texts into words.
///
/// **Internal.** Public only so that both packages of the testkit word their messages alike; not
/// part of the API, and it may change in any release.
public final class Words {

    /// Any run of whitespace, non-breaking spaces included.
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    /// Framework attributes such as @click, [title] and (change) still need an identifier.
    /// A standalone operator in "Offset <x + 1 and >0" must not count as an attribute.
    private static final String IDENTIFIER = "[\\p{L}_][\\p{L}\\p{N}_:.-]*";
    private static final String ATTRIBUTE_NAME = "(?:[@#*.:]?" + IDENTIFIER
        + "|\\[" + IDENTIFIER + "\\]|\\(" + IDENTIFIER + "\\)|\\[\\(" + IDENTIFIER + "\\)\\])";

    /// Require a tag name immediately after the opening bracket. Quoted attribute
    /// values and comments can contain a closing bracket.
    private static final String TAG_REST =
        "(?:\\s+" + ATTRIBUTE_NAME + "(?:\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s\"'=<>]+))?)*+\\s*/?>";
    private static final Pattern MARKUP = Pattern.compile("(?s:<!--.*?-->)|</?[A-Za-z][\\w:.-]*" + TAG_REST);

    /// What a page's reader never sees: comments, and the elements whose content isn't shown.
    private static final Pattern UNSHOWN = Pattern.compile(
        "<!--.*?-->|<(head|script|style|template)\\b[^>]*>.*?</\\1\\s*>",
        Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    /// The tags that separate words: all but those of phrasing elements, which a browser shows
    /// inline, and of Wicket's own elements, which a browser doesn't know and shows inline too.
    /// Doctypes and processing instructions as well.
    private static final Pattern SEPARATING = Pattern.compile(
        "</?(?!(?i:a|abbr|b|bdi|bdo|cite|code|data|dfn|em|i|kbd|label|mark|q|s|samp|small|span|strong|sub|sup"
        + "|time|u|var|wbr)(?![\\w:.-])|wicket:)[A-Za-z][\\w:.-]*" + TAG_REST + "|<![A-Za-z][^>]*>|<\\?.*?\\?>",
        Pattern.DOTALL);

    private static final Pattern NUMERIC_REFERENCE = Pattern.compile("&#(?:[xX]([0-9a-fA-F]+)|([0-9]+));");

    private Words() {
    }

    /// The class that can match a model object or choice of the given type.
    ///
    /// @param type the type supplied with a predicate
    /// @return the wrapper class for a primitive, otherwise the class itself
    public static Class<?> boxed(Class<?> type) {
        return type.isPrimitive() ? MethodType.methodType(type).wrap().returnType() : type;
    }

    /// The noun with `a` in front, or `an` before a vowel letter.
    ///
    /// @param noun the noun
    /// @return the noun with its article
    public static String withArticle(String noun) {
        return ("AEIOUaeiou".indexOf(noun.charAt(0)) >= 0 ? "an " : "a ") + noun;
    }

    /// The class itself, or its nearest named superclass if it is anonymous.
    ///
    /// @param type the class
    /// @return the named class
    public static Class<?> namedClass(Class<?> type) {
        var named = type;
        while (named.isAnonymousClass()) {
            named = named.getSuperclass();
        }
        return named;
    }

    /// The simple name of the class, or of its nearest named superclass if it is anonymous.
    ///
    /// @param type the class
    /// @return the name
    public static String className(Class<?> type) {
        return namedClass(type).getSimpleName();
    }

    /// A string in double quotes, any other value as `String.valueOf` shows it, or by its class if
    /// its `toString` throws.
    ///
    /// @param value the value
    /// @return the value in words
    public static String value(Object value) {
        if (value instanceof String) {
            return "\"" + value + "\"";
        }
        try {
            return String.valueOf(value);
        } catch (RuntimeException e) {
            return withArticle(className(value.getClass())) + " whose toString throws";
        }
    }

    /// The text without whitespace at either end, and every run of whitespace as one space, as a
    /// browser shows it.
    ///
    /// @param text the text
    /// @return the normalized text
    public static String normalized(String text) {
        return WHITESPACE.matcher(text).replaceAll(" ").strip();
    }

    /// The text of a page as a reader sees it: without comments, without the `head`, `script`,
    /// `style` and `template` elements, with the tags of inline elements left out and every other
    /// tag as a space, character entities decoded and whitespace as in [#normalized].
    ///
    /// @param document the page's markup
    /// @return the text, such as `Category Plumbing (inactive)`
    public static String pageText(String document) {
        var shown = UNSHOWN.matcher(document).replaceAll(" ");
        return normalized(textOf(SEPARATING.matcher(shown).replaceAll(" ")));
    }

    /// The text of markup without tags or comments, with character entities decoded.
    ///
    /// @param markup the markup, such as `Terms &amp; <b>conditions</b>`
    /// @return the text, such as `Terms & conditions`
    public static String textOf(String markup) {
        var text = MARKUP.matcher(markup).replaceAll("");
        // Wicket decodes references that fit in a single char. Expand supplementary
        // characters first so escaped references such as &amp;#128512; stay literal.
        if (text.contains("&#")) {
            text = NUMERIC_REFERENCE.matcher(text).replaceAll(match -> {
                try {
                    int codePoint = match.group(1) == null
                        ? Integer.parseInt(match.group(2)) : Integer.parseInt(match.group(1), 16);
                    if (Character.isSupplementaryCodePoint(codePoint)) {
                        return Character.toString(codePoint);
                    }
                } catch (NumberFormatException ignored) {
                    // An oversized number is not a Unicode code point.
                }
                return match.group();
            });
        }
        return Strings.unescapeMarkup(text).toString();
    }
}
