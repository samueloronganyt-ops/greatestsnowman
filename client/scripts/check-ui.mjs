import { readFile } from 'node:fs/promises';

const theme = await readFile(new URL('../src/ui/theme.css', import.meta.url), 'utf8');
const errors = [];
for (const [name, pattern] of [
  ['backdrop-filter', /backdrop-filter\s*:\s*(?!none\b)/i],
  ['legacy dark panel class', /(?:account-panel|pause-card|control-editor-card)\s*\{[^}]*background:\s*#(?:0[0-9a-f]|1[0-9a-f]){3,4}/i]
]) {
  if (pattern.test(theme)) errors.push(`Banned UI style found: ${name}`);
}
if (errors.length) {
  console.error(errors.join('\n'));
  process.exitCode = 1;
} else {
  console.log('UI theme check passed (shared theme contains no backdrop filters or legacy translucent panels).');
}
