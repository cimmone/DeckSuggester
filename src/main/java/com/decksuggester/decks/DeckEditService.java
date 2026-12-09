package com.decksuggester.decks;

import com.decksuggester.InvalidRequestException;
import com.decksuggester.auth.UserIdentity;
import com.decksuggester.cards.Card;
import com.decksuggester.cards.CardNameIndex;
import com.decksuggester.cards.CardRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Mutating deck operations exposed by the deck editor: searching for cards by
 * name, and adding/removing individual cards from a deck. Every mutation is
 * written to the rolling deck-edit history.
 */
@Service
public class DeckEditService {

    private static final int MAX_SUGGESTIONS = 10;
    private static final int MAX_SIGNATURE_CARDS = 2;
    private static final String COMMANDER_CATEGORY = "Commander";
    private static final String COMPANION_CATEGORY = "Companion";
    private static final String MAIN_LIST_CATEGORY = "Mainboard";

    private final DeckRepository deckRepository;
    private final CardRepository cardRepository;
    private final CardNameIndex cardNameIndex;
    private final DeckHistoryService historyService;

    public DeckEditService(DeckRepository deckRepository, CardRepository cardRepository,
                           CardNameIndex cardNameIndex, DeckHistoryService historyService) {
        this.deckRepository = deckRepository;
        this.cardRepository = cardRepository;
        this.cardNameIndex = cardNameIndex;
        this.historyService = historyService;
    }

    public List<CardSuggestion> searchCards(String query) {
        if (query == null || query.trim().length() < 2) {
            return List.of();
        }
        return cardNameIndex.search(query, MAX_SUGGESTIONS)
                .map(matches -> matches.stream()
                        .map(match -> new CardSuggestion(match.scryfallId(), match.name(),
                                match.typeLine(), match.imageUrl()))
                        .toList())
                .orElseGet(() -> searchCardsInDatabase(query));
    }

    /** Much slower than {@link CardNameIndex}, so it is only used until the index has loaded. */
    private List<CardSuggestion> searchCardsInDatabase(String query) {
        // Build a case-insensitive regex where every whitespace-separated token
        // must appear somewhere in the name (in any order), matched at a word
        // boundary. This supports partial matches at space breaks without being
        // anchored to the start of the name and without being case-sensitive,
        // e.g. "bolt light" and "light bolt" both match "Lightning Bolt".
        String regex = buildNameRegex(query);
        // Over-fetch, then de-duplicate by card name (a card can have dozens of
        // printings) so the autocomplete shows each distinct card once.
        Map<String, CardSuggestion> byName = new LinkedHashMap<>();
        for (var card : cardRepository.searchByName(regex, PageRequest.of(0, 60))) {
            byName.putIfAbsent(normalizeName(card.getName()),
                    new CardSuggestion(card.getScryfallId(), card.getName(),
                            card.getTypeLine(), card.getImageUrl()));
            if (byName.size() >= MAX_SUGGESTIONS) {
                break;
            }
        }
        return List.copyOf(byName.values());
    }

    static String buildNameRegex(String query) {
        String[] tokens = query.trim().split("\\s+");
        StringBuilder regex = new StringBuilder();
        for (String token : tokens) {
            if (token.isBlank()) {
                continue;
            }
            // Anchor each token at a word boundary so partial words match at
            // space breaks (e.g. "light" matches "Lightning"), and quote the
            // token so any regex metacharacters in a card name are literal.
            regex.append("(?=.*\\b").append(Pattern.quote(token)).append(')');
        }
        return regex.append(".*").toString();
    }

    private static String normalizeName(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    public Deck addCard(UserIdentity owner, String deckId, String cardName) {
        Deck deck = requireDeck(owner, deckId);
        if (cardName == null || cardName.isBlank()) {
            throw new InvalidRequestException("A card name is required");
        }
        Card card = cardRepository.findPreferredPrinting(cardName.trim()).orElse(null);

        List<DeckCard> cards = new ArrayList<>(deck.getCards());
        int existingIndex = indexOfIncluded(cards, card, cardName);
        String recordedName;
        String scryfallId;
        if (existingIndex >= 0) {
            DeckCard existing = cards.get(existingIndex);
            cards.set(existingIndex, withQuantity(existing, existing.quantity() + 1, true));
            recordedName = existing.name();
            scryfallId = existing.scryfallId();
        } else if (card != null) {
            cards.add(new DeckCard(card.getScryfallId(), card.getOracleId(), card.getName(),
                    card.getCmc() == null ? 0.0 : card.getCmc(),
                    normalizeColors(card.getColors()), normalizeColors(card.getColorIdentity()),
                    card.getTypeLine(), card.getImageUrl(), 1, List.of(), true, true,
                    card.getPower(), card.getToughness(), card.getReleasedAt(),
                    card.getBackImageUrl(), card.getLayout()));
            recordedName = card.getName();
            scryfallId = card.getScryfallId();
        } else {
            // Only real Scryfall cards can be added. Refusing arbitrary text
            // here means the deck never accumulates cards without metadata.
            throw new InvalidRequestException(
                    "\"" + cardName.trim() + "\" is not a known Magic card");
        }
        deck.setCards(cards);
        Deck saved = deckRepository.save(deck);
        historyService.record(owner, saved, DeckHistory.Action.ADD_CARD, recordedName,
                scryfallId, 1);
        return saved;
    }

    public Deck removeCard(UserIdentity owner, String deckId, String scryfallIdOrName) {
        Deck deck = requireDeck(owner, deckId);
        List<DeckCard> cards = new ArrayList<>(deck.getCards());
        int index = indexOfCard(cards, scryfallIdOrName);
        if (index < 0) {
            throw new InvalidRequestException("That card is not in the deck");
        }
        DeckCard existing = cards.get(index);
        String recordedName = existing.name();
        String scryfallId = existing.scryfallId();
        if (existing.quantity() > 1) {
            cards.set(index, withQuantity(existing, existing.quantity() - 1,
                    existing.includedInDeck()));
        } else {
            cards.remove(index);
        }
        deck.setCards(cards);
        Deck saved = deckRepository.save(deck);
        historyService.record(owner, saved, DeckHistory.Action.REMOVE_CARD, recordedName,
                scryfallId, 1);
        return saved;
    }

    /**
     * Reselects a deck's commanders and companion, as one change so that cards can
     * swap roles. A chosen card keeps its printing if it is already in the deck, and
     * one copy leaves the main list. A replaced commander goes back to the main list,
     * while a replaced companion leaves the deck, since companions sit outside it.
     */
    public Deck setSignatureCards(UserIdentity owner, String deckId, List<String> commanderNames,
                                  String companionName) {
        Deck deck = requireDeck(owner, deckId);
        List<String> commanders = commanderNames == null ? List.of() : commanderNames.stream()
                .map(name -> name == null ? "" : name.trim()).toList();
        String companion = companionName == null || companionName.isBlank() ? null : companionName.trim();
        if (commanders.isEmpty() || commanders.size() > MAX_SIGNATURE_CARDS
                || commanders.stream().anyMatch(String::isEmpty)) {
            throw new InvalidRequestException("A deck needs one or two signature cards");
        }
        Set<String> uniqueNames = new HashSet<>();
        for (String name : commanders) {
            uniqueNames.add(normalizeName(name));
        }
        if (uniqueNames.size() < commanders.size()
                || (companion != null && uniqueNames.contains(normalizeName(companion)))) {
            throw new InvalidRequestException("A card can only be chosen once");
        }

        List<DeckCard> previousSignature = new ArrayList<>(deck.getSignatureCards());
        DeckCard previousCompanion = deck.getCompanion();
        List<DeckCard> cards = new ArrayList<>(deck.getCards());
        List<DeckCard> signatureCards = new ArrayList<>();
        for (String name : commanders) {
            signatureCards.add(chooseCard(name, COMMANDER_CATEGORY, previousSignature, previousCompanion, cards));
        }
        DeckCard chosenCompanion = companion == null ? null
                : chooseCard(companion, COMPANION_CATEGORY, previousSignature, previousCompanion, cards);

        for (DeckCard replaced : previousSignature) {
            if (!containsName(signatureCards, replaced.name())
                    && (chosenCompanion == null || !chosenCompanion.name().equalsIgnoreCase(replaced.name()))) {
                returnToMainList(cards, replaced);
            }
        }
        if (sameCards(previousSignature, signatureCards) && sameCard(previousCompanion, chosenCompanion)) {
            return deck;
        }
        deck.setCards(cards);
        deck.setSignatureCards(signatureCards);
        deck.setCompanion(chosenCompanion);
        Deck saved = deckRepository.save(deck);
        historyService.record(owner, saved, DeckHistory.Action.CHANGE_SIGNATURE_CARDS, null, null, 1);
        return saved;
    }

    /** Finds a card already held by the deck, taking a copy from the main list if needed, or else looks it up. */
    private DeckCard chooseCard(String name, String category, List<DeckCard> previousSignature,
                                DeckCard previousCompanion, List<DeckCard> cards) {
        for (DeckCard card : previousSignature) {
            if (card.name().equalsIgnoreCase(name)) {
                return COMMANDER_CATEGORY.equals(category) ? card : card.asSingleCopyIn(category);
            }
        }
        if (previousCompanion != null && previousCompanion.name().equalsIgnoreCase(name)) {
            return COMPANION_CATEGORY.equals(category) ? previousCompanion : previousCompanion.asSingleCopyIn(category);
        }
        for (int i = 0; i < cards.size(); i++) {
            DeckCard card = cards.get(i);
            if (card.includedInDeck() && card.name().equalsIgnoreCase(name)) {
                if (card.quantity() > 1) {
                    cards.set(i, card.withQuantity(card.quantity() - 1));
                } else {
                    cards.remove(i);
                }
                return card.asSingleCopyIn(category);
            }
        }
        Card printing = cardRepository.findPreferredPrinting(name).orElseThrow(
                () -> new InvalidRequestException("\"" + name + "\" is not a known Magic card"));
        return withPrinting(new DeckCard(null, null, name, 0, null, null, null, null, 1,
                List.of(category), true, true, null, null, null, null, null), printing, 1);
    }

    private static void returnToMainList(List<DeckCard> cards, DeckCard card) {
        for (int i = 0; i < cards.size(); i++) {
            DeckCard current = cards.get(i);
            if (current.includedInDeck() && current.name().equalsIgnoreCase(card.name())) {
                cards.set(i, current.withQuantity(current.quantity() + 1));
                return;
            }
        }
        cards.add(card.asSingleCopyIn(MAIN_LIST_CATEGORY));
    }

    private static boolean containsName(List<DeckCard> cards, String name) {
        return cards.stream().anyMatch(card -> card.name().equalsIgnoreCase(name));
    }

    private static boolean sameCards(List<DeckCard> first, List<DeckCard> second) {
        return first.size() == second.size() && first.containsAll(second);
    }

    private static boolean sameCard(DeckCard first, DeckCard second) {
        return first == null ? second == null : first.equals(second);
    }

    /** Swaps a card in the deck or its signature cards for another printing of the same card. */
    public Deck changePrinting(UserIdentity owner, String deckId, String currentScryfallId,
                               String printingScryfallId) {
        Deck deck = requireDeck(owner, deckId);
        if (currentScryfallId == null || printingScryfallId == null) {
            throw new InvalidRequestException("A card and a printing are required");
        }
        Card printing = cardRepository.findFirstByScryfallId(printingScryfallId)
                .orElseThrow(() -> new InvalidRequestException("That printing could not be found"));
        List<DeckCard> signatureCards = new ArrayList<>(deck.getSignatureCards());
        List<DeckCard> cards = new ArrayList<>(deck.getCards());
        int signatureIndex = indexOfPrinting(signatureCards, currentScryfallId);
        int cardIndex = indexOfPrinting(cards, currentScryfallId);
        boolean isCompanion = deck.getCompanion() != null
                && currentScryfallId.equals(deck.getCompanion().scryfallId());
        DeckCard existing;
        if (isCompanion) {
            existing = deck.getCompanion();
        } else if (signatureIndex >= 0) {
            existing = signatureCards.get(signatureIndex);
        } else if (cardIndex >= 0) {
            existing = cards.get(cardIndex);
        } else {
            throw new InvalidRequestException("That card is not in the deck");
        }
        if (!existing.name().equalsIgnoreCase(printing.getName())) {
            throw new InvalidRequestException("That is a printing of a different card");
        }
        if (currentScryfallId.equals(printingScryfallId)) {
            return deck;
        }
        if (isCompanion) {
            deck.setCompanion(withPrinting(existing, printing, existing.quantity()));
        } else if (signatureIndex >= 0) {
            signatureCards.set(signatureIndex, withPrinting(existing, printing, existing.quantity()));
            deck.setSignatureCards(signatureCards);
        } else {
            // A row that already has this printing absorbs the changed one, so it isn't listed twice.
            int sameIndex = indexOfPrinting(cards, printingScryfallId);
            if (sameIndex >= 0 && cards.get(sameIndex).includedInDeck() == existing.includedInDeck()) {
                DeckCard same = cards.get(sameIndex);
                cards.set(sameIndex, withQuantity(same, same.quantity() + existing.quantity(),
                        same.includedInDeck()));
                cards.remove(cardIndex);
            } else {
                cards.set(cardIndex, withPrinting(existing, printing, existing.quantity()));
            }
            deck.setCards(cards);
        }
        Deck saved = deckRepository.save(deck);
        historyService.record(owner, saved, DeckHistory.Action.CHANGE_PRINTING, existing.name(),
                printingScryfallId, existing.quantity());
        return saved;
    }

    private static int indexOfPrinting(List<DeckCard> cards, String scryfallId) {
        for (int i = 0; i < cards.size(); i++) {
            if (scryfallId.equals(cards.get(i).scryfallId())) {
                return i;
            }
        }
        return -1;
    }

    private static DeckCard withPrinting(DeckCard card, Card printing, int quantity) {
        return new DeckCard(printing.getScryfallId(), printing.getOracleId(), printing.getName(),
                printing.getCmc() == null ? 0.0 : printing.getCmc(),
                normalizeColors(printing.getColors()), normalizeColors(printing.getColorIdentity()),
                printing.getTypeLine(), printing.getImageUrl(), quantity, card.categories(),
                card.includedInDeck(), true, printing.getPower(), printing.getToughness(),
                printing.getReleasedAt(), printing.getBackImageUrl(), printing.getLayout());
    }

    private Deck requireDeck(UserIdentity owner, String deckId) {
        return deckRepository.findByIdAndOwnerIdAndLibraryId(
                        deckId, owner.ownerId(), owner.libraryId())
                .orElseThrow(() -> new DeckNotFoundException(deckId));
    }

    private static int indexOfIncluded(List<DeckCard> cards, Card card, String name) {
        for (int i = 0; i < cards.size(); i++) {
            DeckCard current = cards.get(i);
            boolean matches = card != null && card.getScryfallId() != null
                    && card.getScryfallId().equals(current.scryfallId());
            if (!matches && name != null) {
                matches = name.trim().equalsIgnoreCase(current.name());
            }
            if (matches) {
                return i;
            }
        }
        return -1;
    }

    private static int indexOfCard(List<DeckCard> cards, String scryfallIdOrName) {
        for (int i = 0; i < cards.size(); i++) {
            DeckCard current = cards.get(i);
            if (scryfallIdOrName.equals(current.scryfallId())
                    || scryfallIdOrName.equalsIgnoreCase(current.name())) {
                return i;
            }
        }
        return -1;
    }

    private static DeckCard withQuantity(DeckCard card, int quantity, boolean included) {
        return new DeckCard(card.scryfallId(), card.oracleId(), card.name(), card.manaValue(),
                card.colors(), card.colorIdentity(), card.typeLine(), card.imageUrl(),
                quantity, card.categories(), included, card.matchedScryfallCard(),
                card.power(), card.toughness(), card.releasedAt(), card.backImageUrl(),
                card.layout());
    }

    private static List<String> normalizeColors(List<String> colors) {
        return colors.stream()
                .map(color -> CardColors.NAMES.getOrDefault(color, color))
                .toList();
    }

    public record CardSuggestion(String scryfallId, String name, String typeLine,
                                 String imageUrl) {
    }
}
