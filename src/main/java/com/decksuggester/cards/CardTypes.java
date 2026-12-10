package com.decksuggester.cards;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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

    private static final Set<String> SPELL_SUBTYPES = Set.of("Adventure", "Arcane", "Chorus", "Lesson", "Omen", "Trap");

    /**
     * Subtypes that belong to a card type other than Creature, from the
     * comprehensive rules. Keep in step with the client's cardFormatting.js.
     */
    private static final Map<String, Set<String>> SUBTYPES_OF = Map.of(
            "Artifact", Set.of("Attraction", "Blood", "Bobblehead", "Clue", "Contraption", "Equipment",
                    "Food", "Fortification", "Gold", "Incubator", "Infinity", "Junk", "Lander", "Map",
                    "Powerstone", "Spacecraft", "Stone", "Treasure", "Vehicle"),
            "Enchantment", Set.of("Aura", "Background", "Cartouche", "Case", "Class", "Curse", "Role",
                    "Room", "Rune", "Saga", "Shard", "Shrine"),
            "Land", Set.of("Cave", "Desert", "Forest", "Gate", "Island", "Lair", "Locus", "Mine",
                    "Mountain", "Plains", "Planet", "Power-Plant", "Sphere", "Swamp", "Tower", "Town",
                    "Urza's"),
            "Instant", SPELL_SUBTYPES,
            "Sorcery", SPELL_SUBTYPES,
            "Battle", Set.of("Siege"));

    /** Subtypes written as more than one word. */
    private static final List<String> MULTI_WORD_SUBTYPES = List.of("Time Lord");

    private CardTypes() {
    }

    /**
     * Each card type's subtypes across every face. On a face with several types,
     * such as {@code "Artifact Creature — Golem"}, each subtype goes to the type
     * whose list has it; any other subtype goes to Creature and Kindred, which
     * share the creature types, or, on a face with neither, to all of the face's types.
     */
    public static Map<String, Set<String>> subtypesByType(String typeLine) {
        if (typeLine == null) {
            return Map.of();
        }
        Map<String, Set<String>> byType = new LinkedHashMap<>();
        for (String face : typeLine.split("//")) {
            String[] parts = face.split("—", 2);
            if (parts.length < 2) {
                continue;
            }
            List<String> types = ofFace(parts[0]);
            List<String> creatureTypes = types.stream()
                    .filter(type -> type.equals("Creature") || type.equals("Kindred")).toList();
            for (String subtype : splitSubtypes(parts[1])) {
                List<String> owners = types.stream()
                        .filter(type -> SUBTYPES_OF.getOrDefault(type, Set.of()).contains(subtype)).toList();
                List<String> targets = !owners.isEmpty() ? owners : !creatureTypes.isEmpty() ? creatureTypes : types;
                targets.forEach(type -> byType.computeIfAbsent(type, key -> new LinkedHashSet<>()).add(subtype));
            }
        }
        Map<String, Set<String>> copy = new LinkedHashMap<>();
        byType.forEach((type, subtypes) -> copy.put(type, Collections.unmodifiableSet(subtypes)));
        return Collections.unmodifiableMap(copy);
    }

    private static List<String> splitSubtypes(String text) {
        List<String> subtypes = new ArrayList<>();
        String rest = text.trim();
        while (!rest.isEmpty()) {
            String remaining = rest;
            String word = MULTI_WORD_SUBTYPES.stream()
                    .filter(name -> remaining.equals(name) || remaining.startsWith(name + " "))
                    .findFirst().orElse(remaining.split("\\s+", 2)[0]);
            subtypes.add(word);
            rest = rest.substring(word.length()).trim();
        }
        return subtypes;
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
