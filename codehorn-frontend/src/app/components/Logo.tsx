/** The CodeHorn mark: a horn on the brand yellow. */
export const LogoMark = ({ size = 30 }: { size?: number }) => (
  <span
    className="inline-flex items-center justify-center rounded-lg bg-brand text-brand-ink shadow-[0_6px_18px_-8px_var(--color-brand)]"
    style={{ width: size, height: size }}
    aria-hidden
  >
    <svg viewBox="0 0 24 24" width={size * 0.62} height={size * 0.62} fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
      <path d="M3 9l11-4v14L3 15z" />
      <path d="M14 8.5c3 .5 5 1.8 6 3.5-1 1.7-3 3-6 3.5" />
      <path d="M6 15l1.2 4.5" />
    </svg>
  </span>
);

export const Wordmark = () => (
  <span className="hidden sm:inline font-extrabold tracking-tight text-[17px] text-zinc-100">
    Code<span className="text-accent">Horn</span>
  </span>
);
