export const BRACKET_SOURCE_URL = 'https://magic.wizards.com/en/formats/commander';

// Short summaries of Wizards' Commander Brackets (beta), last checked December 2026.
// The latest change to the brackets found then was the February 2026 update.
export const BRACKETS = [
  {
    number: 1,
    name: 'Exhibition',
    philosophy: 'A theme, goal or idea matters more than power. Win conditions are highly thematic or deliberately weak, and the game is a chance to show off what you built.',
    turns: 'At least 9 turns',
    gameChangers: 'None',
    combos: 'No intentional two-card infinite combos',
    extraTurns: 'No extra-turn cards',
    landDenial: 'None',
  },
  {
    number: 2,
    name: 'Core',
    philosophy: 'Unoptimized and straightforward, with some cards chosen for fun. Wins build up gradually in plain sight and can be disrupted, and play is low pressure and social.',
    turns: 'At least 8 turns',
    gameChangers: 'None',
    combos: 'No intentional two-card infinite combos',
    extraTurns: 'Few, and not chained or looped',
    landDenial: 'None',
  },
  {
    number: 3,
    name: 'Upgraded',
    philosophy: 'Powered up with strong synergy and card quality, and able to disrupt opponents. A deck can win in one big turn from resources it has built up.',
    turns: 'At least 6 turns',
    gameChangers: 'Up to 3',
    combos: 'None cheaply in about the first six turns',
    extraTurns: 'Few, and not chained or looped',
    landDenial: 'None',
  },
  {
    number: 4,
    name: 'Optimized',
    philosophy: 'Lethal, consistent and fast, with huge threats and efficient disruption, but not built around the cEDH metagame.',
    turns: 'At least 4 turns',
    gameChangers: 'Unlimited',
    combos: 'No limit',
    extraTurns: 'No limit',
    landDenial: 'No limit',
  },
  {
    number: 5,
    name: 'cEDH',
    philosophy: 'Meticulously built for the cEDH metagame. Play is intricate with razor-thin margins, and players prioritize winning over everything else.',
    turns: 'Could end on any turn',
    gameChangers: 'Unlimited',
    combos: 'No limit',
    extraTurns: 'No limit',
    landDenial: 'No limit',
  },
];

export function bracketLabel(number) {
  const bracket = BRACKETS.find((candidate) => candidate.number === number);
  return bracket ? `Bracket ${bracket.number}: ${bracket.name}` : null;
}
