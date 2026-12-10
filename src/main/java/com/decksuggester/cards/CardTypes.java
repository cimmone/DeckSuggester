package com.decksuggester.cards;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Reads the card types off a Scryfall type line. Mirrors the deck editor's
 * {@code cardTypesAcrossFaces} and {@code countsAsLand} in the client, so that
 * searching the catalog in build mode matches what filtering the deck shows.
 */
public final class CardTypes {

    private static final Set<String> KNOWN_TYPES = Set.of(
            "Artifact", "Battle", "Conspiracy", "Creature", "Dungeon", "Enchantment",
            "Instant", "Kindred", "Land", "Phenomenon", "Plane", "Planeswalker",
            "Scheme", "Sorcery", "Vanguard");

    private CardTypes() {
    }

    /**
     * The card types of every face, leaving out super-types and sub-types:
     * {@code "Instant // Sorcery"} gives Instant and Sorcery. A type line with no
     * known type gives {@code Other}, and a missing one {@code Unknown}.
     */
    public static Set<String> acrossFaces(String typeLine) {
        if (typeLine == null || typeLine.isEmpty()) {
            return Set.of("Unknown");
        }
        Set<String> types = new LinkedHashSet<>();
        for (String face : typeLine.split("//")) {
            types.addAll(ofFace(face));
        }
        return types.isEmpty() ? Set.of("Other") : Set.copyOf(types);
    }

    /**
     * Whether a card is a land for the mana curve: a modal double-faced card only
     * when both faces are lands, any other card when its front face is one.
     */
    public static boolean countsAsLand(String layout, String typeLine) {
        if (typeLine == null) {
            return false;
        }
        if ("modal_dfc".equals(layout)) {
            return Arrays.stream(typeLine.split("//")).allMatch(face -> ofFace(face).contains("Land"));
        }
        return ofFace(typeLine.split("//", 2)[0]).contains("Land");
    }

    // Everything before the dash is super-types and types; after it, sub-types.
    private static List<String> ofFace(String face) {
        String types = face.trim().split("[—-]", 2)[0].trim();
        return Arrays.stream(types.split("\\s+")).filter(KNOWN_TYPES::contains).toList();
    }
}
