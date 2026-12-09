import { describe, expect, it } from 'vitest'
import { validateResumeFile } from '../files'

const file = (name: string, size: number) => new File([new Uint8Array(size)], name)

describe('validateResumeFile', () => {
  it('accepts PDF and DOCX up to 5 MB (any case)', () => {
    expect(validateResumeFile(file('cv.pdf', 1000))).toBeNull()
    expect(validateResumeFile(file('CV.DOCX', 1000))).toBeNull()
    expect(validateResumeFile(file('cv.pdf', 5 * 1024 * 1024))).toBeNull()
  })

  it('rejects other types, oversized and empty files', () => {
    expect(validateResumeFile(file('cv.txt', 10))).toBe('Choose a PDF or DOCX file.')
    expect(validateResumeFile(file('cv.doc', 10))).toBe('Choose a PDF or DOCX file.')
    expect(validateResumeFile(file('cv.pdf', 5 * 1024 * 1024 + 1))).toBe('That file is larger than 5 MB.')
    expect(validateResumeFile(file('cv.pdf', 0))).toBe('That file is empty.')
  })
})
