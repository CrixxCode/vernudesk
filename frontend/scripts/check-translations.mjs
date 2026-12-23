// Checks the interface translations (VD-049, ADR-0012) without extra dependencies:
//  1. src/locale/messages.json matches the messages marked in the code (`npm run i18n:extract`);
//  2. src/locale/messages.es.json translates every message, and nothing else;
//  3. each translation keeps the placeholders ({$NAME}) of its source.
// Exits with 1 and lists the problems when any check fails.
import { spawnSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const SOURCE = 'src/locale/messages.json';
const SPANISH = 'src/locale/messages.es.json';

const read = (path) => JSON.parse(readFileSync(path, 'utf8')).translations ?? {};
const placeholders = (text) => [...text.matchAll(/\{\$[A-Z0-9_]+\}/g)].map((m) => m[0]).sort().join(' ');

const workDir = mkdtempSync(join(tmpdir(), 'vd-i18n-'));
const problems = [];
try {
  // The Angular CLI of the project, run with this same Node and without a shell.
  const extraction = spawnSync(process.execPath, ['node_modules/@angular/cli/bin/ng.js', 'extract-i18n', '--output-path', workDir], {
    encoding: 'utf8',
  });
  if (extraction.status !== 0) {
    console.error(extraction.stdout, extraction.stderr);
    process.exit(1);
  }
  const extracted = read(join(workDir, 'messages.json'));
  const committed = read(SOURCE);
  const spanish = read(SPANISH);

  const sameSource =
    Object.keys(extracted).length === Object.keys(committed).length &&
    Object.entries(extracted).every(([id, text]) => committed[id] === text);
  if (!sameSource) {
    problems.push(`${SOURCE} is out of date: run "npm run i18n:extract" and translate the new messages.`);
  }

  for (const [id, text] of Object.entries(extracted)) {
    const translation = spanish[id];
    if (typeof translation !== 'string' || translation.trim() === '') {
      problems.push(`Missing Spanish translation for ${id}: "${text}"`);
    } else if (placeholders(translation) !== placeholders(text)) {
      problems.push(`Placeholders differ for ${id}: "${text}" → "${translation}"`);
    }
  }
  for (const id of Object.keys(spanish)) {
    if (!(id in extracted)) {
      problems.push(`Unused Spanish translation ${id}: "${spanish[id]}"`);
    }
  }
} finally {
  rmSync(workDir, { recursive: true, force: true });
}

if (problems.length > 0) {
  console.error(problems.join('\n'));
  console.error(`\n${problems.length} translation problem(s).`);
  process.exit(1);
}
console.log('Translations are complete.');
