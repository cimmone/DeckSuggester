package com.decksuggester.cards;

import com.decksuggester.testsupport.TestCards;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CardNameIndexTests {

    private final CardRepository repository = mock(CardRepository.class);
    private final CardNameIndex index = new CardNameIndex(repository);

    private static Card card(String name, String typeLine) {
        return TestCards.card("id-" + name, "oracle-" + name, name, 1.0, typeLine, List.of(),
                List.of(), null, null, null, Map.of(), "https://img/" + name);
    }

    private void load(Card... cards) {
        when(repository.streamOnePrintingPerName()).thenReturn(Stream.of(cards));
        index.load();
    }

    private List<String> names(String query) {
        return index.search(query, 10).orElseThrow().stream().map(CardNameIndex.Entry::name).toList();
    }

    @Test
    void isUnavailableBeforeLoading() {
        assertThat(index.search("soup", 10)).isEmpty();
    }

    @Test
    void staysUnavailableWhenThereAreNoCards() {
        load();

        assertThat(index.search("soup", 10)).isEmpty();
    }

    @Test
    void staysUnavailableWhenLoadingFails() {
        when(repository.streamOnePrintingPerName()).thenThrow(new IllegalStateException("no mongo"));

        index.load();

        assertThat(index.search("soup", 10)).isEmpty();
    }

    @Test
    void returnsEveryFieldOfAMatch() {
        load(card("Hot Soup", "Artifact — Equipment"));

        assertThat(index.search("soup", 10).orElseThrow()).containsExactly(new CardNameIndex.Entry(
                "id-Hot Soup", "Hot Soup", "Artifact — Equipment", "https://img/Hot Soup", "hot soup",
                1.0, List.of(), null, false, null, null, null, Set.of("Artifact"),
                Map.of("Artifact", Set.of("Equipment")), false, ""));
    }

    @Test
    void matchesTokensInAnyOrderAtWordBoundariesIgnoringCase() {
        load(card("Lightning Bolt", "Instant"), card("Bolt of Lightning", "Instant"),
                card("Sol Ring", "Artifact"), card("Skylight", "Land"));

        assertThat(names("BOLT light")).containsExactly("Bolt of Lightning", "Lightning Bolt");
        assertThat(names("light")).containsExactly("Lightning Bolt", "Bolt of Lightning");
    }

    @Test
    void ranksAnExactNameThenNamesStartingWithTheQueryThenTheRest() {
        load(card("Barbarian Ring", "Land"), card("Aladdin's Ring", "Artifact"),
                card("Ring of Gix", "Artifact"), card("Ring", "Artifact"),
                card("Ringhart Crest", "Artifact"));

        assertThat(names("RING")).containsExactly(
                "Ring", "Ring of Gix", "Ringhart Crest", "Aladdin's Ring", "Barbarian Ring");
    }

    @Test
    void ranksAMultiWordQueryAsAWholeIgnoringExtraSpaces() {
        load(card("Emeritus of Conflict // Lightning Bolt", "Instant"),
                card("Lightning Bolt // Lightning Bolt", "Instant"), card("Lightning Bolt", "Instant"));

        assertThat(names("  lightning   bolt ")).containsExactly("Lightning Bolt",
                "Lightning Bolt // Lightning Bolt", "Emeritus of Conflict // Lightning Bolt");
    }

    @Test
    void appliesTheLimitAfterRanking() {
        load(card("Aladdin's Ring", "Artifact"), card("Barbarian Ring", "Land"),
                card("Ring of Gix", "Artifact"));

        assertThat(index.search("ring", 1).orElseThrow()).extracting(CardNameIndex.Entry::name)
                .containsExactly("Ring of Gix");
    }

    @Test
    void treatsRegexCharactersInTheQueryLiterally() {
        load(card("Sol Ring", "Artifact"), card("Who/What/When/Where/Why", "Instant"));

        assertThat(names("so.")).isEmpty();
        assertThat(names("what/when")).containsExactly("Who/What/When/Where/Why");
    }

    @Test
    void returnsTheFirstMatchesByNameUpToTheLimit() {
        load(card("Soup C", "Instant"), card("Soup A", "Instant"), card("Soup B", "Instant"));

        assertThat(index.search("soup", 2).orElseThrow()).extracting(CardNameIndex.Entry::name)
                .containsExactly("Soup A", "Soup B");
    }

    @Test
    void listsNamesDifferingOnlyInCaseOnce() {
        load(card("Hot Soup", "Artifact"), card("HOT SOUP", "Artifact"));

        assertThat(names("soup")).hasSize(1);
    }

    @Test
    void skipsCardsWithoutANameAndKeepsCardsWithoutATypeOrImage() {
        load(card(null, "Artifact"), TestCards.card("id", "oracle", "Hot Soup", 1.0, null, List.of(),
                List.of(), null, null, null, Map.of(), null));

        assertThat(index.search("soup", 10).orElseThrow()).extracting(CardNameIndex.Entry::name,
                CardNameIndex.Entry::typeLine, CardNameIndex.Entry::imageUrl)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Hot Soup", null, null));
    }

    @Test
    void sharesOneCopyOfEachTypeLine() {
        load(card("Soup A", new String("Instant")), card("Soup B", new String("Instant")));

        List<CardNameIndex.Entry> entries = index.search("soup", 10).orElseThrow();
        assertThat(entries.get(0).typeLine()).isSameAs(entries.get(1).typeLine());
    }

    @Test
    void readsWhatTheCatalogFiltersOnFromEachCard() {
        Card pathway = TestCards.withLayout(TestCards.card("p", "op", "Brightclove Pathway", 0.0,
                "Land // Land", List.of(), List.of("W", "U"), null, null, "2021-02-05",
                Map.of("commander", "legal"), null), "modal_dfc");
        load(pathway);

        CardNameIndex.Entry entry = index.search("pathway", 10).orElseThrow().getFirst();
        assertThat(entry.colorIdentity()).containsExactly("W", "U");
        assertThat(entry.commanderLegal()).isTrue();
        assertThat(entry.types()).containsExactly("Land");
        assertThat(entry.land()).isTrue();
        assertThat(entry.layout()).isEqualTo("modal_dfc");
    }

    @Test
    void browsesMatchesAlphabeticallyOnePageAtATime() {
        load(card("Ring of Gix", "Artifact"), card("Llanowar Elves", "Creature — Elf Druid"),
                card("Aladdin's Ring", "Artifact"), card("Sol Ring", "Artifact"));

        CardNameIndex.Page page = index.browse(entry -> entry.types().contains("Artifact"), 1, 2)
                .orElseThrow();

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.entries()).extracting(CardNameIndex.Entry::name)
                .containsExactly("Ring of Gix", "Sol Ring");
        assertThat(index.browse(entry -> true, 10, 5).orElseThrow().entries()).isEmpty();
    }

    @Test
    void cannotBrowseBeforeLoading() {
        assertThat(index.browse(entry -> true, 0, 10)).isEmpty();
        assertThat(index.matching(entry -> true)).isEmpty();
    }

    @Test
    void keepsRulesTextAndFindsCardsByName() {
        load(TestCards.withOracleText(card("Serra Angel", "Creature — Angel"), "Flying, vigilance"));

        assertThat(index.isReady()).isTrue();
        assertThat(index.find("  SERRA angel ").orElseThrow().lowerOracleText()).isEqualTo("flying, vigilance");
        assertThat(index.find("Wind Drake")).isEmpty();
    }

    @Test
    void listsEveryMatch() {
        load(card("Sol Ring", "Artifact"), card("Llanowar Elves", "Creature — Elf Druid"));

        assertThat(index.matching(entry -> entry.types().contains("Creature")).orElseThrow())
                .extracting(CardNameIndex.Entry::name).containsExactly("Llanowar Elves");
    }
}
