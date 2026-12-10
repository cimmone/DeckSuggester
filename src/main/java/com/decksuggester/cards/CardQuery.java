package com.decksuggester.cards;

import com.decksuggester.InvalidRequestException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A card search written in Lucene's query syntax, with Scryfall's field names.
 *
 * <ul>
 *   <li>A bare word or {@code "quoted phrase"} must appear in the card's name.</li>
 *   <li>{@code o:word} or {@code o:"phrase"} (also {@code oracle:}) must appear in
 *       its rules text; {@code o:(draw OR discard)} applies the field to a group.</li>
 *   <li>Terms are all required (MUST) unless joined with {@code OR} or {@code ||};
 *       {@code AND}, {@code &&} and a leading {@code +} say so explicitly.</li>
 *   <li>{@code -term}, {@code !term} and {@code NOT term} exclude matches.</li>
 *   <li>Parentheses group; NOT binds tightest, then AND, then OR.</li>
 *   <li>A backslash escapes the next character, as in {@code Protection\:}.</li>
 * </ul>
 *
 * Matching ignores case and finds the text anywhere, as Scryfall does, so
 * {@code o:draw} matches "draws". An empty query matches every card.
 */
public final class CardQuery {

    /** What a query can search: a card's name and rules text, in lower case. */
    public interface Searchable {
        String lowerName();

        String lowerOracleText();
    }

    enum Field { NAME, ORACLE }

    private static final Map<String, Field> FIELDS = Map.of(
            "name", Field.NAME, "o", Field.ORACLE, "oracle", Field.ORACLE);

    private sealed interface Node permits Term, And, Or, Not {
        boolean matches(Searchable card);
    }

    private record Term(Field field, String value) implements Node {
        public boolean matches(Searchable card) {
            String text = field == Field.NAME ? card.lowerName() : card.lowerOracleText();
            return text != null && text.contains(value);
        }
    }

    private record And(List<Node> clauses) implements Node {
        public boolean matches(Searchable card) {
            return clauses.stream().allMatch(clause -> clause.matches(card));
        }
    }

    private record Or(List<Node> clauses) implements Node {
        public boolean matches(Searchable card) {
            return clauses.stream().anyMatch(clause -> clause.matches(card));
        }
    }

    private record Not(Node clause) implements Node {
        public boolean matches(Searchable card) {
            return !clause.matches(card);
        }
    }

    private static final CardQuery EVERYTHING = new CardQuery(null);

    private final Node root;

    private CardQuery(Node root) {
        this.root = root;
    }

    /**
     * Parses a query.
     *
     * @throws InvalidRequestException naming what is wrong, when it isn't valid
     */
    public static CardQuery parse(String query) {
        if (query == null || query.isBlank()) {
            return EVERYTHING;
        }
        return new CardQuery(new Parser(tokenize(query)).parseQuery());
    }

    public boolean matches(Searchable card) {
        return root == null || root.matches(card);
    }

    public boolean isEmpty() {
        return root == null;
    }

    // --- Tokenizing ------------------------------------------------------------

    private enum Kind { LPAREN, RPAREN, AND, OR, NOT, MUST, FIELD, TERM, END }

    private record Token(Kind kind, String text) {
        String describe() {
            return switch (kind) {
                case END -> "the end of the search";
                case FIELD -> "'" + text + ":'";
                default -> "'" + text + "'";
            };
        }
    }

    private static List<Token> tokenize(String query) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int length = query.length();
        while (i < length) {
            char c = query.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '(') {
                tokens.add(new Token(Kind.LPAREN, "("));
                i++;
            } else if (c == ')') {
                tokens.add(new Token(Kind.RPAREN, ")"));
                i++;
            } else if (query.startsWith("&&", i)) {
                tokens.add(new Token(Kind.AND, "&&"));
                i += 2;
            } else if (query.startsWith("||", i)) {
                tokens.add(new Token(Kind.OR, "||"));
                i += 2;
            } else if ((c == '-' || c == '!' || c == '+') && startsClause(query, i + 1)) {
                tokens.add(new Token(c == '+' ? Kind.MUST : Kind.NOT, String.valueOf(c)));
                i++;
            } else if (c == '"') {
                StringBuilder phrase = new StringBuilder();
                i++;
                while (i < length && query.charAt(i) != '"') {
                    if (query.charAt(i) == '\\' && i + 1 < length) {
                        i++;
                    }
                    phrase.append(query.charAt(i++));
                }
                if (i >= length) {
                    throw new InvalidRequestException("Search: a quoted phrase is missing its closing quote");
                }
                i++;
                tokens.add(new Token(Kind.TERM, phrase.toString()));
            } else {
                int fieldEnd = i;
                while (fieldEnd < length && Character.isLetter(query.charAt(fieldEnd))) {
                    fieldEnd++;
                }
                if (fieldEnd > i && fieldEnd < length && query.charAt(fieldEnd) == ':') {
                    tokens.add(new Token(Kind.FIELD, query.substring(i, fieldEnd)));
                    i = fieldEnd + 1;
                    continue;
                }
                StringBuilder word = new StringBuilder();
                while (i < length) {
                    char next = query.charAt(i);
                    if (Character.isWhitespace(next) || next == '(' || next == ')' || next == '"') {
                        break;
                    }
                    if (next == '\\' && i + 1 < length) {
                        i++;
                        next = query.charAt(i);
                    }
                    word.append(next);
                    i++;
                }
                String text = word.toString();
                tokens.add(switch (text) {
                    case "AND" -> new Token(Kind.AND, text);
                    case "OR" -> new Token(Kind.OR, text);
                    case "NOT" -> new Token(Kind.NOT, text);
                    default -> new Token(Kind.TERM, text);
                });
            }
        }
        tokens.add(new Token(Kind.END, ""));
        return tokens;
    }

    /** A prefix operator only counts when something follows it directly, so "a - b" keeps its dash. */
    private static boolean startsClause(String query, int index) {
        return index < query.length() && !Character.isWhitespace(query.charAt(index))
                && query.charAt(index) != ')';
    }

    // --- Parsing ---------------------------------------------------------------

    private static final class Parser {

        private final List<Token> tokens;
        private int position;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        Node parseQuery() {
            Node query = parseOr(Field.NAME);
            if (peek().kind() != Kind.END) {
                throw error("Search: unexpected " + peek().describe());
            }
            return query;
        }

        private Node parseOr(Field field) {
            List<Node> clauses = new ArrayList<>(List.of(parseAnd(field)));
            while (peek().kind() == Kind.OR) {
                position++;
                clauses.add(parseAnd(field));
            }
            return clauses.size() == 1 ? clauses.getFirst() : new Or(List.copyOf(clauses));
        }

        // Clauses side by side are all required: the default operator is MUST.
        private Node parseAnd(Field field) {
            List<Node> clauses = new ArrayList<>();
            while (true) {
                Kind kind = peek().kind();
                if (kind == Kind.END || kind == Kind.RPAREN || kind == Kind.OR) {
                    break;
                }
                if (kind == Kind.AND) {
                    if (clauses.isEmpty()) {
                        throw error("Search: 'AND' needs a term before it");
                    }
                    position++;
                    requireClauseAfter("AND");
                }
                clauses.add(parseClause(field));
            }
            if (clauses.isEmpty()) {
                throw error("Search: expected a search term before " + peek().describe());
            }
            return clauses.size() == 1 ? clauses.getFirst() : new And(List.copyOf(clauses));
        }

        private Node parseClause(Field field) {
            Token token = peek();
            if (token.kind() == Kind.NOT) {
                position++;
                requireClauseAfter(token.text());
                return new Not(parseClause(field));
            }
            if (token.kind() == Kind.MUST) {
                position++;
                return parseClause(field);
            }
            return parsePrimary(field);
        }

        private Node parsePrimary(Field field) {
            Token token = next();
            return switch (token.kind()) {
                case TERM -> term(field, token.text());
                case LPAREN -> group(field);
                case FIELD -> {
                    Field named = FIELDS.get(token.text().toLowerCase(Locale.ROOT));
                    if (named == null) {
                        throw error("Search: unknown field '" + token.text() + ":'. Try o: for rules text");
                    }
                    Token value = next();
                    if (value.kind() == Kind.TERM) {
                        yield term(named, value.text());
                    }
                    if (value.kind() == Kind.LPAREN) {
                        yield group(named);
                    }
                    throw error("Search: expected a value after " + token.describe());
                }
                default -> throw error("Search: unexpected " + token.describe());
            };
        }

        private Node group(Field field) {
            Node inner = parseOr(field);
            if (next().kind() != Kind.RPAREN) {
                throw error("Search: a '(' is missing its ')'");
            }
            return inner;
        }

        private static Node term(Field field, String value) {
            return new Term(field, value.toLowerCase(Locale.ROOT));
        }

        private void requireClauseAfter(String operator) {
            Kind kind = peek().kind();
            if (kind == Kind.END || kind == Kind.RPAREN || kind == Kind.OR || kind == Kind.AND) {
                throw error("Search: '" + operator + "' needs a term after it");
            }
        }

        private Token peek() {
            return tokens.get(position);
        }

        private Token next() {
            return tokens.get(position++);
        }

        private static InvalidRequestException error(String message) {
            return new InvalidRequestException(message);
        }
    }
}
