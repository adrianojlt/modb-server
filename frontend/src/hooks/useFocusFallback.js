import { useLayoutEffect, useRef } from 'react'

/**
 * Moves the focus to `fallbackRef` when the focused element goes away, such as a title that leaves its list.
 * The answer goes in the element around everything that can go away.
 */
export function useFocusFallback(fallbackRef) {
  const focusedRef = useRef(null)

  // Without dependencies: any render can take the focused element away. React sends no blur event for that.
  useLayoutEffect(() => {
    if (focusedRef.current && !focusedRef.current.isConnected) {
      focusedRef.current = null
      fallbackRef.current?.focus({ preventScroll: true })
    }
  })

  return {
    // A dialog inside the page looks after its own focus.
    onFocus: (event) => {
      event.stopPropagation()
      focusedRef.current = event.target
    },
    onBlur: (event) => {
      event.stopPropagation()
      focusedRef.current = null
    },
  }
}
