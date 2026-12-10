package com.decksuggester.decks;

import com.decksuggester.InvalidRequestException;
import com.decksuggester.auth.UserIdentity;
import com.decksuggester.cards.CardNameIndex;
import com.decksuggester.cards.CardQuery;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Browses every card in the catalog with the deck editor's filters, for
 * building a deck: the same mana value and card type filters that narrow the
 * deck list, applied to the whole card pool instead.
 */
@Service
public class DeckCatalogService {

    static final int MAX_PAGE_SIZE = 200;
    static final int MAX_SUBTYPES = 100;

    private static final Map<String, String> COLOR_LETTERS = CardColors.NAMES.entrySet().stream()
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getValue, Map.Entry::getKey));

    private final DeckRepository deckRepository;
    private final CardNameIndex cardNameIndex;

    public DeckCatalogService(DeckRepository deckRepository, CardNameIndex cardNameIndex) {
        this.deckRepository = deckRepository;
        this.cardNameIndex = cardNameIndex;
    }

    /**
     * Catalog cards matching the filters, alphabetically. A card matches when it
     * matches the search {@code query} (see {@link CardQuery}; blank for any
     * card), has one of the mana values (if any are given; lands are left out
     * unless {@code includeLands}), one of the card types (if any are given) and
     * one of the subtypes (if any are given). Once the deck has a commander, only
     * cards legal in Commander and inside the commander's color identity are offered.
     *
     * @return the page, or a page that is not ready while the card index loads
     */
    public CatalogPage browse(UserIdentity owner, String deckId, String query,
                              Collection<String> manaValues, Collection<String> types,
                              Collection<String> subtypes, boolean includeLands, int offset, int limit) {
        Deck deck = requireDeck(owner, deckId);
        if (offset < 0 || limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("The page must start at 0 or later and hold 1 to "
                    + MAX_PAGE_SIZE + " cards");
        }
        Predicate<CardNameIndex.Entry> filter = matching(CardQuery.parse(query))
                .and(matchingManaValues(parseManaValues(manaValues), includeLands))
                .and(matchingTypes(setOf(types)))
                .and(matchingSubtypes(setOf(subtypes)))
                .and(playableIn(deck));
        return cardNameIndex.browse(filter, offset, limit)
                .map(page -> new CatalogPage(page.entries().stream().map(CatalogCard::of).toList(),
                        page.total(), true))
                .orElseGet(() -> new CatalogPage(List.of(), 0, false));
    }

    /**
     * How many catalog cards there are at each mana value, of each card type and
     * of each subtype of {@code subtypeOf}, for the deck editor's charts in build
     * mode. Each chart counts the cards matching every filter but its own, so
     * selecting a mana value doesn't empty the rest of the curve: the mana values
     * are counted with the type and subtype filters (and without lands, unless
     * {@code includeLands}, as on the curve), the types with the mana value and
     * subtype filters, and the subtypes with the mana value and type filters,
     * keeping the {@value #MAX_SUBTYPES} most common. All keep the commander's
     * limits and the search {@code query}. A card counts once, not per copy, and
     * towards each of its types and subtypes.
     *
     * @return the counts, or counts that are not ready while the card index loads
     */
    public CatalogStats stats(UserIdentity owner, String deckId, String query,
                              Collection<String> manaValues, Collection<String> types,
                              Collection<String> subtypes, boolean includeLands, String subtypeOf) {
        Deck deck = requireDeck(owner, deckId);
        Predicate<CardNameIndex.Entry> playable = matching(CardQuery.parse(query)).and(playableIn(deck));
        Predicate<CardNameIndex.Entry> byManaValue = matchingManaValues(parseManaValues(manaValues), includeLands);
        Predicate<CardNameIndex.Entry> byType = matchingTypes(setOf(types));
        Predicate<CardNameIndex.Entry> bySubtype = matchingSubtypes(setOf(subtypes));
        Optional<List<CardNameIndex.Entry>> curveCards = cardNameIndex.matching(
                byType.and(bySubtype).and(entry -> includeLands || !entry.land()).and(playable));
        Optional<List<CardNameIndex.Entry>> typeCards = cardNameIndex.matching(
                byManaValue.and(bySubtype).and(playable));
        Optional<List<CardNameIndex.Entry>> subtypeCards = subtypeOf == null || subtypeOf.isBlank()
                ? Optional.of(List.of())
                : cardNameIndex.matching(byManaValue.and(byType).and(playable));
        if (curveCards.isEmpty() || typeCards.isEmpty() || subtypeCards.isEmpty()) {
            return new CatalogStats(Map.of(), Map.of(), Map.of(), false);
        }
        Map<String, Integer> manaValueCounts = new TreeMap<>();
        curveCards.get().forEach(entry -> manaValueCounts.merge(formatManaValue(entry.manaValue()), 1, Integer::sum));
        Map<String, Integer> typeCounts = new TreeMap<>();
        typeCards.get().forEach(entry -> entry.types().forEach(type -> typeCounts.merge(type, 1, Integer::sum)));
        Map<String, Integer> subtypeCounts = new HashMap<>();
        subtypeCards.get().forEach(entry -> entry.subtypes().getOrDefault(subtypeOf, Set.of())
                .forEach(subtype -> subtypeCounts.merge(subtype, 1, Integer::sum)));
        return new CatalogStats(manaValueCounts, typeCounts, mostCommon(subtypeCounts), true);
    }

    private static Map<String, Integer> mostCommon(Map<String, Integer> counts) {
        Map<String, Integer> top = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(MAX_SUBTYPES)
                .forEach(entry -> top.put(entry.getKey(), entry.getValue()));
        return top;
    }

    private static Set<String> setOf(Collection<String> values) {
        return values == null ? Set.of() : Set.copyOf(values);
    }

    private static Predicate<CardNameIndex.Entry> matchingSubtypes(Set<String> subtypes) {
        return subtypes.isEmpty() ? entry -> true : entry -> entry.hasAnySubtype(subtypes);
    }

    /**
     * The names of the deck's cards that a search matches, for filtering the
     * deck list in edit mode. A card the index doesn't know (one not matched to
     * Scryfall) is searched by name alone.
     *
     * @return the names, or a result that is not ready while the card index loads
     */
    public DeckSearch searchDeck(UserIdentity owner, String deckId, String query) {
        Deck deck = requireDeck(owner, deckId);
        CardQuery parsed = CardQuery.parse(query);
        if (!cardNameIndex.isReady()) {
            return new DeckSearch(List.of(), false);
        }
        List<String> names = java.util.stream.Stream.concat(deck.getSignatureCards().stream(), deck.getCards().stream())
                .map(DeckCard::name)
                .filter(name -> name != null && parsed.matches(cardNameIndex.find(name)
                        .<CardQuery.Searchable>map(entry -> entry)
                        .orElseGet(() -> new NameOnly(name.trim().toLowerCase(java.util.Locale.ROOT)))))
                .distinct()
                .toList();
        return new DeckSearch(names, true);
    }

    private record NameOnly(String lowerName) implements CardQuery.Searchable {
        public String lowerOracleText() {
            return "";
        }
    }

    private static Predicate<CardNameIndex.Entry> matching(CardQuery query) {
        return query.isEmpty() ? entry -> true : query::matches;
    }

    private Deck requireDeck(UserIdentity owner, String deckId) {
        return deckRepository.findByIdAndOwnerIdAndLibraryId(deckId, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(deckId));
    }

    /** As the client writes a mana value: {@code 2} rather than {@code 2.0}, but {@code 0.5} as is. */
    static String formatManaValue(double manaValue) {
        return manaValue == Math.rint(manaValue) && !Double.isInfinite(manaValue)
                ? Long.toString((long) manaValue) : Double.toString(manaValue);
    }

    private static Set<Double> parseManaValues(Collection<String> manaValues) {
        Set<Double> parsed = new HashSet<>();
        for (String value : manaValues == null ? List.<String>of() : manaValues) {
            try {
                parsed.add(Double.parseDouble(value));
            } catch (NumberFormatException exception) {
                throw new InvalidRequestException("Not a mana value: " + value);
            }
        }
        return parsed;
    }

    private static Predicate<CardNameIndex.Entry> matchingManaValues(Set<Double> manaValues,
                                                                    boolean includeLands) {
        if (manaValues.isEmpty()) {
            return entry -> true;
        }
        return entry -> manaValues.contains(entry.manaValue()) && (includeLands || !entry.land());
    }

    private static Predicate<CardNameIndex.Entry> matchingTypes(Set<String> types) {
        if (types.isEmpty()) {
            return entry -> true;
        }
        return entry -> entry.types().stream().anyMatch(types::contains);
    }

    private static Predicate<CardNameIndex.Entry> playableIn(Deck deck) {
        boolean hasCommander = deck.getSignatureCards().stream().anyMatch(DeckCard::includedInDeck);
        if (!hasCommander) {
            return entry -> true;
        }
        Set<String> identity = deck.getColorIdentity().stream()
                .map(name -> COLOR_LETTERS.getOrDefault(name, name))
                .collect(Collectors.toUnmodifiableSet());
        return entry -> entry.commanderLegal() && identity.containsAll(entry.colorIdentity());
    }

    /**
     * Catalog card counts keyed by mana value (as the client writes it), by card
     * type and by subtype (most common first); {@code ready} is false while the
     * card index is still loading.
     */
    public record CatalogStats(Map<String, Integer> manaValues, Map<String, Integer> types,
                               Map<String, Integer> subtypes, boolean ready) {
    }

    /** The deck's cards a search matched; {@code ready} is false while the card index is still loading. */
    public record DeckSearch(List<String> names, boolean ready) {
    }

    /** A page of catalog cards; {@code ready} is false while the card index is still loading. */
    public record CatalogPage(List<CatalogCard> cards, int total, boolean ready) {
    }

    /** What the deck editor's card table shows of a catalog card. */
    public record CatalogCard(String scryfallId, String name, String typeLine, double manaValue,
                              String layout, String power, String toughness, String releasedAt) {

        static CatalogCard of(CardNameIndex.Entry entry) {
            return new CatalogCard(entry.scryfallId(), entry.name(), entry.typeLine(),
                    entry.manaValue(), entry.layout(), entry.power(), entry.toughness(),
                    entry.releasedAt());
        }
    }
}
