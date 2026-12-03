import { useEffect, useState } from 'react'

/**
 * While `active`, steps through `messages` every `intervalMs` and stays on the last one.
 * Used for long AI calls, so the user sees progress instead of a frozen spinner.
 */
export function useStagedMessage(active: boolean, messages: string[], intervalMs = 4000): string {
  const [index, setIndex] = useState(0)
  const [wasActive, setWasActive] = useState(active)

  // Restart from the first message each time it becomes active (state adjusted during render, not in an effect).
  if (active !== wasActive) {
    setWasActive(active)
    if (active) setIndex(0)
  }

  useEffect(() => {
    if (!active) return
    const id = window.setInterval(() => setIndex((i) => Math.min(i + 1, messages.length - 1)), intervalMs)
    return () => window.clearInterval(id)
  }, [active, intervalMs, messages.length])

  return messages[Math.min(index, messages.length - 1)]
}
