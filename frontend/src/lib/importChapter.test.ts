import { describe, expect, it } from 'vitest';
import { chapterTextFromMarkdown, readChapterFile } from './importChapter';

const file = (content: BlobPart, name = 'chapter.md') => new File([content], name, { type: 'text/markdown' });

describe('chapterTextFromMarkdown', () => {
  it('strips a leading BOM', () => {
    expect(chapterTextFromMarkdown('\uFEFFMai')).toBe('Mai');
  });

  it('turns CRLF and lone CR into LF', () => {
    expect(chapterTextFromMarkdown('a\r\nb\rc\n')).toBe('a\nb\nc\n');
  });

  it('turns <u> back into __, several per line', () => {
    expect(chapterTextFromMarkdown('<u>a</u> và <u>b c</u>')).toBe('__a__ và __b c__');
  });

  it('leaves a <u> that spans lines', () => {
    expect(chapterTextFromMarkdown('<u>a\nb</u>')).toBe('<u>a\nb</u>');
  });

  it('keeps everything else', () => {
    const md = '# Chương 1\n\n\n**đậm** *nghiêng*\n[center]giữa\n[right]phải\n\n';
    expect(chapterTextFromMarkdown(md)).toBe(md);
  });
});

describe('readChapterFile', () => {
  it('reads a .md file, whatever the case of its extension', async () => {
    expect(await readChapterFile(file('Xin chào', 'A.MD'))).toEqual({ text: 'Xin chào' });
  });

  it('refuses another extension', async () => {
    expect(await readChapterFile(file('x', 'a.txt'))).toEqual({ error: 'Only .md files can be imported' });
  });

  it('refuses a blank file', async () => {
    expect(await readChapterFile(file('\uFEFF \r\n\n'))).toEqual({ error: 'The file is empty' });
  });

  it('refuses invalid UTF-8', async () => {
    expect(await readChapterFile(file(new Uint8Array([0x61, 0xff, 0xfe])))).toEqual({
      error: 'The file is not valid UTF-8',
    });
  });
});
