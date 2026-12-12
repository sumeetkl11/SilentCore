import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import "./index.css";

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 10_000,
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

const rootEl = document.getElementById("root");
if (!rootEl) {
  throw new Error("Root container #root not found");
}

createRoot(rootEl).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <main className="mx-auto flex min-h-dvh max-w-3xl flex-col justify-center gap-4 px-6 py-12">
        <h1 className="text-2xl font-medium tracking-tight">PulseGuard</h1>
        <p className="text-sm text-[var(--pg-text-secondary)]">
          API uptime, silent structural drift, and 10-minute Keep-Alive monitor foundation ready.
        </p>
      </main>
    </QueryClientProvider>
  </StrictMode>,
);
