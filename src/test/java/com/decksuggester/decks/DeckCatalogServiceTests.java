package com.decksuggester.decks;

import com.decksuggester.InvalidRequestException;
import com.decksuggester.auth.UserIdentity;
import com.decksuggester.cards.CardNameIndex;
import com.decksuggester.cards.CardTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DeckCatalogServiceTests {

    private final DeckRepository deckRepository = mock(DeckRepository.class);
    private final CardNameIndex index = mock(CardNameIndex.class);
    private final DeckCatalogService service = new DeckCatalogService(deckRepository, index);
    private final UserIdentity alice = new UserIdentity("alice", "alice", "alice-lib");

    private String deckId;

    private static CardNameIndex.Entry entry(String name, double cmc, String typeLine,
                                             List<String> identity, String layout, boolean legal) {
        return new CardNameIndex.Entry("id-" + name, name, typeLine, null,
                name.toLowerCase(Locale.ROOT), cmc, identity, layout, legal, null, null, null,
                CardTypes.acrossFaces(typeLine), CardTypes.subtypesByType(typeLine),
                CardTypes.countsAsLand(layout, typeLine), ORACLE_TEXT.getOrDefault(name, ""));
    }

    private static final Map<String, String> ORACLE_TEXT = Map.of(
            "Llanowar Elves", "{t}: add {g}.",
            "Lys Alana Huntmaster", "whenever you cast an elf spell, you may create a 1/1 green elf warrior creature token.",
            "Lightning Bolt", "lightning bolt deals 3 damage to any target.",
            "Channel", "pay any amount of life: add {c} for each 1 life paid.");

    // Alphabetical, as the index keeps them; browse applies the service's filter.
    private static final List<CardNameIndex.Entry> CATALOG = List.of(
            entry("Carnival // Carnage", 2, "Instant // Sorcery", List.of("B", "R"), "split", true),
            entry("Channel", 2, "Sorcery", List.of("G"), "normal", false),
            entry("Forest", 0, "Basic Land — Forest", List.of(), "normal", true),
            entry("Lightning Bolt", 1, "Instant", List.of("R"), "normal", true),
            entry("Llanowar Elves", 1, "Creature — Elf Druid", List.of("G"), "normal", true),
            entry("Lys Alana Huntmaster", 4, "Creature — Elf Warrior", List.of("G"), "normal", true),
            entry("Ornithopter", 0, "Artifact Creature — Thopter", List.of(), "normal", true),
            entry("Turntimber Symbiosis", 7, "Sorcery // Land", List.of("G"), "modal_dfc", true));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void stubIndex() {
        when(index.browse(any(), anyInt(), anyInt())).thenAnswer(invocation -> {
            Predicate<CardNameIndex.Entry> filter = invocation.getArgument(0);
            int offset = invocation.getArgument(1);
            int limit = invocation.getArgument(2);
            List<CardNameIndex.Entry> matches = CATALOG.stream().filter(filter).toList();
            int from = Math.min(offset, matches.size());
            return Optional.of(new CardNameIndex.Page(
                    matches.subList(from, Math.min(from + limit, matches.size())), matches.size()));
        });
        when(index.matching(any())).thenAnswer(invocation -> {
            Predicate<CardNameIndex.Entry> filter = invocation.getArgument(0);
            return Optional.of(CATALOG.stream().filter(filter).toList());
        });
    }

    private void givenDeck(List<DeckCard> signatureCards) {
        Deck deck = new Deck(alice, 1, "Elves", null, null, 0, null, 0, null, Instant.now(),
                List.of(), DeckSource.MANUAL, signatureCards, null);
        deckId = deck.getId();
        when(deckRepository.findByIdAndOwnerIdAndLibraryId(deckId, "alice", "alice-lib"))
                .thenReturn(Optional.of(deck));
    }

    private static DeckCard commander(List<String> identity) {
        return new DeckCard("c", "oc", "Commander", 3, identity, identity, "Legendary Creature — Elf",
                null, 1, List.of("Commander"), true, true, null, null, null, null, null);
    }

    private List<String> names(List<String> manaValues, List<String> types, boolean includeLands) {
        return names(manaValues, types, includeLands, null);
    }

    private List<String> names(List<String> manaValues, List<String> types, boolean includeLands,
                               List<String> subtypes) {
        return service.browse(alice, deckId, null, manaValues, types, subtypes, includeLands, 0, 100).cards().stream()
                .map(DeckCatalogService.CatalogCard::name).toList();
    }

    @Test
    void filtersByManaValueLeavingOutLandsUnlessAsked() {
        givenDeck(List.of());

        assertThat(names(List.of("0", "7"), List.of(), false))
                .containsExactly("Ornithopter", "Turntimber Symbiosis");
        assertThat(names(List.of("0"), List.of(), true)).containsExactly("Forest", "Ornithopter");
    }

    @Test
    void filtersByAnyTypeOnAnyFace() {
        givenDeck(List.of());

        assertThat(names(List.of(), List.of("Sorcery"), false))
                .containsExactly("Carnival // Carnage", "Channel", "Turntimber Symbiosis");
        assertThat(names(List.of("1"), List.of("Creature", "Instant"), false))
                .containsExactly("Lightning Bolt", "Llanowar Elves");
    }

    @Test
    void offersOnlyLegalCardsInTheCommandersIdentity() {
        givenDeck(List.of(commander(List.of("Green"))));

        assertThat(names(List.of(), List.of(), true)).containsExactly(
                "Forest", "Llanowar Elves", "Lys Alana Huntmaster", "Ornithopter", "Turntimber Symbiosis");
    }

    @Test
    void pagesThroughMatchesAndCountsThemAll() {
        givenDeck(List.of());

        DeckCatalogService.CatalogPage page = service.browse(alice, deckId, null, null, null, null, true, 2, 2);

        assertThat(page.ready()).isTrue();
        assertThat(page.total()).isEqualTo(8);
        assertThat(page.cards()).extracting(DeckCatalogService.CatalogCard::name)
                .containsExactly("Forest", "Lightning Bolt");
    }

    @Test
    void rejectsBadPagesAndManaValues() {
        givenDeck(List.of());

        assertThatThrownBy(() -> service.browse(alice, deckId, null, null, null, null, false, 0, 0))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.browse(alice, deckId, null, List.of("two"), null, null, false, 0, 10))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void countsEachChartWithEveryFilterButItsOwn() {
        givenDeck(List.of());

        DeckCatalogService.CatalogStats stats = service.stats(alice, deckId, null, List.of("2"), List.of("Sorcery"), null, false, null);

        assertThat(stats.ready()).isTrue();
        // The curve ignores the mana value filter but keeps the type filter.
        assertThat(stats.manaValues()).containsExactlyInAnyOrderEntriesOf(Map.of("2", 2, "7", 1));
        // The types ignore the type filter but keep the mana value filter.
        assertThat(stats.types()).containsExactlyInAnyOrderEntriesOf(Map.of("Instant", 1, "Sorcery", 2));
    }

    @Test
    void countsLandsOnTheCurveOnlyWhenAskedAndKeepsTheCommandersLimits() {
        givenDeck(List.of(commander(List.of("Green"))));

        assertThat(service.stats(alice, deckId, null, null, null, null, false, null).manaValues())
                .containsExactlyInAnyOrderEntriesOf(Map.of("0", 1, "1", 1, "4", 1, "7", 1));
        assertThat(service.stats(alice, deckId, null, null, null, null, true, null).manaValues())
                .containsExactlyInAnyOrderEntriesOf(Map.of("0", 2, "1", 1, "4", 1, "7", 1));
        assertThat(service.stats(alice, deckId, null, null, null, null, true, null).types()).containsExactlyInAnyOrderEntriesOf(
                Map.of("Land", 2, "Creature", 3, "Artifact", 1, "Sorcery", 1));
    }

    @Test
    void filtersBySubtype() {
        givenDeck(List.of());

        assertThat(names(List.of(), List.of(), true, List.of("Elf"))).containsExactly(
                "Llanowar Elves", "Lys Alana Huntmaster");
        assertThat(names(List.of("1"), List.of(), true, List.of("Elf", "Forest"))).containsExactly("Llanowar Elves");
    }

    @Test
    void countsTheChosenTypesSubtypesWithEveryFilterButTheSubtypeFilter() {
        givenDeck(List.of());

        DeckCatalogService.CatalogStats stats = service.stats(alice, deckId, null, null, List.of("Creature"),
                List.of("Warrior"), true, "Creature");

        // Most common first; the subtype filter (Warrior) doesn't narrow its own chart.
        assertThat(stats.subtypes()).containsExactly(Map.entry("Elf", 2), Map.entry("Druid", 1),
                Map.entry("Thopter", 1), Map.entry("Warrior", 1));
        // The other charts do apply it: only Lys Alana Huntmaster is a Warrior.
        assertThat(stats.manaValues()).containsExactlyInAnyOrderEntriesOf(Map.of("4", 1));
        assertThat(stats.types()).containsExactlyInAnyOrderEntriesOf(Map.of("Creature", 1));
        assertThat(service.stats(alice, deckId, null, null, null, null, true, "Land").subtypes())
                .containsExactly(Map.entry("Forest", 1));
        assertThat(service.stats(alice, deckId, null, null, null, null, true, null).subtypes()).isEmpty();
    }

    @Test
    void appliesTheSearchToTheListAndEveryChart() {
        givenDeck(List.of());

        assertThat(service.browse(alice, deckId, "o:add -o:life", null, null, null, true, 0, 100).cards())
                .extracting(DeckCatalogService.CatalogCard::name).containsExactly("Llanowar Elves");
        DeckCatalogService.CatalogStats stats = service.stats(alice, deckId, "o:token OR bolt", null, null, null,
                true, "Creature");
        assertThat(stats.manaValues()).containsExactlyInAnyOrderEntriesOf(Map.of("1", 1, "4", 1));
        assertThat(stats.types()).containsExactlyInAnyOrderEntriesOf(Map.of("Creature", 1, "Instant", 1));
        assertThat(stats.subtypes()).containsExactly(Map.entry("Elf", 1), Map.entry("Warrior", 1));
    }

    @Test
    void searchesTheDecksCardsByRulesTextAndName() {
        Deck deck = new Deck(alice, 1, "Elves", null, null, 0, null, 0, null, Instant.now(),
                List.of(deckCard("Llanowar Elves"), deckCard("Lightning Bolt"), deckCard("Homebrew Elf")),
                DeckSource.MANUAL, List.of(), null);
        when(deckRepository.findByIdAndOwnerIdAndLibraryId(deck.getId(), "alice", "alice-lib"))
                .thenReturn(Optional.of(deck));
        when(index.isReady()).thenReturn(true);
        CATALOG.forEach(entry -> when(index.find(entry.name())).thenReturn(Optional.of(entry)));

        assertThat(service.searchDeck(alice, deck.getId(), "o:damage").names()).containsExactly("Lightning Bolt");
        assertThat(service.searchDeck(alice, deck.getId(), "elf").names()).containsExactly("Homebrew Elf");
        assertThat(service.searchDeck(alice, deck.getId(), "").names())
                .containsExactly("Llanowar Elves", "Lightning Bolt", "Homebrew Elf");
        assertThatThrownBy(() -> service.searchDeck(alice, deck.getId(), "o:("))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void cannotSearchTheDeckWhileTheIndexLoads() {
        givenDeck(List.of());

        assertThat(service.searchDeck(alice, deckId, "o:flying").ready()).isFalse();
    }

    private static DeckCard deckCard(String name) {
        return new DeckCard("id-" + name, "o-" + name, name, 1, List.of(), List.of(), "Creature", null, 1,
                List.of(), true, true, null, null, null, null, null);
    }

    @Test
    void writesManaValuesAsTheClientDoes() {
        assertThat(DeckCatalogService.formatManaValue(2.0)).isEqualTo("2");
        assertThat(DeckCatalogService.formatManaValue(0.5)).isEqualTo("0.5");
        assertThat(DeckCatalogService.formatManaValue(1_000_000)).isEqualTo("1000000");
    }

    @Test
    void isNotReadyWhileTheIndexLoads() {
        givenDeck(List.of());
        doReturn(Optional.empty()).when(index).browse(any(), anyInt(), anyInt());
        doReturn(Optional.empty()).when(index).matching(any());

        assertThat(service.browse(alice, deckId, null, null, null, null, false, 0, 10).ready()).isFalse();
        assertThat(service.stats(alice, deckId, null, null, null, null, false, null).ready()).isFalse();
    }

    @Test
    void failsForSomeoneElsesDeck() {
        when(deckRepository.findByIdAndOwnerIdAndLibraryId("d2", "alice", "alice-lib"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.browse(alice, "d2", null, null, null, null, false, 0, 10))
                .isInstanceOf(DeckNotFoundException.class);
    }
}
