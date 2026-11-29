import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useRef, useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fakeFetch, problem } from '../../test/fakeFetch';
import { chapterDetail } from '../../test/novelFixtures';
import { ChapterTextEditor } from './ChapterTextEditor';

function Harness({ initial, locked = false, onText, slot = false }: { initial: string; locked?: boolean; onText?: (t: string) => void; slot?: boolean }) {
  const [barSlot, setBarSlot] = useState<HTMLElement | null>(null);
  const [text, setText] = useState(initial);
  const ref = useRef<HTMLTextAreaElement>(null);
  return (
    <>
      {slot && <div data-testid="bar" ref={setBarSlot} />}
      <ChapterTextEditor
        chapter={chapterDetail({ sourceType: 'SCREENSHOTS' })}
        idBase="c"
        showOriginal={false}
        text={text}
        onTextChange={(t) => {
          setText(t);
          onText?.(t);
        }}
        textRef={ref}
        locked={locked}
        hits={{ matches: [], current: null }}
        finding={false}
        barSlot={barSlot}
      />
    </>
  );
}

const noProfile = { method: 'GET', path: '/api/novels/3/profile', status: 404, body: problem(404, 'NO_PROFILE', 'none') } as const;

function area() {
  return screen.getByLabelText('Chapter text') as HTMLTextAreaElement;
}

function select(start: number, end: number) {
  const a = area();
  a.focus();
  a.setSelectionRange(start, end);
  fireEvent.select(a);
}

const BUTTONS = ['Bold (Ctrl+B)', 'Italic (Ctrl+I)', 'Underline (Ctrl+U)', 'Align left', 'Align center', 'Align right'];

describe('FormatToolbar', () => {
  it('boldButtonWrapsSelection', async () => {
    fakeFetch([noProfile]);
    const onText = vi.fn();
    render(<Harness initial="a bc d" onText={onText} />);
    select(2, 4);

    await userEvent.setup().click(screen.getByRole('button', { name: 'Bold (Ctrl+B)' }));

    expect(onText).toHaveBeenLastCalledWith('a **bc** d');
    expect(area().value).toBe('a **bc** d');
  });

  it.each([
    ['b', '**', '**'],
    ['i', '*', '*'],
    ['u', '__', '__'],
  ])('Ctrl+%s wraps the selection', (key, open, close) => {
    fakeFetch([noProfile]);
    const onText = vi.fn();
    render(<Harness initial="a bc d" onText={onText} />);
    select(2, 4);

    const notCancelled = fireEvent.keyDown(area(), { key, ctrlKey: true });

    expect(notCancelled).toBe(false); // default prevented
    expect(onText).toHaveBeenLastCalledWith(`a ${open}bc${close} d`);
  });

  it('Cmd+B works as well', () => {
    fakeFetch([noProfile]);
    const onText = vi.fn();
    render(<Harness initial="a bc d" onText={onText} />);
    select(2, 4);

    fireEvent.keyDown(area(), { key: 'b', metaKey: true });

    expect(onText).toHaveBeenLastCalledWith('a **bc** d');
  });

  it('alignCenterTagsLine', async () => {
    fakeFetch([noProfile]);
    const onText = vi.fn();
    render(<Harness initial={'x\ny'} onText={onText} />);
    select(0, 0);

    await userEvent.setup().click(screen.getByRole('button', { name: 'Align center' }));

    expect(onText).toHaveBeenLastCalledWith('[center]x\ny');
  });

  it('alignButtonShowsPressed', () => {
    fakeFetch([noProfile]);
    render(<Harness initial={'[center]x\ny'} />);
    select(3, 3);
    fireEvent.click(area());

    expect(screen.getByRole('button', { name: 'Align center' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: 'Align left' })).toHaveAttribute('aria-pressed', 'false');

    select(10, 10);
    fireEvent.click(area());
    expect(screen.getByRole('button', { name: 'Align left' })).toHaveAttribute('aria-pressed', 'true');
  });

  it('disabledWhenLocked', () => {
    fakeFetch([noProfile]);
    const onText = vi.fn();
    render(<Harness initial="a bc d" locked onText={onText} />);

    for (const name of BUTTONS) expect(screen.getByRole('button', { name })).toBeDisabled();
    fireEvent.keyDown(area(), { key: 'b', ctrlKey: true });
    expect(onText).not.toHaveBeenCalled();
    expect(area().value).toBe('a bc d');
  });

  it('renderedInBarSlotWhenGiven', async () => {
    fakeFetch([noProfile]);
    render(<Harness initial="x" slot />);

    const bar = screen.getByTestId('bar');
    expect(await within(bar).findByRole('toolbar', { name: 'Formatting' })).toBeInTheDocument();
    expect(screen.getAllByRole('toolbar', { name: 'Formatting' })).toHaveLength(1);
  });

  it('is in the tools row without a slot', () => {
    fakeFetch([noProfile]);
    render(<Harness initial="x" />);
    expect(screen.getAllByRole('toolbar', { name: 'Formatting' })).toHaveLength(1);
  });
});
