import { describe, expect, it } from 'vitest';
import { lineAt, lineCount } from './lineNumbers';

describe('lineCount', () => {
  it('counts a line per newline plus one, blank lines included', () => {
    expect(lineCount('')).toBe(1);
    expect(lineCount('a\n\nb')).toBe(3);
    expect(lineCount('a\n')).toBe(2);
  });
});

describe('lineAt', () => {
  it('gives the 0-based line of a caret offset', () => {
    expect(lineAt('a\nbc\nd', 0)).toBe(0);
    expect(lineAt('a\nbc\nd', 2)).toBe(1);
    expect(lineAt('a\nbc\nd', 4)).toBe(1);
    expect(lineAt('a\nbc\nd', 5)).toBe(2);
  });

  it('clamps an offset past the end (and a negative one)', () => {
    expect(lineAt('ab', 99)).toBe(0);
    expect(lineAt('a\nb', 99)).toBe(1);
    expect(lineAt('a\nb', -3)).toBe(0);
  });
});
