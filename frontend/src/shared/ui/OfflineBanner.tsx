import { useEffect, useState } from "react";
import { WifiOff } from "lucide-react";

export function OfflineBanner() {
  const [online, setOnline] = useState(() =>
    typeof navigator !== "undefined" ? navigator.onLine : true,
  );

  useEffect(() => {
    const handleOnline = () => setOnline(true);
    const handleOffline = () => setOnline(false);
    window.addEventListener("online", handleOnline);
    window.addEventListener("offline", handleOffline);
    return () => {
      window.removeEventListener("online", handleOnline);
      window.removeEventListener("offline", handleOffline);
    };
  }, []);

  if (online) return null;

  return (
    <div
      role="alert"
      className="flex items-center justify-center gap-2 border-b border-amber-500/35 bg-amber-500/12 px-4 py-2 text-xs font-medium text-[var(--pg-warn)]"
    >
      <WifiOff className="h-4 w-4 shrink-0" strokeWidth={1.5} aria-hidden="true" />
      <span>You are offline. Live monitor checks and updates will resume when connection returns.</span>
    </div>
  );
}
