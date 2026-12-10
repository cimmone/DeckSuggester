package com.decksuggester.cards;

import com.decksuggester.InvalidRequestException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CardQueryTests {

    private record Card(String lowerName, String lowerOracleText) implements CardQuery.Searchable {
        static Card of(String name, String oracleText) {
            return new Card(name.toLowerCase(Locale.ROOT), oracleText.toLowerCase(Locale.ROOT));
        }
    }

    private static final List<Card> CARDS = List.of(
            Card.of("Serra Angel", "Flying, vigilance"),
            Card.of("Divination", "Draw two cards."),
            Card.of("Faithless Looting", "Draw two cards, then discard two cards.\nFlashback {2}{R}"),
            Card.of("Wind Drake", "Flying"),
            Card.of("Circle of Protection: Red", "{1}: The next time a red source would deal damage..."),
            Card.of("Llanowar Elves", "{T}: Add {G}."));

    private static List<String> search(String query) {
        CardQuery parsed = CardQuery.parse(query);
        return CARDS.stream().filter(parsed::matches).map(Card::lowerName).toList();
    }

    @Test
    void matchesEverythingWhenEmpty() {
        assertThat(search("")).hasSize(CARDS.size());
        assertThat(search("   ")).hasSize(CARDS.size());
        assertThat(CardQuery.parse(null).isEmpty()).isTrue();
    }

    @Test
    void matchesBareWordsAnywhereInTheNameIgnoringCase() {
        assertThat(search("ELVES")).containsExactly("llanowar elves");
        assertThat(search("angel serra")).containsExactly("serra angel");
        assertThat(search("\"wind drake\"")).containsExactly("wind drake");
    }

    @Test
    void matchesRulesTextWithO() {
        assertThat(search("o:flying")).containsExactly("serra angel", "wind drake");
        assertThat(search("oracle:\"draw two\"")).containsExactly("divination", "faithless looting");
        assertThat(search("o:draws")).isEmpty();
        assertThat(search("O:Flashback")).containsExactly("faithless looting");
    }

    @Test
    void requiresEveryTermByDefault() {
        assertThat(search("o:draw o:discard")).containsExactly("faithless looting");
        assertThat(search("o:flying angel")).containsExactly("serra angel");
        assertThat(search("+o:draw +o:discard")).containsExactly("faithless looting");
        assertThat(search("o:draw AND o:discard")).containsExactly("faithless looting");
        assertThat(search("o:draw && o:discard")).containsExactly("faithless looting");
    }

    @Test
    void excludesWithMinusBangAndNot() {
        assertThat(search("o:draw -o:discard")).containsExactly("divination");
        assertThat(search("o:draw !o:discard")).containsExactly("divination");
        assertThat(search("o:draw NOT o:discard")).containsExactly("divination");
        assertThat(search("-o:flying -o:draw")).containsExactly("circle of protection: red", "llanowar elves");
    }

    @Test
    void combinesWithOrAndGroups() {
        assertThat(search("angel OR drake")).containsExactly("serra angel", "wind drake");
        assertThat(search("angel || elves")).containsExactly("serra angel", "llanowar elves");
        assertThat(search("o:(vigilance OR discard)")).containsExactly("serra angel", "faithless looting");
        assertThat(search("o:flying (angel OR elves)")).containsExactly("serra angel");
        // AND binds tighter than OR.
        assertThat(search("o:flying drake OR elves")).containsExactly("wind drake", "llanowar elves");
        assertThat(search("-(o:flying OR o:draw) elves")).containsExactly("llanowar elves");
    }

    @Test
    void keepsPunctuationThatIsNotAnOperator() {
        assertThat(search("o:{T}:")).containsExactly("llanowar elves");
        assertThat(search("protection\\: red")).containsExactly("circle of protection: red");
        assertThat(search("\"protection: red\"")).containsExactly("circle of protection: red");
        assertThat(search("o:{1}: - o:red")).isEmpty();
    }

    @Test
    void explainsWhatIsWrong() {
        assertThatThrownBy(() -> CardQuery.parse("t:creature"))
                .isInstanceOf(InvalidRequestException.class).hasMessageContaining("unknown field 't:'");
        assertThatThrownBy(() -> CardQuery.parse("o:")).hasMessageContaining("expected a value after 'o:'");
        assertThatThrownBy(() -> CardQuery.parse("(o:draw")).hasMessageContaining("missing its ')'");
        assertThatThrownBy(() -> CardQuery.parse("o:draw)")).hasMessageContaining("unexpected ')'");
        assertThatThrownBy(() -> CardQuery.parse("\"draw")).hasMessageContaining("closing quote");
        assertThatThrownBy(() -> CardQuery.parse("o:draw OR")).hasMessageContaining("expected a search term");
        assertThatThrownBy(() -> CardQuery.parse("AND o:draw")).hasMessageContaining("needs a term before it");
        assertThatThrownBy(() -> CardQuery.parse("o:draw NOT")).hasMessageContaining("'NOT' needs a term after it");
    }
}
