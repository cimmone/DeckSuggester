package com.decksuggester.cards;

import com.decksuggester.testsupport.EmbeddedMongoSupport;
import com.decksuggester.testsupport.TestCards;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = "app.migrations.enabled=false")
class CardRepositoryEndToEndTests {

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("mongodb.host", EmbeddedMongoSupport::connectionString);
    }

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    @Qualifier("scryfallMongoTemplate")
    private MongoTemplate scryfallMongoTemplate;

    @Test
    void findOnePerOracleIdReturnsASingleProjectedPrintingPerCard() {
        Map<String, String> legal = Map.of("commander", "legal");
        cardRepository.saveAll(List.of(
                TestCards.card("ring-lea", "oracle-ring", "Sol Ring", 1.0, "Artifact",
                        List.of(), List.of(), null, null, "1993-08-05", legal, "https://img/ring-lea"),
                TestCards.card("ring-c21", "oracle-ring", "Sol Ring", 1.0, "Artifact",
                        List.of(), List.of(), null, null, "2021-04-23", legal, "https://img/ring-c21"),
                TestCards.card("ring-cmm", "oracle-ring", "Sol Ring", 1.0, "Artifact",
                        List.of(), List.of(), null, null, "2023-11-17", legal, "https://img/ring-cmm"),
                TestCards.card("bolt-1", "oracle-bolt", "Lightning Bolt", 1.0, "Instant",
                        List.of("R"), List.of("R"), null, null, "2020-01-01", legal, null)));

        List<Card> cards = cardRepository.findOnePerOracleId(
                List.of("oracle-ring", "oracle-bolt", "oracle-unknown"));

        assertEquals(2, cards.size());
        Card ring = cards.stream().filter(card -> "oracle-ring".equals(card.getOracleId()))
                .findFirst().orElseThrow();
        assertEquals("Sol Ring", ring.getName());
        assertTrue(ring.isLegal("commander"));
        assertNotNull(ring.getImageUrl());
        assertTrue(cardRepository.findOnePerOracleId(List.of()).isEmpty());
    }

    private static Document printing(String id, String name, String lang, String releasedAt) {
        return new Document("id", id).append("oracle_id", "oracle-" + name).append("name", name)
                .append("lang", lang).append("released_at", releasedAt).append("set_type", "expansion")
                .append("digital", false).append("promo", false);
    }

    @Test
    void findPreferredPrintingsPrefersEnglishThenRegularPaperThenNewest() {
        scryfallMongoTemplate.insert(List.of(
                printing("broth-it", "Preferred Broth", "it", "2026-06-01"),
                printing("broth-old", "Preferred Broth", "en", "2010-01-01"),
                printing("broth-new", "Preferred Broth", "en", "2015-01-01"),
                printing("broth-digital", "Preferred Broth", "en", "2026-01-01").append("digital", true),
                printing("broth-promo", "Preferred Broth", "en", "2026-02-01").append("promo", true),
                printing("broth-box", "Preferred Broth", "en", "2026-03-01").append("set_type", "box"),
                printing("broth-crossover", "Preferred Broth", "en", "2026-04-01")
                        .append("set_type", "masterpiece"),
                printing("stock-it", "Preferred Stock", "it", "2026-06-01"),
                printing("stock-promo", "Preferred Stock", "en", "2020-01-01").append("promo", true),
                printing("sauce-ja", "Preferred Sauce", "ja", "2026-06-01")), "cards");

        Map<String, String> ids = cardRepository.findPreferredPrintings(List.of(
                        "PREFERRED broth", "Preferred Stock", "preferred sauce", "Preferred Unknown"))
                .stream().collect(Collectors.toMap(Card::getName, Card::getScryfallId));

        assertEquals(Map.of("Preferred Broth", "broth-new", "Preferred Stock", "stock-promo",
                "Preferred Sauce", "sauce-ja"), ids);
        assertEquals("broth-new",
                cardRepository.findPreferredPrinting("preferred BROTH").orElseThrow().getScryfallId());
        assertTrue(cardRepository.findPreferredPrinting("Preferred Unknown").isEmpty());
        assertTrue(cardRepository.findPreferredPrintings(List.of()).isEmpty());
    }

    @Test
    void findPrintingsListsEveryPrintingWithThePreferredFirst() {
        scryfallMongoTemplate.insert(List.of(
                printing("ladle-it", "Printing Ladle", "it", "2026-06-01").append("set", "ita")
                        .append("set_name", "Italian Set").append("collector_number", "7"),
                printing("ladle-promo", "Printing Ladle", "en", "2026-02-01").append("promo", true),
                printing("ladle-en", "Printing Ladle", "en", "2015-01-01").append("set", "eng")
                        .append("set_name", "English Set").append("collector_number", "12"),
                printing("spoon-en", "Printing Spoon", "en", "2020-01-01")), "cards");

        List<Card> printings = cardRepository.findPrintings("printing LADLE");

        assertEquals(List.of("ladle-en", "ladle-promo", "ladle-it"),
                printings.stream().map(Card::getScryfallId).toList());
        Card first = printings.getFirst();
        assertEquals("en", first.getLang());
        assertEquals("eng", first.getSetCode());
        assertEquals("English Set", first.getSetName());
        assertEquals("12", first.getCollectorNumber());
        assertTrue(cardRepository.findPrintings("Printing Unknown").isEmpty());
    }

    @Test
    void playablePrintingsOutrankNonPlayableOnesWithTheSameName() {
        scryfallMongoTemplate.insert(List.of(
                printing("temmet-token", "Rank Temmet", "en", "2026-01-01").append("layout", "token")
                        .append("set_type", "token"),
                printing("temmet-foreign", "Rank Temmet", "ja", "2015-01-01").append("layout", "normal"),
                printing("temmet-real", "Rank Temmet", "en", "2017-01-01").append("layout", "normal"),
                printing("only-token", "Rank Only Token", "en", "2026-01-01").append("layout", "token"),
                printing("only-token-2", "Rank Only Token", "en", "2020-01-01").append("layout", "token"),
                printing("mostly-token", "Rank Foreign Real", "en", "2026-01-01").append("layout", "token"),
                printing("foreign-real", "Rank Foreign Real", "ja", "2015-01-01").append("layout", "normal")), "cards");

        assertEquals("temmet-real", cardRepository.findPreferredPrinting("Rank Temmet").orElseThrow().getScryfallId());
        assertEquals("foreign-real", cardRepository.findPreferredPrinting("Rank Foreign Real").orElseThrow().getScryfallId());
        assertEquals("only-token", cardRepository.findPreferredPrinting("Rank Only Token").orElseThrow().getScryfallId());

        assertEquals(List.of("temmet-real", "temmet-foreign"),
                cardRepository.findPrintings("Rank Temmet").stream().map(Card::getScryfallId).toList());
        assertEquals(List.of("only-token", "only-token-2"),
                cardRepository.findPrintings("Rank Only Token").stream().map(Card::getScryfallId).toList());
    }

    private void insertSearchFixtures() {
        scryfallMongoTemplate.insert(Stream.of("flip", "transform", "modal_dfc", "adventure", "split", "meld")
                .map(layout -> printing("search-" + layout, "Filter Test " + layout + " // Other Side", "en", "2020-01-01")
                        .append("layout", layout))
                .toList(), "cards");
        scryfallMongoTemplate.insert(List.of(
                printing("search-art", "Filter Test Art // Filter Test Art", "en", "2020-01-01")
                        .append("layout", "art_series").append("type_line", "Card // Card"),
                printing("search-dfc-token", "Filter Test Token // Wanted!", "en", "2020-01-01")
                        .append("layout", "double_faced_token").append("type_line", "Card // Card"),
                printing("search-token", "Filter Test Beast", "en", "2020-01-01").append("layout", "token"),
                printing("search-emblem", "Filter Test Emblem", "en", "2020-01-01").append("layout", "emblem"),
                printing("search-plane", "Filter Test Plane", "en", "2020-01-01").append("layout", "planar"),
                printing("search-scheme", "Filter Test Scheme", "en", "2020-01-01").append("layout", "scheme"),
                printing("search-vanguard", "Filter Test Vanguard", "en", "2020-01-01").append("layout", "vanguard"),
                printing("search-front", "Filter Test Front", "en", "2020-01-01").append("layout", "front_card"),
                printing("search-reversible", "Filter Test Reversible // Filter Test Reversible", "en", "2020-01-01")
                        .append("layout", "reversible_card"),
                printing("search-both-art", "Filter Test Both", "en", "2026-01-01").append("layout", "art_series"),
                printing("search-both-real", "Filter Test Both", "en", "2020-01-01").append("layout", "normal")), "cards");
    }

    private static final Set<String> EXPECTED_SEARCH_IDS = Set.of("search-flip", "search-transform",
            "search-modal_dfc", "search-adventure", "search-split", "search-meld", "search-reversible",
            "search-both-real");

    @Test
    void searchLeavesOutNonPlayableCardsButKeepsFlipAndOtherMultiFacedCards() {
        insertSearchFixtures();

        Set<String> indexed;
        try (Stream<Card> cards = cardRepository.streamOnePrintingPerName()) {
            indexed = cards.filter(card -> card.getName().startsWith("Filter Test"))
                    .map(Card::getScryfallId).collect(Collectors.toSet());
        }
        Set<String> fallback = cardRepository.searchByName("Filter Test", PageRequest.of(0, 60)).stream()
                .map(Card::getScryfallId).collect(Collectors.toSet());

        assertEquals(EXPECTED_SEARCH_IDS, indexed);
        assertEquals(EXPECTED_SEARCH_IDS, fallback);
    }

    @Test
    void streamOnePrintingPerNamePrefersTheNewestEnglishPrinting() {
        scryfallMongoTemplate.insert(List.of(
                new Document("id", "soup-it").append("name", "Index Test Soup").append("lang", "it")
                        .append("released_at", "2026-01-01").append("type_line", "Artifact"),
                new Document("id", "soup-en-old").append("name", "Index Test Soup").append("lang", "en")
                        .append("released_at", "2020-01-01").append("type_line", "Artifact"),
                new Document("id", "soup-en-new").append("name", "Index Test Soup").append("lang", "en")
                        .append("released_at", "2025-01-01").append("type_line", "Artifact")
                        .append("image_uris", new Document("normal", "https://img/soup")),
                new Document("id", "stew-ja").append("name", "Index Test Stew").append("lang", "ja")
                        .append("card_faces", List.of(
                                new Document("name", "Front"),
                                new Document("image_uris", new Document("normal", "https://img/stew"))))),
                "cards");

        Map<String, Card> byName;
        try (Stream<Card> cards = cardRepository.streamOnePrintingPerName()) {
            byName = cards.filter(card -> card.getName().startsWith("Index Test"))
                    .collect(Collectors.toMap(Card::getName, Function.identity()));
        }

        assertEquals(2, byName.size());
        Card soup = byName.get("Index Test Soup");
        assertEquals("soup-en-new", soup.getScryfallId());
        assertEquals("Artifact", soup.getTypeLine());
        assertEquals("https://img/soup", soup.getImageUrl());
        Card stew = byName.get("Index Test Stew");
        assertEquals("stew-ja", stew.getScryfallId());
        assertEquals("https://img/stew", stew.getImageUrl());
    }
}
