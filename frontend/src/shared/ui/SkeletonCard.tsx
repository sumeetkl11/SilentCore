export interface SkeletonCardProps {
  count?: number;
  label?: string;
}

export function SkeletonCard({ count = 3, label = "Loading content..." }: SkeletonCardProps) {
  return (
    <div className="space-y-4">
      <p className="visually-hidden" role="status">
        {label}
      </p>
      <div aria-busy="true" aria-hidden="true" className="grid gap-4">
        {Array.from({ length: count }, (_, idx) => (
          <div
            key={idx}
            className="rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] p-5"
          >
            <div className="motion-safe:animate-pulse space-y-3">
              <div className="h-4 w-1/3 rounded bg-[var(--pg-raised)]" />
              <div className="h-3 w-3/4 rounded bg-[var(--pg-raised)]" />
              <div className="h-3 w-1/2 rounded bg-[var(--pg-raised)]" />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
