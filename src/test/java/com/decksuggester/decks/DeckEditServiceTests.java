package com.decksuggester.decks;

import com.decksuggester.InvalidRequestException;
import com.decksuggester.auth.UserIdentity;
import com.decksuggester.cards.Card;
import com.decksuggester.cards.CardNameIndex;
import com.decksuggester.cards.CardRepository;
import com.decksuggester.testsupport.TestCards;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeckEditServiceTests {

    private final DeckRepository deckRepository = mock(DeckRepository.class);
    private final CardRepository cardRepository = mock(CardRepository.class);
    private final CardNameIndex cardNameIndex = mock(CardNameIndex.class);
    private final DeckHistoryService historyService = mock(DeckHistoryService.class);
    private final DeckEditService service =
            new DeckEditService(deckRepository, cardRepository, cardNameIndex, historyService);
    private final UserIdentity alice = new UserIdentity("alice", "alice", "alice-lib");

    private Deck deck(DeckCard... cards) {
        return new Deck(1L, "Deck", null, "url", 1L, "root", 1L, "folder",
                Instant.now(), List.of(cards));
    }

    @Test
    void addingAnExistingCardIncrementsItsQuantityAndRecordsHistory() {
        DeckCard existing = new DeckCard("s1", "o1", "Sol Ring", 1.0, List.of(), List.of(),
                "Artifact", null, 1, List.of(), true, true, null, null, null, null, null);
        Deck deck = deck(existing);
        when(deckRepository.findByIdAndOwnerIdAndLibraryId(deck.getId(), "alice", "alice-lib"))
                .thenReturn(Optional.of(deck));
        when(cardRepository.findPreferredPrinting("Sol Ring")).thenReturn(Optional.empty());
        when(deckRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        Deck result = service.addCard(alice, deck.getId(), "Sol Ring");

        assertThat(result.getCards()).hasSize(1);
        assertThat(result.getCards().get(0).quantity()).isEqualTo(2);
        verify(historyService).record(eq(alice), any(), eq(DeckHistory.Action.ADD_CARD),
                eq("Sol Ring"), any(), eq(1));
    }

    @Test
    void removingTheLastCopyDropsTheCard() {
        DeckCard existing = new DeckCard("s1", "o1", "Sol Ring", 1.0, List.of(), List.of(),
                "Artifact", null, 1, List.of(), true, true, null, null, null, null, null);
        Deck deck = deck(existing);
        when(deckRepository.findByIdAndOwnerIdAndLibraryId(deck.getId(), "alice", "alice-lib"))
                .thenReturn(Optional.of(deck));
        when(deckRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        Deck result = service.removeCard(alice, deck.getId(), "s1");

        assertThat(result.getCards()).isEmpty();
        verify(historyService).record(eq(alice), any(), eq(DeckHistory.Action.REMOVE_CARD),
                eq("Sol Ring"), eq("s1"), eq(1));
    }

    @Test
    void removingACardThatIsNotPresentFails() {
        Deck deck = deck();
        when(deckRepository.findByIdAndOwnerIdAndLibraryId(deck.getId(), "alice", "alice-lib"))
                .thenReturn(Optional.of(deck));

        assertThatThrownBy(() -> service.removeCard(alice, deck.getId(), "missing"))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void searchRequiresAtLeastTwoCharacters() {
        assertThat(service.searchCards("a")).isEmpty();
    }

    @Test
    void searchUsesTheNameIndexWithoutQueryingTheDatabase() {
        when(cardNameIndex.search("soup", 10)).thenReturn(Optional.of(List.of(
                new CardNameIndex.Entry("s1", "Hot Soup", "Artifact — Equipment", "https://img/1",
                        "hot soup"))));

        assertThat(service.searchCards("soup")).containsExactly(new DeckEditService.CardSuggestion(
                "s1", "Hot Soup", "Artifact — Equipment", "https://img/1"));
        verify(cardRepository, never()).searchByName(any(), any());
    }

    @Test
    void searchFallsBackToTheDatabaseUntilTheNameIndexIsAvailable() {
        when(cardNameIndex.search("soup", 10)).thenReturn(Optional.empty());
        Card printing = TestCards.card("s1", "o1", "Hot Soup", 1.0, "Artifact — Equipment",
                List.of(), List.of(), null, null, null, Map.of(), "https://img/1");
        Card otherPrinting = TestCards.card("s2", "o1", "Hot Soup", 1.0, "Artifact — Equipment",
                List.of(), List.of(), null, null, null, Map.of(), "https://img/2");
        when(cardRepository.searchByName(any(), any())).thenReturn(List.of(printing, otherPrinting));

        assertThat(service.searchCards("soup")).containsExactly(new DeckEditService.CardSuggestion(
                "s1", "Hot Soup", "Artifact — Equipment", "https://img/1"));
    }

    private static Card printing(String scryfallId, String name) {
        return TestCards.card(scryfallId, "o1", name, 1.0, "Artifact", List.of(), List.of(),
                null, null, "2020-01-01", Map.of(), "https://img/" + scryfallId);
    }

    private static DeckCard deckCard(String scryfallId, String name, int quantity) {
        return new DeckCard(scryfallId, "o1", name, 1.0, List.of(), List.of(), "Artifact", null,
                quantity, List.of("Ramp"), true, true, null, null, null, null, null);
    }

    private void givenDeck(Deck deck) {
        when(deckRepository.findByIdAndOwnerIdAndLibraryId(deck.getId(), "alice", "alice-lib"))
                .thenReturn(Optional.of(deck));
        when(deckRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void changingAPrintingKeepsQuantityAndCategoriesAndRecordsHistory() {
        Deck deck = deck(deckCard("ja", "Sol Ring", 2));
        givenDeck(deck);
        when(cardRepository.findFirstByScryfallId("en")).thenReturn(Optional.of(printing("en", "Sol Ring")));

        Deck result = service.changePrinting(alice, deck.getId(), "ja", "en");

        DeckCard card = result.getCards().getFirst();
        assertThat(card.scryfallId()).isEqualTo("en");
        assertThat(card.imageUrl()).isEqualTo("https://img/en");
        assertThat(card.quantity()).isEqualTo(2);
        assertThat(card.categories()).containsExactly("Ramp");
        verify(historyService).record(eq(alice), any(), eq(DeckHistory.Action.CHANGE_PRINTING),
                eq("Sol Ring"), eq("en"), eq(2));
    }

    @Test
    void changingACommandersPrintingUpdatesTheSignatureCards() {
        Deck deck = deck();
        deck.setSignatureCards(List.of(deckCard("zhs", "Extus", 1)));
        givenDeck(deck);
        when(cardRepository.findFirstByScryfallId("en")).thenReturn(Optional.of(printing("en", "Extus")));

        Deck result = service.changePrinting(alice, deck.getId(), "zhs", "en");

        assertThat(result.getSignatureCards()).extracting(DeckCard::scryfallId).containsExactly("en");
    }

    @Test
    void changingToAPrintingAlreadyInTheDeckMergesTheRows() {
        Deck deck = deck(deckCard("ja", "Sol Ring", 2), deckCard("en", "Sol Ring", 1));
        givenDeck(deck);
        when(cardRepository.findFirstByScryfallId("en")).thenReturn(Optional.of(printing("en", "Sol Ring")));

        Deck result = service.changePrinting(alice, deck.getId(), "ja", "en");

        assertThat(result.getCards()).hasSize(1);
        assertThat(result.getCards().getFirst().quantity()).isEqualTo(3);
    }

    @Test
    void changingToADifferentCardIsRejected() {
        Deck deck = deck(deckCard("ring", "Sol Ring", 1));
        givenDeck(deck);
        when(cardRepository.findFirstByScryfallId("bolt"))
                .thenReturn(Optional.of(printing("bolt", "Lightning Bolt")));

        assertThatThrownBy(() -> service.changePrinting(alice, deck.getId(), "ring", "bolt"))
                .isInstanceOf(InvalidRequestException.class);
        verify(deckRepository, never()).save(any());
    }

    @Test
    void changingACardThatIsNotInTheDeckIsRejected() {
        Deck deck = deck();
        givenDeck(deck);
        when(cardRepository.findFirstByScryfallId("en")).thenReturn(Optional.of(printing("en", "Sol Ring")));

        assertThatThrownBy(() -> service.changePrinting(alice, deck.getId(), "ja", "en"))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void choosingTheCurrentPrintingChangesNothing() {
        Deck deck = deck(deckCard("en", "Sol Ring", 1));
        givenDeck(deck);
        when(cardRepository.findFirstByScryfallId("en")).thenReturn(Optional.of(printing("en", "Sol Ring")));

        service.changePrinting(alice, deck.getId(), "en", "en");

        verify(deckRepository, never()).save(any());
    }

    @Test
    void addingACardThatIsNotAKnownScryfallCardIsRejected() {
        Deck deck = deck();
        when(deckRepository.findByIdAndOwnerIdAndLibraryId(deck.getId(), "alice", "alice-lib"))
                .thenReturn(Optional.of(deck));
        when(cardRepository.findPreferredPrinting("Frogzilla")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addCard(alice, deck.getId(), "Frogzilla"))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Frogzilla");
    }

    @Test
    void nameRegexMatchesTokensInAnyOrderAtWordBoundaries() {
        String regex = DeckEditService.buildNameRegex("bolt light");
        Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        assertThat(pattern.matcher("Lightning Bolt").find()).isTrue();
        assertThat(pattern.matcher("Bolt of Lightning").find()).isTrue();
        assertThat(pattern.matcher("Sol Ring").find()).isFalse();
    }
}
