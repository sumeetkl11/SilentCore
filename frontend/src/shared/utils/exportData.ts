const FORMULA_PREFIX_RE = /^[=+\-@\t\r]/;

export interface CsvColumn<T> {
  key: keyof T;
  header: string;
}

export function sanitizeCsvCell(value: unknown): string {
  if (value === null || value === undefined) return "";
  let str = typeof value === "object" ? JSON.stringify(value) : String(value);
  if (FORMULA_PREFIX_RE.test(str)) {
    str = `'${str}`;
  }
  if (/[",\n\r]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

export function toCsv<T extends object>(
  rows: readonly T[],
  columns: readonly CsvColumn<T>[],
): string {
  const headerLine = columns.map((col) => sanitizeCsvCell(col.header)).join(",");
  const dataLines = rows.map((row) =>
    columns.map((col) => sanitizeCsvCell(row[col.key])).join(","),
  );
  return [headerLine, ...dataLines].join("\r\n");
}

function downloadBlob(content: string, filename: string, mimeType: string): void {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.style.display = "none";
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function dateStamp(): string {
  return new Date().toISOString().slice(0, 10);
}

export function exportJson(data: unknown, filenamePrefix: string): void {
  const payload = JSON.stringify(data, null, 2);
  downloadBlob(payload, `${filenamePrefix}-${dateStamp()}.json`, "application/json;charset=utf-8");
}

export function exportCsv<T extends object>(
  rows: readonly T[],
  columns: readonly CsvColumn<T>[],
  filenamePrefix: string,
): void {
  const csv = `\uFEFF${toCsv(rows, columns)}`;
  downloadBlob(csv, `${filenamePrefix}-${dateStamp()}.csv`, "text/csv;charset=utf-8");
}
