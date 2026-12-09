import { describe, expect, it } from 'vitest'
import { formatScore, scoreTone, seniorityLabel, toneClasses } from '../format'

describe('scoreTone', () => {
  it.each([
    [100, 'good'],
    [75, 'good'],
    [74.99, 'fair'],
    [50, 'fair'],
    [49.9, 'poor'],
    [0, 'poor'],
  ])('%s → %s (design doc bands: >=75, 50-74, <50)', (score, tone) => {
    expect(scoreTone(score)).toBe(tone)
  })

  it('every tone has a label and a colour', () => {
    for (const t of Object.values(toneClasses)) {
      expect(t.label).toBeTruthy()
      expect(t.hex).toMatch(/^#[0-9a-f]{6}$/)
    }
  })
})

describe('formatScore', () => {
  it('rounds to a whole number', () => {
    expect(formatScore(51.92)).toBe('52')
    expect(formatScore(51.49)).toBe('51')
  })
})

describe('seniorityLabel', () => {
  it('title-cases levels and hides UNSPECIFIED', () => {
    expect(seniorityLabel('SENIOR')).toBe('Senior')
    expect(seniorityLabel('MID')).toBe('Mid')
    expect(seniorityLabel('UNSPECIFIED')).toBe('')
  })
})
