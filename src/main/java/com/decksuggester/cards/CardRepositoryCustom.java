package com.decksuggester.cards;

import java.util.Collection;
import java.util.List;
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
     * One printing per distinct name, preferring the newest English one, with
     * only the id, name, type line and image populated. Scans every printing,
     * so it is for building {@link CardNameIndex}. The caller must close the stream.
     */
    Stream<Card> streamOnePrintingPerName();
}
