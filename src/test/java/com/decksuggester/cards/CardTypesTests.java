package com.decksuggester.cards;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CardTypesTests {

    @Test
    void readsOnlyCardTypesFromEveryFace() {
        assertThat(CardTypes.acrossFaces("Instant // Sorcery")).containsExactlyInAnyOrder("Instant", "Sorcery");
        assertThat(CardTypes.acrossFaces("Legendary Snow Creature — Elf // Land"))
                .containsExactlyInAnyOrder("Creature", "Land");
        assertThat(CardTypes.acrossFaces("Kindred Instant — Elf")).containsExactlyInAnyOrder("Kindred", "Instant");
        assertThat(CardTypes.acrossFaces("Hero")).containsExactly("Other");
        assertThat(CardTypes.acrossFaces(null)).containsExactly("Unknown");
    }

    @Test
    void countsAModalDoubleFacedCardAsALandOnlyWhenBothFacesAreLands() {
        assertThat(CardTypes.countsAsLand("modal_dfc", "Land // Land")).isTrue();
        assertThat(CardTypes.countsAsLand("modal_dfc", "Sorcery // Land")).isFalse();
        assertThat(CardTypes.countsAsLand("normal", "Basic Land — Forest")).isTrue();
        assertThat(CardTypes.countsAsLand("transform", "Legendary Enchantment // Legendary Land")).isFalse();
    }

    @Test
    void givesEachSubtypeToTheCardTypeItBelongsTo() {
        assertThat(CardTypes.subtypesByType("Legendary Creature — Elf Druid"))
                .isEqualTo(Map.of("Creature", Set.of("Elf", "Druid")));
        assertThat(CardTypes.subtypesByType("Artifact Creature — Golem")).isEqualTo(Map.of("Creature", Set.of("Golem")));
        assertThat(CardTypes.subtypesByType("Artifact Creature — Equipment Dog"))
                .isEqualTo(Map.of("Artifact", Set.of("Equipment"), "Creature", Set.of("Dog")));
        assertThat(CardTypes.subtypesByType("Kindred Instant — Elf")).isEqualTo(Map.of("Kindred", Set.of("Elf")));
        assertThat(CardTypes.subtypesByType("Land Creature — Forest Dryad"))
                .isEqualTo(Map.of("Land", Set.of("Forest"), "Creature", Set.of("Dryad")));
        assertThat(CardTypes.subtypesByType("Land — Urza's Tower")).isEqualTo(Map.of("Land", Set.of("Urza's", "Tower")));
        assertThat(CardTypes.subtypesByType("Legendary Creature — Time Lord Doctor"))
                .isEqualTo(Map.of("Creature", Set.of("Time Lord", "Doctor")));
    }

    @Test
    void readsSubtypesFromEveryFace() {
        assertThat(CardTypes.subtypesByType("Creature — Giant // Instant — Adventure"))
                .isEqualTo(Map.of("Creature", Set.of("Giant"), "Instant", Set.of("Adventure")));
        assertThat(CardTypes.subtypesByType("Instant // Sorcery")).isEmpty();
        assertThat(CardTypes.subtypesByType(null)).isEmpty();
    }
}
