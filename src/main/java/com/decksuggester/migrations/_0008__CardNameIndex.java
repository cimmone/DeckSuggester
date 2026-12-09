package com.decksuggester.migrations;

import com.mongodb.client.model.Collation;
import com.mongodb.client.model.CollationStrength;
import com.mongodb.client.model.IndexOptions;
import io.flamingock.api.RecoveryStrategy;
import io.flamingock.api.annotations.Apply;
import io.flamingock.api.annotations.Change;
import io.flamingock.api.annotations.Recovery;
import io.flamingock.api.annotations.TargetSystem;
import org.bson.Document;

/**
 * Case-insensitive card name index, so looking up a card's preferred printing
 * doesn't scan every printing. Mongo only uses it for queries with this same
 * collation, as in {@code CardRepositoryCustomImpl#findPreferredPrintings}.
 */
@Change(id = "V008-card-name-index", author = "deck-suggester", transactional = false)
@TargetSystem(id = "mongodb")
@Recovery(strategy = RecoveryStrategy.ALWAYS_RETRY)
public class _0008__CardNameIndex {

    @Apply
    public void apply(CardIndexTarget cardIndexTarget) {
        cardIndexTarget.cardsTemplate().getCollection("cards").createIndex(new Document("name", 1),
                new IndexOptions().name("cards_name_case_insensitive").background(true)
                        .collation(Collation.builder().locale("en")
                                .collationStrength(CollationStrength.SECONDARY).build()));
    }
}
