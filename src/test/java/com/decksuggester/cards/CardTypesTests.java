package com.decksuggester.cards;

import org.junit.jupiter.api.Test;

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
}
