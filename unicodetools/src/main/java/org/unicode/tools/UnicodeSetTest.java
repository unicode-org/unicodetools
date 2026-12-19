package org.unicode.tools;

import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.VersionInfo;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.unicode.text.UCD.Normalizer;
import org.unicode.text.UCD.VersionedSymbolTable;
import org.unicode.text.utility.DiffingPrintWriter;
import org.unicode.text.utility.Settings;
import org.unicode.text.utility.Utility;

public class UnicodeSetTest {
    // Some tests use lb=HH, introduced in Unicode Version 17.0.
    public static VersionInfo MINIMUM_IMPLICIT_VERSION = VersionInfo.UNICODE_17_0;

    // Ideally we would have the parser generate an AST and we would manipulate the AST to generate
    // variants of some test cases.
    // Unfortunately the parser lives in ICU, so adding hooks there is cumbersome, so we hack away
    // with regular expressions.
    // This regular expression accepts things that are not valid property queries,
    // but in a well-formed set it should find all the perl-style queries.
    private static final Pattern PERL_STYLE_QUERY =
            Pattern.compile(
                    """
        (?<!\\\\)\\\\([Pp])\\{
            ((?:
              \\\\}
             |\\\\N\\{[^}]*\\}
             |\\\\x\\{[^}]*\\}
             |[^}]
            )*)
        \\}
        """,
                    Pattern.COMMENTS);
    // This regex would get confused by a string literal containing [::], but we
    // don’t do that in our tests.
    private static final Pattern POSIX_STYLE_QUERY =
            Pattern.compile(
                    """
        (?<!\\\\)\\[:(\\^?)
            ((?:\\\\:|:[^\\]]|[^:])*)
        :\\]
        """,
                    Pattern.COMMENTS);

    public static enum Scope {
        Syntactically_Complete,
        Minimally_Consistent,
        Consistent,
        Ill_Formed,
    }

    public static enum Feature {
        VERSION_QUALIFIER,
        PROPERTY_COMPARISON,
        REGULAR_EXPRESSION_MATCH,
        DOUBLY_NEGATED,
        LM2,
        LM3,
        LM3_IS,
        POSIX,
        PERL,
    }

    public static class TestCase {
        public final Scope scope;
        public final Set<Feature> features;
        public final Set<String> properties;
        public final Set<String> elements;
        public final Set<String> nonElements;
        public final Integer size;
        public final String expression;

        public final String context;

        private static final Pattern ELEMENT = Pattern.compile("<([^>]*)>|[^ ;<>]+");

        public TestCase(
                TestCase other, Set<Feature> alternateFeatures, String alternateExpression) {
            scope = other.scope;
            features = alternateFeatures;
            properties = other.properties;
            elements = other.elements;
            nonElements = other.nonElements;
            size = other.size;
            expression = alternateExpression;
            context = other.context;
        }

        public TestCase(String lineWithoutComments, String context) {
            final String[] fields =
                    Arrays.stream(lineWithoutComments.split(";"))
                            .map(String::strip)
                            .toArray(String[]::new);
            scope = Scope.valueOf(fields[0]);
            features =
                    fields[1].isEmpty()
                            ? Set.of()
                            : Arrays.stream(fields[1].split(" "))
                                    .map(
                                            f ->
                                                    Feature.valueOf(
                                                            f.toUpperCase(Locale.ROOT)
                                                                    .replace("-", "_")))
                                    .collect(Collectors.toCollection(TreeSet::new));
            properties =
                    fields[2].isEmpty()
                            ? Set.of()
                            : Arrays.stream(fields[2].split(" "))
                                    .collect(Collectors.toCollection(TreeSet::new));
            elements =
                    ELEMENT.matcher(fields[3])
                            .results()
                            .map(
                                    r ->
                                            r.group().startsWith("<")
                                                    ? Utility.fromHex(r.group(1))
                                                    : r.group())
                            .collect(Collectors.toCollection(TreeSet::new));
            nonElements =
                    ELEMENT.matcher(fields[4])
                            .results()
                            .map(
                                    r ->
                                            r.group().startsWith("<")
                                                    ? Utility.fromHex(r.group(1))
                                                    : r.group())
                            .collect(Collectors.toCollection(TreeSet::new));
            size = fields[5].isBlank() ? null : Integer.parseInt(fields[5]);
            expression = fields[6];

            this.context = context;
        }

        @Override
        public String toString() {
            return scope.toString()
                    + " ; "
                    + features.stream()
                            .map(f -> f.toString().toLowerCase(Locale.ROOT).replace("_", "-"))
                            .collect(Collectors.joining(" "))
                    + " ; "
                    + properties.stream().collect(Collectors.joining(" "))
                    + " ; "
                    + elements.stream()
                            .map(TestCase::printableElement)
                            .collect(Collectors.joining(" "))
                    + " ; "
                    + nonElements.stream()
                            .map(TestCase::printableElement)
                            .collect(Collectors.joining(" "))
                    + " ; "
                    + (size == null ? "" : size.toString())
                    + " ; "
                    + expression;
        }

        private static final UnicodeSet HEX_REQUIRED =
                new UnicodeSet(
                        """
                [
                    #;\\ <>
                    [:C:][:Z:]
                    [:bc=R:][:bc=AL:]
                    [:gcb=Prepend:][:gcb=Extend:][:gcb=SpacingMark:]
                ]""",
                        null,
                        VersionedSymbolTable.frozenAt(MINIMUM_IMPLICIT_VERSION));

        private static String printableElement(final String element) {
            if (!element.isEmpty()
                    && element.codePoints().noneMatch(cp -> HEX_REQUIRED.contains(cp))
                    && Normalizer.getNfcInstance().isNormalized(element)) {
                return element;
            }
            return "<" + Utility.hex(element) + ">";
        }
    }

    public static void regenerateLatest() {
        String path =
                org.unicode.text.utility.Utility.getMostRecentUnicodeDataFile(
                        "unicodeset/*/UnicodeSetTest", Settings.latestVersion, true, false);
        int lineNumber = 0;
        TreeMap<String, TestCase> posixEquivalents = new TreeMap<>();
        TreeMap<String, TestCase> perlEquivalents = new TreeMap<>();
        TreeSet<String> expressions = new TreeSet<>();
        final var lines = new ArrayList<String>();
        try {
            final var reader = new BufferedReader(new FileReader(new File(path)));
            for (final var line : (Iterable<String>) reader.lines()::iterator) {
                if (line.startsWith("# Date:")) {
                    lines.add(
                            "# Date: "
                                    + DateTimeFormatter.ofPattern("yyyy-MM-dd, HH:mm:ss' UTC'")
                                            .withZone(ZoneId.of("UTC"))
                                            .format(Instant.now()));
                    continue;
                }
                if (line.startsWith("# MINIMUM_IMPLICIT_VERSION:")) {
                    lines.add(
                            "# MINIMUM_IMPLICIT_VERSION: "
                                    + MINIMUM_IMPLICIT_VERSION.getVersionString(3, 3));
                    continue;
                }
                if (line.startsWith("# MAXIMUM_IMPLICIT_VERSION:")) {
                    lines.add(
                            "# MAXIMUM_IMPLICIT_VERSION: "
                                    + Settings.LAST_VERSION_INFO.getVersionString(3, 3));
                    continue;
                }
                if (line.startsWith("## Generated")) {
                    break;
                }
                ++lineNumber;
                final int commentPosition = line.indexOf('#');
                final String contents =
                        commentPosition >= 0 ? line.substring(0, commentPosition) : line;
                if (contents.isEmpty()) {
                    lines.add(line);
                    continue;
                }
                final var testCase = new TestCase(contents, lineNumber + ": " + line);
                if (!expressions.add(testCase.expression)) {
                    throw new IllegalArgumentException("Duplicate test case " + testCase.context);
                }
                if (testCase.features.contains(Feature.PERL)) {
                    posixEquivalents.put(
                            PERL_STYLE_QUERY
                                    .matcher(testCase.expression)
                                    .replaceAll(r -> r.group(1).equals("p") ? "[:$2:]" : "[:^$2:]"),
                            testCase);
                }
                if (testCase.features.contains(Feature.POSIX)) {
                    perlEquivalents.put(
                            POSIX_STYLE_QUERY
                                    .matcher(testCase.expression)
                                    .replaceAll(
                                            r -> r.group(1).isEmpty() ? "\\\\p{$2}" : "\\\\P{$2}"),
                            testCase);
                }
                lines.add(testCase.toString());
            }
            reader.close();
            lines.add(
                    "## Generated Perl-style equivalents of earlier POSIX-style test cases, and vice");
            lines.add("## versa.");
            for (final var entry : posixEquivalents.entrySet()) {
                if (expressions.contains(entry.getKey())) {
                    // Already tested in the generated tests.
                    continue;
                }
                final var posixFeatures = new TreeSet<>(entry.getValue().features);
                if (!POSIX_STYLE_QUERY.matcher(entry.getKey()).find()) {
                    throw new IllegalArgumentException(
                            "POSIX-style equivalent does not appear to contain a POSIX-style query: "
                                    + entry.getKey());
                }
                posixFeatures.remove(Feature.PERL);
                posixFeatures.add(Feature.POSIX);
                lines.add(new TestCase(entry.getValue(), posixFeatures, entry.getKey()).toString());
            }
            for (final var entry : perlEquivalents.entrySet()) {
                if (expressions.contains(entry.getKey())) {
                    // Already tested in the generated tests.
                    continue;
                }
                if (!PERL_STYLE_QUERY.matcher(entry.getKey()).find()) {
                    throw new IllegalArgumentException(
                            "Perl-style equivalent does not appear to contain a Perl-style query: "
                                    + entry.getKey());
                }
                final var perlFeatures = new TreeSet<>(entry.getValue().features);
                perlFeatures.remove(Feature.POSIX);
                perlFeatures.add(Feature.PERL);
                lines.add(new TestCase(entry.getValue(), perlFeatures, entry.getKey()).toString());
            }
        } catch (IOException e) {
            throw new IllegalArgumentException(e);
        }
        try (final var out = new DiffingPrintWriter(path, "")) {
            for (final String line : lines) {
                out.println(line);
            }
        }
    }
}
