import { fireEvent, render } from '@testing-library/react';
import { createRef } from 'react';
import { describe, expect, it } from 'vitest';
import { LineNumbers } from './LineNumbers';

function setup(text: string, disabled = false) {
  const ref = createRef<HTMLTextAreaElement>();
  const ui = (t: string) => (
    <div>
      <textarea ref={ref} value={t} disabled={disabled} onChange={() => {}} />
      <LineNumbers text={t} textareaRef={ref} />
    </div>
  );
  const view = render(ui(text));
  const numbers = () => Array.from(view.container.querySelectorAll('.line-numbers__n')).map((n) => n.textContent);
  return { ref, view, ui, numbers };
}

describe('LineNumbers', () => {
  it('renders 1..n for the lines of the text, blank lines included', () => {
    const { numbers } = setup('a\n\nb');
    expect(numbers()).toEqual(['1', '2', '3']);
  });

  it('is hidden from assistive technology', () => {
    const { view } = setup('a');
    expect(view.container.querySelector('.line-numbers')).toHaveAttribute('aria-hidden', 'true');
  });

  it('updates numbers when the text prop changes', () => {
    const { view, ui, numbers } = setup('a\nb');
    view.rerender(ui('a\nb\nc\nd'));
    expect(numbers()).toEqual(['1', '2', '3', '4']);
  });

  it('renders numbers for a disabled textarea', () => {
    const { numbers } = setup('a\nb', true);
    expect(numbers()).toEqual(['1', '2']);
  });

  it('marks the caret line', () => {
    const { ref, view } = setup('a\nb\nc');
    ref.current!.selectionStart = 4;
    ref.current!.selectionEnd = 4;
    fireEvent.select(ref.current!);
    const items = view.container.querySelectorAll('.line-numbers__n');
    expect(items[2]).toHaveClass('line-numbers__n--current');
    expect(items[0]).not.toHaveClass('line-numbers__n--current');
  });
});
