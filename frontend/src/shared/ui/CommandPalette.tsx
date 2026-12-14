import { useEffect, useMemo, useState } from "react";
import { Command, Search } from "lucide-react";
import { useNavigate } from "react-router";
import { useMonitorsList } from "../../features/monitors/useMonitors";

function cycleTheme(): void {
  const cur = localStorage.getItem("pg-color-scheme") || "system";
  const next = cur === "dark" ? "light" : cur === "light" ? "system" : "dark";
  localStorage.setItem("pg-color-scheme", next);
  const meta = document.querySelector('meta[name="color-scheme"]');
  if (meta) meta.setAttribute("content", next === "system" ? "light dark" : next);
}

interface PaletteItem {
  id: string;
  label: string;
  hint: string;
  run: () => void;
}

export function CommandPalette() {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState("");
  const navigate = useNavigate();
  const { data: monitors = [] } = useMonitorsList();

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        setOpen((v) => !v);
        setQuery("");
      } else if (e.key === "Escape") {
        setOpen(false);
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);

  const items = useMemo<PaletteItem[]>(() => {
    const go = (to: string) => () => {
      navigate(to);
      setOpen(false);
    };
    const nav: PaletteItem[] = [
      { id: "nav-monitors", label: "Go to Monitors", hint: "/monitors", run: go("/monitors") },
      { id: "nav-incidents", label: "Go to Incidents", hint: "/incidents", run: go("/incidents") },
      { id: "nav-alerts", label: "Go to Alert Channels", hint: "/alerts", run: go("/alerts") },
      { id: "nav-chaos", label: "Go to Chaos Simulator", hint: "/chaos", run: go("/chaos") },
      { id: "nav-assistant", label: "Go to AI Assistant", hint: "/assistant", run: go("/assistant") },
      { id: "nav-settings", label: "Go to Settings & Team", hint: "/settings", run: go("/settings") },
      {
        id: "act-theme",
        label: "Cycle color theme (System / Light / Dark)",
        hint: "Action",
        run: () => {
          cycleTheme();
          setOpen(false);
        },
      },
    ];
    const monItems: PaletteItem[] = monitors.slice(0, 12).map((m) => ({
      id: `mon-${m.id}`,
      label: `Monitor: ${m.name}`,
      hint: m.healthState,
      run: go(`/monitors/${m.id}`),
    }));
    const q = query.trim().toLowerCase();
    return [...nav, ...monItems].filter((it) => !q || it.label.toLowerCase().includes(q) || it.hint.toLowerCase().includes(q));
  }, [monitors, navigate, query]);

  if (!open) {
    return (
      <button
        type="button"
        onClick={() => {
          setOpen(true);
          setQuery("");
        }}
        className="hidden min-h-9 items-center gap-2 rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-card)] px-2.5 text-xs text-[var(--pg-text-muted)] hover:border-[var(--pg-border-strong)] hover:text-[var(--pg-text)] sm:inline-flex"
      >
        <Command className="h-3.5 w-3.5" strokeWidth={1.5} aria-hidden="true" />
        <span>Quick jump</span>
        <kbd className="rounded bg-[var(--pg-raised)] px-1.5 py-0.5 font-mono text-[10px]">Ctrl K</kbd>
      </button>
    );
  }

  return (
    <div className="fixed inset-0 z-50 flex items-start justify-center bg-black/60 p-4 pt-20" role="dialog" aria-modal="true" aria-label="Command palette">
      <div className="w-full max-w-lg overflow-hidden rounded-2xl border border-[var(--pg-hairline)] bg-[var(--pg-card)] shadow-2xl">
        <div className="flex items-center gap-2 border-b border-[var(--pg-hairline)] px-4 py-3">
          <Search className="h-4 w-4 text-[var(--pg-text-muted)]" strokeWidth={1.5} aria-hidden="true" />
          <input
            autoFocus
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to page, monitor, or action..."
            className="w-full bg-transparent text-sm text-[var(--pg-text)] outline-none placeholder:text-[var(--pg-text-muted)]"
          />
          <button type="button" onClick={() => setOpen(false)} className="text-xs text-[var(--pg-text-muted)] hover:text-[var(--pg-text)]">Esc</button>
        </div>
        <ul className="max-h-72 overflow-y-auto divide-y divide-[var(--pg-hairline)]">
          {items.length === 0 ? (
            <li className="px-4 py-6 text-center text-xs text-[var(--pg-text-muted)]">No matching commands</li>
          ) : (
            items.map((item) => (
              <li key={item.id}>
                <button
                  type="button"
                  onClick={item.run}
                  className="flex w-full items-center justify-between px-4 py-2.5 text-left text-sm hover:bg-[var(--pg-raised)]"
                >
                  <span className="text-[var(--pg-text)]">
                    {item.label}
                  </span>
                  <span className="font-mono text-[11px] text-[var(--pg-text-muted)]">{item.hint}</span>
                </button>
              </li>
            ))
          )}
        </ul>
      </div>
    </div>
  );
}
