import { describe, expect, it } from 'vitest';
import { cardTypesAcrossFaces } from '../cardFormatting';
import { breakdownFromCounts, cardTypeBreakdown, filterByCardTypes } from '../cardTypeBreakdown';

const cards = [
  { name: 'Carnival // Carnage', typeLine: 'Instant // Sorcery', quantity: 1 },
  { name: 'Bonecrusher Giant', typeLine: 'Creature — Giant // Instant — Adventure', quantity: 1 },
  { name: 'Forest', typeLine: 'Basic Snow Land — Forest', quantity: 8 },
  { name: 'Sol Ring', typeLine: 'Artifact', quantity: 1 },
  { name: 'Ornithopter', typeLine: 'Artifact Creature — Thopter', quantity: 2 },
  { name: 'Maybe', typeLine: 'Enchantment', quantity: 1, includedInDeck: false },
];

describe('cardTypesAcrossFaces', () => {
  it('collects only card types, from every face', () => {
    expect(cardTypesAcrossFaces(cards[0])).toEqual(['Instant', 'Sorcery']);
    expect(cardTypesAcrossFaces({ typeLine: 'Legendary Snow Creature — Elf // Land' }))
      .toEqual(['Creature', 'Land']);
    expect(cardTypesAcrossFaces({ typeLine: 'Kindred Instant — Elf' })).toEqual(['Kindred', 'Instant']);
    expect(cardTypesAcrossFaces({ typeLine: 'Creature // Creature' })).toEqual(['Creature']);
    expect(cardTypesAcrossFaces({})).toEqual(['Unknown']);
  });
});

describe('cardTypeBreakdown', () => {
  it('counts copies towards every type a card has, in palette order', () => {
    expect(cardTypeBreakdown(cards)).toEqual([
      { type: 'Creature', count: 3 }, { type: 'Instant', count: 2 }, { type: 'Sorcery', count: 1 },
      { type: 'Artifact', count: 3 }, { type: 'Land', count: 8 },
    ]);
  });
});

describe('filterByCardTypes', () => {
  it('keeps cards with any selected type', () => {
    expect(filterByCardTypes(cards, new Set())).toBe(cards);
    expect(filterByCardTypes(cards, new Set(['Sorcery', 'Artifact'])).map((card) => card.name))
      .toEqual(['Carnival // Carnage', 'Sol Ring', 'Ornithopter']);
  });
});

describe('breakdownFromCounts', () => {
  it('orders counted types by palette slot and drops empty ones', () => {
    expect(breakdownFromCounts({ Land: 3, Creature: 9, Instant: 0, Scheme: 1 })).toEqual([
      { type: 'Creature', count: 9 }, { type: 'Land', count: 3 }, { type: 'Scheme', count: 1 },
    ]);
  });
});
