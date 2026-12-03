import { useId, useRef, useState, type DragEvent, type KeyboardEvent } from 'react'
import { validateResumeFile } from '../lib/files'

interface Props {
  onFile: (file: File) => void
  disabled?: boolean
  busyLabel?: string
}

export function FileDropzone({ onFile, disabled = false, busyLabel }: Props) {
  const inputRef = useRef<HTMLInputElement>(null)
  const hintId = useId()
  const [dragging, setDragging] = useState(false)
  const [error, setError] = useState<string | null>(null)

  function pick(file: File | undefined) {
    if (!file || disabled) return
    const problem = validateResumeFile(file)
    setError(problem)
    if (!problem) onFile(file)
  }

  function onDrop(e: DragEvent) {
    e.preventDefault()
    setDragging(false)
    pick(e.dataTransfer.files[0])
  }

  function onKeyDown(e: KeyboardEvent) {
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault()
      inputRef.current?.click()
    }
  }

  return (
    <div>
      <div
        role="button"
        tabIndex={disabled ? -1 : 0}
        aria-disabled={disabled}
        aria-describedby={hintId}
        onClick={() => !disabled && inputRef.current?.click()}
        onKeyDown={onKeyDown}
        onDragOver={(e) => {
          e.preventDefault()
          if (!disabled) setDragging(true)
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={onDrop}
        className={`flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-6 py-10 text-center transition-colors ${
          disabled ? 'cursor-wait border-slate-200 bg-slate-50' : dragging ? 'border-indigo-500 bg-indigo-50' : 'border-indigo-300 bg-indigo-50/40 hover:bg-indigo-50'
        }`}
      >
        <svg viewBox="0 0 24 24" className="mb-2 h-8 w-8 text-indigo-500" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
          <path d="M12 16V4m0 0-4 4m4-4 4 4M4 16v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
        {busyLabel ? (
          <p className="font-medium text-slate-700" role="status">{busyLabel}</p>
        ) : (
          <>
            <p className="font-medium text-slate-800">Drop a PDF or DOCX here</p>
            <p id={hintId} className="text-sm text-slate-500">
              or <span className="text-indigo-600">browse files</span> · max 5 MB
            </p>
          </>
        )}
        <input
          ref={inputRef}
          type="file"
          accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
          className="sr-only"
          tabIndex={-1}
          onChange={(e) => {
            pick(e.target.files?.[0])
            e.target.value = ''
          }}
        />
      </div>
      {error && <p className="mt-2 text-sm text-rose-600" role="alert">{error}</p>}
    </div>
  )
}
