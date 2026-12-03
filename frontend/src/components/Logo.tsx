export function Logo({ className = '' }: { className?: string }) {
  return (
    <span className={`inline-flex items-center gap-2 font-semibold ${className}`}>
      <svg viewBox="0 0 32 32" className="h-6 w-6" aria-hidden="true">
        <circle cx="16" cy="16" r="13" fill="none" stroke="currentColor" strokeWidth="3" className="text-indigo-500" />
        <circle cx="16" cy="16" r="5.5" className="fill-indigo-500" />
      </svg>
      ResumeFit
    </span>
  )
}
