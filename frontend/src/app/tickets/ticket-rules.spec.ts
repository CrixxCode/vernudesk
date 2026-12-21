import { checkFiles, fileSize, isOpen, transitionsFrom } from './ticket-rules';

const file = (name: string, size = 1024) => new File([new Uint8Array(size)], name);

describe('transitionsFrom', () => {
  const steps = (status: Parameters<typeof transitionsFrom>[0]) =>
    transitionsFrom(status).map((transition) => `${transition.to}:${transition.label}`);

  it('offers only the steps the backend allows (VD-041)', () => {
    expect(steps('NEW')).toEqual(['IN_PROGRESS:Start work', 'RESOLVED:Resolve']);
    expect(steps('IN_PROGRESS')).toEqual(['RESOLVED:Resolve']);
    expect(steps('RESOLVED')).toEqual(['IN_PROGRESS:Reopen', 'CLOSED:Close ticket']);
    expect(steps('CLOSED')).toEqual([]);
  });

  it('marks closing as final, so the screen asks first', () => {
    expect(transitionsFrom('RESOLVED').map((transition) => transition.final)).toEqual([false, true]);
  });

  it('treats new and in-progress tickets as open', () => {
    expect([isOpen('NEW'), isOpen('IN_PROGRESS'), isOpen('RESOLVED'), isOpen('CLOSED')]).toEqual([true, true, false, false]);
  });
});

describe('checkFiles', () => {
  it('accepts the allowed types up to 10 MB', () => {
    const files = ['report.pdf', 'shot.PNG', 'photo.jpeg', 'photo.jpg', 'pic.webp', 'notes.txt', 'app.log', 'data.csv'];
    const { accepted, errors } = checkFiles([], files.slice(0, 5).map((name) => file(name)));
    expect(accepted.map((accepted) => accepted.name)).toEqual(files.slice(0, 5));
    expect(errors).toEqual([]);
    expect(checkFiles([], [file('big.pdf', 10 * 1024 * 1024)]).accepted.length).toBe(1);
  });

  it('explains each file it refuses and keeps the rest', () => {
    const { accepted, errors } = checkFiles([], [
      file('ok.pdf'),
      file('script.exe'),
      file('page.html'),
      file('noextension'),
      file('empty.txt', 0),
      file('huge.png', 10 * 1024 * 1024 + 1),
    ]);
    expect(accepted.map((accepted) => accepted.name)).toEqual(['ok.pdf']);
    expect(errors).toEqual([
      "script.exe: this type of file isn't allowed.",
      "page.html: this type of file isn't allowed.",
      "noextension: this type of file isn't allowed.",
      'empty.txt: the file is empty.',
      'huge.png: the file is larger than 10\u00a0MB.',
    ]);
  });

  it('allows five files at a time, counting those already chosen', () => {
    const chosen = [file('1.pdf'), file('2.pdf'), file('3.pdf'), file('4.pdf')];
    const { accepted, errors } = checkFiles(chosen, [file('5.pdf'), file('6.pdf')]);
    expect(accepted.map((accepted) => accepted.name)).toEqual(['5.pdf']);
    expect(errors).toEqual(['6.pdf: you can attach up to 5 files at a time.']);
  });
});

describe('fileSize', () => {
  it('reads like a person would say it', () => {
    expect(fileSize(512)).toBe('512\u00a0B');
    expect(fileSize(12_288)).toBe('12\u00a0KB');
    expect(fileSize(3 * 1024 * 1024 + 300_000)).toBe('3.3\u00a0MB');
  });
});
