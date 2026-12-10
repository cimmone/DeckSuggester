package com.decksuggester.cards;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationOptions;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Repository
class CardRepositoryCustomImpl implements CardRepositoryCustom {

    // Everything Card#... and DeckImportService#deckCardFromCard read; skips oracle text, rulings, prices and other large payloads.
    private static final Document PROJECTION = new Document()
            .append("oracle_id", 1).append("id", 1).append("name", 1).append("cmc", 1)
            .append("colors", 1).append("color_identity", 1).append("type_line", 1)
            .append("power", 1).append("toughness", 1).append("released_at", 1)
            .append("layout", 1).append("legalities", 1).append("image_uris", 1)
            .append("card_faces.image_uris", 1);

    // Sets of alternate-art, novelty or collectible printings, which are a surprising default.
    private static final List<String> SPECIAL_SET_TYPES =
            List.of("box", "funny", "masterpiece", "memorabilia", "promo");

    // Playable first, then English, then regular paper printings, then the newest.
    private static final Document PREFERENCE_ORDER = new Document("nonPlayable", 1).append("nonEnglish", 1)
            .append("specialPrinting", 1).append("released_at", -1).append("id", 1);

    // Filtering each printing by layout keeps a real printing of a name that also
    // has a token or art card, such as the many creatures with a matching token.
    private static final List<String> NON_PLAYABLE = Document.parse(
            "{ layouts: " + CardRepository.NON_PLAYABLE_LAYOUTS + " }").getList("layouts", String.class);
    private static final Document PLAYABLE = new Document("layout", new Document("$nin", NON_PLAYABLE));

    // Must match the card name index, or Mongo can't use it.
    private static final Collation NAME_COLLATION = Collation.parse("{ locale: 'en', strength: 2 }");

    private final MongoTemplate scryfallMongoTemplate;

    CardRepositoryCustomImpl(@Qualifier("scryfallMongoTemplate") MongoTemplate scryfallMongoTemplate) {
        this.scryfallMongoTemplate = scryfallMongoTemplate;
    }

    @Override
    public List<Card> findOnePerOracleId(Collection<String> oracleIds) {
        if (oracleIds.isEmpty()) {
            return List.of();
        }
        List<AggregationOperation> stages = List.of(
                context -> new Document("$match",
                        new Document("oracle_id", new Document("$in", List.copyOf(oracleIds)))),
                context -> new Document("$project", PROJECTION),
                context -> new Document("$group", new Document("_id", "$oracle_id")
                        .append("card", new Document("$first", "$$ROOT"))),
                context -> new Document("$replaceRoot", new Document("newRoot", "$card")));
        return scryfallMongoTemplate
                .aggregate(Aggregation.newAggregation(stages), "cards", Card.class)
                .getMappedResults();
    }

    @Override
    public Stream<Card> streamOnePrintingPerName() {
        Document fields = new Document()
                .append("id", 1).append("name", 1).append("type_line", 1)
                .append("cmc", 1).append("color_identity", 1).append("layout", 1)
                .append("legalities.commander", 1).append("power", 1).append("toughness", 1)
                .append("oracle_text", 1).append("card_faces.oracle_text", 1)
                .append("image_uris.normal", 1).append("card_faces.image_uris.normal", 1);
        return scryfallMongoTemplate.aggregateStream(
                Aggregation.newAggregation(onePrintingPerName(PLAYABLE, fields))
                        .withOptions(AggregationOptions.builder().allowDiskUse(true).build()),
                "cards", Card.class);
    }

    @Override
    public List<Card> findPreferredPrintings(Collection<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        Document match = new Document("name", new Document("$in", List.copyOf(names)));
        return scryfallMongoTemplate.aggregate(
                Aggregation.newAggregation(onePrintingPerName(match, PROJECTION))
                        .withOptions(AggregationOptions.builder().allowDiskUse(true)
                                .collation(NAME_COLLATION).build()),
                "cards", Card.class).getMappedResults();
    }

    @Override
    public List<Card> findPrintings(String name) {
        List<Card> printings = printingsMatching(new Document("name", name).append("layout", PLAYABLE.get("layout")));
        return printings.isEmpty() ? printingsMatching(new Document("name", name)) : printings;
    }

    private List<Card> printingsMatching(Document match) {
        Document fields = new Document("id", 1).append("name", 1).append("lang", 1).append("set", 1)
                .append("set_name", 1).append("collector_number", 1);
        List<AggregationOperation> stages = List.of(
                context -> new Document("$match", match),
                context -> new Document("$project", withPreferenceFields(fields)),
                context -> new Document("$sort", PREFERENCE_ORDER));
        return scryfallMongoTemplate.aggregate(
                Aggregation.newAggregation(stages)
                        .withOptions(AggregationOptions.builder().allowDiskUse(true)
                                .collation(NAME_COLLATION).build()),
                "cards", Card.class).getMappedResults();
    }

    /** Picks each name's preferred printing, using {@link #PREFERENCE_ORDER}. */
    private static List<AggregationOperation> onePrintingPerName(Document match, Document fields) {
        Document projection = withPreferenceFields(fields);
        List<AggregationOperation> stages = new ArrayList<>();
        if (match != null) {
            stages.add(context -> new Document("$match", match));
        }
        stages.add(context -> new Document("$project", projection));
        stages.add(context -> new Document("$group", new Document("_id", "$name")
                .append("card", new Document("$top", new Document()
                        .append("sortBy", PREFERENCE_ORDER)
                        .append("output", "$$ROOT")))));
        stages.add(context -> new Document("$replaceRoot", new Document("newRoot", "$card")));
        return stages;
    }

    private static Document withPreferenceFields(Document fields) {
        return new Document(fields)
                .append("released_at", 1)
                .append("nonPlayable", new Document("$cond",
                        List.of(new Document("$in", List.of("$layout", NON_PLAYABLE)), 1, 0)))
                .append("nonEnglish", new Document("$cond",
                        List.of(new Document("$eq", List.of("$lang", "en")), 0, 1)))
                .append("specialPrinting", new Document("$cond", List.of(
                        new Document("$or", List.of(
                                new Document("$eq", List.of("$digital", true)),
                                new Document("$eq", List.of("$promo", true)),
                                new Document("$in", List.of("$set_type", SPECIAL_SET_TYPES)))),
                        1, 0)));
    }

    @Override
    public Set<String> findGameChangerOracleIds(Collection<String> oracleIds) {
        if (oracleIds.isEmpty()) {
            return Set.of();
        }
        Query query = new Query(Criteria.where("oracle_id").in(oracleIds).and("game_changer").is(true));
        return Set.copyOf(scryfallMongoTemplate.findDistinct(query, "oracle_id", "cards", String.class));
    }

    @Override
    public Map<String, Set<String>> findOracleIdsByTag(Collection<String> slugs) {
        Query query = new Query(Criteria.where("slug").in(slugs));
        Map<String, Set<String>> oracleIdsBySlug = new HashMap<>();
        for (Document tag : scryfallMongoTemplate.find(query, Document.class, "oracle_tags")) {
            Set<String> oracleIds = tag.getList("taggings", Document.class, List.of()).stream()
                    .map(tagging -> tagging.getString("oracle_id"))
                    .collect(Collectors.toSet());
            oracleIdsBySlug.put(tag.getString("slug"), oracleIds);
        }
        return oracleIdsBySlug;
    }
}
