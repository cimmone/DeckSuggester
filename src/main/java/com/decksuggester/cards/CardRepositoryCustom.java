package com.decksuggester.cards;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Hand-written half of {@link CardRepository}, needed because the lookup groups server-side, which a derived query can't express. */
public interface CardRepositoryCustom {

    /**
     * One card (an arbitrary printing) per oracle id, with only the fields deck
     * import and combo scoring read. Looking up by oracle id otherwise returns
     * every printing of every card, which is many times more documents than needed.
     */
    List<Card> findOnePerOracleId(Collection<String> oracleIds);

    /**
     * One printing per distinct name of playable cards, chosen as in {@link #findPreferredPrintings},
     * with only the fields {@link CardNameIndex} keeps populated. Scans every printing,
     * so it is for building {@link CardNameIndex}. The caller must close the stream.
     */
    Stream<Card> streamOnePrintingPerName();

    /**
     * Each given name's preferred printing, ignoring case: a playable one rather
     * than a token or art card, then an English one, then a regular paper one rather
     * than a promo, digital or novelty one, then the newest. A name with no printings
     * is left out of the result.
     */
    List<Card> findPreferredPrintings(Collection<String> names);

    /** The preferred printing of one name, as in {@link #findPreferredPrintings}. */
    default Optional<Card> findPreferredPrinting(String name) {
        return findPreferredPrintings(List.of(name)).stream().findFirst();
    }

    /**
     * Every playable printing of a name, ignoring case, or every printing if none is
     * playable, in the order of {@link #findPreferredPrintings}, with only the fields
     * needed to tell the printings apart populated.
     */
    List<Card> findPrintings(String name);

    /** The given oracle ids that are on Wizards' Commander Game Changers list. */
    Set<String> findGameChangerOracleIds(Collection<String> oracleIds);

    /**
     * The oracle ids carrying each Scryfall Tagger tag. A tag that has not been
     * imported has no key in the result, unlike one that matches no cards.
     */
    Map<String, Set<String>> findOracleIdsByTag(Collection<String> slugs);
}
