import { PolarAngleAxis, RadialBar, RadialBarChart } from 'recharts'
import { formatScore, scoreTone, toneClasses } from '../lib/format'

/** Half-donut 0-100 gauge colored by score band. */
export function ScoreGauge({ score }: { score: number }) {
  const tone = toneClasses[scoreTone(score)]
  return (
    <div className="relative mx-auto h-32 w-56" role="img" aria-label={`Fit score ${formatScore(score)} out of 100, ${tone.label.toLowerCase()}`}>
      <RadialBarChart
        width={224}
        height={224}
        cx={112}
        cy={112}
        innerRadius={78}
        outerRadius={100}
        startAngle={180}
        endAngle={0}
        data={[{ value: score, fill: tone.hex }]}
        barSize={20}
      >
        <PolarAngleAxis type="number" domain={[0, 100]} tick={false} axisLine={false} />
        <RadialBar dataKey="value" cornerRadius={10} background={{ fill: '#e2e8f0' }} isAnimationActive={false} />
      </RadialBarChart>
      <div className="absolute inset-x-0 top-14 text-center" aria-hidden="true">
        <div className="text-4xl font-semibold text-slate-900">{formatScore(score)}</div>
        <div className={`text-xs font-medium ${tone.text}`}>{tone.label}</div>
      </div>
    </div>
  )
}
