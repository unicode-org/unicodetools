package org.unicode.text.tools;

import com.google.common.base.Objects;
import com.ibm.icu.util.VersionInfo;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.unicode.props.DerivedPropertyStatus;
import org.unicode.props.IndexUnicodeProperties;
import org.unicode.props.UcdProperty;
import org.unicode.props.UcdPropertyValues;
import org.unicode.text.utility.Utility;

public class IsoPropertyChanges {
    private static final UcdProperty[] SCRIPT_NONSPECIFIC_NORMATIVELY_REFERENCED =
            new UcdProperty[] {
                // Via the reference to #9.
                UcdProperty.Bidi_Class,
                UcdProperty.Bidi_Paired_Bracket,
                UcdProperty.Bidi_Paired_Bracket_Type,
                // Via the reference to #15; but immutable.
                UcdProperty.Decomposition_Mapping,
                UcdProperty.Decomposition_Type,
                // Directly listed in Clause 2, from Chapter 4.
                UcdProperty.General_Category,
                UcdProperty.Canonical_Combining_Class,
                UcdProperty.Bidi_Mirrored,
            };
    private static final UcdProperty[] UNIHAN_NORMATIVELY_REFERENCED =
            new UcdProperty[] {
                // Clause 24.2.
                UcdProperty.kIRG_GSource,
                UcdProperty.kIRG_HSource,
                UcdProperty.kIRG_MSource,
                UcdProperty.kIRG_TSource,
                UcdProperty.kIRG_JSource,
                UcdProperty.kIRG_KSource,
                UcdProperty.kIRG_KPSource,
                UcdProperty.kIRG_VSource,
                UcdProperty.kIRG_USource,
                UcdProperty.kIRG_UKSource, // UcdProperty.kIRG_SSsource,
                UcdProperty.kIICore,
                UcdProperty.kCompatibilityVariant,
                UcdProperty.kRSUnicode,
                UcdProperty.kTotalStrokes,
            };
    private static final UcdProperty[] TANGUT =
            Arrays.stream(UcdProperty.values())
                    .filter(p -> p.associatedScript() == UcdPropertyValues.Script_Values.Tangut)
                    .filter(p -> p.getDerivedStatus() == DerivedPropertyStatus.Approved)
                    .toArray(UcdProperty[]::new);
    private static final UcdProperty[] JURCHEN =
            Arrays.stream(UcdProperty.values())
                    .filter(p -> p.associatedScript() == UcdPropertyValues.Script_Values.Jurchen)
                    .filter(p -> p.getDerivedStatus() == DerivedPropertyStatus.Approved)
                    .toArray(UcdProperty[]::new);
    // Clause 27 says that the sources define character identity, but the MCJK and Radical show up
    // in the charts anyway.
    private static final UcdProperty[] SEAL =
            Arrays.stream(UcdProperty.values())
                    .filter(p -> p.associatedScript() == UcdPropertyValues.Script_Values.Seal)
                    .toArray(UcdProperty[]::new);
    private static final UcdProperty[] NUSHU =
            Arrays.stream(UcdProperty.values())
                    .filter(p -> p.associatedScript() == UcdPropertyValues.Script_Values.Nushu)
                    .filter(p -> p.getDerivedStatus() == DerivedPropertyStatus.Approved)
                    .toArray(UcdProperty[]::new);
    // Clause 29 seemingly refers indiscriminately to all of Unikemet as defining character
    // identity.
    private static final UcdProperty[] UNIKEMET =
            Arrays.stream(UcdProperty.values())
                    .filter(
                            p ->
                                    p.associatedScript()
                                            == UcdPropertyValues.Script_Values.Egyptian_Hieroglyphs)
                    .filter(p -> p.getDerivedStatus() == DerivedPropertyStatus.Approved)
                    .toArray(UcdProperty[]::new);

    private static final VersionInfo BASELINE =
            VersionInfo.UNICODE_16_0; // ISO/IEC 10646:2020/Amd 2:2025

    public static final void main(String[] args) throws IOException {
        final var iup = IndexUnicodeProperties.make();
        final var baselineProperties = IndexUnicodeProperties.make(BASELINE);
        final var name = iup.getProperty(UcdProperty.Name);
        final var assignedInBaseline =
                baselineProperties
                        .getProperty(UcdProperty.General_Category)
                        .getSet(UcdPropertyValues.General_Category_Values.Unassigned)
                        .complement();
        for (final var category :
                new UcdProperty[][] {
                    SCRIPT_NONSPECIFIC_NORMATIVELY_REFERENCED,
                    UNIHAN_NORMATIVELY_REFERENCED,
                    TANGUT,
                    JURCHEN,
                    SEAL,
                    NUSHU,
                    UNIKEMET
                }) {
            for (final var property : category) {
                final var baselineProperty = baselineProperties.getProperty(property);
                final var currentProperty = iup.getProperty(property);
                final var propertyReasons = Ætiologer.getReasons().get(property);
                for (int cp : assignedInBaseline.codePoints()) {
                    final var newValue = currentProperty.getValue(cp);
                    final var oldValue = baselineProperty.getValue(cp);
                    if (!Objects.equal(oldValue, newValue)) {
                        System.err.println(
                                property
                                        + " of "
                                        + Utility.hex(cp)
                                        + " "
                                        + name.getValue(cp)
                                        + ":\n  was "
                                        + oldValue
                                        + ",\n  now "
                                        + newValue);
                        List<String> reasons = new ArrayList<>();
                        for (var version = Utility.getVersionFollowing(BASELINE);
                                version != null;
                                version = Utility.getVersionFollowing(version)) {
                            if (propertyReasons != null
                                    && propertyReasons.containsKey(version)
                                    && propertyReasons.get(version).containsKey(cp)) {
                                reasons.addAll(propertyReasons.get(version).get(cp));
                            }
                        }
                        for (final String reason : reasons) {
                            System.err.println("  see " + reason);
                        }
                    }
                }
            }
        }
    }
}
