/** Private token representing a safe line break inside Markdown table cells. */
export const TABLE_BR_TOKEN = "\uE000PG_BR\uE000";

const BR_TAG_RE = /<br\s*\/?>/gi;
const FENCE_RE = /^```/gm;

/**
 * Cleans model output for safe Markdown rendering without mutating the stored
 * raw answer (which Copy still uses). Never outputs raw HTML.
 */
export function normalizeAnswer(raw: string): string {
  if (!raw) return "";
  let text = raw.replace(/\r\n?/g, "\n").trim();

  // Strip leading horizontal rules that models sometimes emit before the first heading.
  text = text.replace(/^(?:---+\s*\n+)+/, "");

  // Convert <br> tags line-by-line: preserve as a private token inside GFM table rows
  // so multi-line cells render cleanly, and turn into newlines elsewhere.
  text = text
    .split("\n")
    .map((line) => {
      const trimmed = line.trim();
      const isTableRow = trimmed.startsWith("|") && trimmed.endsWith("|");
      return line.replace(BR_TAG_RE, isTableRow ? TABLE_BR_TOKEN : "\n");
    })
    .join("\n");

  // Collapse 3+ consecutive blank lines into a single blank line.
  text = text.replace(/\n{3,}/g, "\n\n");

  // Close an unclosed fenced code block (e.g. if the answer was truncated mid-block).
  const fenceMatches = text.match(FENCE_RE);
  if (fenceMatches && fenceMatches.length % 2 === 1) {
    text = `${text}\n\`\`\``;
  }

  return text;
}
