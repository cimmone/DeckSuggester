package com.decksuggester.decks;

import com.decksuggester.cards.CardRepository;
import com.decksuggester.decks.BracketAnalysisService.BracketAnalysis;
import com.decksuggester.decks.BracketAnalysisService.Note;
import com.decksuggester.decks.BracketAnalysisService.TwoCardCombo;
import com.decksuggester.spellbook.Combo;
import com.decksuggester.spellbook.ComboRepository;
import com.decksuggester.testsupport.TestCombos;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BracketAnalysisServiceTests {

    private final CardRepository cardRepository = mock(CardRepository.class);
    private final ComboRepository comboRepository = mock(ComboRepository.class);
    private final BracketAnalysisService service =
            new BracketAnalysisService(cardRepository, comboRepository);

    private static DeckCard card(String name, boolean included) {
        return new DeckCard("s-" + name, name, name, 1.0, List.of(), List.of(), "Artifact", null, 1,
                List.of(), included, true, null, null, null, null, null);
    }

    private static Deck deck(Integer bracket, String... names) {
        Deck deck = new Deck(1L, "Deck", null, "url", 1L, "root", 1L, "folder", Instant.now(),
                List.of(names).stream().map(name -> card(name, true)).toList());
        deck.setBracket(bracket);
        return deck;
    }

    private static String[] names(String prefix, int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> prefix + i).toArray(String[]::new);
    }

    /** Card names double as oracle ids in these tests. */
    private void given(Set<String> gameChangers, Set<String> extraTurn, Set<String> landDenial,
                       Combo... combos) {
        when(cardRepository.findGameChangerOracleIds(any())).thenAnswer(call -> {
            java.util.Collection<String> ids = call.getArgument(0);
            return gameChangers.stream().filter(ids::contains).collect(java.util.stream.Collectors.toSet());
        });
        when(cardRepository.findOracleIdsByTag(any())).thenReturn(Map.of(
                "extra-turn", extraTurn, "mass-land-denial", landDenial));
        when(comboRepository.findTwoCardCombos(any())).thenReturn(List.of(combos));
    }

    private static Combo combo(String tag, String first, String second) {
        return TestCombos.withBracketTag(TestCombos.combo("C", true,
                TestCombos.use(first, first, "Artifact"), TestCombos.use(second, second, "Artifact")), tag);
    }

    private static List<String> messages(BracketAnalysis analysis) {
        return analysis.notes().stream().map(Note::message).toList();
    }

    @Test
    void aDeckWithNothingFlaggedEstimatesBracket1WithoutNotes() {
        given(Set.of(), Set.of(), Set.of());

        BracketAnalysis analysis = service.analyze(deck(2, "Plain Card"));

        assertThat(analysis.estimatedBracket()).isEqualTo(1);
        assertThat(analysis.notes()).isEmpty();
        assertThat(analysis.extraTurnCheckAvailable()).isTrue();
        assertThat(analysis.massLandDenialCheckAvailable()).isTrue();
    }

    @Test
    void gameChangerCountSetsTheEstimate() {
        String[] four = names("GC", 4);
        given(Set.of(four), Set.of(), Set.of());

        assertThat(service.analyze(deck(null, "GC1")).estimatedBracket()).isEqualTo(3);
        assertThat(service.analyze(deck(null, "GC1", "GC2", "GC3")).estimatedBracket()).isEqualTo(3);
        assertThat(service.analyze(deck(null, four)).estimatedBracket()).isEqualTo(4);
    }

    @Test
    void anExtraTurnCardEstimatesBracket2() {
        given(Set.of(), Set.of("Time Walk"), Set.of());

        assertThat(service.analyze(deck(null, "Time Walk")).estimatedBracket()).isEqualTo(2);
    }

    @Test
    void landDenialAddsAReviewNoteWithoutRaisingTheEstimate() {
        given(Set.of(), Set.of(), Set.of("Armageddon", "Winter Orb"));

        BracketAnalysis analysis = service.analyze(deck(2, "Armageddon", "Winter Orb", "Plain Card"));

        assertThat(analysis.estimatedBracket()).isEqualTo(1);
        assertThat(analysis.massLandDenialCards()).containsExactly("Armageddon", "Winter Orb");
        assertThat(analysis.notes()).containsExactly(new Note(Note.Severity.REVIEW,
                "Review for Brackets 1–3: Armageddon, Winter Orb are tagged as mass land denial."));
    }

    @Test
    void landDenialReviewAlsoShowsWithNoBracketChosenButNotAtBracket4() {
        given(Set.of(), Set.of(), Set.of("Armageddon"));

        assertThat(messages(service.analyze(deck(null, "Armageddon")))).containsExactly(
                "Review for Brackets 1–3: Armageddon is tagged as mass land denial.");
        assertThat(service.analyze(deck(4, "Armageddon")).notes()).isEmpty();
    }

    @Test
    void reportsGameChangersAboveTheChosenBracketsLimit() {
        String[] four = names("GC", 4);
        given(Set.of(four), Set.of(), Set.of());

        assertThat(messages(service.analyze(deck(2, "GC1")))).containsExactly(
                "Bracket 2 excludes Game Changers; this deck has 1.");
        assertThat(service.analyze(deck(3, "GC1", "GC2", "GC3")).notes()).isEmpty();
        assertThat(messages(service.analyze(deck(3, four)))).containsExactly(
                "Bracket 3 allows up to 3 Game Changers; this deck has 4.");
        assertThat(service.analyze(deck(4, four)).notes()).isEmpty();
    }

    @Test
    void reportsExtraTurnCardsByTheChosenBracket() {
        String[] three = names("Turn", 3);
        given(Set.of(), Set.of(three), Set.of());

        assertThat(messages(service.analyze(deck(1, "Turn1")))).containsExactly(
                "Bracket 1 expects no extra-turn cards; this deck has 1.");
        assertThat(service.analyze(deck(2, "Turn1", "Turn2")).notes()).isEmpty();
        assertThat(messages(service.analyze(deck(3, three)))).containsExactly(
                "Review for Brackets 2–3: they expect few extra-turn cards, not chained or looped; "
                        + "this deck has 3.");
        assertThat(service.analyze(deck(4, three)).notes()).isEmpty();
    }

    @Test
    void ratesTwoCardCombosFromSpellbookTags() {
        given(Set.of(), Set.of(), Set.of(),
                combo("S", "Spicy A", "Spicy B"), combo("E", "Mild A", "Mild B"),
                combo("B", "Banned A", "Banned B"), combo("R", "Ruthless B", "Ruthless A"));

        BracketAnalysis analysis = service.analyze(deck(3, "Plain Card"));

        assertThat(analysis.estimatedBracket()).isEqualTo(4);
        assertThat(analysis.twoCardCombos()).containsExactly(
                new TwoCardCombo(List.of("Ruthless A", "Ruthless B"), 4),
                new TwoCardCombo(List.of("Spicy A", "Spicy B"), 3));
        assertThat(messages(analysis)).containsExactly(
                "Ruthless A + Ruthless B: Commander Spellbook rates this two-card combo Bracket 4.");
    }

    @Test
    void listsAPairOfCardsOnceAtItsHighestRating() {
        given(Set.of(), Set.of(), Set.of(), combo("C", "A", "B"), combo("R", "B", "A"));

        assertThat(service.analyze(deck(null, "A", "B")).twoCardCombos())
                .containsExactly(new TwoCardCombo(List.of("A", "B"), 4));
    }

    @Test
    void mapsEverySpellbookTagToItsBracket() {
        assertThat(List.of("R", "S", "P", "O", "C", "E", "B").stream()
                .map(BracketAnalysisService::bracketOfSpellbookTag))
                .containsExactly(4, 3, 3, 2, 2, 1, 0);
        assertThat(BracketAnalysisService.bracketOfSpellbookTag(null)).isZero();
    }

    @Test
    void countsCommandersButNotCardsLeftOutOfTheDeck() {
        given(Set.of("Commander GC", "Sideboard GC"), Set.of(), Set.of());
        Deck deck = new Deck(1L, "Deck", null, "url", 1L, "root", 1L, "folder", Instant.now(),
                List.of(card("Sideboard GC", false)));
        deck.setSignatureCards(List.of(card("Commander GC", true)));

        assertThat(service.analyze(deck).gameChangers()).containsExactly("Commander GC");
    }

    @Test
    void countsTheCompanion() {
        given(Set.of("Companion GC"), Set.of(), Set.of());
        Deck deck = deck(null, "Plain Card");
        deck.setCompanion(card("Companion GC", true));

        assertThat(service.analyze(deck).gameChangers()).containsExactly("Companion GC");
    }

    @Test
    void marksTheTagChecksUnavailableWhenTagsWereNotImported() {
        when(cardRepository.findGameChangerOracleIds(any())).thenReturn(Set.of());
        when(cardRepository.findOracleIdsByTag(any())).thenReturn(Map.of());
        when(comboRepository.findTwoCardCombos(any())).thenReturn(List.of());

        BracketAnalysis analysis = service.analyze(deck(1, "Armageddon"));

        assertThat(analysis.extraTurnCheckAvailable()).isFalse();
        assertThat(analysis.massLandDenialCheckAvailable()).isFalse();
    }
}
