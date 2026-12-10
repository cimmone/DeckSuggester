package com.decksuggester.decks;

import com.decksuggester.InvalidRequestException;
import com.decksuggester.auth.UserIdentity;
import com.decksuggester.cards.CardNameIndex;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
     * has one of the mana values (if any are given; lands are left out unless
     * {@code includeLands}) and one of the card types (if any are given). Once
     * the deck has a commander, only cards legal in Commander and inside the
     * commander's color identity are offered.
     *
     * @return the page, or a page that is not ready while the card index loads
     */
    public CatalogPage browse(UserIdentity owner, String deckId, Collection<String> manaValues,
                              Collection<String> types, boolean includeLands, int offset, int limit) {
        Deck deck = deckRepository.findByIdAndOwnerIdAndLibraryId(deckId, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(deckId));
        if (offset < 0 || limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("The page must start at 0 or later and hold 1 to "
                    + MAX_PAGE_SIZE + " cards");
        }
        Predicate<CardNameIndex.Entry> filter = matchingManaValues(parseManaValues(manaValues), includeLands)
                .and(matchingTypes(types == null ? Set.of() : Set.copyOf(types)))
                .and(playableIn(deck));
        return cardNameIndex.browse(filter, offset, limit)
                .map(page -> new CatalogPage(page.entries().stream().map(CatalogCard::of).toList(),
                        page.total(), true))
                .orElseGet(() -> new CatalogPage(List.of(), 0, false));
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
