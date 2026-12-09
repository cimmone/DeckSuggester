package com.decksuggester.decks;

import com.decksuggester.cards.CardRepository;
import com.decksuggester.spellbook.Combo;
import com.decksuggester.spellbook.ComboRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Compares a deck's cards with the limits of Wizards' Commander Brackets. The
 * result only advises: Wizards says intent decides a deck's bracket, so the
 * owner chooses it and nothing here ever changes that choice. Cards cannot tell
 * Bracket 4 from Bracket 5, so the estimate never goes above 4.
 */
@Service
public class BracketAnalysisService {

    static final String EXTRA_TURN_TAG = "extra-turn";
    static final String MASS_LAND_DENIAL_TAG = "mass-land-denial";

    /** Wizards asks for "low quantities" without a number, so this threshold is our own. */
    private static final int MANY_EXTRA_TURN_CARDS = 3;

    private final CardRepository cardRepository;
    private final ComboRepository comboRepository;

    public BracketAnalysisService(CardRepository cardRepository, ComboRepository comboRepository) {
        this.cardRepository = cardRepository;
        this.comboRepository = comboRepository;
    }

    public BracketAnalysis analyze(Deck deck) {
        Map<String, String> namesByOracleId = new HashMap<>();
        Stream.of(deck.getSignatureCards().stream(), deck.getCards().stream(),
                        Stream.ofNullable(deck.getCompanion()))
                .flatMap(cards -> cards)
                .filter(DeckCard::includedInDeck)
                .filter(card -> card.oracleId() != null)
                .forEach(card -> namesByOracleId.putIfAbsent(card.oracleId(), card.name()));
        Set<String> oracleIds = namesByOracleId.keySet();

        List<String> gameChangers = namesOf(cardRepository.findGameChangerOracleIds(oracleIds),
                namesByOracleId);
        Map<String, Set<String>> tags = cardRepository.findOracleIdsByTag(
                List.of(EXTRA_TURN_TAG, MASS_LAND_DENIAL_TAG));
        List<String> extraTurnCards = namesOf(tags.getOrDefault(EXTRA_TURN_TAG, Set.of()),
                namesByOracleId);
        List<String> massLandDenialCards = namesOf(tags.getOrDefault(MASS_LAND_DENIAL_TAG, Set.of()),
                namesByOracleId);
        List<TwoCardCombo> combos = twoCardCombos(comboRepository.findTwoCardCombos(oracleIds));

        return new BracketAnalysis(
                estimate(gameChangers, extraTurnCards, combos),
                gameChangers, extraTurnCards, massLandDenialCards, combos,
                tags.containsKey(EXTRA_TURN_TAG), tags.containsKey(MASS_LAND_DENIAL_TAG),
                notes(deck.getBracket(), gameChangers, extraTurnCards, massLandDenialCards, combos));
    }

    private static List<String> namesOf(Collection<String> oracleIds, Map<String, String> namesByOracleId) {
        return oracleIds.stream()
                .map(namesByOracleId::get)
                .filter(name -> name != null)
                .sorted()
                .toList();
    }

    /** Keeps the combos Spellbook rates above Bracket 1, once per pair of cards, highest first. */
    private static List<TwoCardCombo> twoCardCombos(List<Combo> combos) {
        Map<List<String>, Integer> bracketByCards = new LinkedHashMap<>();
        for (Combo combo : combos) {
            int bracket = bracketOfSpellbookTag(combo.getBracketTag());
            if (bracket > 1) {
                List<String> cards = combo.getCards().stream().map(Combo.ComboCard::name).sorted().toList();
                bracketByCards.merge(cards, bracket, Math::max);
            }
        }
        return bracketByCards.entrySet().stream()
                .map(entry -> new TwoCardCombo(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingInt(TwoCardCombo::bracket).reversed()
                        .thenComparing(combo -> String.join(" ", combo.cards())))
                .toList();
    }

    /** Mirrors how Commander Spellbook converts its tags to bracket numbers; 0 means unrated. */
    static int bracketOfSpellbookTag(String tag) {
        return switch (tag == null ? "" : tag) {
            case "R" -> 4;
            case "S", "P" -> 3;
            case "O", "C" -> 2;
            case "E" -> 1;
            default -> 0;
        };
    }

    /** Land denial only adds a note, because the tag includes cards that rarely deny land in play. */
    private static int estimate(List<String> gameChangers, List<String> extraTurnCards,
                                List<TwoCardCombo> combos) {
        int estimate = extraTurnCards.isEmpty() ? 1 : 2;
        if (!gameChangers.isEmpty()) {
            estimate = Math.max(estimate, gameChangers.size() > 3 ? 4 : 3);
        }
        for (TwoCardCombo combo : combos) {
            estimate = Math.max(estimate, combo.bracket());
        }
        return estimate;
    }

    private static List<Note> notes(Integer chosen, List<String> gameChangers, List<String> extraTurnCards,
                                    List<String> massLandDenialCards, List<TwoCardCombo> combos) {
        List<Note> notes = new ArrayList<>();
        int count = gameChangers.size();
        if (chosen != null && chosen <= 2 && count > 0) {
            notes.add(Note.conflict("Bracket %d excludes Game Changers; this deck has %d."
                    .formatted(chosen, count)));
        } else if (chosen != null && chosen == 3 && count > 3) {
            notes.add(Note.conflict("Bracket 3 allows up to 3 Game Changers; this deck has %d."
                    .formatted(count)));
        }
        if (chosen != null) {
            for (TwoCardCombo combo : combos) {
                if (combo.bracket() > chosen) {
                    notes.add(Note.conflict("%s: Commander Spellbook rates this two-card combo Bracket %d."
                            .formatted(String.join(" + ", combo.cards()), combo.bracket())));
                }
            }
        }
        boolean upToBracket3 = chosen == null || chosen <= 3;
        if (chosen != null && chosen == 1 && !extraTurnCards.isEmpty()) {
            notes.add(Note.conflict("Bracket 1 expects no extra-turn cards; this deck has %d."
                    .formatted(extraTurnCards.size())));
        } else if (upToBracket3 && extraTurnCards.size() >= MANY_EXTRA_TURN_CARDS) {
            notes.add(Note.review("Review for Brackets 2–3: they expect few extra-turn cards, "
                    + "not chained or looped; this deck has %d.".formatted(extraTurnCards.size())));
        }
        if (upToBracket3 && !massLandDenialCards.isEmpty()) {
            notes.add(Note.review("Review for Brackets 1–3: %s tagged as mass land denial."
                    .formatted(String.join(", ", massLandDenialCards)
                            + (massLandDenialCards.size() == 1 ? " is" : " are"))));
        }
        return notes;
    }

    public record BracketAnalysis(int estimatedBracket, List<String> gameChangers,
                                  List<String> extraTurnCards, List<String> massLandDenialCards,
                                  List<TwoCardCombo> twoCardCombos, boolean extraTurnCheckAvailable,
                                  boolean massLandDenialCheckAvailable, List<Note> notes) {
    }

    public record TwoCardCombo(List<String> cards, int bracket) {
    }

    public record Note(Severity severity, String message) {

        public enum Severity { CONFLICT, REVIEW }

        static Note conflict(String message) {
            return new Note(Severity.CONFLICT, message);
        }

        static Note review(String message) {
            return new Note(Severity.REVIEW, message);
        }
    }
}
