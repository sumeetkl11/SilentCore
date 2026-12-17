import { Fragment, type ReactNode } from "react";
import ReactMarkdown, { type Components } from "react-markdown";
import remarkGfm from "remark-gfm";
import { TABLE_BR_TOKEN } from "./normalizeAnswer";

function renderWithTableBreaks(children: ReactNode): ReactNode {
  if (typeof children === "string") {
    if (!children.includes(TABLE_BR_TOKEN)) return children;
    const parts = children.split(TABLE_BR_TOKEN);
    return parts.map((part, idx) => (
      <Fragment key={idx}>
        {part}
        {idx < parts.length - 1 ? <br /> : null}
      </Fragment>
    ));
  }
  if (Array.isArray(children)) {
    return children.map((child, idx) => (
      <Fragment key={idx}>{renderWithTableBreaks(child)}</Fragment>
    ));
  }
  return children;
}

function isSafeHttpUrl(href: string | undefined): boolean {
  if (!href) return false;
  try {
    const parsed = new URL(href, "https://silentcore.invalid");
    return parsed.protocol === "http:" || parsed.protocol === "https:";
  } catch {
    return false;
  }
}

const MARKDOWN_COMPONENTS: Components = {
  h1: ({ children }) => (
    <h2 className="mt-6 mb-2 text-base font-medium text-[var(--pg-text)] first:mt-0">{children}</h2>
  ),
  h2: ({ children }) => (
    <h2 className="mt-6 mb-2 text-base font-medium text-[var(--pg-text)] first:mt-0">{children}</h2>
  ),
  h3: ({ children }) => (
    <h3 className="mt-4 mb-1.5 text-sm font-medium text-[var(--pg-text)] first:mt-0">{children}</h3>
  ),
  h4: ({ children }) => (
    <h4 className="mt-4 mb-1.5 text-sm font-medium text-[var(--pg-text)] first:mt-0">{children}</h4>
  ),
  p: ({ children }) => (
    <p className="mb-3 text-sm leading-6 text-[var(--pg-text-secondary)] last:mb-0">{children}</p>
  ),
  strong: ({ children }) => (
    <strong className="font-medium text-[var(--pg-text)]">{children}</strong>
  ),
  ul: ({ children }) => (
    <ul className="mb-3 list-disc space-y-1 pl-5 text-sm leading-6 text-[var(--pg-text-secondary)] marker:text-[var(--pg-text-muted)] last:mb-0 [&_ul]:mt-1 [&_ul]:mb-0 [&_ul]:pl-4">
      {children}
    </ul>
  ),
  ol: ({ children }) => (
    <ol className="mb-3 list-decimal space-y-1 pl-5 text-sm leading-6 text-[var(--pg-text-secondary)] marker:text-[var(--pg-text-muted)] last:mb-0 [&_ol]:mt-1 [&_ol]:mb-0 [&_ol]:pl-4">
      {children}
    </ol>
  ),
  li: ({ children }) => <li>{children}</li>,
  blockquote: ({ children }) => (
    <blockquote className="my-3 border-l-2 border-[var(--pg-border-strong)] pl-3 text-sm leading-6 text-[var(--pg-text-secondary)]">
      {children}
    </blockquote>
  ),
  pre: ({ children }) => (
    <pre className="mb-3 overflow-x-auto rounded-lg border border-[var(--pg-hairline)] bg-[var(--pg-raised)] p-3 font-mono text-xs leading-5 text-[var(--pg-text)] last:mb-0">
      {children}
    </pre>
  ),
  code: ({ className, children }) => {
    const isBlock = Boolean(className?.startsWith("language-")) || String(children).includes("\n");
    if (isBlock) {
      return <code className="font-mono text-xs text-[var(--pg-text)]">{children}</code>;
    }
    return (
      <code className="rounded border border-[var(--pg-hairline)] bg-[var(--pg-raised)] px-1.5 py-0.5 font-mono text-xs text-[var(--pg-text)]">
        {children}
      </code>
    );
  },
  table: ({ children }) => (
    <div className="my-3 overflow-x-auto rounded-lg border border-[var(--pg-hairline)]">
      <table className="w-full border-collapse text-left text-xs">{children}</table>
    </div>
  ),
  thead: ({ children }) => (
    <thead className="bg-[var(--pg-raised)] text-[var(--pg-text)]">{children}</thead>
  ),
  th: ({ children }) => (
    <th className="whitespace-nowrap border-b border-[var(--pg-hairline)] px-3 py-2 font-medium">
      {renderWithTableBreaks(children)}
    </th>
  ),
  td: ({ children }) => (
    <td className="border-b border-[var(--pg-hairline)] px-3 py-2 align-top text-[var(--pg-text-secondary)] [tr:last-child_&]:border-b-0">
      {renderWithTableBreaks(children)}
    </td>
  ),
  hr: () => <hr className="my-6 border-0 border-t border-[var(--pg-hairline)]" />,
  a: ({ href, children }) =>
    isSafeHttpUrl(href) ? (
      <a
        href={href}
        target="_blank"
        rel="noopener noreferrer"
        className="text-[var(--pg-text)] underline decoration-[var(--pg-accent)] underline-offset-2 hover:opacity-85"
      >
        {children}
      </a>
    ) : (
      <span>{children}</span>
    ),
  img: () => null,
};

export default function AssistantMarkdown({ content }: { content: string }) {
  return (
    <div className="max-w-[72ch] break-words">
      <ReactMarkdown remarkPlugins={[remarkGfm]} components={MARKDOWN_COMPONENTS}>
        {content}
      </ReactMarkdown>
    </div>
  );
}
