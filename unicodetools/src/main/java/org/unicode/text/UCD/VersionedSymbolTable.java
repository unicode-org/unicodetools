package org.unicode.text.UCD;

import com.ibm.icu.lang.UCharacter;
import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.VersionInfo;
import java.text.ParsePosition;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.unicode.props.IndexUnicodeProperties;
import org.unicode.props.UcdProperty;
import org.unicode.props.UcdPropertyValues;
import org.unicode.props.UnicodeProperty;
import org.unicode.props.UnicodePropertySymbolTable;
import org.unicode.text.utility.Settings;
import org.unicode.text.utility.Utility;

/**
 * This class implements the semantics of property-query as defined in the UnicodeSet specification.
 */
public class VersionedSymbolTable extends UnicodeSet.XSymbolTable {
    private VersionedSymbolTable() {}

    public static VersionedSymbolTable forReview(Supplier<VersionInfo> oldestLoadedUcd) {
        var result = new VersionedSymbolTable();
        result.requireSuffixForLatest = true;
        result.implicitVersion = Settings.LAST_VERSION_INFO;
        result.previousVersion = Settings.LAST2_VERSION_INFO;
        result.oldestLoadedUcd = oldestLoadedUcd;
        return result;
    }

    public static VersionedSymbolTable forDevelopment() {
        var result = new VersionedSymbolTable();
        result.requireSuffixForLatest = false;
        result.implicitVersion = Settings.LATEST_VERSION_INFO;
        result.previousVersion = Settings.LAST_VERSION_INFO;
        return result;
    }

    protected VersionedSymbolTable(VersionInfo version) {
        requireSuffixForLatest = false;
        implicitVersion = version;
        previousVersion = Utility.getVersionPreceding(version);
    }

    public static VersionedSymbolTable frozenAt(VersionInfo version) {
        return new VersionedSymbolTable(version);
    }

    public VersionedSymbolTable setUnversionedExtensions(UnicodeProperty.Factory factory) {
        unversionedExtensions = factory;
        return this;
    }

    @Override
    public boolean applyPropertyAlias(String beforeEquals, String afterEquals, UnicodeSet result) {
        result.clear();
        String leftHandSide = beforeEquals;
        String propertyPredicate = afterEquals;
        boolean interiorlyNegated = false;
        int posNotEqual = beforeEquals.indexOf('≠');
        if (posNotEqual >= 0) {
            propertyPredicate =
                    afterEquals == null
                            ? beforeEquals.substring(posNotEqual + 1)
                            : beforeEquals.substring(posNotEqual + 1) + "=" + afterEquals;
            leftHandSide = beforeEquals.substring(0, posNotEqual);
            interiorlyNegated = true;
        }
        if (interiorlyNegated) {
            final var complement = getNonNegatedPropertyQuerySet(leftHandSide, propertyPredicate);
            result.addAll(complement.complement().removeAllStrings());
        } else {
            result.addAll(getNonNegatedPropertyQuerySet(leftHandSide, propertyPredicate));
        }
        return true;
    }

    private UnicodeSet getNonNegatedPropertyQuerySet(
            String leftHandSide, String propertyPredicate) {
        final var mutableLeftHandSide = new StringBuilder(leftHandSide);
        final var queriedVersion = parseVersionQualifier(mutableLeftHandSide);
        final String unqualifiedLeftHandSide = mutableLeftHandSide.toString();
        final var deducedQueriedVersion = queriedVersion == null ? implicitVersion : queriedVersion;
        checkLoaded(deducedQueriedVersion);
        final var queriedProperties = IndexUnicodeProperties.make(deducedQueriedVersion);

        if (propertyPredicate == null) {
            return computeUnaryQuery(queriedProperties, unqualifiedLeftHandSide);
        } else {
            return computeBinaryQuery(
                    queriedProperties, unqualifiedLeftHandSide, propertyPredicate);
        }
    }

    private UnicodeSet computeUnaryQuery(
            IndexUnicodeProperties queriedProperties, String unqualifiedQuery) {
        final var script = queriedProperties.getProperty(UcdProperty.Script);
        final var generalCategory = queriedProperties.getProperty(UcdProperty.General_Category);
        final var scriptAlias = script.getMatchingAlias(unqualifiedQuery);
        if (scriptAlias != null) {
            notifyUsedProperty(script);
            notifyAliasMatch(unqualifiedQuery, scriptAlias);
            return script.getSet(unqualifiedQuery);
        }
        final var generalCategoryAlias = generalCategory.getMatchingAlias(unqualifiedQuery);
        if (generalCategoryAlias != null) {
            notifyUsedProperty(generalCategory);
            notifyAliasMatch(unqualifiedQuery, generalCategoryAlias);
            return getGeneralCategorySet(queriedProperties, unqualifiedQuery);
        }
        UnicodeProperty queriedProperty = queriedProperties.getProperty(unqualifiedQuery);
        if (queriedProperty == null && unversionedExtensions != null) {
            queriedProperty = unversionedExtensions.getProperty(unqualifiedQuery);
        }
        if (queriedProperty == null) {
            throw new IllegalArgumentException(
                    "Invalid unary-query-expression; could not find property " + unqualifiedQuery);
        }
        final var propertyAliases = queriedProperty.getNameAliases();
        if (propertyAliases.contains(unqualifiedQuery)) {
            notifyAliasMatch(unqualifiedQuery, unqualifiedQuery);
        } else {
            for (final var alias : propertyAliases) {
                if (UnicodeProperty.equalNames(unqualifiedQuery, alias)) {
                    notifyAliasMatch(unqualifiedQuery, alias);
                    break;
                }
            }
        }
        if (!queriedProperty.isType(UnicodeProperty.BINARY_MASK)) {
            throw new IllegalArgumentException(
                    "Invalid unary-query-expression for non-binary property "
                            + queriedProperty.getName());
        }
        notifyUsedProperty(queriedProperty);
        return queriedProperty.getSet(UcdPropertyValues.Binary.Yes);
    }

    private UnicodeSet computeBinaryQuery(
            IndexUnicodeProperties queriedProperties,
            String unqualifiedLeftHandSide,
            String propertyPredicate) {
        // We have a binary-property-query.
        UnicodeProperty queriedProperty = queriedProperties.getProperty(unqualifiedLeftHandSide);
        if (queriedProperty == null && unversionedExtensions != null) {
            queriedProperty = unversionedExtensions.getProperty(unqualifiedLeftHandSide);
        }
        if (queriedProperty == null) {
            throw new IllegalArgumentException(
                    "Invalid binary-query-expression; could not find property "
                            + unqualifiedLeftHandSide);
        }
        final var propertyAliases = queriedProperty.getNameAliases();
        if (propertyAliases.contains(unqualifiedLeftHandSide)) {
            notifyAliasMatch(unqualifiedLeftHandSide, unqualifiedLeftHandSide);
        } else {
            for (final var alias : propertyAliases) {
                if (UnicodeProperty.equalNames(unqualifiedLeftHandSide, alias)) {
                    notifyAliasMatch(unqualifiedLeftHandSide, alias);
                    break;
                }
            }
        }
        notifyUsedProperty(queriedProperty);
        final boolean isAge = queriedProperty.getName().equals("Age");
        final boolean isName = queriedProperty.getName().equals("Name");
        final boolean isPropertyComparison =
                propertyPredicate.startsWith("@") && propertyPredicate.endsWith("@");
        final boolean isRegularExpressionMatch =
                propertyPredicate.startsWith("/") && propertyPredicate.endsWith("/");
        if (isPropertyComparison) {
            notifyPropertyComparison();
            if (isAge) {
                throw new IllegalArgumentException(
                        "Invalid binary-query-expression with property-comparison for Age");
            }
            final var unqualifiedRightHandSide =
                    new StringBuilder(
                            propertyPredicate.substring(1, propertyPredicate.length() - 1));
            final var comparisonVersion = parseVersionQualifier(unqualifiedRightHandSide);
            if (UnicodeProperty.equalNames(unqualifiedRightHandSide.toString(), "code point")) {
                notifyAliasMatch(unqualifiedRightHandSide.toString(), "code point");
                if (comparisonVersion != null) {
                    throw new IllegalArgumentException(
                            "Invalid binary-query-expression with comparison version on identity query");
                }
                if (!queriedProperty.isType(UnicodeProperty.STRING_MASK)) {
                    throw new IllegalArgumentException(
                            "Invalid binary-query-expression with identity query for "
                                    + queriedProperty.getTypeName()
                                    + " property");
                }
                return getIdentitySet(queriedProperty);
            } else if (UnicodeProperty.equalNames(unqualifiedRightHandSide.toString(), "none")) {
                notifyAliasMatch(unqualifiedRightHandSide.toString(), "none");
                if (comparisonVersion != null) {
                    throw new IllegalArgumentException(
                            "Invalid binary-query-expression with comparison version on null query");
                }
                if (!queriedProperty.isType(UnicodeProperty.STRING_OR_MISC_MASK)) {
                    throw new IllegalArgumentException(
                            "Invalid binary-query-expression with null query for "
                                    + queriedProperty.getTypeName()
                                    + " property");
                }
                return queriedProperty.getSet((String) null);
            } else {
                if (comparisonVersion != null) {
                    checkLoaded(comparisonVersion);
                }
                UnicodeProperty comparisonProperty =
                        IndexUnicodeProperties.make(
                                        comparisonVersion == null
                                                ? implicitVersion
                                                : comparisonVersion)
                                .getProperty(unqualifiedRightHandSide.toString());
                if (comparisonProperty == null && unversionedExtensions != null) {
                    comparisonProperty =
                            unversionedExtensions.getProperty(unqualifiedRightHandSide.toString());
                }
                if (comparisonProperty == null) {
                    throw new IllegalArgumentException(
                            "Invalid binary-query-expression; could not find comparison property "
                                    + unqualifiedRightHandSide);
                }
                final var comparisonPropertyAliases = comparisonProperty.getNameAliases();
                if (comparisonPropertyAliases.contains(unqualifiedRightHandSide.toString())) {
                    notifyAliasMatch(
                            unqualifiedRightHandSide.toString(),
                            unqualifiedRightHandSide.toString());
                } else {
                    for (final var alias : comparisonPropertyAliases) {
                        if (UnicodeProperty.equalNames(
                                unqualifiedRightHandSide.toString(), alias)) {
                            notifyAliasMatch(unqualifiedRightHandSide.toString(), alias);
                            break;
                        }
                    }
                }
                notifyUsedProperty(comparisonProperty);
                return compareProperties(queriedProperty, comparisonProperty);
            }
        } else if (isRegularExpressionMatch) {
            notifyRegularExpressionMatch();
            if (isAge) {
                throw new IllegalArgumentException(
                        "Invalid binary-query-expression with regular-expression-match for Age");
            }
            return queriedProperty.getSet(
                    new UnicodeProperty.RegexMatcher()
                            .set(propertyPredicate.substring(1, propertyPredicate.length() - 1)));
        } else {
            String propertyValue = propertyPredicate;
            if (isAge) {
                VersionInfo version = null;
                boolean valid = false;
                if (VERSION_NUMBER_PATTERN.matcher(propertyValue).matches()) {
                    version = VersionInfo.getInstance(propertyValue);
                    // VERSION_NUMBER_PATTERN precludes UAX44-LM3 shenanigans, so no
                    // notifyAliasMatch here.
                    valid = queriedProperty.isValidValue(version.getVersionString(2, 3));
                } else {
                    String shortAlias = null;
                    ageValues:
                    for (final String longAlias : queriedProperty.getAvailableValues()) {
                        final var aliases = queriedProperty.getValueAliases(longAlias);
                        for (final String alias : aliases) {
                            if (UnicodeProperty.equalNames(alias, propertyValue)) {
                                notifyAliasMatch(propertyValue, alias);
                                shortAlias = aliases.get(0);
                                break ageValues;
                            }
                        }
                    }
                    if (shortAlias != null) {
                        valid = true;
                        if (shortAlias.equals("NA")) {
                            return queriedProperty.getSet(propertyValue);
                        }
                        version = VersionInfo.getInstance(shortAlias);
                    }
                }
                if (!valid) {
                    throw new IllegalArgumentException(
                            "The value '"
                                    + propertyValue
                                    + "' is illegal. Values for "
                                    + queriedProperty.getName()
                                    + " must match "
                                    + queriedProperty.getAvailableValues()
                                    + " or "
                                    + queriedProperty.getValueAliases());
                }
                return queriedProperty.getSet(
                        new UnicodePropertySymbolTable.ComparisonMatcher<VersionInfo>(
                                version,
                                UnicodePropertySymbolTable.Relation.geq,
                                Comparator.nullsFirst(Comparator.naturalOrder()),
                                UnicodePropertySymbolTable::parseVersionInfoOrMax));
            }
            // Validation.  For Name, validation entails computing the query, so we return here.
            // See https://www.unicode.org/reports/tr61/#Valid-Values-and-Resolved-Sets.
            if (isName) { // Case 1.
                var result = queriedProperty.getSet(propertyValue);
                if (!result.isEmpty()) {
                    notifyNameMatch(propertyValue, queriedProperty.getValue(result.charAt(0)));
                    return result;
                }
                final var nameAlias = queriedProperties.getProperty(UcdProperty.Name_Alias);
                notifyUsedProperty(nameAlias);
                result = nameAlias.getSet(propertyValue);
                if (result.isEmpty()) {
                    throw new IllegalArgumentException(
                            "No character name nor name alias matches " + propertyValue);
                }
                for (final String alias : nameAlias.getValues(result.charAt(0))) {
                    // TODO(egg): I don’t think we have name aliases that are equivalent to each
                    // other under LM2.  If we did, we should prefer an exact match over an LM2
                    // match for notification purposes…
                    if (UnicodeProperty.compareCharacterNames(propertyValue, alias) == 0) {
                        notifyNameMatch(propertyValue, alias);
                    }
                }
                return result;
            } else if (queriedProperty.getName().startsWith("Name_Alias")) { // Case 2.
                var result = queriedProperty.getSet(propertyValue);
                if (result.isEmpty()) {
                    throw new IllegalArgumentException("No name alias matches " + propertyValue);
                }
                for (final String alias : queriedProperty.getValues(result.charAt(0))) {
                    if (UnicodeProperty.compareCharacterNames(propertyValue, alias) == 0) {
                        notifyNameMatch(propertyValue, alias);
                    }
                }
                return result;
            } else if (queriedProperty.isType(UnicodeProperty.NUMERIC_MASK)) { // Case 5.
                if (UnicodeProperty.equalNames(propertyValue, "NaN")) {
                    notifyAliasMatch(propertyValue, "NaN");
                } else if (!RATIONAL_PATTERN.matcher(propertyValue).matches()
                        && !FLOAT_PATTERN.matcher(propertyValue).matches()) {
                    throw new IllegalArgumentException(
                            "Invalid value '"
                                    + propertyValue
                                    + "' for numeric property "
                                    + queriedProperty.getName());
                }
            } else if (queriedProperty.isType(
                    UnicodeProperty.BINARY_OR_ENUMERATED_OR_CATALOG_MASK)) { // Case 3.
                final var matchingAlias = queriedProperty.getMatchingAlias(propertyValue);
                if (matchingAlias == null) {
                    throw new IllegalArgumentException(
                            "The value '"
                                    + propertyValue
                                    + "' is illegal. Values for "
                                    + queriedProperty.getName()
                                    + " must be in "
                                    + queriedProperty.getAvailableValues()
                                    + " or in "
                                    + queriedProperty.getValueAliases());
                }
                notifyAliasMatch(propertyValue, matchingAlias);
            } else { // Case 4.
                if (!PROPERTY_VALUE_PATTERN.matcher(propertyValue).matches()) {
                    throw new IllegalArgumentException("Invalid property-value " + propertyValue);
                }
                // Now that we have checked that we don’t have any of the characters forbidden in
                // property-value, sticking it in a string deals with unescaping escaped-element and
                // named-element without having to export the relevant ICU innards (nor
                // reimplementing them here).
                final UnicodeSet valueString;
                try {
                    valueString = new UnicodeSet("[{" + propertyValue + "}]", null, this);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(
                            "Invalid property-value " + propertyValue, e);
                }
                return queriedProperty.getSet(valueString.iterator().next());
            }
            if (queriedProperty.getName().equals("General_Category")) {
                return getGeneralCategorySet(queriedProperties, propertyValue);
            }
            return queriedProperty.getSet(propertyValue);
        }
    }

    /**
     * Parses a string prefixed with an optional-version-qualifier. If there is a version-qualifier,
     * returns the corresponding VersionInfo and removes the prefix from the given StringBuilder.
     * Otherwise returns null.
     */
    private VersionInfo parseVersionQualifier(StringBuilder qualified) {
        int posColon = qualified.indexOf(":", 0);
        if (posColon < 0) {
            return null;
        }
        notifyVersionQualifier();
        final String versionQualifier = qualified.substring(0, posColon + 1);
        qualified.delete(0, posColon + 1);
        if (versionQualifier.equals("U-1:")) {
            return previousVersion;
        } else {
            switch (versionQualifier.charAt(0)) {
                case 'R':
                // Extension: we allow a version-qualifier starting with R for retroactive
                // properties, that is, property derivations applied before the property
                // existed.
                // TODO(egg): Actually support that.
                case 'U':
                    break;
                default:
                    throw new IllegalArgumentException(
                            "Invalid version-qualifier " + versionQualifier);
            }
            String versionNumber = versionQualifier.substring(1, posColon);
            if (versionNumber.endsWith("dev")) {
                versionNumber = versionNumber.substring(0, versionNumber.length() - 3);
                if (!versionNumber.isEmpty()
                        && VersionInfo.getInstance(versionNumber) != Settings.LATEST_VERSION_INFO) {
                    throw new IllegalArgumentException(
                            "Invalid version-qualifier "
                                    + versionQualifier
                                    + " with version-suffix dev: the current dev version is "
                                    + Settings.latestVersion);
                }
                return Settings.LATEST_VERSION_INFO;
            } else if (versionNumber.endsWith("α") || versionNumber.endsWith("β")) {
                final String versionSuffix = versionNumber.substring(versionNumber.length() - 1);
                versionNumber = versionNumber.substring(0, versionNumber.length() - 1);
                if (!versionSuffix.equals(Settings.latestVersionPhase.toString())) {
                    throw new IllegalArgumentException(
                            "Invalid version-qualifier "
                                    + versionQualifier
                                    + " with version-suffix "
                                    + versionSuffix
                                    + ": the current stage is "
                                    + Settings.latestVersionPhase);
                }
                if (!versionNumber.isEmpty()
                        && VersionInfo.getInstance(versionNumber) != Settings.LATEST_VERSION_INFO) {
                    throw new IllegalArgumentException(
                            "Invalid version-qualifier "
                                    + versionQualifier
                                    + " with version-suffix "
                                    + versionNumber
                                    + ": the current "
                                    + versionSuffix
                                    + " version is "
                                    + Settings.latestVersion);
                }
                return Settings.LATEST_VERSION_INFO;
            } else {
                var result = VersionInfo.getInstance(versionNumber);
                if (result == Settings.LATEST_VERSION_INFO && requireSuffixForLatest) {
                    throw new IllegalArgumentException(
                            "Invalid version-qualifier "
                                    + versionQualifier
                                    + " version-suffix "
                                    + Settings.latestVersionPhase
                                    + " required for unpublished version");
                }
                return result;
            }
        }
    }

    private static Map<UcdPropertyValues.General_Category_Values, Set<String>>
            COARSE_GENERAL_CATEGORIES =
                    Map.of(
                            UcdPropertyValues.General_Category_Values.Other,
                            Set.of("Cc", "Cf", "Cn", "Co", "Cs"),
                            UcdPropertyValues.General_Category_Values.Letter,
                            Set.of("Ll", "Lm", "Lo", "Lt", "Lu"),
                            UcdPropertyValues.General_Category_Values.Cased_Letter,
                            Set.of("Ll", "Lt", "Lu"),
                            UcdPropertyValues.General_Category_Values.Mark,
                            Set.of("Mc", "Me", "Mn"),
                            UcdPropertyValues.General_Category_Values.Number,
                            Set.of("Nd", "Nl", "No"),
                            UcdPropertyValues.General_Category_Values.Punctuation,
                            Set.of("Pc", "Pd", "Pe", "Pf", "Pi", "Po", "Ps"),
                            UcdPropertyValues.General_Category_Values.Symbol,
                            Set.of("Sc", "Sk", "Sm", "So"),
                            UcdPropertyValues.General_Category_Values.Separator,
                            Set.of("Zl", "Zp", "Zs"));

    /**
     * Similar to iup.getProperty(UcdProperty.General_Category).getSet(propertyValue), but takes the
     * groupings into account. Implements both unary-query-expression for a General_Category alias
     * and binary-query-expression with a property-value where the queried property is
     * General_Category.
     */
    private static UnicodeSet getGeneralCategorySet(
            IndexUnicodeProperties iup, String propertyValue) {
        var gc = iup.getProperty(UcdProperty.General_Category);
        for (var entry : COARSE_GENERAL_CATEGORIES.entrySet()) {
            final var aliases = entry.getKey().getNames().getAllNames();
            if (aliases.stream().anyMatch(a -> UnicodeProperty.equalNames(propertyValue, a))) {
                UnicodeSet result = new UnicodeSet();
                for (var value : entry.getValue()) {
                    gc.getSet(value, result);
                }
                return result;
            }
        }
        return gc.getSet(propertyValue);
    }

    private static UnicodeSet getIdentitySet(UnicodeProperty queriedProperty) {
        final var result = new UnicodeSet();
        // Note that while UnicodeProperty, can return strings from getSet, which is an extension of
        // the UnicodeSet property-query specification, identity queries exclude any strings of
        // length other than 1, otherwise we would end up with infinite sets, e.g., the set of all
        // strings that normalize to themselves.
        for (int cp = 0; cp <= 0x10FFFF; ++cp) {
            if (UnicodeProperty.equals(cp, queriedProperty.getValue(cp))) {
                result.add(cp);
            }
        }
        return result;
    }

    private static UnicodeSet compareProperties(
            UnicodeProperty queriedProperty, UnicodeProperty comparisonProperty) {
        if (!((queriedProperty.isType(UnicodeProperty.BINARY_MASK)
                        && comparisonProperty.isType(UnicodeProperty.BINARY_MASK))
                || (queriedProperty.isType(UnicodeProperty.NUMERIC_MASK)
                        && comparisonProperty.isType(UnicodeProperty.NUMERIC_MASK))
                || (queriedProperty.isType(UnicodeProperty.STRING_MASK)
                        && comparisonProperty.isType(UnicodeProperty.STRING_MASK))
                || (queriedProperty.isType(UnicodeProperty.ENUMERATED_OR_CATALOG_MASK)
                        && comparisonProperty.isType(UnicodeProperty.ENUMERATED_OR_CATALOG_MASK)
                        && queriedProperty
                                .getAvailableValues()
                                .equals(comparisonProperty.getAvailableValues()))
                || queriedProperty.getName().equals(comparisonProperty.getName()))) {
            throw new IllegalArgumentException(
                    "Invalid property comparison between "
                            + queriedProperty.getTypeName()
                            + " property "
                            + queriedProperty.getName()
                            + " and "
                            + comparisonProperty.getTypeName()
                            + " property "
                            + comparisonProperty.getName());
        }
        final var result = new UnicodeSet();
        // Note that while UnicodeProperty, can return strings from getSet, which is an extension of
        // the UnicodeSet property-query specification, property comparisons exclude any strings of
        // length other than 1.  Extending them to include those leads to messy questions of
        // defining the value of character properties for string (null?) and avoiding infinite sets.
        for (int cp = 0; cp <= 0x10FFFF; ++cp) {
            if (UnicodeProperty.equals(
                    queriedProperty.getValue(cp), comparisonProperty.getValue(cp))) {
                result.add(cp);
            }
        }
        return result;
    }

    private void checkLoaded(VersionInfo version) {
        if (oldestLoadedUcd != null) {
            final VersionInfo oldestLoaded = oldestLoadedUcd.get();
            if (version.compareTo(oldestLoaded) < 0) {
                throw new IllegalStateException(
                        "Requested version "
                                + version
                                + " is older than the oldest loaded version "
                                + oldestLoaded
                                + ". Try again later.");
            }
        }
    }

    private static final Comparator<String> LONGEST_FIRST =
            new Comparator<String>() {
                @Override
                public int compare(String o1, String o2) {
                    final int len = o2.length() - o1.length();
                    if (len != 0) {
                        return len;
                    }
                    return o1.compareTo(o2);
                }
            };

    Map<String, char[]> variables = new TreeMap<String, char[]>(LONGEST_FIRST);

    public void addVariable(String variable, String value) {
        if (variables.containsKey(variable)) {
            throw new IllegalArgumentException("Attempt to reset variable " + variable);
        }
        variables.put(variable, value.toCharArray());
    }

    @Override
    public char[] lookup(String s) {
        return variables.get(s);
    }

    // Warning: this depends on pos being left alone unless a string is returned!!
    @Override
    public String parseReference(String text, ParsePosition pos, int limit) {
        final int start = pos.getIndex();
        int i = start;
        while (i < limit) {
            final char c = text.charAt(i);
            if ((i == start && !UCharacter.isUnicodeIdentifierStart(c))
                    || !UCharacter.isUnicodeIdentifierPart(c)) {
                break;
            }
            ++i;
        }
        if (i == start) { // No valid name chars
            return null;
        }
        pos.setIndex(i);
        return text.substring(start, i);
    }

    protected void notifyUsedProperty(UnicodeProperty property) {}

    // Called when `query` matches `alias` (whether a property or value alias) in circumstances
    // where the matching rule is UAX44-LM3.
    protected void notifyAliasMatch(String query, String alias) {}

    // Called when `query` matches `name` (whether a name or name alias) in circumstances
    // where the matching rule is UAX44-LM2.
    protected void notifyNameMatch(String query, String name) {}

    protected void notifyVersionQualifier() {}

    protected void notifyPropertyComparison() {}

    protected void notifyRegularExpressionMatch() {}

    protected VersionInfo implicitVersion;
    protected VersionInfo previousVersion;
    protected boolean requireSuffixForLatest;
    private UnicodeProperty.Factory unversionedExtensions;
    private Supplier<VersionInfo> oldestLoadedUcd;
    private static Pattern VERSION_NUMBER_PATTERN =
            Pattern.compile("[0-9]+(\\.[0-9]+(\\.[0-9]+)?)?");
    private static Pattern RATIONAL_PATTERN = Pattern.compile("[+-]?[0-9]+(/[0-9]*[1-9][0-9]*)?");
    private static Pattern FLOAT_PATTERN = Pattern.compile("[+-]?[0-9]+\\.[0-9]+");
    private static Pattern INITIAL_PROPERTY_VALUE_ELEMENT =
            Pattern.compile("(\\\\[xN]\\{[^}]*\\}|\\\\c?.|[^\\\\:{}=≠@/])");
    private static Pattern PROPERTY_VALUE_PATTERN =
            Pattern.compile(
                    "("
                            + INITIAL_PROPERTY_VALUE_ELEMENT.pattern()
                            + "("
                            + INITIAL_PROPERTY_VALUE_ELEMENT.pattern()
                            + "|/)*"
                            + ")?",
                    Pattern.DOTALL);

    public static UnicodeSet.XSymbolTable NO_PROPS =
            new UnicodeSet.XSymbolTable() {
                @Override
                public boolean applyPropertyAlias(
                        String propertyName, String propertyValue, UnicodeSet result) {
                    throw new IllegalArgumentException(
                            "Don't use any ICU Unicode Properties! "
                                    + propertyName
                                    + "="
                                    + propertyValue);
                }
                ;
            };
}
