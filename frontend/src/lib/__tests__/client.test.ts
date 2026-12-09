import { describe, expect, it } from 'vitest'
import { ApiError, fileNameFrom } from '../../api/client'
import { errorMessage } from '../errors'

describe('ApiError', () => {
  it('keeps status, message, field errors and Retry-After', () => {
    const e = new ApiError(
      { status: 400, message: 'Validation failed', fieldErrors: [{ field: 'email', message: 'must be a well-formed email address' }] },
      30,
    )
    expect(e.status).toBe(400)
    expect(e.message).toBe('Validation failed')
    expect(e.fieldMap()).toEqual({ email: 'must be a well-formed email address' })
    expect(e.retryAfterSeconds).toBe(30)
  })

  it('has no field errors by default', () => {
    expect(new ApiError({ status: 500, message: 'x' }).fieldMap()).toEqual({})
  })
})

describe('errorMessage', () => {
  it('uses the server message for API errors and a safe default otherwise', () => {
    expect(errorMessage(new ApiError({ status: 429, message: 'Try again in 3 minutes.' }))).toBe('Try again in 3 minutes.')
    expect(errorMessage(new Error('stack trace detail'))).toBe('Something went wrong. Try again.')
    expect(errorMessage('weird')).toBe('Something went wrong. Try again.')
  })
})

describe('fileNameFrom', () => {
  it('reads the server file name from Content-Disposition', () => {
    expect(fileNameFrom('attachment; filename="alex-morgan-stripe-v1.docx"')).toBe('alex-morgan-stripe-v1.docx')
    expect(fileNameFrom('attachment; filename=resume.pdf')).toBe('resume.pdf')
    expect(fileNameFrom(null)).toBeNull()
    expect(fileNameFrom('inline')).toBeNull()
  })
})
