package org.unicode.propstest;

import static org.unicode.propstest.TestProperties.ArabicPatternLocation.*;

import com.ibm.icu.dev.util.CollectionUtilities;
import com.ibm.icu.impl.UnicodeMap;
import com.ibm.icu.impl.UnicodeMap.EntryRange;
import com.ibm.icu.impl.Utility;
import com.ibm.icu.text.NumberFormat;
import com.ibm.icu.text.Transform;
import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.text.UnicodeSetIterator;
import com.ibm.icu.util.VersionInfo;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.unicode.cldr.draft.FileUtilities;
import org.unicode.cldr.util.Counter;
import org.unicode.props.GenerateEnums;
import org.unicode.props.IndexUnicodeProperties;
import org.unicode.props.IndexUnicodeProperties.DefaultValueType;
import org.unicode.props.PropertyNames;
import org.unicode.props.PropertyType;
import org.unicode.props.PropertyValueSets;
import org.unicode.props.UcdProperty;
import org.unicode.props.UcdPropertyValues;
import org.unicode.props.UcdPropertyValues.Age_Values;
import org.unicode.props.UcdPropertyValues.Binary;
import org.unicode.props.UcdPropertyValues.General_Category_Values;
import org.unicode.props.UcdPropertyValues.Line_Break_Values;
import org.unicode.props.UcdPropertyValues.Numeric_Type_Values;
import org.unicode.props.UcdPropertyValues.Script_Values;
import org.unicode.props.UnicodeProperty;
import org.unicode.props.ValueCardinality;
import org.unicode.text.UCD.Default;
import org.unicode.text.UCD.Normalizer;
import org.unicode.text.utility.Settings;
import org.unicode.text.utility.UTF16Plus;
import org.unicode.tools.emoji.EmojiData;
import org.unicode.unittest.TestFmwkMinusMinus;

public class TestProperties extends TestFmwkMinusMinus {

    // TODO generate list of versions, plus 'latest'

    private static final IndexUnicodeProperties iup =
            IndexUnicodeProperties.make(GenerateEnums.ENUM_VERSION);
    private static final UnicodeMap<String> newName = iup.load(UcdProperty.Name);
    private static final UnicodeMap<String> blocks = iup.load(UcdProperty.Block);
    private static final IndexUnicodeProperties lastVersion = IndexUnicodeProperties.make("6.3");
    private static final UnicodeMap<String> generalCategory =
            iup.load(UcdProperty.General_Category);
    private static final UnicodeSet newChars =
            iup.load(UcdProperty.Age).getSet(UcdPropertyValues.Age_Values.V7_0.name());
    private static final UnicodeMap<String> nameMap = iup.load(UcdProperty.Name);

    @Test
    public void TestMathClass() {
        // This test checks that we find the data files across versioning transitions.
        assertEquals(
                "Math_Class of ! in the latest revision",
                "Closing",
                IndexUnicodeProperties.make(Settings.latestVersion)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('!'));
        // Revision 17 corresponds to Unicode Version 17.0; its data files are numbered 17.0.0.
        assertEquals(
                "Math_Class of ! in the revision for 17.0",
                "Closing",
                IndexUnicodeProperties.make(VersionInfo.UNICODE_17_0)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('!'));
        // The revision before revision 17 for 17.0 was revision 15 for 9.0.
        assertEquals(
                "Math_Class of ! in the revision for 16.0",
                "Normal",
                IndexUnicodeProperties.make(VersionInfo.UNICODE_16_0)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('!'));
        assertEquals(
                "Math_Class of ! in the revision for 9.0",
                "Normal",
                IndexUnicodeProperties.make(VersionInfo.UNICODE_9_0)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('!'));
        // There were no data file changes between revisions 14 (7.0) and 15 (9.0).
        // Revision 13 was for 6.1, and added some Math_Class assignments.
        assertEquals(
                "Math_Class of ⭅ in the revision for 9.0",
                "Relation",
                IndexUnicodeProperties.make(VersionInfo.UNICODE_9_0)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('⭅'));
        assertEquals(
                "Math_Class of ⭅ in the revision for 7.0",
                "Relation",
                IndexUnicodeProperties.make(VersionInfo.UNICODE_7_0)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('⭅'));
        assertEquals(
                "Math_Class of ⭅ in the revision for 6.2",
                "None",
                IndexUnicodeProperties.make(VersionInfo.UNICODE_6_2)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('⭅'));
        assertEquals(
                "Math_Class of ⭅ in the revision for 6.1",
                "None",
                IndexUnicodeProperties.make(VersionInfo.UNICODE_6_1)
                        .getProperty(UcdProperty.Math_Class)
                        .getValue('⭅'));
    }

    @Test
    public void TestPropertyValuesSetCoverage() {
        EnumSet<General_Category_Values> all = EnumSet.allOf(General_Category_Values.class);
        all.removeAll(PropertyValueSets.CONTROL);
        all.removeAll(PropertyValueSets.LETTER);
        all.removeAll(PropertyValueSets.MARK);
        all.removeAll(PropertyValueSets.NUMBER);
        all.removeAll(PropertyValueSets.PUNCTUATION);
        all.removeAll(PropertyValueSets.SEPARATOR);
        all.removeAll(PropertyValueSets.SYMBOL);
        all.removeAll(
                EnumSet.of(
                        General_Category_Values.Other,
                        General_Category_Values.Letter,
                        General_Category_Values.Cased_Letter,
                        General_Category_Values.Mark,
                        General_Category_Values.Number,
                        General_Category_Values.Punctuation,
                        General_Category_Values.Separator,
                        General_Category_Values.Symbol));
        assertEquals("", Collections.EMPTY_SET, all);
    }

    @Test
    public void TestNames() {
        for (Binary value : Binary.values()) {
            PropertyNames<Binary> propNames = value.getNames();
            for (String name : propNames.getAllNames()) {
                assertEquals("", value, Binary.forName(name));
            }
        }
        for (Line_Break_Values value : Line_Break_Values.values()) {
            PropertyNames<Line_Break_Values> propValueNames = value.getNames();
            for (String name : propValueNames.getAllNames()) {
                assertEquals(name, value, Line_Break_Values.forName(name));
            }
        }
    }

    @Disabled("Broken")
    @Test
    public void TestAAEmoji() {
        EmojiData emojiData = EmojiData.EMOJI_DATA;
        {
            UnicodeMap<Binary> emoji = iup.loadEnum(UcdProperty.Emoji, Binary.class);
            assertSameContents(
                    "Emoji", emojiData.getSingletonsWithoutDefectives(), emoji.getSet(Binary.Yes));
        }
        {
            UnicodeMap<Binary> presentation =
                    iup.loadEnum(UcdProperty.Emoji_Presentation, Binary.class);
            assertSameContents(
                    "Emoji_Presentation",
                    emojiData.getEmojiPresentationSet(),
                    presentation.getSet(Binary.Yes));
        }
        {
            UnicodeMap<Binary> modifiers = iup.loadEnum(UcdProperty.Emoji_Modifier, Binary.class);
            assertSameContents("Emoji_Modifier", EmojiData.MODIFIERS, modifiers.getSet(Binary.Yes));
        }
        {
            UnicodeMap<Binary> bases = iup.loadEnum(UcdProperty.Emoji_Modifier_Base, Binary.class);
            assertSameContents(
                    "Emoji_Modifier_Base", emojiData.getModifierBases(), bases.getSet(Binary.Yes));
        }
    }

    private void assertSameContents(String string, UnicodeSet a, UnicodeSet b) {
        if (!a.equals(b)) {
            assertEquals(
                    string + " (missing)", "[]", new UnicodeSet(a).removeAll(b).toPattern(false));
            assertEquals(
                    string + " (extra)", "[]", new UnicodeSet(b).removeAll(a).toPattern(false));
        } else {
            logln(string + " OK:\t" + a.toPattern(false));
        }
    }

    private <T> void showByValue(
            UcdProperty prop, UnicodeMap<T> emojiStyle, ValueCardinality cardinality) {
        TreeSet<T> sorted =
                cardinality == ValueCardinality.Singleton
                        ? new TreeSet<T>()
                        : new TreeSet<T>(new SetComparator());
        sorted.addAll(emojiStyle.values());
        for (T value : sorted) {
            if (value == Binary.No) {
                continue;
            }
            UnicodeSet us = emojiStyle.getSet(value);
            logln("\t" + value + ":\t" + us.size() + "\t" + us.toPattern(false));
        }
    }

    //    public static <T extends Comparable, U extends Set<T>> int compare(U o1, U o2) {
    //        int diff = o1.size() - o2.size();
    //        if (diff != 0) {
    //            return diff;
    //        }
    //        Collection<T> x1 = SortedSet.class.isInstance(o1) ? o1 : new TreeSet<T>(o1);
    //        Collection<T> x2 = SortedSet.class.isInstance(o2) ? o2 : new TreeSet<T>(o2);
    //        return CollectionUtilities.compare(x1, x2);
    //    }

    public static class SetComparator<T extends Comparable> implements Comparator<Set<T>> {
        public int compare(Set<T> o1, Set<T> o2) {
            return CollectionUtilities.compare((Collection<T>) o1, (Collection<T>) o2);
        }
    }
    ;

    @Test
    public void TestAAScripts() {
        UnicodeMap<String> scriptInfo = iup.load(UcdProperty.Script);
        UnicodeSet unknownScript =
                scriptInfo.getSet(UcdPropertyValues.Script_Values.Unknown.toString());
        unknownScript
                .removeAll(
                        generalCategory.getSet(
                                UcdPropertyValues.General_Category_Values.Unassigned.toString()))
                .removeAll(
                        generalCategory.getSet(
                                UcdPropertyValues.General_Category_Values.Private_Use.toString()))
                .removeAll(
                        generalCategory.getSet(
                                UcdPropertyValues.General_Category_Values.Surrogate.toString()));
        UnicodeSet unknownMarks =
                new UnicodeSet(
                                generalCategory.getSet(
                                        UcdPropertyValues.General_Category_Values.Nonspacing_Mark
                                                .toString()))
                        .addAll(
                                generalCategory.getSet(
                                        UcdPropertyValues.General_Category_Values.Enclosing_Mark
                                                .toString()))
                        .addAll(
                                generalCategory.getSet(
                                        UcdPropertyValues.General_Category_Values.Spacing_Mark
                                                .toString()))
                        .retainAll(unknownScript);
        unknownScript.removeAll(unknownMarks);
        assertEquals("Missing Inherited", UnicodeSet.EMPTY, unknownMarks);
        assertEquals("Missing Common", UnicodeSet.EMPTY, unknownScript);
        for (UnicodeSetIterator it = new UnicodeSetIterator(unknownScript); it.nextRange(); ) {
            logln(
                    Utility.hex(it.codepoint)
                            + ".."
                            + Utility.hex(it.codepointEnd)
                            + "; Common # ("
                            + generalCategory.get(it.codepoint)
                            + ".."
                            + generalCategory.get(it.codepointEnd)
                            + ") "
                            + nameMap.get(it.codepoint)
                            + ".."
                            + nameMap.get(it.codepointEnd));
        }
    }

    @Test
    public void TestNFCQuickCheck() {
        checkQuickCheckOnNormalizationTest(Default.nfc(), iup.load(UcdProperty.NFC_Quick_Check));
    }

    @Test
    public void TestNFKCQuickCheck() {
        checkQuickCheckOnNormalizationTest(Default.nfkc(), iup.load(UcdProperty.NFKC_Quick_Check));
    }

    private void checkQuickCheckOnNormalizationTest(
            Normalizer normalizer, UnicodeMap<String> isAllowed) {
        String normalizationTest =
                org.unicode.text.utility.Utility.getMostRecentUnicodeDataFile(
                        "NormalizationTest", GenerateEnums.ENUM_VERSION, true, false);
        String partLine = null;
        for (String line : FileUtilities.in("", normalizationTest)) {
            line = line.trim();
            if (line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("@Part")) {
                partLine = line;
                continue;
            }
            String[] parts = Arrays.copyOfRange(line.split(";"), 0, 5);
            for (String part : parts) {
                checkQuickCheck(
                        normalizer,
                        isAllowed,
                        org.unicode.text.utility.Utility.fromHex(part),
                        partLine);
            }
        }
    }

    private void checkQuickCheck(
            Normalizer normalizer, UnicodeMap<String> isAllowed, String testCase, String context) {
        if (testCase.equals(normalizer.normalize(testCase))) {
            if (quickCheck(isAllowed, testCase) == NO) {
                errln(
                        normalizer.getName()
                                + " quickCheck returns NO for normalized string "
                                + Default.ucd().getName(testCase)
                                + " ("
                                + context
                                + ")");
            }
        } else {
            if (quickCheck(isAllowed, testCase) == YES) {
                errln(
                        normalizer.getName()
                                + " quickCheck returns YES for non-normalized string "
                                + Default.ucd().getName(testCase)
                                + " ("
                                + context
                                + ")");
            }
        }
    }

    private static final int NO = 0, YES = 1, MAYBE = -1;

    // From UAX #15.
    private static int quickCheck(UnicodeMap<String> isAllowed, String source) {
        short lastCanonicalClass = 0;
        int result = YES;
        for (int i = 0; i < source.length(); ++i) {
            int ch = source.codePointAt(i);
            if (Character.isSupplementaryCodePoint(ch)) ++i;
            short canonicalClass = Default.ucd().getCombiningClass(ch);
            if (lastCanonicalClass > canonicalClass && canonicalClass != 0) {
                return NO;
            }
            String check = isAllowed.getValue(ch);
            if (check.toUpperCase().equals("NO")) return NO;
            if (check.toUpperCase().equals("MAYBE")) result = MAYBE;
            lastCanonicalClass = canonicalClass;
        }
        return result;
    }

    @Test
    public void TestNFCQuickCheckConsistency() {
        UnicodeMap<String> nfcqc = iup.load(UcdProperty.NFC_Quick_Check);
        UnicodeMap<String> dm = iup.load(UcdProperty.Decomposition_Mapping);
        UnicodeMap<String> dt = iup.load(UcdProperty.Decomposition_Type);
        for (String codepoint : nfcqc.getSet("Yes")) {
            if (!dt.getValue(codepoint).equals("Canonical")) {
                continue;
            }
            String decompositionFirst = UTF16Plus.codePointSubstringAt(dm.getValue(codepoint), 0);
            String decompositionFirstNFCQC = nfcqc.getValue(decompositionFirst);
            if (!decompositionFirstNFCQC.equals("Yes")) {
                errln(
                        "U+"
                                + getCodeAndName(codepoint)
                                + " has NFC_QC=Yes, but its (canonical) Decomposition_Mapping starts with U+"
                                + getCodeAndName(decompositionFirst)
                                + ", which has NFC_QC="
                                + decompositionFirstNFCQC);
            }
        }
    }

    @Test
    public void TestNFKCQuickCheckConsistency() {
        UnicodeMap<String> nfkcqc = iup.load(UcdProperty.NFKC_Quick_Check);
        UnicodeMap<String> dm = iup.load(UcdProperty.Decomposition_Mapping);
        for (String codepoint : nfkcqc.getSet("Yes")) {
            String decompositionFirst = UTF16Plus.codePointSubstringAt(dm.getValue(codepoint), 0);
            String decompositionFirstNFKCQC = nfkcqc.getValue(decompositionFirst);
            if (!decompositionFirstNFKCQC.equals("Yes")) {
                errln(
                        "U+"
                                + getCodeAndName(codepoint)
                                + " has NFKC_QC=Yes, but its Decomposition_Mapping starts with U+"
                                + getCodeAndName(decompositionFirst)
                                + ", which has NFKC_QC="
                                + decompositionFirstNFKCQC);
            }
        }
    }

    enum ArabicPatternLocation {
        BELOW,
        WITHIN,
        ABOVE
    }

    @Test
    void TestArabicShapingSchematicNames() {
        // Check that the grammar from L2/11-092 and the associated rules apply to the schematic
        // names of Arabic joining characters.
        // The grammar is regular, but since we need to check some semantics and we want decent
        // error messages, we parse various bits by hand. This might want a separate lexer
        // eventually, but it is just about manageable for now…
        final UnicodeProperty script = iup.getProperty(UcdProperty.Script);
        final UnicodeProperty jg = iup.getProperty(UcdProperty.Joining_Group);
        final UnicodeProperty schematicName =
                iup.getProperty(UcdProperty.Arabic_Shaping_Schematic_Name);
        final UnicodeSet grammarScope =
                script.getSet("Arabic").removeAll(jg.getSet("No_Joining_Group"));

        class Dots {
            Dots(int count, ArabicPatternLocation location) {
                this.count = count;
                this.location = location;
            }

            int count;
            ArabicPatternLocation location;
        }
        final Map<UcdPropertyValues.Joining_Group_Values, Dots> dottedGroups =
                Map.of(
                        UcdPropertyValues.Joining_Group_Values.Beh, new Dots(1, BELOW),
                        UcdPropertyValues.Joining_Group_Values.Feh, new Dots(1, ABOVE),
                        UcdPropertyValues.Joining_Group_Values.Noon, new Dots(1, ABOVE),
                        UcdPropertyValues.Joining_Group_Values.Qaf, new Dots(2, ABOVE),
                        UcdPropertyValues.Joining_Group_Values.Rohingya_Yeh, new Dots(2, BELOW),
                        UcdPropertyValues.Joining_Group_Values.Teh_Marbuta, new Dots(2, ABOVE),
                        UcdPropertyValues.Joining_Group_Values.Teh_Marbuta_Goal, new Dots(2, ABOVE),
                        UcdPropertyValues.Joining_Group_Values.Yeh, new Dots(2, BELOW),
                        // New dotted groups not in L2/11-092:
                        UcdPropertyValues.Joining_Group_Values.Crown_Beh, new Dots(1, BELOW),
                        UcdPropertyValues.Joining_Group_Values.Crown_Feh, new Dots(1, ABOVE));
        final Pattern prefix = Pattern.compile("HIGH HAMZA (?<remainder>.*)");
        final Pattern suffixPart = Pattern.compile(" WITH (?<remainder>.*)");
        final Pattern patternLocation =
                Pattern.compile(
                        " (?<location>"
                                + Arrays.stream(ArabicPatternLocation.values())
                                        .map(ArabicPatternLocation::toString)
                                        .collect(Collectors.joining("|"))
                                + ")\\b(?<remainder>.*)");
        final Pattern patternUnit =
                Pattern.compile(
                        "("
                                // We split the unqualified dots to check for non-minimal
                                // representations, e.g., DOTLESS BEH WITH DOT BELOW.
                                + "(?<dots>(?<plainDots>DOT"
                                + "|2 DOTS"
                                + "|3 DOTS"
                                + "|4 DOTS)"
                                + "|VERTICAL 2 DOTS"
                                + "|(INVERTED|HORIZONTAL) 3 DOTS"
                                // DIAMOND 4 DOTS not in L2/11-092:
                                + "|DIAMOND 4 DOTS)"
                                // ELONGATED not in L2/11-092:
                                + "|(WAVY |ELONGATED )?HAMZA"
                                + "|ALEF|DAMMA|MADDA|TAH|WASLA"
                                + "|(INVERTED )?V"
                                + "|DIGIT (TWO|THREE|FOUR)"
                                + "|(ATTACHED |SEPARATE )RING"
                                // Not in L2/11-092:
                                + "|COMMA|MEEM|TEH|NOON"
                                + "|ATTACHED ROUND DOT"
                                + "|STROKE"
                                + ")\\b(?<remainder>.*)");
        // The laterally-located-pattern-unit is a post L2/11-092 innovation.
        // These pattern-units do not take a location (ABOVE, BELOW, or WITHIN).
        // They occur before any other suffix-unit.
        // All but two of them include a lateral (LEFT or RIGHT) location in their name,
        // the exceptions being ATTACHED FATHA and ATTACHED KASRA.  The RIGHT ones come before the
        // LEFT ones.
        final Pattern laterallyLocatedPatternUnit =
                Pattern.compile(
                        "("
                                + "(?<right>ATTACHED TOP RIGHT FATHA"
                                + "|RIGHT MIDDLE STROKE"
                                + "|(ATTACHED )?BOTTOM RIGHT KASRA"
                                + "|(ATTACHED )?RIGHT ROUND DOT"
                                + "|(ATTACHED )?RIGHT HAMZA"
                                + ")"
                                + "|(?<left>ATTACHED LEFT HAMZA"
                                + "|LEFT MIDDLE STROKE"
                                + "|LEFT RING"
                                + "|ATTACHED LEFT ROUND DOT"
                                + ")"
                                + "|ATTACHED( FATHA| KASRA))\\b(?<remainder>.*)");
        final Pattern nonPatternSuffixUnit =
                Pattern.compile("(?:(?<bar>(DOUBLE )?BAR)|(?<loop>LOOP))\\b(?<remainder>.*)");
        final Pattern coordinator = Pattern.compile(" AND (?<remainder>.*)");
        codePoints:
        for (final int codePoint : grammarScope.codePoints()) {
            final String joiningGroup = jg.getValue(codePoint).toUpperCase().replace('_', ' ');
            final var implicitDots =
                    dottedGroups.get(UcdPropertyValues.Joining_Group_Values.forName(joiningGroup));
            String skeletonPattern =
                    joiningGroup.equals("GAF")
                            ? "KEHEH|GAF"
                            : implicitDots != null
                                    ? "(?<dotless>DOTLESS )?" + joiningGroup
                                    : joiningGroup;
            String remainder = schematicName.getValue(codePoint);
            var matcher = prefix.matcher(remainder);
            if (matcher.matches()) {
                remainder = matcher.group("remainder");
            }
            matcher =
                    Pattern.compile("(" + skeletonPattern + ")\\b(?<remainder>.*)")
                            .matcher(remainder);
            if (!matcher.matches()) {
                errln(
                        "Schematic name of U+"
                                + Utility.hex(codePoint)
                                + ": Expected "
                                + skeletonPattern
                                + " based on Joining_Group "
                                + joiningGroup
                                + ", got "
                                + remainder);
                continue codePoints;
            }
            final boolean dotless = implicitDots != null && matcher.group("dotless") != null;
            remainder = matcher.group("remainder");
            if (remainder.isEmpty()) {
                continue codePoints;
            }
            matcher = suffixPart.matcher(remainder);
            if (!matcher.matches()) {
                errln(
                        "Schematic name of U+"
                                + Utility.hex(codePoint)
                                + ": Expected "
                                + suffixPart
                                + ", got "
                                + remainder);
                continue codePoints;
            }
            remainder = matcher.group("remainder");
            ArabicPatternLocation lastLocation = null;
            boolean seenBar = false;
            boolean seenLoop = false;
            boolean seenLeft = false;
            for (; ; ) {
                matcher = nonPatternSuffixUnit.matcher(remainder);
                if (matcher.matches()) {
                    final boolean isBar = matcher.group("bar") != null;
                    final boolean isLoop = matcher.group("loop") != null;
                    if (seenBar && isBar) {
                        errln(
                                "Schematic name of U+"
                                        + Utility.hex(codePoint)
                                        + ": got multiple BARs");
                    }
                    if (seenLoop && isLoop) {
                        errln(
                                "Schematic name of U+"
                                        + Utility.hex(codePoint)
                                        + ": got multiple LOOPs");
                    }
                    if (seenLoop && isBar) {
                        errln(
                                "Schematic name of U+"
                                        + Utility.hex(codePoint)
                                        + ": Expected "
                                        + matcher.group("bar")
                                        + " to occur before LOOP");
                    }
                    seenBar |= isBar;
                    seenLoop |= isLoop;
                    remainder = matcher.group("remainder");
                } else {
                    matcher = laterallyLocatedPatternUnit.matcher(remainder);
                    if (matcher.matches()) {
                        final boolean isLeft = matcher.group("left") != null;
                        final boolean isRight = matcher.group("right") != null;
                        if (lastLocation != null) {
                            errln(
                                    "Schematic name of U+"
                                            + Utility.hex(codePoint)
                                            + ": Expected "
                                            + remainder
                                            + " to occur before suffix-units "
                                            + lastLocation);
                        }
                        if (seenLoop || seenBar) {
                            errln(
                                    "Schematic name of U+"
                                            + Utility.hex(codePoint)
                                            + ": Expected "
                                            + remainder
                                            + " to occur before LOOP or BAR");
                        }
                        if (isRight && seenLeft) {
                            errln(
                                    "Schematic name of U+"
                                            + Utility.hex(codePoint)
                                            + ": Expected "
                                            + remainder
                                            + " to occur before LEFT suffix-units");
                        }
                        seenLeft |= isLeft;
                        remainder = matcher.group("remainder");
                    } else {
                        // We must have a pattern.
                        String fromStartOfPattern = remainder;
                        boolean anyDots = false;
                        Integer plainDots = null;
                        patternUnits:
                        for (; ; ) {
                            matcher = patternUnit.matcher(remainder);
                            if (!matcher.matches()) {
                                errln(
                                        "Schematic name of U+"
                                                + Utility.hex(codePoint)
                                                + ": Expected pattern-unit, got "
                                                + remainder);
                                continue codePoints;
                            }
                            if (seenLoop || seenBar) {
                                errln(
                                        "Schematic name of U+"
                                                + Utility.hex(codePoint)
                                                + ": Expected "
                                                + remainder
                                                + " to occur before any LOOP or BAR");
                            }
                            anyDots |= matcher.group("dots") != null;
                            if (matcher.group("plainDots") != null) {
                                if (plainDots != null) {
                                    errln(
                                            "Schematic name of U+"
                                                    + Utility.hex(codePoint)
                                                    + ": Multiple plain dots in "
                                                    + fromStartOfPattern);
                                }
                                plainDots =
                                        matcher.group("plainDots").equals("DOT")
                                                ? 1
                                                : Integer.parseInt(
                                                        matcher.group("plainDots").split(" ")[0]);
                            }
                            remainder = matcher.group("remainder");
                            matcher = coordinator.matcher(remainder);
                            if (matcher.matches()) {
                                remainder = matcher.group("remainder");
                                continue patternUnits; // Expect another pattern-unit.
                            }
                            matcher = patternLocation.matcher(remainder);
                            if (matcher.matches()) {
                                final var location =
                                        ArabicPatternLocation.valueOf(matcher.group("location"));
                                if (lastLocation != null) {
                                    if (location.compareTo(lastLocation) < 0) {
                                        errln(
                                                "Schematic name of U+"
                                                        + Utility.hex(codePoint)
                                                        + ": Expected suffix-unit "
                                                        + matcher.group(1)
                                                        + " to occur before suffix-unit "
                                                        + lastLocation);
                                    }
                                    if (location.compareTo(lastLocation) == 0) {
                                        errln(
                                                "Schematic name of U+"
                                                        + Utility.hex(codePoint)
                                                        + ": Multiple suffix-units "
                                                        + lastLocation);
                                    }
                                }
                                if (implicitDots != null
                                        && implicitDots.location.equals(location)) {
                                    // This would catch BEH WITH 2 DOTS BELOW AND DOT ABOVE.
                                    if (anyDots && !dotless) {
                                        errln(
                                                "Schematic name of U+"
                                                        + Utility.hex(codePoint)
                                                        + ": "
                                                        + joiningGroup
                                                        + " with dots "
                                                        + location
                                                        + " should be DOTLESS");
                                    }
                                    // This would catch DOTLESS BEH WITH DOT BELOW AND 3 DOTS
                                    // ABOVE, given as an example in L2/11-092.
                                    if (plainDots != null && plainDots == implicitDots.count) {
                                        errln(
                                                "Schematic name of U+"
                                                        + Utility.hex(codePoint)
                                                        + ": DOTLESS "
                                                        + joiningGroup
                                                        + " with "
                                                        + plainDots
                                                        + " dots "
                                                        + location
                                                        + " should be plain "
                                                        + joiningGroup);
                                    }
                                }
                                lastLocation = location;
                                remainder = matcher.group("remainder");
                                // End of the suffix-unit.
                                break patternUnits;
                            } else {
                                errln(
                                        "Schematic name of U+"
                                                + Utility.hex(codePoint)
                                                + ": Expected location for pattern "
                                                + fromStartOfPattern);
                            }
                        }
                    }
                }
                if (remainder.isEmpty()) {
                    break;
                } else {
                    matcher = coordinator.matcher(remainder);
                    if (!matcher.matches()) {
                        errln(
                                "Schematic name of U+"
                                        + Utility.hex(codePoint)
                                        + ": Expected AND, got "
                                        + remainder);
                        continue codePoints;
                    }
                    remainder = matcher.group("remainder");
                }
            }
        }
    }

    @Test
    public void TestScripts() {

        logln("New chars: " + newChars.size());
        {
            LinkedHashSet<Script_Values> values =
                    new LinkedHashSet(Arrays.asList(Script_Values.values()));
            values.remove(Script_Values.Unknown);
            values.remove(Script_Values.Katakana_Or_Hiragana);
            listValues(
                    UcdProperty.Script,
                    values,
                    new Transform<Script_Values, String>() {
                        @Override
                        public String transform(Script_Values source) {
                            return source.getShortName();
                        }
                    });
        }
        {
            LinkedHashSet<General_Category_Values> values =
                    new LinkedHashSet(Arrays.asList(General_Category_Values.values()));
            listValues(
                    UcdProperty.General_Category,
                    values,
                    new Transform<General_Category_Values, String>() {
                        @Override
                        public String transform(General_Category_Values source) {
                            return source.getShortName();
                        }
                    });
        }
        // TODO(egg): Is the stuff above a test, or just another tool that screams into the void?

        for (final var iup :
                new IndexUnicodeProperties[] {
                    IndexUnicodeProperties.make(VersionInfo.UNICODE_5_0),
                    IndexUnicodeProperties.make(VersionInfo.UNICODE_4_1),
                    IndexUnicodeProperties.make(VersionInfo.UNICODE_4_0_1),
                    IndexUnicodeProperties.make(VersionInfo.UNICODE_4_0)
                }) {
            // Unassigned code points were made Unknown by 106-C17 for Unicode Version 5.0.
            // The default for unlisted code points changed from Common to Unknown in that version.
            // Assigned Common code points were explicitly listed since 4.0.1, but were missing in
            // 4.0.0, so we need a versioned @missing in ExtraPropertyValueAliases to interpret the
            // older files correctly.
            final var scriptValue2072 =
                    Script_Values.forName(iup.getProperty(UcdProperty.Script).getValue(0x2072));
            assertEquals(
                    "Script of U+2072 in " + iup.getUcdVersion(),
                    iup.getUcdVersion() == VersionInfo.UNICODE_5_0
                            ? Script_Values.Unknown
                            : Script_Values.Common,
                    scriptValue2072);
            final var scriptValueEmDash =
                    Script_Values.forName(iup.getProperty(UcdProperty.Script).getValue('—'));
            assertEquals(
                    "Script of EM DASH in " + iup.getUcdVersion(),
                    Script_Values.Common,
                    scriptValueEmDash);
        }
    }

    public <T extends Enum<T>> void listValues(
            UcdProperty ucdProperty, Collection<T> values, Transform<T, String> transform) {
        UnicodeMap<String> scripts = iup.load(ucdProperty);
        UnicodeMap<String> oldScripts = lastVersion.load(ucdProperty);

        Counter<T> newScriptCounts = new Counter<T>();
        Counter<T> oldScriptCounts = new Counter<T>();
        for (T s : values) {
            String name = s.name();
            UnicodeSet set = scripts.getSet(name);
            if (set.size() == 0) {
                continue;
            }
            UnicodeSet newSet = new UnicodeSet(set).retainAll(newChars);
            int oldSize = set.size() - newSet.size();
            if (oldSize > 0) {
                oldScriptCounts.add(s, oldSize);
            }
            if (newSet.size() > 0) {
                newScriptCounts.add(s, newSet.size());
            }
        }
        logln("#counts");
        LinkedHashSet<T> sorted = new LinkedHashSet(newScriptCounts.getKeysetSortedByCount(false));
        sorted.addAll(oldScriptCounts.getKeysetSortedByCount(false));
        NumberFormat nf = NumberFormat.getInstance();
        for (T c : sorted) {
            logln(
                    nf.format(oldScriptCounts.get(c))
                            + "\t"
                            + nf.format(newScriptCounts.get(c))
                            + "\t"
                            + transform.transform(c)
                            + "\t"
                            + c);
        }
    }

    public HashMap<String, String> getSkeletonMap(
            Collection<String> collection, boolean skeletonToNormal) {
        HashMap<String, String> capNewScripts = new HashMap<String, String>();
        for (String normal : collection) {
            String skeleton = normal.toUpperCase(Locale.ENGLISH).replace("_", "");
            if (skeletonToNormal) {
                capNewScripts.put(skeleton, normal);
            } else {
                capNewScripts.put(normal, skeleton);
            }
        }
        return capNewScripts;
    }

    private void showValues(UnicodeSet us) {
        for (UnicodeSetIterator it = new UnicodeSetIterator(us); it.nextRange(); ) {
            int start = it.codepoint;
            int end = it.codepointEnd;
            logln(
                    Utility.hex(start)
                            + (start == end ? "" : ".." + Utility.hex(end))
                            + "\t#\t"
                            + newName.get(start)
                            + (start == end ? "" : ".." + newName.get(end)));
        }
    }

    private <T> void showValues(UnicodeMap<T> us) {
        Iterable<EntryRange<T>> ers = us.entryRanges();
        for (EntryRange<T> it : ers) {
            if (it.value == null) {
                continue;
            }
            int start = it.codepoint;
            int end = it.codepointEnd;
            logln(
                    Utility.hex(start)
                            + (start == end ? "" : ".." + Utility.hex(end))
                            + " ;\t"
                            + it.value
                            + "\t#\t"
                            + newName.get(start)
                            + (start == end ? "" : ".." + newName.get(end)));
        }
    }

    @Test
    public void TestIdn() {
        show(UcdProperty.Idn_Status);
        show(UcdProperty.Idn_2008);
        show(UcdProperty.Idn_Mapping);
    }

    @Test
    public void TestIdmod() {
        show(UcdProperty.Identifier_Status);
        show(UcdProperty.Identifier_Type);
        show(UcdProperty.Confusable_MA);
    }

    static class ExemplarExceptions {
        static final Map<String, ExemplarExceptions> exemplarExceptions = new HashMap<>();
        UnicodeSet additions = new UnicodeSet();
        UnicodeSet subtractions = new UnicodeSet();

        ExemplarExceptions add(String additions) {
            if (additions != null) {
                this.additions.addAll(new UnicodeSet(additions));
            }
            return this;
        }

        ExemplarExceptions remove(String subtractions) {
            if (subtractions != null) {
                this.subtractions.addAll(subtractions);
            }
            return this;
        }

        static ExemplarExceptions get(String locale) {
            ExemplarExceptions ee = exemplarExceptions.get(locale);
            if (ee == null) {
                exemplarExceptions.put(locale, ee = new ExemplarExceptions());
            }
            return ee;
        }

        public static void add(String locale, String chars) {
            ExemplarExceptions.get(locale).add(chars);
        }

        public static void remove(String locale, String chars) {
            ExemplarExceptions.get(locale).remove(chars);
        }

        static {
            add("en", "[0-9]"); // good enough
            add("ar", "[٠-٩]"); // arab
            add("fa", "[۰-۹]"); // arabext
            add("ks", "[۰-۹]"); // arabext
            add("pa_Arab", "[۰-۹]"); // arabext
            add("ps", "[۰-۹]"); // arabext
            add("ur_IN", "[۰-۹]"); // arabext
            add("uz_Arab", "[۰-۹]"); // arabext
            add("as", "[০-৯]"); // beng
            add("bn", "[০-৯]"); // beng
            add("mr", "[०-९]"); // deva
            add("ne", "[०-९]"); // deva
            add("my", "[၀-၉]"); // mymr
            add("dz", "[༠-༩]"); // tibt
            remove("ks", "[ٖٗٚٛٮ۪ۭ]");
            remove("kn", "[ೞ]");
            remove("km", "[់-៑]");
            remove("si", "[ෟ]");
        }
    }

    public String getCodeAndName(String cp) {
        return Utility.hex(cp) + " (" + cp + ") " + nameMap.get(cp);
    }

    private UnicodeMap<String> show(UcdProperty ucdProperty) {
        UnicodeMap<String> propMap = iup.load(ucdProperty);
        int count = 0;
        for (String value : propMap.values()) {
            if (++count > 50) {
                logln("...");
                break;
            }
            UnicodeSet set = propMap.getSet(value);
            logln(ucdProperty + "\t" + value + "\t" + set);
        }
        return propMap;
    }

    @Test
    public void TestValues() {
        for (final UcdProperty prop : UcdProperty.values()) {
            logln(prop + "\t" + prop.getNames() + "\t" + prop.getEnums());
            //            Collection<Enum> values = PropertyValues.valuesOf(prop);
            //            logln("values: " + values);
        }
        for (final UcdPropertyValues.General_Category_Values prop :
                UcdPropertyValues.General_Category_Values.values()) {
            logln(prop + "\t" + prop.getNames());
            //            Collection<Enum> values = PropertyValues.valuesOf(prop);
            //            logln("values: " + values);
        }

        final UcdPropertyValues.General_Category_Values q =
                UcdPropertyValues.General_Category_Values.Unassigned;
        logln(q.getNames().toString());

        //        Enum x = PropertyValues.forValueName(UcdProperty.General_Category, "Cc");
        //        //Bidi_Mirrored_Values y = Properties.Bidi_Mirrored_Values.No;
        //        Enum z = PropertyValues.forValueName(UcdProperty.Bidi_Mirrored, "N");
        //        Enum w = PropertyValues.forValueName(UcdProperty.General_Category, "Cc");
        //        logln(x + " " + z + " " + w);
    }

    @Test
    public void TestDefaults() {
        assertEquals(
                "Wrong CCC for U+FFFF",
                "Not_Reordered",
                iup.getProperty(UcdProperty.Canonical_Combining_Class).getValue('\uFFFF'));
        assertEquals(
                "Wrong Simple_Lowercase_Mapping for a",
                "a",
                iup.getProperty(UcdProperty.Simple_Lowercase_Mapping).getValue('a'));
        assertEquals(
                "Wrong Simple_Uppercase_Mapping for A",
                "A",
                iup.getProperty(UcdProperty.Simple_Uppercase_Mapping).getValue('A'));
        assertEquals(
                "Wrong Case_Folding for a",
                "a",
                iup.getProperty(UcdProperty.Case_Folding).getValue('a'));
        assertEquals(
                "Wrong Simple_Case_Folding for a",
                "a",
                iup.getProperty(UcdProperty.Simple_Case_Folding).getValue('a'));
        assertEquals(
                "Wrong Lowercase_Mapping for a",
                "a",
                iup.getProperty(UcdProperty.Lowercase_Mapping).getValue('a'));
        assertEquals(
                "Wrong Uppercase_Mapping for a",
                "A",
                iup.getProperty(UcdProperty.Uppercase_Mapping).getValue('a'));
        assertEquals(
                "Wrong Titlecase_Mapping for a",
                "A",
                iup.getProperty(UcdProperty.Titlecase_Mapping).getValue('a'));

        for (var property : UcdProperty.values()) {
            if (property.getType() != PropertyType.Miscellaneous
                    && IndexUnicodeProperties.getResolvedDefaultValueType(property)
                            != DefaultValueType.NONE) {
                assertNotNull(
                        "Null "
                                + property.name()
                                + " for U+FFFF but property is "
                                + property.getType()
                                + " with default value type "
                                + IndexUnicodeProperties.getResolvedDefaultValueType(property)
                                + ". Add an @missing line to ExtraPropertyValueAliases.txt if needed.",
                        iup.getProperty(property).getValue('\uFFFF'));
            }
        }
    }

    @Test
    public void TestNumbers() {
        for (final Age_Values age : Age_Values.values()) {
            if (age == Age_Values.Unassigned) { //  || age.compareTo(Age_Values.V4_0) < 0
                continue;
            }
            final PropertyNames<Age_Values> names = age.getNames();
            // logln(names.getShortName());
            final IndexUnicodeProperties props =
                    age == Age_Values.V2_1
                            ? IndexUnicodeProperties.make(VersionInfo.UNICODE_2_1_2)
                            : IndexUnicodeProperties.make(names.getShortName());
            final UnicodeMap<String> gc = props.load(UcdProperty.General_Category);
            final UnicodeMap<String> nt = props.load(UcdProperty.Numeric_Type);
            final UnicodeSet gcNum =
                    new UnicodeSet()
                            .addAll(gc.getSet(General_Category_Values.Decimal_Number.toString()))
                            .addAll(gc.getSet(General_Category_Values.Letter_Number.toString()))
                            .addAll(gc.getSet(General_Category_Values.Other_Number.toString()));
            final UnicodeSet ntNum =
                    new UnicodeSet()
                            .addAll(nt.getSet(Numeric_Type_Values.Decimal.toString()))
                            .addAll(nt.getSet(Numeric_Type_Values.Digit.toString()))
                            .addAll(nt.getSet(Numeric_Type_Values.Numeric.toString()));
            UnicodeSet diff;
            //            diff = new UnicodeSet(ntNum).removeAll(gcNum);
            //            logln(age + ", nt-gc:N" + diff);
            diff = new UnicodeSet(gcNum).removeAll(ntNum);
            logln(age + ", gc:N-nt" + diff);
        }
    }

    @Test
    public void TestVowelCarrierInSc() {
        // If a script has a single independent vowel character which is the inherent vowel, with
        // all other independent vowels formed by sticking dependent vowels on it, that independent
        // vowel is treated as a (null) consonant.
        // See L2/24-203 and 181-C44.
        final var inSC = iup.getProperty(UcdProperty.Indic_Syllabic_Category);
        final var inSCVowelIndependent =
                inSC.getSet(UcdPropertyValues.Indic_Syllabic_Category_Values.Vowel_Independent);
        final var sc = iup.getProperty(UcdProperty.Script);
        for (final var script : UcdPropertyValues.Script_Values.values()) {
            final var independentVowels = sc.getSet(script).retainAll(inSCVowelIndependent);
            assertNotEquals(
                    "The set "
                            + independentVowels
                            + " of independent vowels in "
                            + script
                            + " must not have size 1, see L2/24-203",
                    independentVowels.size(),
                    1);
        }
    }

    @Test
    public void TestGetMatchingAlias() {
        final var dt = iup.getProperty(UcdProperty.Decomposition_Type);
        assertEquals(
                "font is an exact spelling of a dt alias", dt.getMatchingAlias("font"), "font");
        assertEquals(
                "Font is an exact spelling of a dt alias", dt.getMatchingAlias("Font"), "Font");
        assertEquals(
                "FONT is not an exact spelling of a dt alias", dt.getMatchingAlias("FONT"), "Font");
    }
}
