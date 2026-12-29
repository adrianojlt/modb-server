const VARIANT_CLASSES = {
  primary: 'border-accent bg-accent text-on-accent hover:bg-accent-hover active:bg-accent-active',
  secondary: 'border-border bg-canvas text-text hover:border-border-strong',
  danger: 'border-danger/40 bg-danger/10 text-danger hover:bg-danger/20',
}

export default function DialogButton({ variant = 'secondary', type = 'button', ...props }) {
  return (
    <button
      type={type}
      className={`cursor-pointer rounded-xl border px-4 py-2.5 text-sm font-semibold transition-colors aria-disabled:cursor-not-allowed aria-disabled:opacity-60 disabled:cursor-not-allowed disabled:opacity-60 ${VARIANT_CLASSES[variant]}`}
      {...props}
    />
  )
}
