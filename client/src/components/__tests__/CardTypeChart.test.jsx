import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import Highcharts from 'highcharts';
import { CardTypeChart } from '../CardTypeChart';
import { CARD_TYPE_COLORS } from '../../lib/cardTypeBreakdown';

vi.mock('highcharts', () => ({ default: { chart: vi.fn(() => ({ destroy: vi.fn() })) } }));

const breakdown = [{ type: 'Creature', count: 30 }, { type: 'Land', count: 36 }];

describe('CardTypeChart', () => {
  it('draws a slice per type in its own colour, fading unselected types', () => {
    render(<CardTypeChart breakdown={breakdown} selected={new Set(['Land'])} onToggle={() => {}} />);
    const [creature, land] = Highcharts.chart.mock.calls.at(-1)[1].series[0].data;
    expect(land).toMatchObject({ name: 'Land', y: 36, color: CARD_TYPE_COLORS.Land });
    expect(creature.color).not.toBe(CARD_TYPE_COLORS.Creature);
  });

  it('toggles a type from its slice or its legend entry', () => {
    const onToggle = vi.fn();
    render(<CardTypeChart breakdown={breakdown} selected={new Set()} onToggle={onToggle} />);
    const options = Highcharts.chart.mock.calls.at(-1)[1];
    options.plotOptions.pie.point.events.click.call({ name: 'Creature' });
    const event = { legendItem: { name: 'Land' }, preventDefault: vi.fn() };
    options.legend.events.itemClick(event);
    expect(onToggle.mock.calls).toEqual([['Creature'], ['Land']]);
    expect(event.preventDefault).toHaveBeenCalled();
  });

  it('says so when there is nothing to chart', () => {
    render(<CardTypeChart breakdown={[]} selected={new Set()} onToggle={() => {}} />);
    expect(screen.getByText('No cards to chart')).toBeInTheDocument();
  });
});
