package org.unicode.text.tools;

import com.ibm.icu.impl.RBBIDataWrapper;
import com.ibm.icu.text.RuleBasedBreakIterator;
import com.ibm.icu.text.UnicodeSet;
import com.ibm.icu.util.VersionInfo;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.unicode.cldr.draft.FileUtilities;
import org.unicode.props.IndexUnicodeProperties;
import org.unicode.props.UcdPropertyValues.Grapheme_Cluster_Break_Values;
import org.unicode.text.UCD.VersionedSymbolTable;
import org.unicode.text.utility.DiffingPrintWriter;
import org.unicode.text.utility.Settings;
import org.unicode.text.utility.Utility;
import org.unicode.tools.Segmenter;
import org.unicode.tools.Segmenter.Builder.NamedRefinedSet;
import org.unicode.tools.Segmenter.Builder.NamedSet;

public class GenerateBreakStateTables {
    public static void main(String[] args) throws IOException {
        for (final var version :
                new VersionInfo[] {VersionInfo.UNICODE_18_0, VersionInfo.UNICODE_17_0}) {
            Generate("Line", "uline", version, Map.of(100, "Mandatory"));
            Generate("GraphemeCluster", "char", version, Map.of());
            GenerateFromRules(
                    "GraphemeCluster",
                    ExpandGCBGrammar(version),
                    "GCB regex",
                    version,
                    Map.of(),
                    /* checkNoOp= */ true);
            Generate("Word", "word", version, Map.of(100, "Number", 200, "Letter", 400, "Letter"));
            Generate("Sentence", "sent", version, Map.of(100, "Nonterminated"));
        }
    }

    private static final Map<Integer, String> SHADOW_SYMBOLS =
            Map.ofEntries(
                    Map.entry(0x100003, "NON_EAST_ASIAN_UNCLASSIFIED"),
                    Map.entry(0x100000, "EAST_ASIAN_UNCLASSIFIED"),
                    Map.entry(0x100001, "NON_EAST_ASIAN_LOOSE_IN"),
                    Map.entry(0x100002, "EAST_ASIAN_LOOSE_IN"),
                    Map.entry(0x100004, "NON_EAST_ASIAN_POX"),
                    Map.entry(0x100005, "EAST_ASIAN_POX"),
                    Map.entry(0x100006, "NON_EAST_ASIAN_PRX"),
                    Map.entry(0x100007, "EAST_ASIAN_PRX"),
                    Map.entry(0x100008, "LOOSE_HYPHEN"),
                    Map.entry(0x100010, "LOOSE_DASH"),
                    Map.entry(0x100011, "ALetter_Dictionary"),
                    Map.entry(0x100012, "Katakana_NoDictionary") /*,
                    Map.entry(0x100009, "EAST_ASIAN_PHRASE_ID"),
                    Map.entry(0x10000A, "EAST_ASIAN_PHRASE_AL"),
                    Map.entry(0x10000B, "EAST_ASIAN_PHRASE_CM"),
                    Map.entry(0x10000C, "EAST_ASIAN_PHRASE_NS"),
                    Map.entry(0x10000D, "EAST_ASIAN_PHRASE_H2"),
                    Map.entry(0x10000E, "EAST_ASIAN_PHRASE_H3"),
                    Map.entry(0x10000F, "EAST_ASIAN_ID_AL")*/);

    private static String ExpandGCBGrammar(final VersionInfo version) throws IOException {
        Set<String> aliases = new HashSet<>();
        Map<String, String> nonterminals = new HashMap<>();
        for (final var value : Grapheme_Cluster_Break_Values.values()) {
            for (final var alias : value.getNames().getAllNames()) {
                nonterminals.put(alias, "[:gcb=" + alias + ":]");
                aliases.add(alias);
            }
        }
        String currentNonterminal = null;
        StringBuilder currentRule = null;
        final var queryOrIdentifier = Pattern.compile("\\[:[^:]+:\\]|([A-Za-z][A-Za-z0-9_-]*)");
        for (String line :
                FileUtilities.in(
                        Segmenter.class,
                        "gcb-regex-"
                                + (version == Settings.LATEST_VERSION_INFO
                                        ? "dev"
                                        : version.getVersionString(3, 3))
                                + ".txt")) {
            line = line.strip();
            if (line.contains(":=")) {
                if (currentRule != null) {
                    nonterminals.put(currentNonterminal, "(" + currentRule.toString() + ")");
                }
                final String[] parts = line.split(":=");
                if (parts.length != 2) {
                    throw new IllegalArgumentException(line);
                }
                currentNonterminal = parts[0].strip();
                currentRule = new StringBuilder();
                line = parts[1].strip();
            }
            line = line.replace("\\p{", "[:");
            line = line.replace("}", ":]");
            currentRule.append(
                    queryOrIdentifier
                            .matcher(line)
                            .replaceAll(
                                    id ->
                                            nonterminals.containsKey(id.group(1))
                                                    ? (nonterminals.get(id.group(1)))
                                                    : id.group()));
        }
        if (currentRule != null) {
            nonterminals.put(currentNonterminal, "(" + currentRule.toString() + ")");
        }
        boolean expanded;
        do {
            expanded = false;
            for (final var entry : nonterminals.entrySet()) {
                final var name = entry.getKey();
                final var definition = entry.getValue();
                final var expandedDefinition =
                        queryOrIdentifier
                                .matcher(definition)
                                .replaceAll(
                                        id ->
                                                nonterminals.containsKey(id.group(1))
                                                        ? nonterminals.get(id.group(1))
                                                        : id.group());
                if (!definition.equals(expandedDefinition)) {
                    expanded = true;
                    nonterminals.put(name, expandedDefinition);
                }
            }
        } while (expanded);
        return "!!quoted_literals_only;\n" + nonterminals.get("extended-grapheme-cluster") + ";\n";
    }

    private static void Generate(
            final String name,
            final String icuName,
            final VersionInfo version,
            final Map<Integer, String> tagNames)
            throws IOException {
        String rules =
                StreamSupport.stream(
                                FileUtilities.in(
                                                Segmenter.class,
                                                icuName
                                                        + "-"
                                                        + (version == Settings.LATEST_VERSION_INFO
                                                                ? "dev"
                                                                : version.getVersionString(3, 3))
                                                        + ".txt")
                                        .spliterator(),
                                false)
                        .collect(Collectors.joining("\n"));
        // If some rule statuses are merged in our public state machine (this is the case of ICU
        // ideographic and alphabetic words), we should merge them before generating the state
        // machine, so that we do not maintain needless distinctions.
        final Map<String, TreeSet<Integer>> nameToTags =
                tagNames.entrySet().stream()
                        .collect(
                                Collectors.groupingBy(
                                        Map.Entry::getValue,
                                        Collectors.mapping(
                                                Map.Entry::getKey,
                                                Collectors.toCollection(TreeSet::new))));
        for (final var tags : nameToTags.values()) {
            if (tags.size() > 1) {
                for (final var tag : tags) {
                    rules = rules.replace("{" + tag + "}", "{" + tags.first() + "}");
                }
            }
        }
        GenerateFromRules(name, rules, icuName, version, tagNames, /* checkNoOp= */ false);
    }

    private static String symbolName(List<NamedRefinedSet> symbol) {
        return symbol.stream()
                .map(NamedRefinedSet::getName)
                .map(s -> s.replace("orig", ""))
                .collect(Collectors.joining("|"));
    }

    /**
     * Checks that the two {@link RuleBasedBreakIterator}s are equivalent on their non-dictionary
     * characters. {@code nonDictionary} must have no dictionary. Returns a mapping from dictionary
     * symbols of {@code dictionary} to non-dictionary symbols in {@code dictionary} which are
     * equivalent to the symbols in {@code nonDictionary} that contain the characters in those
     * dictionary symbols. For example, if Han is a dictionary symbol for {@code dictionary}, the
     * resulting map maps the Han dictionary symbol to a symbol which behaves like Han does with the
     * {@code nonDictionary} segmenter.
     */
    private static Map<Integer, Integer> computeNonDictionarySymbols(
            RuleBasedBreakIterator dictionary,
            RuleBasedBreakIterator nonDictionary,
            Segmenter segmenter,
            IndexUnicodeProperties iup) {
        final var dictionarySymbols = computeSymbols(dictionary, segmenter, iup);
        final var nonDictionarySymbols = computeSymbols(nonDictionary, segmenter, iup);
        final var dictionaryTable = dictionary.fRData.fFTable;
        final var nonDictionaryTable = nonDictionary.fRData.fFTable;
        // First check that there are the same number of non-dictionary symbols.
        if (dictionaryTable.fDictCategoriesStart != nonDictionaryTable.fDictCategoriesStart) {
            final Set<String> dictionaryNames =
                    computeSymbols(dictionary, segmenter, iup).entrySet().stream()
                            .filter(e -> e.getKey() < dictionaryTable.fDictCategoriesStart)
                            .map(Map.Entry::getValue)
                            .map(GenerateBreakStateTables::symbolName)
                            .collect(Collectors.toSet());
            final Set<String> nonDictionaryNames =
                    computeSymbols(nonDictionary, segmenter, iup).entrySet().stream()
                            .filter(e -> e.getKey() < nonDictionaryTable.fDictCategoriesStart)
                            .map(Map.Entry::getValue)
                            .map(GenerateBreakStateTables::symbolName)
                            .collect(Collectors.toSet());
            final var dictionaryOnlyNames = new TreeSet<>(dictionaryNames);
            dictionaryOnlyNames.removeAll(nonDictionaryNames);
            final var nonDictionaryOnlyNames = new TreeSet<>(nonDictionaryNames);
            nonDictionaryOnlyNames.removeAll(dictionaryNames);
            throw new IllegalArgumentException(
                    dictionaryTable.fDictCategoriesStart
                            + " non-dictionary symbols with $dictionary defined, but "
                            + nonDictionaryTable.fDictCategoriesStart
                            + " without; define shadow symbols as needed."
                            + "\nThe following non-dictionary symbols are present only with $dictionary defined:\n"
                            + dictionaryOnlyNames.stream().collect(Collectors.joining("\n"))
                            + "\nThe following are present only without $dictionary:\n"
                            + nonDictionaryOnlyNames.stream().collect(Collectors.joining("\n")));
        }
        final Map<Integer, UnicodeSet> nonDictionaryPartition = new HashMap<>();
        for (int cp = 0; cp <= 0x10FFFF; ++cp) {
            final int symbol = nonDictionary.fRData.fTrie.get(cp);
            nonDictionaryPartition.computeIfAbsent(symbol, k -> new UnicodeSet()).add(cp);
        }
        final Map<Integer, Integer> nonDictionaryToDictionarySymbol = new HashMap<>();
        final Map<Integer, Integer> dictionaryToNonDictionarySymbol = new HashMap<>();
        for (int s = 0; s < nonDictionaryTable.fDictCategoriesStart; ++s) {
            final UnicodeSet set = nonDictionaryPartition.getOrDefault(s, new UnicodeSet());
            Integer dictionarySymbol = null;
            for (final int cp : set.codePoints()) {
                final int cpSymbol = dictionary.fRData.fTrie.get(cp);
                if (cpSymbol >= dictionaryTable.fDictCategoriesStart) {
                    final Integer existingSymbol = dictionaryToNonDictionarySymbol.get(cpSymbol);
                    if (existingSymbol != null && existingSymbol != s) {
                        throw new IllegalArgumentException(
                                "Dictionary symbol "
                                        + symbolName(dictionarySymbols.get(cpSymbol))
                                        + " corresponds to multiple non-dictionary symbols "
                                        + symbolName(nonDictionarySymbols.get(existingSymbol))
                                        + " and "
                                        + symbolName(nonDictionarySymbols.get(s)));
                    }
                    dictionaryToNonDictionarySymbol.put(cpSymbol, s);
                    continue;
                }
                if (dictionarySymbol != null && dictionarySymbol != cpSymbol) {
                    throw new IllegalArgumentException(
                            dictionaryTable.fDictCategoriesStart
                                    + " symbol "
                                    + symbolName(nonDictionarySymbols.get(s))
                                    + " without $dictionary has characters in multiple non-dictionary symbols with $dictionary: "
                                    + symbolName(dictionarySymbols.get(dictionarySymbol))
                                    + " and "
                                    + symbolName(dictionarySymbols.get(cpSymbol))
                                    + " ("
                                    + Utility.hex(cp)
                                    + ")");
                }
                dictionarySymbol = cpSymbol;
            }
            if (dictionarySymbol == null) {
                // Special empty symbols.
                if (s <= 2) {
                    dictionarySymbol = s;
                } else {
                    throw new IllegalArgumentException(
                            "Could not map symbol "
                                    + s
                                    + " "
                                    + symbolName(nonDictionarySymbols.get(s)));
                }
            }
            nonDictionaryToDictionarySymbol.put(s, dictionarySymbol);
        }
        final Set<Integer> dictionaryVisited = new HashSet<>();
        final Set<Integer> nonDictionaryVisited = new HashSet<>();
        class StateAndPath {
            public StateAndPath(int dictionaryState, int nonDictionaryState, List<Integer> path) {
                this.dictionaryState = dictionaryState;
                this.nonDictionaryState = nonDictionaryState;
                this.path = path;
            }

            final int dictionaryState;
            final int nonDictionaryState;
            final List<Integer> path;
        }
        Queue<StateAndPath> boundary = new LinkedList<>();
        boundary.add(new StateAndPath(1, 1, List.of()));
        while (!boundary.isEmpty()) {
            final var stateAndPath = boundary.poll();
            final int dictionaryRow = dictionary.fRData.getRowIndex(stateAndPath.dictionaryState);
            final int dictionaryAccepting =
                    dictionary.fRData.fFTable.fTable[dictionaryRow + RBBIDataWrapper.ACCEPTING];
            final int nonDictionaryRow =
                    nonDictionary.fRData.getRowIndex(stateAndPath.nonDictionaryState);
            final int nonDictionaryAccepting =
                    nonDictionary
                            .fRData
                            .fFTable
                            .fTable[nonDictionaryRow + RBBIDataWrapper.ACCEPTING];
            // We are assuming that the lookaheads do not get renumbered by the elimination of the
            // dictionary.
            if (dictionaryAccepting != nonDictionaryAccepting) {
                throw new IllegalArgumentException(
                        "State "
                                + stateAndPath.dictionaryState
                                + " with $dictionary has accepting="
                                + dictionaryAccepting
                                + " but the corresponding state without dictionary is "
                                + stateAndPath.nonDictionaryState
                                + " which has accepting="
                                + nonDictionaryAccepting
                                + ";\n Reached by:\n"
                                + stateAndPath.path.stream()
                                        .map(
                                                s ->
                                                        symbolName(
                                                                        dictionarySymbols.get(
                                                                                nonDictionaryToDictionarySymbol
                                                                                        .get(s)))
                                                                + " ~ "
                                                                + symbolName(
                                                                        nonDictionarySymbols.get(
                                                                                s)))
                                        .collect(Collectors.joining("\n")));
            }
            dictionaryVisited.add(stateAndPath.dictionaryState);
            nonDictionaryVisited.add(stateAndPath.nonDictionaryState);
            for (int col = 0; col < nonDictionaryTable.fDictCategoriesStart; ++col) {
                final int dictionaryNext =
                        dictionary
                                .fRData
                                .fFTable
                                .fTable[
                                dictionaryRow
                                        + RBBIDataWrapper.NEXTSTATES
                                        + nonDictionaryToDictionarySymbol.get(col)];
                final int nonDictionaryNext =
                        nonDictionary
                                .fRData
                                .fFTable
                                .fTable[nonDictionaryRow + RBBIDataWrapper.NEXTSTATES + col];
                if (dictionaryVisited.contains(dictionaryNext)
                        != nonDictionaryVisited.contains(nonDictionaryNext)) {
                    throw new IllegalArgumentException(
                            "Inconsistent visitedness taking "
                                    + symbolName(nonDictionarySymbols.get(col))
                                    + " ~ "
                                    + symbolName(
                                            dictionarySymbols.get(
                                                    nonDictionaryToDictionarySymbol.get(col)))
                                    + " out of "
                                    + stateAndPath.dictionaryState
                                    + " with $dictionary ~ "
                                    + stateAndPath.nonDictionaryState
                                    + " without;\n Reached by:\n"
                                    + stateAndPath.path.stream()
                                            .map(
                                                    s ->
                                                            symbolName(
                                                                            dictionarySymbols.get(
                                                                                    nonDictionaryToDictionarySymbol
                                                                                            .get(
                                                                                                    s)))
                                                                    + " ~ "
                                                                    + symbolName(
                                                                            nonDictionarySymbols
                                                                                    .get(s)))
                                            .collect(Collectors.joining("\n")));
                }
                if (dictionaryVisited.contains(dictionaryNext)) {
                    continue;
                }
                final var path = new ArrayList<>(stateAndPath.path);
                path.add(col);
                boundary.add(new StateAndPath(dictionaryNext, nonDictionaryNext, path));
            }
        }
        System.out.println(
                "Compared " + dictionaryVisited.size() + " states for non-dictionary equivalence");
        return dictionaryToNonDictionarySymbol.entrySet().stream()
                .collect(
                        Collectors.toMap(
                                Map.Entry::getKey,
                                e -> nonDictionaryToDictionarySymbol.get(e.getValue())));
    }

    private static Map<Integer, List<NamedRefinedSet>> computeSymbols(
            RuleBasedBreakIterator rbbi, Segmenter segmenter, IndexUnicodeProperties iup) {
        final var unassigned = iup.getProperty("gc").getSet("Unassigned");
        final var pua = iup.getProperty("gc").getSet("Private Use");
        List<NamedRefinedSet> namedPartition = segmenter.getPartitionDefinition();
        Map<Integer, UnicodeSet> symbolPartition = new HashMap<>();
        Map<Integer, List<NamedRefinedSet>> rbbiNames = new HashMap<>();
        final int privateUseClass = rbbi.fRData.fTrie.get(0xF0000);
        for (int cp = 0; cp <= 0x10FFFF; ++cp) {
            int partIndex = rbbi.fRData.fTrie.get(cp);
            if (SHADOW_SYMBOLS.containsKey(cp) && partIndex != privateUseClass) {
                final String symbolName = SHADOW_SYMBOLS.get(cp);
                symbolPartition.computeIfAbsent(partIndex, k -> new UnicodeSet()).add(symbolName);
                namedPartition.add(
                        new NamedRefinedSet()
                                .intersect(
                                        new NamedSet(
                                                symbolName,
                                                "[{" + symbolName + "}]",
                                                new UnicodeSet("[{" + symbolName + "}]"))));
                partIndex = privateUseClass;
            }
            symbolPartition.computeIfAbsent(partIndex, k -> new UnicodeSet()).add(cp);
        }
        final var table = rbbi.fRData.fFTable;
        if (!symbolPartition.containsKey(1)) {
            symbolPartition.put(1, new UnicodeSet());
        }
        symbolPartition.get(1).add("eot");
        namedPartition.add(
                new NamedRefinedSet()
                        .intersect(new NamedSet("eot", "[{eot}]", new UnicodeSet("[{eot}]"))));
        loopOversymbolPartition:
        for (var entry : symbolPartition.entrySet()) {
            // UnicodeSet strings = new UnicodeSet().addAll(entry.getValue().strings());
            UnicodeSet rbbiPart = entry.getValue(); // .cloneAsThawed().removeAll(strings);
            UnicodeSet rbbiPartRemaining = rbbiPart.cloneAsThawed();
            List<NamedRefinedSet> refinement = new ArrayList<>();
            for (var part : namedPartition) {
                if (part.getSet().equals(rbbiPart)) {
                    rbbiNames.put(entry.getKey(), List.of(part));
                    System.out.println("Part " + entry.getKey() + " is " + part.getName());
                    continue loopOversymbolPartition;
                } else if (rbbiPart.containsAll(part.getSet())) {
                    refinement.add(part);
                    rbbiPartRemaining.removeAll(part.getSet());
                    if (rbbiPartRemaining.isEmpty()) {
                        System.out.println(
                                "Part "
                                        + entry.getKey()
                                        + " is a union of: "
                                        + refinement.stream()
                                                .map(NamedRefinedSet::getName)
                                                .collect(Collectors.joining(", ")));
                        if (refinement.stream()
                                .map(NamedRefinedSet::getName)
                                .collect(Collectors.joining(", "))
                                .equals("CMorig_EastAsian, CMorigmEastAsian")) {
                            rbbiNames.put(
                                    entry.getKey(),
                                    List.of(
                                            new NamedRefinedSet()
                                                    .intersect(
                                                            refinement
                                                                    .get(0)
                                                                    .intersectionTerms
                                                                    .get(0))));
                        } else {
                            rbbiNames.put(entry.getKey(), refinement);
                        }
                        continue loopOversymbolPartition;
                    }
                }
            }
            System.out.println(
                    "Part " + entry.getKey() + " is nameless: " + entry.getValue().toString());
            if (!refinement.isEmpty()) {
                System.out.println(
                        "Partially covered by "
                                + refinement.stream()
                                        .map(NamedRefinedSet::getName)
                                        .collect(Collectors.joining(", ")));
                System.out.println("Remaining: " + rbbiPartRemaining.toString());
            }
            rbbiNames.put(
                    entry.getKey(),
                    List.of(
                            new NamedRefinedSet()
                                    .intersect(
                                            new NamedSet(
                                                    "UNIDENTIFIED-" + entry.getKey(),
                                                    entry.getValue().toString(),
                                                    entry.getValue()))));
        }
        System.out.println("Named categories:");
        for (int col = 0; col < rbbi.fRData.fHeader.fCatCount; ++col) {
            System.out.print(col + " : ");
            if (!rbbiNames.containsKey(col)) {
                System.out.println("NAMELESS");
            } else
                System.out.println(
                        rbbiNames.get(col).stream()
                                .sorted(
                                        Comparator.<NamedRefinedSet>comparingInt(
                                                s ->
                                                        -s.getSet()
                                                                .removeAll(unassigned)
                                                                .removeAll(pua)
                                                                .size()))
                                .map(NamedRefinedSet::getName)
                                .map(s -> s.replace("orig", ""))
                                .findFirst()
                                .orElse(""));
        }
        System.out.println(symbolPartition.size() + " symbols");
        return rbbiNames;
    }

    private static void GenerateFromRules(
            final String name,
            final String rules,
            final String source,
            final VersionInfo version,
            final Map<Integer, String> tagNames,
            final boolean checkNoOp)
            throws IOException {
        final String outDir =
                Settings.UnicodeTools.DATA_DIR + "pri555/" + version.getVersionString(3, 3) + "/";
        final var rbbi = new RuleBasedBreakIterator(rules, VersionedSymbolTable.frozenAt(version));
        final var rbbiNoDictionary =
                new RuleBasedBreakIterator(
                        Pattern.compile(".*\\$dictionary.*").matcher(rules).replaceAll(""),
                        VersionedSymbolTable.frozenAt(version));
        final var iup = IndexUnicodeProperties.make(version);
        final var segmenter = Segmenter.make(version, name + "Break").make();
        final Map<Integer, Integer> nonDictionarySymbols =
                computeNonDictionarySymbols(rbbi, rbbiNoDictionary, segmenter, iup);
        final Map<Integer, List<NamedRefinedSet>> rbbiNames = computeSymbols(rbbi, segmenter, iup);

        final var unassigned = iup.getProperty("gc").getSet("Unassigned");
        final var pua = iup.getProperty("gc").getSet("Private Use");
        final var table = rbbi.fRData.fFTable;
        System.out.println(table.fNumStates + " states");
        Map<Integer, String> stateNames = new HashMap<>();
        Map<Integer, List<Integer>> lookaheadPrefixes = new HashMap<>();
        stateNames.put(0, "STOP");
        stateNames.put(1, "START");
        Queue<Integer> neighbourhoodsToName = new LinkedList<>();
        neighbourhoodsToName.add(1);
        do {
            final int state = neighbourhoodsToName.poll();
            final int row = rbbi.fRData.getRowIndex(state);
            final String stateName = stateNames.get(state);
            {
                final int lookahead = table.fTable[row + RBBIDataWrapper.LOOKAHEAD];
                if (lookahead != 0) {
                    lookaheadPrefixes.computeIfAbsent(lookahead, l -> new ArrayList<>()).add(state);
                }
            }
            for (int col = 0; col < rbbi.fRData.fHeader.fCatCount; ++col) {
                final int next = table.fTable[row + RBBIDataWrapper.NEXTSTATES + col];
                if (stateNames.containsKey(next)) {
                    continue;
                }
                stateNames.put(
                        next,
                        (state == 1 ? "" : stateName + " ")
                                + (rbbiNames.get(col).stream()
                                        .sorted(
                                                Comparator.<NamedRefinedSet>comparingInt(
                                                        s ->
                                                                -s.getSet()
                                                                        .removeAll(unassigned)
                                                                        .removeAll(pua)
                                                                        .size()))
                                        .map(NamedRefinedSet::getName)
                                        .map(s -> s.replace("orig", ""))
                                        .findFirst()
                                        .get()));
                neighbourhoodsToName.add(next);
            }
        } while (!neighbourhoodsToName.isEmpty());
        Map<String, Integer> nameToState = new HashMap<>();
        for (var entry : stateNames.entrySet()) {
            if (nameToState.containsKey(entry.getValue())) {
                throw new IllegalArgumentException(
                        "Duplicate state name "
                                + entry.getValue()
                                + " for states "
                                + nameToState.get(entry.getValue())
                                + " and "
                                + entry.getKey());
            }
            nameToState.put(entry.getValue(), entry.getKey());
        }
        final Map<Integer, List<String>> lookaheadNameParts = new HashMap<>();
        for (final var prefixEntry : lookaheadPrefixes.entrySet()) {
            final int lookahead = prefixEntry.getKey();
            System.out.println(
                    "Lookahead "
                            + lookahead
                            + " is set by "
                            + prefixEntry.getValue().size()
                            + " states");
            for (int startingState : prefixEntry.getValue()) {
                Set<Integer> visited = new HashSet<>();
                // We do not start with a 1-element boundary of set to startingState, because if
                // startingState accepts the lookahead it sets, it should do so when we come back to
                // it, not as it sets it.
                class StateAndPath {
                    public StateAndPath(int state, List<Integer> path) {
                        this.state = state;
                        this.path = path;
                    }

                    final int state;
                    final List<Integer> path;
                }
                Queue<StateAndPath> boundary = new LinkedList<>();
                final int startingRow = rbbi.fRData.getRowIndex(startingState);
                for (int col = 0; col < rbbi.fRData.fHeader.fCatCount; ++col) {
                    final int next = table.fTable[startingRow + RBBIDataWrapper.NEXTSTATES + col];
                    boundary.add(new StateAndPath(next, List.of(col)));
                }
                for (; ; ) {
                    final var stateAndPath = boundary.poll();
                    final var state = stateAndPath.state;
                    final int row = rbbi.fRData.getRowIndex(state);
                    final int accepting = table.fTable[row + RBBIDataWrapper.ACCEPTING];
                    if (accepting == lookahead) {
                        lookaheadNameParts
                                .computeIfAbsent(lookahead, l -> new ArrayList<>())
                                .add(
                                        stateNames.get(startingState)
                                                + " / "
                                                + stateAndPath.path.stream()
                                                        .map(
                                                                symbol ->
                                                                        rbbiNames
                                                                                .get(symbol)
                                                                                .stream()
                                                                                .sorted(
                                                                                        Comparator
                                                                                                .<NamedRefinedSet>
                                                                                                        comparingInt(
                                                                                                                s ->
                                                                                                                        -s.getSet()
                                                                                                                                .removeAll(
                                                                                                                                        unassigned)
                                                                                                                                .removeAll(
                                                                                                                                        pua)
                                                                                                                                .size()))
                                                                                .map(
                                                                                        NamedRefinedSet
                                                                                                ::getName)
                                                                                .map(
                                                                                        s ->
                                                                                                s
                                                                                                        .replace(
                                                                                                                "orig",
                                                                                                                ""))
                                                                                .findFirst()
                                                                                .get())
                                                        .collect(Collectors.joining(" ")));
                        break;
                    }
                    visited.add(state);
                    for (int col = 0; col < rbbi.fRData.fHeader.fCatCount; ++col) {
                        final int next = table.fTable[row + RBBIDataWrapper.NEXTSTATES + col];
                        if (visited.contains(next)) {
                            continue;
                        }
                        final var path = new ArrayList<>(stateAndPath.path);
                        path.add(col);
                        boundary.add(new StateAndPath(next, path));
                    }
                }
            }
        }
        final var lookaheadNames =
                lookaheadNameParts.entrySet().stream()
                        .collect(
                                Collectors.toMap(
                                        kv -> kv.getKey(),
                                        kv ->
                                                kv.getValue().stream()
                                                        .sorted(
                                                                Comparator.<String>comparingInt(
                                                                                s -> s.length())
                                                                        .thenComparing(s -> s))
                                                        .findFirst()
                                                        .get()));
        Map<String, Integer> nameToLookahead = new HashMap<>();
        for (var entry : lookaheadNames.entrySet()) {
            if (nameToLookahead.containsKey(entry.getValue())) {
                throw new IllegalArgumentException(
                        "Duplicate lookahead name "
                                + entry.getValue()
                                + " for lookaheads "
                                + nameToLookahead.get(entry.getValue())
                                + " and "
                                + entry.getKey());
            }
            nameToLookahead.put(entry.getValue(), entry.getKey());
        }
        try (var file =
                new DiffingPrintWriter(
                        new File(
                                outDir
                                        + name
                                        + "BreakSymbols"
                                        + (checkNoOp ? "-new" : "")
                                        + ".txt"))) {
            file.println(
                    Utility.getDataHeader(
                            name + "BreakSymbols-" + version.getVersionString(3, 3) + ".txt"));
            printReference(file);
            file.println(
                    "# Symbol name ; Symbol definition in UnicodeSet notation ; Optional non-dictionary symbol");
            for (final var entry : rbbiNames.entrySet()) {
                final int i = entry.getKey();
                final boolean isDictionarySymbol = i >= table.fDictCategoriesStart;
                final var symbol = entry.getValue();
                final String symbolName = symbolName(symbol);
                file.print(symbolName + " ; ");
                if (symbol.size() > 1) {
                    file.print("[");
                }
                file.print(
                        symbol.stream()
                                .map(NamedRefinedSet::getDefinition)
                                .collect(Collectors.joining(" ")));
                if (symbol.size() > 1) {
                    file.print("]");
                }
                file.print(" ; ");
                if (isDictionarySymbol) {
                    file.print(symbolName(rbbiNames.get(nonDictionarySymbols.get(i))));
                }
                file.println();
            }
        }
        try (var file =
                new DiffingPrintWriter(
                        new File(
                                outDir
                                        + name
                                        + "BreakStates"
                                        + (checkNoOp ? "-new" : "")
                                        + ".txt"))) {
            file.println(
                    Utility.getDataHeader(
                            name + "BreakStates-" + version.getVersionString(3, 3) + ".txt"));
            printReference(file);
            file.println(
                    "# State name ; Accepting (Yes, No, or lookahead name); lookahead name or empty; Break type.");
            for (int state = 1; state < table.fNumStates; ++state) {
                final int row = rbbi.fRData.getRowIndex(state);
                file.print(stateNames.get(state) + " ; ");
                final int accepting = table.fTable[row + RBBIDataWrapper.ACCEPTING];
                if (accepting == RBBIDataWrapper.ACCEPTING_UNCONDITIONAL) {
                    file.print("Yes");
                } else if (accepting > RBBIDataWrapper.ACCEPTING_UNCONDITIONAL) {
                    file.print(lookaheadNames.get(accepting));
                } else {
                    file.print("No");
                }
                file.print(" ; ");
                final int lookahead = table.fTable[row + RBBIDataWrapper.LOOKAHEAD];
                if (lookahead != 0) {
                    file.print(lookaheadNames.get(lookahead));
                }
                file.print(" ; ");
                final int tagIndex = table.fTable[row + RBBIDataWrapper.TAGSIDX];
                final int tag =
                        rbbi.fRData.fStatusTable[tagIndex + rbbi.fRData.fStatusTable[tagIndex]];
                if (tag != 0) {
                    file.print(tagNames.get(tag));
                }
                file.println();
            }
        }
        try (var file =
                new DiffingPrintWriter(
                        new File(
                                outDir
                                        + name
                                        + "BreakTransitions"
                                        + (checkNoOp ? "-new" : "")
                                        + ".txt"))) {
            file.println(
                    Utility.getDataHeader(
                            name + "BreakTransitions-" + version.getVersionString(3, 3) + ".txt"));
            printReference(file);
            file.println("# From state ; symbol ; to state");
            for (int state = 1; state < table.fNumStates; ++state) {
                final int row = rbbi.fRData.getRowIndex(state);

                for (int col = 0; col < rbbi.fRData.fHeader.fCatCount; ++col) {
                    int next = table.fTable[row + RBBIDataWrapper.NEXTSTATES + col];
                    if (rbbiNames.get(col) == null && next == 0) {
                        continue;
                    }
                    String ahead =
                            rbbiNames.get(col).stream()
                                    .map(NamedRefinedSet::getName)
                                    .map(s -> s.replace("orig", ""))
                                    .collect(Collectors.joining("|"));
                    if (next != 0 && !ahead.isEmpty()) {
                        file.print(stateNames.get(state) + " ; ");
                        file.println(ahead + " ; " + stateNames.get(next));
                    }
                }
            }
        }
        try (var file =
                new DiffingPrintWriter(
                        new File(
                                outDir
                                        + name
                                        + "BreakSafePairs"
                                        + (checkNoOp ? "-new" : "")
                                        + ".txt"))) {
            file.println(
                    Utility.getDataHeader(
                            name + "BreakSafePairs-" + version.getVersionString(3, 3) + ".txt"));
            printReference(file);
            file.println("# First symbol ; second symbol");
            Map<Integer, UnicodeSet> rbbiPartition = new HashMap<>();
            for (int cp = 0; cp <= 0x10FFFF; ++cp) {
                int partIndex = rbbi.fRData.fTrie.get(cp);
                rbbiPartition.computeIfAbsent(partIndex, k -> new UnicodeSet()).add(cp);
            }
            for (final var firstSymbol : rbbiNames.entrySet()) {
                if (!rbbiPartition.containsKey(firstSymbol.getKey())) {
                    if (firstSymbol.getKey() != 1) {
                        throw new IllegalArgumentException(
                                "empty symbol " + firstSymbol.getKey() + " is not the eot symbol");
                    }
                    continue;
                }
                for (final var secondSymbol : rbbiNames.entrySet()) {
                    if (!rbbiPartition.containsKey(secondSymbol.getKey())) {
                        if (secondSymbol.getKey() != 1) {
                            throw new IllegalArgumentException(
                                    "empty symbol "
                                            + secondSymbol.getKey()
                                            + " is not the eot symbol");
                        }
                        continue;
                    }
                    rbbi.setText(
                            "A"
                                    + Character.toString(
                                            rbbiPartition.get(firstSymbol.getKey()).charAt(0))
                                    + Character.toString(
                                            rbbiPartition.get(secondSymbol.getKey()).charAt(0)));
                    if (rbbi.handleSafePrevious(rbbi.getText().getEndIndex()) == 1) {
                        file.println(
                                symbolName(firstSymbol.getValue())
                                        + " ; "
                                        + symbolName(secondSymbol.getValue()));
                    }
                }
            }
        }
        if (checkNoOp) {
            boolean anyChange = false;
            for (final var f : new String[] {"Symbols", "States", "Transitions"}) {
                final var lines = new String[2];
                if (!Utility.filesAreIdentical(
                        outDir + name + "Break" + f + ".txt",
                        outDir + name + "Break" + f + "-new.txt",
                        /* skipCopyright= */ false,
                        lines)) {
                    anyChange = true;
                    System.err.println(
                            name
                                    + "Break"
                                    + f
                                    + " version "
                                    + version
                                    + " changed based on "
                                    + source);
                    System.err.println("- " + lines[0]);
                    System.err.println("+ " + lines[1]);
                }
            }
            if (anyChange) {
                System.exit(1);
            }
            for (final var f : new String[] {"Symbols", "States", "Transitions"}) {
                new File(outDir + name + "Break" + f + "-new.txt").delete();
            }
        }
    }

    private static void printReference(DiffingPrintWriter file) {
        // TODO(egg): Once these files get added to the UCD, use UnicodeDataFile or print what that
        // prints.
        file.println("#");
        file.println(
                "# Public Review Issue #555, Finite automata for line breaking and segmentation");
        file.println(
                "#   For documentation, see https://www.unicode.org/L2/L2026/26135-finite-automata.pdf");
        file.println("#");
    }
}
