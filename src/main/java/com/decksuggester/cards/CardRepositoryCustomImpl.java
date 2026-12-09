package com.decksuggester.cards;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationOptions;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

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
        List<AggregationOperation> stages = List.of(
                context -> new Document("$project", new Document()
                        .append("id", 1).append("name", 1).append("type_line", 1)
                        .append("released_at", 1).append("image_uris.normal", 1)
                        .append("card_faces.image_uris.normal", 1)
                        .append("nonEnglish", new Document("$cond",
                                List.of(new Document("$eq", List.of("$lang", "en")), 0, 1)))),
                context -> new Document("$group", new Document("_id", "$name")
                        .append("card", new Document("$top", new Document()
                                .append("sortBy", new Document("nonEnglish", 1)
                                        .append("released_at", -1).append("id", 1))
                                .append("output", "$$ROOT")))),
                context -> new Document("$replaceRoot", new Document("newRoot", "$card")));
        return scryfallMongoTemplate.aggregateStream(
                Aggregation.newAggregation(stages)
                        .withOptions(AggregationOptions.builder().allowDiskUse(true).build()),
                "cards", Card.class);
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
