import type { StructuralDiffItem } from "../api/types";
import { SeverityBadge } from "./SeverityBadge";

export interface JsonSchemaDiffViewProps {
  changes: StructuralDiffItem[];
  caption?: string;
}

export function JsonSchemaDiffView({
  changes,
  caption = "Value-free structural schema diff",
}: JsonSchemaDiffViewProps) {
  if (changes.length === 0) {
    return (
      <p className="rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-4 py-3 text-sm text-[var(--pg-text-secondary)]">
        No structural field changes recorded for this event.
      </p>
    );
  }

  return (
    <div className="pg-surface overflow-x-auto rounded-xl border border-[var(--pg-hairline)] bg-[var(--pg-card)]">
      <table className="w-full border-collapse text-left text-sm">
        <caption className="sr-only">{caption}</caption>
        <thead className="border-b border-[var(--pg-hairline)] bg-[var(--pg-raised)] text-xs font-medium text-[var(--pg-text-secondary)]">
          <tr>
            <th scope="col" className="px-4 py-2.5">
              JSON path
            </th>
            <th scope="col" className="px-4 py-2.5">
              Change
            </th>
            <th scope="col" className="px-4 py-2.5">
              Expected
            </th>
            <th scope="col" className="px-4 py-2.5">
              Observed
            </th>
            <th scope="col" className="px-4 py-2.5">
              Severity
            </th>
          </tr>
        </thead>
        <tbody className="divide-y divide-[var(--pg-hairline)]">
          {changes.map((item) => (
            <tr key={`${item.path}:${item.changeType}`} className="hover:bg-[var(--pg-raised)]/50">
              <td className="px-4 py-3 font-mono text-xs text-[var(--pg-text)]">{item.path}</td>
              <td className="px-4 py-3 font-mono text-xs text-[var(--pg-text-secondary)]">
                {item.changeType}
              </td>
              <td className="px-4 py-3 font-mono text-xs text-[var(--pg-text-secondary)]">
                {item.expectedType}
              </td>
              <td className="px-4 py-3 font-mono text-xs text-[var(--pg-text)]">
                {item.actualType}
              </td>
              <td className="px-4 py-3">
                <SeverityBadge severity={item.severity} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
