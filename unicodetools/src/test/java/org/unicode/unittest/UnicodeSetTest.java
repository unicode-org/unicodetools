package org.unicode.unittest;

import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.VersionInfo;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.unicode.cldr.draft.FileUtilities;
import org.unicode.props.UnicodeProperty;
import org.unicode.text.UCD.VersionedSymbolTable;
import org.unicode.text.utility.Settings;
import org.unicode.text.utility.Utility;

public class UnicodeSetTest extends TestFmwkMinusMinus {
    // One test uses kEH_Desc, introduced in 16.0.
    private static VersionInfo MINIMUM_IMPLICIT_VERSION = VersionInfo.UNICODE_16_0;

    private static enum Scope {
        Syntactically_Complete,
        Minimally_Consistent,
        Consistent,
        Ill_Formed,
    }

    private static enum SpecialPurposeFeature {
        VERSION_QUALIFIER,
        PROPERTY_COMPARISON,
        REGULAR_EXPRESSION_MATCH,
    }

    private static class UnicodeSetTestSymbolTable extends VersionedSymbolTable {

        public UnicodeSetTestSymbolTable(VersionInfo version) {
            super(version);
        }

        public Set<String> properties = new TreeSet<>();
        public Set<SpecialPurposeFeature> specialPurposeFeatures = new TreeSet<>();

        @Override
        protected void notifyUsedProperty(UnicodeProperty property) {
            properties.add(property.getName());
        }

        @Override
        protected void notifyVersionQualifier() {
            specialPurposeFeatures.add(SpecialPurposeFeature.VERSION_QUALIFIER);
        }

        @Override
        protected void notifyPropertyComparison() {
            specialPurposeFeatures.add(SpecialPurposeFeature.PROPERTY_COMPARISON);
        }

        @Override
        protected void notifyRegularExpressionMatch() {
            specialPurposeFeatures.add(SpecialPurposeFeature.REGULAR_EXPRESSION_MATCH);
        }
    }

    private static class TestCase {
        public final Scope scope;
        public final Set<SpecialPurposeFeature> specialPurposeFeatures;
        public final Set<String> properties;
        public final Set<String> elements;
        public final Set<String> nonElements;
        public final Integer size;
        public final String expression;

        private final String context;

        public TestCase(String lineWithoutComments, String context) {
            final String[] fields =
                    Arrays.stream(lineWithoutComments.split(";"))
                            .map(String::strip)
                            .toArray(String[]::new);
            scope = Scope.valueOf(fields[0]);
            specialPurposeFeatures =
                    fields[1].isEmpty()
                            ? Set.of()
                            : Arrays.stream(fields[1].split(" "))
                                    .map(
                                            f ->
                                                    SpecialPurposeFeature.valueOf(
                                                            f.toUpperCase(Locale.ROOT)
                                                                    .replace("-", "_")))
                                    .collect(Collectors.toSet());
            properties =
                    fields[2].isEmpty()
                            ? Set.of()
                            : new TreeSet<>(Arrays.stream(fields[2].split(" ")).toList());
            elements =
                    fields[3].isEmpty()
                            ? Set.of()
                            : Arrays.stream(
                                            fields[3]
                                                    .replaceFirst("^ *<", "")
                                                    .replaceFirst("> *$", "")
                                                    .split("> <"))
                                    .map(Utility::fromHex)
                                    .collect(Collectors.toSet());
            nonElements =
                    fields[4].isEmpty()
                            ? Set.of()
                            : Arrays.stream(
                                            fields[4]
                                                    .replaceFirst("^ *<", "")
                                                    .replaceFirst("> *$", "")
                                                    .split("> <"))
                                    .map(Utility::fromHex)
                                    .collect(Collectors.toSet());
            size = fields[5].isBlank() ? null : Integer.parseInt(fields[5]);
            expression = fields[6];

            this.context = context;
        }

        public void verify(TestFmwkMinusMinus test, VersionInfo implicitVersion) {
            final String context =
                    this.context
                            + " with implicit version "
                            + implicitVersion.getVersionString(2, 3);
            if (scope == Scope.Ill_Formed) {
                test.assertEquals(
                        "Ill-formed test must not expect elements:\n" + context,
                        0,
                        elements.size());
                test.assertEquals(
                        "Ill-formed test must not expect non-elements:\n" + context,
                        0,
                        nonElements.size());
                test.assertEquals("Ill-formed test must not expect size:\n" + context, null, size);
            }
            UnicodeSet setUnderTest = null;
            final var symbolTable = new UnicodeSetTestSymbolTable(implicitVersion);
            try {
                setUnderTest = new UnicodeSet(expression, null, symbolTable);
                if (scope == Scope.Ill_Formed) {
                    System.out.println(
                            "+++ Extension: "
                                    + expression
                                    + " = "
                                    + setUnderTest.complement().complement()
                                    + " for\n    "
                                    + context);
                }
            } catch (Exception e) {
                if (e.getMessage().contains("doubly negated property-query")
                        || e.getMessage()
                                .contains(
                                        "Unescaped Pattern_White_Space in UnicodeSet string literals is prohibited until ICU 81")) {
                    System.out.println(
                            "--- Restriction: " + e.getMessage() + " for\n    " + context);
                } else if (scope != Scope.Ill_Formed) {
                    test.errln("*** Parse error " + e.getMessage() + " for " + context);
                }
                return;
            }
            if (!specialPurposeFeatures.equals(symbolTable.specialPurposeFeatures)) {
                if (!specialPurposeFeatures.containsAll(symbolTable.specialPurposeFeatures)) {
                    final var unexpected = new TreeSet<>(symbolTable.specialPurposeFeatures);
                    unexpected.removeAll(specialPurposeFeatures);
                    test.errln(
                            "*** Evaluation depended on unexpected special-purpose features "
                                    + unexpected.stream()
                                            .map(SpecialPurposeFeature::toString)
                                            .collect(Collectors.joining(", "))
                                    + " for\n    "
                                    + context);
                }
                if (!symbolTable.specialPurposeFeatures.containsAll(specialPurposeFeatures)) {
                    final var expected = new TreeSet<>(specialPurposeFeatures);
                    expected.removeAll(symbolTable.specialPurposeFeatures);
                    test.errln(
                            "*** Evaluation did not depend on expected special-purpose features "
                                    + expected.stream()
                                            .map(SpecialPurposeFeature::toString)
                                            .collect(Collectors.joining(", "))
                                    + " for\n    "
                                    + context);
                }
            }
            if (!properties.equals(symbolTable.properties)) {
                if (!properties.containsAll(symbolTable.properties)) {
                    final var unexpected = new TreeSet<>(symbolTable.properties);
                    unexpected.removeAll(properties);
                    test.errln(
                            "*** Evaluation depended on unexpected properties "
                                    + unexpected.stream().collect(Collectors.joining(", "))
                                    + " for\n    "
                                    + context);
                }
                if (!symbolTable.properties.containsAll(properties)) {
                    final var expected = new TreeSet<>(properties);
                    expected.removeAll(symbolTable.properties);
                    test.errln(
                            "*** Evaluation did not depend on expected properties "
                                    + expected.stream().collect(Collectors.joining(", "))
                                    + " for\n    "
                                    + context);
                }
            }
            for (final String element : elements) {
                if (!setUnderTest.contains(element)) {
                    test.errln(
                            "*** element <"
                                    + Utility.hex(element)
                                    + "> "
                                    + element
                                    + " for\n"
                                    + context);
                }
            }
            for (final String element : nonElements) {
                if (setUnderTest.contains(element)) {
                    test.errln(
                            "*** non-element <"
                                    + Utility.hex(element)
                                    + "> "
                                    + element
                                    + " for\n"
                                    + context);
                }
            }
            if (size != null) {
                if (setUnderTest.size() != size) {
                    test.errln("*** size is " + setUnderTest.size() + " for\n" + context);
                }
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
            final var testCase = new TestCase(contents, lineNumber + ": " + line);
            testCase.verify(this, Settings.LATEST_VERSION_INFO);
            if (!testCase.properties.isEmpty()) {
                for (final var version : Utility.UNICODE_VERSIONS) {
                    if (version.compareTo(MINIMUM_IMPLICIT_VERSION) < 0) {
                        continue;
                    }
                    testCase.verify(this, version);
                }
            }
        }
    }
}
