/**
 * The chapter text of an imported .md file: no BOM, LF line ends, and `<u>…</u>` back to `__…__` (the reverse of the
 * export's `ChapterExportFormat.markdown`). Everything else is the file as it is.
 */
export function chapterTextFromMarkdown(markdown: string): string {
  return markdown
    .replace(/^\uFEFF/, '')
    .replace(/\r\n?/g, '\n')
    .replace(/<u>(.+?)<\/u>/g, '__$1__');
}

export type ImportedChapter = { text: string } | { error: string };

/** Reads one chosen file: the chapter text, or why it cannot be imported. */
export async function readChapterFile(file: File): Promise<ImportedChapter> {
  if (!/\.md$/i.test(file.name)) return { error: 'Only .md files can be imported' };
  let bytes: ArrayBuffer;
  try {
    bytes = await file.arrayBuffer();
  } catch {
    return { error: 'Could not read the file' };
  }
  let markdown: string;
  try {
    markdown = new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    return { error: 'The file is not valid UTF-8' };
  }
  const text = chapterTextFromMarkdown(markdown);
  return text.trim() ? { text } : { error: 'The file is empty' };
}
