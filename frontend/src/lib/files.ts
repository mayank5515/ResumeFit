import { ACCEPTED_EXTENSIONS, MAX_UPLOAD_BYTES } from '../api/resumes'

/** Checks extension and size in the browser too, so obvious mistakes never reach the server. */
export function validateResumeFile(file: File): string | null {
  const name = file.name.toLowerCase()
  if (!ACCEPTED_EXTENSIONS.some((ext) => name.endsWith(ext))) return 'Choose a PDF or DOCX file.'
  if (file.size > MAX_UPLOAD_BYTES) return 'That file is larger than 5 MB.'
  if (file.size === 0) return 'That file is empty.'
  return null
}
