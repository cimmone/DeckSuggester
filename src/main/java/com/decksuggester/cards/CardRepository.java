package com.decksuggester.cards;

import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CardRepository extends MongoRepository<Card, String>, CardRepositoryCustom {

    /** Scryfall layouts of cards that can't be played in a deck, as a Mongo array. Flip and other multi-faced cards have their own layouts. */
    String NON_PLAYABLE_LAYOUTS = "['art_series', 'double_faced_token', 'emblem', 'front_card', 'planar', "
            + "'scheme', 'token', 'vanguard']";

    List<Card> findByScryfallIdIn(Collection<String> ids);

    Optional<Card> findFirstByScryfallId(String id);

    /** Case-insensitive substring search over card names, for the "add card" autocomplete. Leaves out cards that can't be played in a deck. */
    @Query("{ 'name': { $regex: ?0, $options: 'i' }, 'layout': { $nin: " + NON_PLAYABLE_LAYOUTS + " } }")
    List<Card> searchByName(String nameRegex, Pageable pageable);
}
