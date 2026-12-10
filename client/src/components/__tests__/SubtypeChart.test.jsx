import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import Highcharts from 'highcharts';
import { SubtypeChart } from '../SubtypeChart';
import { NEUTRAL_COLOR, SERIES_PALETTE } from '../../lib/cardTypeBreakdown';

vi.mock('highcharts', () => ({ default: { chart: vi.fn(() => ({ destroy: vi.fn() })) } }));

const slices = Array.from({ length: 10 }, (_, i) => ({ subtype: `Sub${i}`, count: 10 - i }));

describe('SubtypeChart', () => {
  it('colours the eight largest slices and greys the rest', () => {
    render(<SubtypeChart cardType="Creature" onCardTypeChange={() => {}} slices={slices}
      selected={new Set()} onToggle={() => {}} />);
    const data = Highcharts.chart.mock.calls.at(-1)[1].series[0].data;
    expect(data[0]).toMatchObject({ name: 'Sub0', y: 10, color: SERIES_PALETTE[0] });
    expect(data[7].color).toBe(SERIES_PALETTE[7]);
    expect(data[8].color).toBe(NEUTRAL_COLOR);
  });

  it('switches the card type and toggles subtypes from slices', () => {
    const onCardTypeChange = vi.fn();
    const onToggle = vi.fn();
    render(<SubtypeChart cardType="Creature" onCardTypeChange={onCardTypeChange} slices={slices}
      selected={new Set()} onToggle={onToggle} />);

    fireEvent.change(screen.getByLabelText('Subtypes of'), { target: { value: 'Land' } });
    expect(onCardTypeChange).toHaveBeenCalledWith('Land');
    Highcharts.chart.mock.calls.at(-1)[1].plotOptions.pie.point.events.click.call({ name: 'Sub3' });
    expect(onToggle).toHaveBeenCalledWith('Sub3');
  });

  it('keeps the dropdown when there is nothing to chart', () => {
    render(<SubtypeChart cardType="Battle" onCardTypeChange={() => {}} slices={[]}
      selected={new Set()} onToggle={() => {}} />);
    expect(screen.getByLabelText('Subtypes of')).toHaveValue('Battle');
    expect(screen.getByText('No subtypes to chart')).toBeInTheDocument();
  });
});
