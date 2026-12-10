import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import Highcharts from 'highcharts';
import { ManaCurveChart } from '../ManaCurveChart';

vi.mock('highcharts', () => ({ default: { chart: vi.fn(() => ({ destroy: vi.fn() })) } }));

const curve = [{ manaValue: '0', count: 1 }, { manaValue: '1', count: 3 }];

describe('ManaCurveChart', () => {
  it('draws a bar per mana value and highlights the selected ones', () => {
    render(<ManaCurveChart curve={curve} selected={new Set(['1'])} onToggle={() => {}} />);
    const options = Highcharts.chart.mock.calls.at(-1)[1];
    expect(options.xAxis.categories).toEqual(['0', '1']);
    const [first, second] = options.series[0].data;
    expect(second.y).toBe(3);
    expect(first.color).not.toBe(second.color);
  });

  it('toggles a mana value when its bar is clicked', () => {
    const onToggle = vi.fn();
    render(<ManaCurveChart curve={curve} selected={new Set()} onToggle={onToggle} />);
    const options = Highcharts.chart.mock.calls.at(-1)[1];
    options.plotOptions.column.point.events.click.call({ category: '1' });
    expect(onToggle).toHaveBeenCalledWith('1');
  });

  it('says so when there is nothing to chart', () => {
    render(<ManaCurveChart curve={[]} selected={new Set()} onToggle={() => {}} />);
    expect(screen.getByText('No cards to chart')).toBeInTheDocument();
  });
});
