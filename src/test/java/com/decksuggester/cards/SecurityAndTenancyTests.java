package com.decksuggester.cards;

import com.decksuggester.auth.UserIdentity;
import com.decksuggester.decks.Deck;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.crypto.password.Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256;

class SecurityAndTenancyTests {

    @Test
    void passwordHashesAreOneWayRandomlySaltedAndUseTheConfiguredPepper() {
        PasswordEncoder firstPepper = new Pbkdf2PasswordEncoder("first-pepper", 16, 1_000,
                PBKDF2WithHmacSHA256);
        PasswordEncoder otherPepper = new Pbkdf2PasswordEncoder("other-pepper", 16, 1_000,
                PBKDF2WithHmacSHA256);

        String firstHash = firstPepper.encode("a sufficiently long password");
        String secondHash = firstPepper.encode("a sufficiently long password");

        assertThat(firstHash).isNotEqualTo("a sufficiently long password")
                .isNotEqualTo(secondHash);
        assertThat(firstPepper.matches("a sufficiently long password", firstHash)).isTrue();
        assertThat(otherPepper.matches("a sufficiently long password", firstHash)).isFalse();
    }

    @Test
    void deckIdsAndOwnershipAreIsolatedByAccountEvenWhenTheSourceIdMatches() {
        UserIdentity alice = new UserIdentity("account-a", "alice", "alice-library");
        UserIdentity bob = new UserIdentity("account-b", "bob", "bob-library");

        Deck aliceDeck = deck(alice);
        Deck bobDeck = deck(bob);

        assertThat(aliceDeck.getId()).isNotEqualTo(bobDeck.getId());
        assertThat(aliceDeck.getOwnerId()).isEqualTo("account-a");
        assertThat(aliceDeck.getLibraryId()).isEqualTo("alice-library");
    }

    @Test
    void cardImageProxyOnlyAcceptsHttpsScryfallHosts() {
        assertThat(ScryfallImageService.validatedScryfallUri(
                "https://cards.scryfall.io/normal/front/test.jpg").getHost())
                .isEqualTo("cards.scryfall.io");
        assertThatThrownBy(() -> ScryfallImageService.validatedScryfallUri(
                "https://example.com/private.jpg"))
                .isInstanceOf(CardImageNotFoundException.class);
        assertThatThrownBy(() -> ScryfallImageService.validatedScryfallUri(
                "http://cards.scryfall.io/test.jpg"))
                .isInstanceOf(CardImageNotFoundException.class);
    }

    @Test
    void thumbnailsComeFromScryfallsSmallFolderAndStillPassValidation() {
        assertThat(ScryfallImageService.smallVersionOf("https://cards.scryfall.io/normal/front/a/b/x.jpg?1"))
                .isEqualTo("https://cards.scryfall.io/small/front/a/b/x.jpg?1");
        assertThat(ScryfallImageService.smallVersionOf("https://cards.scryfall.io/large/front/normal/x.jpg"))
                .isEqualTo("https://cards.scryfall.io/large/front/normal/x.jpg");
        assertThat(ScryfallImageService.smallVersionOf(null)).isNull();
        // Rewriting never turns a disallowed host into an allowed one.
        assertThatThrownBy(() -> ScryfallImageService.validatedScryfallUri(
                ScryfallImageService.smallVersionOf("https://example.com/normal/x.jpg")))
                .isInstanceOf(CardImageNotFoundException.class);
    }

    private Deck deck(UserIdentity owner) {
        return new Deck(owner, 123, "Test", "", "https://archidekt.com/decks/123/test",
                10, "Root", 10, "Root", Instant.EPOCH, List.of());
    }
}
