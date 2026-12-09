package com.decksuggester.decks;

import com.decksuggester.decks.BracketAnalysisService.BracketAnalysis;
import com.decksuggester.decks.BracketAnalysisService.TwoCardCombo;
import com.decksuggester.testsupport.EmbeddedMongoSupport;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs the analysis against real Mongo documents shaped like the Scryfall and Spellbook exports. */
@SpringBootTest(properties = "app.migrations.enabled=false")
class BracketAnalysisEndToEndTests {

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("mongodb.host", EmbeddedMongoSupport::connectionString);
    }

    @Autowired
    private BracketAnalysisService service;

    @Autowired
    @Qualifier("scryfallMongoTemplate")
    private MongoTemplate scryfall;

    @Autowired
    @Qualifier("spellbookMongoTemplate")
    private MongoTemplate spellbook;

    private static Document use(String oracleId) {
        return new Document("quantity", 1).append("card",
                new Document("id", 1L).append("name", oracleId).append("oracleId", oracleId));
    }

    private static Document combo(String tag, List<Document> requires, String... oracleIds) {
        return new Document("bracketTag", tag).append("requires", requires)
                .append("uses", List.of(oracleIds).stream().map(BracketAnalysisEndToEndTests::use).toList());
    }

    private static DeckCard card(String oracleId) {
        return new DeckCard("s-" + oracleId, oracleId, oracleId, 1.0, List.of(), List.of(), "Artifact",
                null, 1, List.of(), true, true, null, null, null, null, null);
    }

    @Test
    void analyzesADeckFromTheExportedData() {
        scryfall.insert(List.of(
                new Document("oracle_id", "e2e-gc").append("game_changer", true),
                new Document("oracle_id", "e2e-gc").append("game_changer", true),
                new Document("oracle_id", "e2e-gc-absent").append("game_changer", true),
                new Document("oracle_id", "e2e-plain").append("game_changer", false)), "cards");
        scryfall.insert(List.of(
                new Document("slug", "mass-land-denial").append("taggings",
                        List.of(new Document("oracle_id", "e2e-land").append("weight", "median"))),
                new Document("slug", "extra-turn").append("taggings",
                        List.of(new Document("oracle_id", "e2e-turn").append("weight", "median")))),
                "oracle_tags");
        spellbook.insert(List.of(
                combo("R", List.of(), "e2e-plain", "e2e-land"),
                combo("R", List.of(), "e2e-plain", "e2e-not-in-deck"),
                combo("R", List.of(new Document("template", "any")), "e2e-plain", "e2e-turn"),
                combo("R", List.of(), "e2e-plain", "e2e-turn", "e2e-gc")), "variants");
        Deck deck = new Deck(1L, "Deck", null, "url", 1L, "root", 1L, "folder", Instant.now(),
                List.of(card("e2e-gc"), card("e2e-plain"), card("e2e-land"), card("e2e-turn")));

        BracketAnalysis analysis = service.analyze(deck);

        assertThat(analysis.gameChangers()).containsExactly("e2e-gc");
        assertThat(analysis.massLandDenialCards()).containsExactly("e2e-land");
        assertThat(analysis.extraTurnCards()).containsExactly("e2e-turn");
        assertThat(analysis.massLandDenialCheckAvailable()).isTrue();
        assertThat(analysis.extraTurnCheckAvailable()).isTrue();
        assertThat(analysis.twoCardCombos()).containsExactly(
                new TwoCardCombo(List.of("e2e-land", "e2e-plain"), 4));
        assertThat(analysis.estimatedBracket()).isEqualTo(4);
    }
}
