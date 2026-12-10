package com.decksuggester.cards;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * In-memory list of every distinct card name, for the "add card" autocomplete
 * and for browsing the catalog by mana value and type in the deck editor.
 * Scanning about 40k names in memory takes milliseconds, where a regex over
 * every printing in Mongo takes more than a second.
 *
 * <p>Loaded once in the background at startup, so reimporting card data needs
 * a restart to show up here. Until a load succeeds, {@link #search} returns
 * empty so that callers can query the database instead.
 */
@Component
public class CardNameIndex {

    private static final Logger log = LoggerFactory.getLogger(CardNameIndex.class);

    /**
     * One card, as its preferred printing. {@code colorIdentity} holds color
     * letters, as Scryfall gives them; {@code types}, {@code subtypes} (keyed
     * by card type) and {@code land} are read off the type line by {@link CardTypes};
     * {@code lowerOracleText} is its rules text in lower case, for {@link CardQuery}.
     */
    public record Entry(String scryfallId, String name, String typeLine, String imageUrl,
                        String lowerName, double manaValue, List<String> colorIdentity,
                        String layout, boolean commanderLegal, String power, String toughness,
                        String releasedAt, Set<String> types, Map<String, Set<String>> subtypes,
                        boolean land, String lowerOracleText) implements CardQuery.Searchable {

        /** Every subtype, whatever its card type. */
        public boolean hasAnySubtype(Set<String> wanted) {
            return subtypes.values().stream().flatMap(Set::stream).anyMatch(wanted::contains);
        }
    }

    /** One page of the entries a browse matched, and how many it matched in all. */
    public record Page(List<Entry> entries, int total) {
    }

    private final CardRepository cardRepository;
    private volatile List<Entry> entries = List.of();
    private volatile Map<String, Entry> entriesByLowerName = Map.of();

    public CardNameIndex(CardRepository cardRepository) {
        this.cardRepository = cardRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadInBackground() {
        Thread.ofVirtual().name("card-name-index").start(this::load);
    }

    void load() {
        long start = System.nanoTime();
        try (Stream<Card> cards = cardRepository.streamOnePrintingPerName()) {
            // Sorted by lowercase name so results have a stable order, and keyed
            // by it so names differing only in case appear once.
            Map<String, Entry> byLowerName = new TreeMap<>();
            // Many cards have the same type line, so keep one copy of each.
            Map<String, String> typeLines = new HashMap<>();
            cards.forEach(card -> {
                String name = card.getName();
                if (name == null || name.isBlank()) {
                    return;
                }
                String lowerName = name.trim().toLowerCase(Locale.ROOT);
                String typeLine = typeLines.computeIfAbsent(card.getTypeLine(), type -> type);
                byLowerName.putIfAbsent(lowerName, new Entry(card.getScryfallId(), name, typeLine,
                        card.getImageUrl(), lowerName, card.getCmc() == null ? 0 : card.getCmc(),
                        List.copyOf(card.getColorIdentity()), card.getLayout(),
                        card.isLegal("commander"), card.getPower(), card.getToughness(),
                        card.getReleasedAt(), CardTypes.acrossFaces(typeLine),
                        CardTypes.subtypesByType(typeLine),
                        CardTypes.countsAsLand(card.getLayout(), typeLine),
                        card.getOracleText().toLowerCase(Locale.ROOT)));
            });
            entriesByLowerName = Map.copyOf(byLowerName);
            entries = List.copyOf(byLowerName.values());
            log.info("Indexed {} card names in {} ms", entries.size(),
                    (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException exception) {
            log.error("Could not build the card name index; searching the database instead",
                    exception);
        }
    }

    /**
     * Finds names containing every whitespace-separated token of the query, in
     * any order, each starting at a word boundary, ignoring case. An exact name
     * comes first, then names starting with the query, then the rest, and
     * alphabetically within each of those groups.
     *
     * @return the best {@code limit} matches, or empty if the index is not available
     */
    public Optional<List<Entry>> search(String query, int limit) {
        List<Entry> current = entries;
        if (current.isEmpty()) {
            return Optional.empty();
        }
        String normalizedQuery = query.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        List<Pattern> tokens = Stream.of(normalizedQuery.split(" "))
                .filter(token -> !token.isEmpty())
                .map(token -> Pattern.compile("\\b" + Pattern.quote(token)))
                .toList();
        List<Entry> matches = new ArrayList<>();
        for (Entry entry : current) {
            if (tokens.stream().allMatch(token -> token.matcher(entry.lowerName()).find())) {
                matches.add(entry);
            }
        }
        // The sort is stable, so entries keep their alphabetical order within a rank.
        matches.sort(Comparator.comparingInt(entry -> rank(entry.lowerName(), normalizedQuery)));
        return Optional.of(List.copyOf(matches.subList(0, Math.min(limit, matches.size()))));
    }

    /**
     * The entries matching a filter, alphabetically, from {@code offset} on.
     *
     * @return up to {@code limit} matches and the number of matches in all, or
     *         empty if the index is not available
     */
    public Optional<Page> browse(Predicate<Entry> filter, int offset, int limit) {
        List<Entry> current = entries;
        if (current.isEmpty()) {
            return Optional.empty();
        }
        List<Entry> matches = current.stream().filter(filter).toList();
        int from = Math.min(Math.max(offset, 0), matches.size());
        int to = Math.min(from + Math.max(limit, 0), matches.size());
        return Optional.of(new Page(matches.subList(from, to), matches.size()));
    }

    /** Whether the index has loaded, so that {@link #find} and the searches can answer. */
    public boolean isReady() {
        return !entries.isEmpty();
    }

    /** The entry for a card name, ignoring case. */
    public Optional<Entry> find(String name) {
        return name == null ? Optional.empty()
                : Optional.ofNullable(entriesByLowerName.get(name.trim().toLowerCase(Locale.ROOT)));
    }

    /**
     * Every entry matching a filter, alphabetically.
     *
     * @return the matches, or empty if the index is not available
     */
    public Optional<List<Entry>> matching(Predicate<Entry> filter) {
        List<Entry> current = entries;
        return current.isEmpty() ? Optional.empty() : Optional.of(current.stream().filter(filter).toList());
    }

    private static int rank(String lowerName, String normalizedQuery) {
        if (lowerName.equals(normalizedQuery)) {
            return 0;
        }
        return lowerName.startsWith(normalizedQuery) ? 1 : 2;
    }
}
