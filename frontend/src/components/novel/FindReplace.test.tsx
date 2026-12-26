import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useRef, useState } from 'react';
import { toast } from 'sonner';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { scrollMatchIntoView } from '../../lib/scrollToMatch';
import { fakeFetch, problem, type Call, type Route } from '../../test/fakeFetch';
import { FindReplace } from './FindReplace';

vi.mock('../../lib/scrollToMatch', () => ({ scrollMatchIntoView: vi.fn() }));

vi.mock('sonner', async (orig) => ({
  ...(await orig<typeof import('sonner')>()),
  toast: { success: vi.fn(), error: vi.fn(), info: vi.fn() },
}));

function Harness({
  initial,
  onClose,
  onOuterSubmit,
  onTextChange,
  onMatchesChange,
}: {
  initial: string;
  onClose?: () => void;
  onOuterSubmit?: () => void;
  onTextChange?: (text: string) => void;
  onMatchesChange?: (matches: { start: number; end: number }[], current: number | null) => void;
}) {
  const [text, setText] = useState(initial);
  const ref = useRef<HTMLTextAreaElement>(null);
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        onOuterSubmit?.();
      }}
    >
      <textarea ref={ref} aria-label="Chapter text" value={text} onChange={(e) => setText(e.target.value)} />
      <FindReplace
        text={text}
        onChange={(t) => {
          onTextChange?.(t);
          setText(t);
        }} textareaRef={ref} onClose={onClose ?? (() => {})} onMatchesChange={onMatchesChange} />
    </form>
  );
}

const box = () => screen.getByLabelText('Chapter text') as HTMLTextAreaElement;
const find = () => screen.getByLabelText('Find');
const counter = () => screen.getByText(/ of \d+$/);
const button = (name: string) => screen.getByRole('button', { name });
const selected = () => box().value.slice(box().selectionStart, box().selectionEnd);

beforeEach(() => {
  vi.mocked(toast.success).mockClear();
  vi.mocked(toast.error).mockClear();
  vi.mocked(toast.info).mockClear();
  vi.unstubAllGlobals();
  vi.mocked(scrollMatchIntoView).mockClear();
});

describe('FindReplace counter and navigation', () => {
  it('reads "0 of 0" with the buttons disabled for an empty query', () => {
    render(<Harness initial="Mai gặp Nam." />);

    expect(counter()).toHaveTextContent('0 of 0');
    for (const name of ['Previous match', 'Next match', 'Replace', 'Replace all']) expect(button(name)).toBeDisabled();
  });

  it('reads "0 of 0" for a query that is not found, without crashing', async () => {
    render(<Harness initial="Mai gặp Nam." />);

    await userEvent.setup().type(find(), 'zzz');

    expect(counter()).toHaveTextContent('0 of 0');
    expect(button('Next match')).toBeDisabled();
    expect(button('Replace all')).toBeDisabled();
  });

  it('counts the matches and selects them in the textarea with Next and Previous', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Mai gặp Nam. Mai cười. Nam hỏi Mai." />);

    await user.type(find(), 'Mai');
    expect(counter()).toHaveTextContent('1 of 3');

    await user.click(button('Next match'));
    expect(selected()).toBe('Mai');
    expect(box().selectionStart).toBe(0);
    expect(counter()).toHaveTextContent('1 of 3');

    await user.click(button('Next match'));
    expect(box().selectionStart).toBe(box().value.indexOf('Mai', 1));
    expect(counter()).toHaveTextContent('2 of 3');

    await user.click(button('Next match'));
    await user.click(button('Next match')); // wraps to the first
    expect(box().selectionStart).toBe(0);
    expect(counter()).toHaveTextContent('1 of 3');

    await user.click(button('Previous match')); // wraps to the last
    expect(box().selectionStart).toBe(box().value.lastIndexOf('Mai'));
    expect(counter()).toHaveTextContent('3 of 3');
  });

  it('Enter in the Find field goes to the next match and does not submit an outer form', async () => {
    const onOuterSubmit = vi.fn();
    const user = userEvent.setup();
    render(<Harness initial="a b a" onOuterSubmit={onOuterSubmit} />);

    await user.type(find(), 'a{Enter}');

    expect(selected()).toBe('a');
    expect(onOuterSubmit).not.toHaveBeenCalled();
  });

  it('Previous and Next are icon buttons with tooltips', () => {
    render(<Harness initial="abc" />);

    expect(screen.getByRole('button', { name: 'Previous match' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Next match' })).toBeInTheDocument();
  });

  it('selecting a match scrolls it into view', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Mai gặp Nam. Mai cười." />);
    await user.type(find(), 'Mai');

    await user.click(button('Next match'));

    expect(scrollMatchIntoView).toHaveBeenCalledWith(box(), 0, expect.any(Number));
  });

  it('Enter in Find never edits the text and keeps the focus in Find', async () => {
    const onChange = vi.fn();
    const user = userEvent.setup();
    render(<Harness initial="Mai gặp Nam. Mai cười. Nam hỏi Mai. Mai đi." onTextChange={onChange} />);
    await user.type(find(), 'Mai');

    await user.keyboard('{Enter}{Enter}{Enter}');

    expect(onChange).not.toHaveBeenCalled();
    expect(find()).toHaveFocus();
    expect(counter()).toHaveTextContent('3 of 4');
    expect(box().value).toBe('Mai gặp Nam. Mai cười. Nam hỏi Mai. Mai đi.');
  });

  it('Escape after Next puts the focus in the textarea with the match still selected', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Mai gặp Nam. Mai cười." />);
    await user.type(find(), 'Mai');
    await user.click(button('Next match'));
    await user.click(button('Next match'));
    const start = box().value.indexOf('Mai', 1);

    await user.keyboard('{Escape}');

    expect(box()).toHaveFocus();
    expect([box().selectionStart, box().selectionEnd]).toEqual([start, start + 3]);
  });

  it('reports the matches and the current one to onMatchesChange, and clears them on unmount', async () => {
    const onMatchesChange = vi.fn();
    const user = userEvent.setup();
    const { unmount } = render(<Harness initial="Mai gặp Nam. Mai cười." onMatchesChange={onMatchesChange} />);
    await user.type(find(), 'Mai');
    expect(onMatchesChange).toHaveBeenLastCalledWith([{ start: 0, end: 3 }, { start: 13, end: 16 }], 0);

    await user.click(button('Next match'));
    await user.click(button('Next match'));
    expect(onMatchesChange).toHaveBeenLastCalledWith([{ start: 0, end: 3 }, { start: 13, end: 16 }], 1);

    unmount();
    expect(onMatchesChange).toHaveBeenLastCalledWith([], null);
  });

  it('Match case narrows the matches', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Mai mai MAI" />);

    await user.type(find(), 'mai');
    expect(counter()).toHaveTextContent('1 of 3');

    await user.click(screen.getByLabelText('Match case'));
    expect(counter()).toHaveTextContent('1 of 1');
  });
});

describe('FindReplace replacing', () => {
  it('Replace replaces the selected match and moves on to the next', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Nam, Nam, Nam" />);
    await user.type(find(), 'Nam');
    await user.type(screen.getByLabelText('Replace with'), 'Khoa');

    await user.click(button('Next match')); // selects the first
    await user.click(button('Replace'));

    expect(box().value).toBe('Khoa, Nam, Nam');
    expect(selected()).toBe('Nam');
    expect(box().selectionStart).toBe(6);
    expect(counter()).toHaveTextContent('1 of 2');
  });

  it('Enter in Replace with replaces the selected match', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Nam, Nam" />);
    await user.type(find(), 'Nam{Enter}'); // selects the first

    await user.type(screen.getByLabelText('Replace with'), 'Khoa{Enter}');

    expect(box().value).toBe('Khoa, Nam');
  });

  it('Replace with nothing selected selects the first match instead of replacing blindly', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Nam, Nam" />);
    await user.type(find(), 'Nam');
    await user.type(screen.getByLabelText('Replace with'), 'Khoa');

    await user.click(button('Replace'));

    expect(box().value).toBe('Nam, Nam');
    expect(selected()).toBe('Nam');
  });

  it('Replace all replaces every match, toasts the count and Undo restores the text', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Nam, Nam, Nam" />);
    await user.type(find(), 'Nam');
    await user.type(screen.getByLabelText('Replace with'), 'Khoa');

    await user.click(button('Replace all'));

    expect(box().value).toBe('Khoa, Khoa, Khoa');
    expect(toast.success).toHaveBeenCalledWith('Replaced 3', expect.objectContaining({ action: expect.objectContaining({ label: 'Undo' }) }));

    const action = vi.mocked(toast.success).mock.calls[0][1]!.action as unknown as { onClick: () => void };
    action.onClick();
    expect(await screen.findByDisplayValue('Nam, Nam, Nam')).toBeInTheDocument();
  });

  it('Replace all can delete the matches with an empty replacement', async () => {
    const user = userEvent.setup();
    render(<Harness initial="a-b-c" />);
    await user.type(find(), '-');

    await user.click(button('Replace all'));

    expect(box().value).toBe('abc');
  });

  it('keeps the case of the text it does not replace and respects Match case', async () => {
    const user = userEvent.setup();
    render(<Harness initial="Mai mai MAI" />);
    await user.click(screen.getByLabelText('Match case'));
    await user.type(find(), 'mai');
    await user.type(screen.getByLabelText('Replace with'), 'X');

    await user.click(button('Replace all'));

    expect(box().value).toBe('Mai X MAI');
    expect(toast.success).toHaveBeenCalledWith('Replaced 1', expect.anything());
  });
});

describe('FindReplace closing', () => {
  it('Esc closes the panel and puts the focus back in the textarea', async () => {
    const onClose = vi.fn();
    const user = userEvent.setup();
    render(<Harness initial="abc" onClose={onClose} />);
    await user.click(find());

    await user.keyboard('{Escape}');

    expect(onClose).toHaveBeenCalledOnce();
    expect(box()).toHaveFocus();
  });

  it('does not submit an outer form from anywhere in the panel', async () => {
    const onOuterSubmit = vi.fn();
    const user = userEvent.setup();
    render(<Harness initial="abc" onOuterSubmit={onOuterSubmit} />);

    await user.type(screen.getByLabelText('Replace with'), 'x{Enter}');
    await user.type(find(), 'a{Enter}');
    await user.click(screen.getByRole('checkbox', { name: 'Match case' }));
    await user.click(button('Next match'));

    expect(onOuterSubmit).not.toHaveBeenCalled();
  });
});

const API = '/api/saved-replacements';
const pair = (id: number, find: string, replace: string, matchCase = false) => ({ id, find, replace, matchCase });
const listRoute = (...items: ReturnType<typeof pair>[]): Route => ({ method: 'GET', path: API, status: 200, body: items });
const saveRoute: Route = { method: 'POST', path: API, status: 200, body: pair(1, 'Nam', 'Khoa') };
const posted = (calls: Call[]) => calls.filter((c) => c.method === 'POST').map((c) => JSON.parse(c.body as string));

async function fill(user: ReturnType<typeof userEvent.setup>, query: string, by: string) {
  await user.type(find(), query);
  if (by) await user.type(screen.getByLabelText('Replace with'), by);
}

const saveBox = () => screen.getByRole('checkbox', { name: 'Save' });
const openSaved = async (user: ReturnType<typeof userEvent.setup>) => {
  await user.click(button('Saved replacements'));
  return screen.findByRole('dialog', { name: 'Saved replacements' });
};

describe('FindReplace saving a pair', () => {
  it('has Save off by default and then never calls the API', async () => {
    const calls = fakeFetch([saveRoute]);
    const user = userEvent.setup();
    render(<Harness initial="Nam, Nam, Nam" />);
    await fill(user, 'Nam', 'Khoa');
    expect(saveBox()).not.toBeChecked();

    await user.click(button('Next match'));
    await user.click(button('Replace'));
    await user.click(button('Replace all'));

    expect(calls).toEqual([]);
  });

  it('saves the typed pair on Replace all, untrimmed and with Match case', async () => {
    const calls = fakeFetch([saveRoute]);
    const user = userEvent.setup();
    render(<Harness initial="a Nam b Nam " />);
    await fill(user, ' Nam ', '  ');
    await user.click(screen.getByLabelText('Match case'));
    await user.click(saveBox());

    await user.click(button('Replace all'));

    expect(box().value).toBe('a  b  ');
    expect(posted(calls)).toEqual([{ find: ' Nam ', replace: '  ', matchCase: true }]);
  });

  it('saves on Replace only once a match is really replaced', async () => {
    const calls = fakeFetch([saveRoute]);
    const user = userEvent.setup();
    render(<Harness initial="Nam, Nam" />);
    await fill(user, 'Nam', 'Khoa');
    await user.click(saveBox());

    await user.click(button('Replace')); // only selects the first match
    expect(calls).toEqual([]);

    await user.click(button('Replace'));
    expect(box().value).toBe('Khoa, Nam');
    expect(posted(calls)).toEqual([{ find: 'Nam', replace: 'Khoa', matchCase: false }]);
  });

  it('still replaces when saving fails, and says so', async () => {
    fakeFetch([{ method: 'POST', path: API, status: 500, body: problem(500, 'INTERNAL_ERROR', 'boom') }]);
    const user = userEvent.setup();
    render(<Harness initial="Nam, Nam" />);
    await fill(user, 'Nam', 'Khoa');
    await user.click(saveBox());

    await user.click(button('Replace all'));

    expect(box().value).toBe('Khoa, Khoa');
    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Replacement not saved', expect.anything()));
  });
});

describe('FindReplace saved replacements', () => {
  it('can be opened with an empty Find field and says when there is none', async () => {
    fakeFetch([listRoute()]);
    const user = userEvent.setup();
    render(<Harness initial="abc" />);

    const panel = await openSaved(user);

    expect(await within(panel).findByText('No saved replacements yet.')).toBeInTheDocument();
  });

  it('lists the pairs with Aa for Match case and (delete) for an empty replacement', async () => {
    fakeFetch([listRoute(pair(2, 'Mai', 'An', true), pair(1, 'rất', ''))]);
    const user = userEvent.setup();
    render(<Harness initial="abc" />);

    const panel = await openSaved(user);

    const items = await within(panel).findAllByRole('listitem');
    expect(items[0]).toHaveTextContent('Mai → AnAa');
    expect(items[1]).toHaveTextContent('rất → (delete)');
  });

  it('replaces all with a clicked pair, closes, leaves the fields alone, and Undo restores', async () => {
    fakeFetch([listRoute(pair(1, 'Nam', 'Khoa', true))]);
    const user = userEvent.setup();
    render(<Harness initial="Nam, nam, Nam" />);
    await fill(user, 'abc', 'def');

    const panel = await openSaved(user);
    await user.click(await within(panel).findByRole('button', { name: /^Nam → Khoa/ }));

    expect(box().value).toBe('Khoa, nam, Khoa');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(find()).toHaveValue('abc');
    expect(screen.getByLabelText('Replace with')).toHaveValue('def');
    expect(screen.getByLabelText('Match case')).not.toBeChecked();
    expect(toast.success).toHaveBeenCalledWith('Replaced 2', expect.objectContaining({ action: expect.objectContaining({ label: 'Undo' }) }));

    const action = vi.mocked(toast.success).mock.calls[0][1]!.action as unknown as { onClick: () => void };
    action.onClick();
    expect(await screen.findByDisplayValue('Nam, nam, Nam')).toBeInTheDocument();
  });

  it('toasts "No matches" and leaves the text alone when the pair matches nothing', async () => {
    fakeFetch([listRoute(pair(1, 'zzz', 'x'))]);
    const onChange = vi.fn();
    const user = userEvent.setup();
    render(<Harness initial="Nam" onTextChange={onChange} />);

    const panel = await openSaved(user);
    await user.click(await within(panel).findByRole('button', { name: /^zzz/ }));

    expect(toast.info).toHaveBeenCalledWith('No matches');
    expect(onChange).not.toHaveBeenCalled();
  });

  it('deletes a pair without replacing anything', async () => {
    const calls = fakeFetch([listRoute(pair(7, 'Nam', 'Khoa')), { method: 'DELETE', path: `${API}/7`, status: 204 }]);
    const onChange = vi.fn();
    const user = userEvent.setup();
    render(<Harness initial="Nam" onTextChange={onChange} />);

    const panel = await openSaved(user);
    await user.click(await within(panel).findByRole('button', { name: 'Delete replacement Nam → Khoa' }));

    expect(await within(panel).findByText('No saved replacements yet.')).toBeInTheDocument();
    expect(calls.map((c) => c.method)).toEqual(['GET', 'DELETE']);
    expect(onChange).not.toHaveBeenCalled();
  });

  it('keeps the pair and says so when deleting fails', async () => {
    fakeFetch([listRoute(pair(7, 'Nam', 'Khoa')), { method: 'DELETE', path: `${API}/7`, status: 500, body: problem(500, 'INTERNAL_ERROR', 'boom') }]);
    const user = userEvent.setup();
    render(<Harness initial="Nam" />);

    const panel = await openSaved(user);
    await user.click(await within(panel).findByRole('button', { name: 'Delete replacement Nam → Khoa' }));

    await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Replacement not deleted', expect.anything()));
    expect(within(panel).getByRole('listitem')).toBeInTheDocument();
  });

  it('Escape closes only the list, not the find panel', async () => {
    fakeFetch([listRoute(pair(1, 'Nam', 'Khoa'))]);
    const onClose = vi.fn();
    const user = userEvent.setup();
    render(<Harness initial="Nam" onClose={onClose} />);
    const panel = await openSaved(user);
    await within(panel).findByRole('listitem');

    await user.keyboard('{Escape}');

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(onClose).not.toHaveBeenCalled();
    expect(button('Saved replacements')).toHaveFocus();
  });
});
