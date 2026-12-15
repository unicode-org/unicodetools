package org.unicode.tools;

import com.ibm.icu.util.VersionInfo;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.unicode.cldr.draft.FileUtilities;
import org.unicode.text.utility.DiffingPrintWriter;
import org.unicode.text.utility.Settings;
import org.unicode.text.utility.Utility;

public class UnicodeSetTest {
    // One test uses kEH_Desc, introduced in 16.0.
    public static VersionInfo MINIMUM_IMPLICIT_VERSION = VersionInfo.UNICODE_16_0;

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
                    fields[3].isEmpty()
                            ? Set.of()
                            : Arrays.stream(
                                            fields[3]
                                                    .replaceFirst("^ *<", "")
                                                    .replaceFirst("> *$", "")
                                                    .split("> <"))
                                    .map(Utility::fromHex)
                                    .collect(Collectors.toCollection(TreeSet::new));
            nonElements =
                    fields[4].isEmpty()
                            ? Set.of()
                            : Arrays.stream(
                                            fields[4]
                                                    .replaceFirst("^ *<", "")
                                                    .replaceFirst("> *$", "")
                                                    .split("> <"))
                                    .map(Utility::fromHex)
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
                            .map(e -> "<" + Utility.hex(e) + ">")
                            .collect(Collectors.joining(" "))
                    + " ; "
                    + nonElements.stream()
                            .map(e -> "<" + Utility.hex(e) + ">")
                            .collect(Collectors.joining(" "))
                    + " ; "
                    + (size == null ? "" : size.toString())
                    + " ; "
                    + expression;
        }
    }

    public static void regenerateLatest() {
        String path =
                org.unicode.text.utility.Utility.getMostRecentUnicodeDataFile(
                        "unicodeset/*/UnicodeSetTest", Settings.latestVersion, true, false);
        int lineNumber = 0;
        try (final var out = new DiffingPrintWriter(path, "")) {
            for (final String line : FileUtilities.in("", path)) {
                if (line.startsWith("# Date:")) {
                    out.println(
                            "# Date: "
                                    + DateTimeFormatter.ofPattern("yyyy-MM-dd, HH:mm:ss' UTC'")
                                            .withZone(ZoneId.of("UTC"))
                                            .format(Instant.now()));
                    continue;
                }
                if (line.startsWith("# MINIMUM_IMPLICIT_VERSION:")) {
                    out.println(
                            "# MINIMUM_IMPLICIT_VERSION: "
                                    + MINIMUM_IMPLICIT_VERSION.getVersionString(3, 3));
                    continue;
                }
                if (line.startsWith("# MAXIMUM_IMPLICIT_VERSION:")) {
                    out.println(
                            "# MAXIMUM_IMPLICIT_VERSION: "
                                    + Settings.LAST_VERSION_INFO.getVersionString(3, 3));
                    continue;
                }
                ++lineNumber;
                final int commentPosition = line.indexOf('#');
                final String contents =
                        commentPosition >= 0 ? line.substring(0, commentPosition) : line;
                if (contents.isEmpty()) {
                    out.println(line);
                    continue;
                }
                final var testCase = new TestCase(contents, lineNumber + ": " + line);
                out.println(testCase.toString());
            }
        }
    }
}
