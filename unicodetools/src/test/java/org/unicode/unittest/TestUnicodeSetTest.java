package org.unicode.unittest;

import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.VersionInfo;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.unicode.cldr.draft.FileUtilities;
import org.unicode.props.UnicodeProperty;
import org.unicode.text.UCD.VersionedSymbolTable;
import org.unicode.text.utility.Settings;
import org.unicode.text.utility.Utility;
import org.unicode.tools.UnicodeSetTest;
import org.unicode.tools.UnicodeSetTest.Feature;

public class TestUnicodeSetTest extends TestFmwkMinusMinus {
    private static final Pattern POSIX_START = Pattern.compile("(?<!\\\\)\\[:");
    private static final Pattern PERL_START = Pattern.compile("(?<!\\\\)\\\\[pP]\\{");

    private static class UnicodeSetTestSymbolTable extends VersionedSymbolTable {

        public UnicodeSetTestSymbolTable(VersionInfo version) {
            super(version);
        }

        public Set<String> properties = new TreeSet<>();
        public Set<UnicodeSetTest.Feature> features = new TreeSet<>();

        @Override
        protected void notifyAliasMatch(String query, String alias) {
            if (!query.equals(alias)) {
                if (UnicodeProperty.toUnicode5Skeleton(query)
                        .equals(UnicodeProperty.toUnicode5Skeleton(alias))) {
                    features.add(UnicodeSetTest.Feature.LM3);
                } else {
                    features.add(UnicodeSetTest.Feature.LM3_IS);
                }
            }
        }

        @Override
        protected void notifyNameMatch(String query, String name) {
            if (!query.equals(name)) {
                features.add(UnicodeSetTest.Feature.LM2);
            }
        }

        @Override
        protected void notifyUsedProperty(UnicodeProperty property) {
            properties.add(property.getName());
        }

        @Override
        protected void notifyVersionQualifier() {
            features.add(UnicodeSetTest.Feature.VERSION_QUALIFIER);
        }

        @Override
        protected void notifyPropertyComparison() {
            features.add(UnicodeSetTest.Feature.PROPERTY_COMPARISON);
        }

        @Override
        protected void notifyRegularExpressionMatch() {
            features.add(UnicodeSetTest.Feature.REGULAR_EXPRESSION_MATCH);
        }
    }

    public void verify(UnicodeSetTest.TestCase testCase, VersionInfo implicitVersion) {
        final String context =
                testCase.context
                        + " with implicit version "
                        + implicitVersion.getVersionString(2, 3);
        if (testCase.scope == UnicodeSetTest.Scope.Ill_Formed) {
            assertEquals(
                    "Ill-formed test must not expect elements:\n" + context,
                    0,
                    testCase.elements.size());
            assertEquals(
                    "Ill-formed test must not expect non-elements:\n" + context,
                    0,
                    testCase.nonElements.size());
            assertEquals("Ill-formed test must not expect size:\n" + context, null, testCase.size);
        }
        UnicodeSet setUnderTest = null;
        final var symbolTable = new UnicodeSetTestSymbolTable(implicitVersion);
        try {
            setUnderTest = new UnicodeSet(testCase.expression, null, symbolTable);
            if (testCase.scope == UnicodeSetTest.Scope.Ill_Formed) {
                System.out.println(
                        "+++ Extension: "
                                + testCase.expression
                                + " = "
                                + setUnderTest.complement().complement()
                                + " for\n    "
                                + context);
            }
        } catch (Exception e) {
            if (e.getMessage().contains("doubly negated property-query")) {
                // ICU does not support doubly-negated property queries; transform the expression
                // into a non-negated property query, and validate that.
                symbolTable.features.add(Feature.DOUBLY_NEGATED);
                setUnderTest =
                        new UnicodeSet(
                                testCase.expression
                                        .replaceAll("\\\\P\\{([^}]*)≠", "\\\\p{$1=")
                                        .replaceAll("\\[:\\^([^:]*)≠", "[:$1="),
                                null,
                                symbolTable);
            } else if (testCase.expression.equals("[{ [ a - z}]")
                    && e.getMessage()
                            .contains(
                                    "Unescaped Pattern_White_Space in UnicodeSet string literals is prohibited until ICU 81")) {
                setUnderTest =
                        new UnicodeSet(
                                testCase.expression.replaceAll(" ", "\\\\ "), null, symbolTable);
            } else {
                if (testCase.scope != UnicodeSetTest.Scope.Ill_Formed) {
                    errln("*** Parse error " + e.getMessage() + " for " + context);
                }
                return;
            }
        }
        if (testCase.scope != UnicodeSetTest.Scope.Ill_Formed) {
            if (POSIX_START.matcher(testCase.expression).find()) {
                symbolTable.features.add(UnicodeSetTest.Feature.POSIX);
            }
            if (PERL_START.matcher(testCase.expression).find()) {
                symbolTable.features.add(UnicodeSetTest.Feature.PERL);
            }
        }
        if (!testCase.features.equals(symbolTable.features)) {
            if (!testCase.features.containsAll(symbolTable.features)) {
                final var unexpected = new TreeSet<>(symbolTable.features);
                unexpected.removeAll(testCase.features);
                errln(
                        "*** Evaluation depended on unexpected features "
                                + unexpected.stream()
                                        .map(UnicodeSetTest.Feature::toString)
                                        .collect(Collectors.joining(", "))
                                + " for\n    "
                                + context);
            }
            if (!symbolTable.features.containsAll(testCase.features)) {
                final var expected = new TreeSet<>(testCase.features);
                expected.removeAll(symbolTable.features);
                errln(
                        "*** Evaluation did not depend on expected features "
                                + expected.stream()
                                        .map(UnicodeSetTest.Feature::toString)
                                        .collect(Collectors.joining(", "))
                                + " for\n    "
                                + context);
            }
        }
        if (!testCase.properties.equals(symbolTable.properties)) {
            if (!testCase.properties.containsAll(symbolTable.properties)) {
                final var unexpected = new TreeSet<>(symbolTable.properties);
                unexpected.removeAll(testCase.properties);
                errln(
                        "*** Evaluation depended on unexpected properties "
                                + unexpected.stream().collect(Collectors.joining(", "))
                                + " for\n    "
                                + context);
            }
            if (!symbolTable.properties.containsAll(testCase.properties)) {
                final var expected = new TreeSet<>(testCase.properties);
                expected.removeAll(symbolTable.properties);
                errln(
                        "*** Evaluation did not depend on expected properties "
                                + expected.stream().collect(Collectors.joining(", "))
                                + " for\n    "
                                + context);
            }
        }
        for (final String element : testCase.elements) {
            if (!setUnderTest.contains(element)) {
                errln("*** element <" + Utility.hex(element) + "> " + element + " for\n" + context);
            }
        }
        for (final String element : testCase.nonElements) {
            if (setUnderTest.contains(element)) {
                errln(
                        "*** non-element <"
                                + Utility.hex(element)
                                + "> "
                                + element
                                + " for\n"
                                + context);
            }
        }
        if (testCase.size != null) {
            if (setUnderTest.size() != testCase.size) {
                errln("*** size is " + setUnderTest.size() + " for\n" + context);
            }
        }
    }

    @Test
    void testLatest() {
        String path =
                org.unicode.text.utility.Utility.getMostRecentUnicodeDataFile(
                        "unicodeset/*/UnicodeSetTest", Settings.latestVersion, true, false);
        int lineNumber = 0;
        for (final String line : FileUtilities.in("", path)) {
            ++lineNumber;
            final int commentPosition = line.indexOf('#');
            if (commentPosition == 0 && line.length() >= 2 && line.charAt(1) == '#') {
                System.out.println(line);
            }
            final String contents =
                    commentPosition >= 0 ? line.substring(0, commentPosition) : line;
            if (contents.isEmpty()) {
                continue;
            }
            final var testCase = new UnicodeSetTest.TestCase(contents, lineNumber + ": " + line);
            verify(testCase, Settings.LATEST_VERSION_INFO);
        }
    }

    @Test
    void testAllApplicableVersions() {
        String path =
                org.unicode.text.utility.Utility.getMostRecentUnicodeDataFile(
                        "unicodeset/*/UnicodeSetTest", Settings.latestVersion, true, false);
        int lineNumber = 0;
        for (final String line : FileUtilities.in("", path)) {
            ++lineNumber;
            final int commentPosition = line.indexOf('#');
            if (commentPosition == 0 && line.length() >= 2 && line.charAt(1) == '#') {
                System.out.println(line);
            }
            final String contents =
                    commentPosition >= 0 ? line.substring(0, commentPosition) : line;
            if (contents.isEmpty()) {
                continue;
            }
            final var testCase = new UnicodeSetTest.TestCase(contents, lineNumber + ": " + line);
            if (!testCase.properties.isEmpty()) {
                for (final var version : Utility.UNICODE_VERSIONS) {
                    if (version.compareTo(UnicodeSetTest.MINIMUM_IMPLICIT_VERSION) < 0) {
                        continue;
                    }
                    verify(testCase, version);
                }
            }
        }
    }
}
