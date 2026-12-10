import { useEffect, useRef } from 'react';
import Highcharts from 'highcharts';

const BAR_COLOR = '#5c9b78';
const SELECTED_COLOR = '#174b38';
const DIMMED_COLOR = '#c4d6cb';

// Column chart of how many cards sit at each mana value. Clicking a bar toggles
// that mana value in `selected`; while any bar is selected the others dim.
export function ManaCurveChart({ curve, selected, onToggle, emptyText = 'No cards to chart' }) {
  const chartElement = useRef(null);

  useEffect(() => {
    if (!chartElement.current || !curve.length) return undefined;
    const anySelected = selected.size > 0;
    const chart = Highcharts.chart(chartElement.current, {
      chart: {
        type: 'column', backgroundColor: 'transparent', height: 260,
        style: { fontFamily: 'Inter, ui-sans-serif, system-ui, sans-serif' },
      },
      title: { text: undefined },
      credits: { enabled: false },
      accessibility: { enabled: false },
      legend: { enabled: false },
      xAxis: {
        categories: curve.map((bar) => bar.manaValue),
        title: { text: 'Mana value', style: { color: '#52605a' } },
        labels: { style: { color: '#52605a' } },
        lineColor: '#d8d8ce', tickLength: 0,
      },
      yAxis: {
        title: { text: undefined }, allowDecimals: false,
        gridLineColor: '#ebebe3', labels: { style: { color: '#8b948f' } },
      },
      tooltip: {
        headerFormat: '', pointFormat: 'Mana value {point.category}: <b>{point.y}</b> cards',
        backgroundColor: '#15231f', borderWidth: 0, borderRadius: 10,
        style: { color: '#f8f5ec' },
      },
      plotOptions: {
        column: {
          cursor: 'pointer', borderRadius: 4, borderWidth: 0, groupPadding: 0.08, pointPadding: 0.04,
          dataLabels: { enabled: true, style: { color: '#52605a', fontWeight: '600', textOutline: 'none' },
            formatter() { return this.y || ''; } },
          point: { events: { click() { onToggle(this.category); } } },
        },
      },
      series: [{
        name: 'Cards',
        data: curve.map((bar) => {
          const isSelected = selected.has(bar.manaValue);
          return {
            y: bar.count,
            color: isSelected ? SELECTED_COLOR : anySelected ? DIMMED_COLOR : BAR_COLOR,
          };
        }),
      }],
    });
    return () => chart.destroy();
  }, [curve, selected, onToggle]);

  if (!curve.length) return <div className="chart-empty deck-chart-empty">{emptyText}</div>;
  return <div ref={chartElement} aria-label="Mana curve bar chart" />;
}
