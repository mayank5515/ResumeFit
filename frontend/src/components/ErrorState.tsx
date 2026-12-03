import { errorMessage } from '../lib/errors'
import { Alert } from './Alert'

export function ErrorState({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  return (
    <Alert
      action={
        onRetry && (
          <button type="button" onClick={onRetry} className="shrink-0 rounded px-2 py-0.5 font-medium underline-offset-2 hover:underline">
            Retry
          </button>
        )
      }
    >
      {errorMessage(error)}
    </Alert>
  )
}
