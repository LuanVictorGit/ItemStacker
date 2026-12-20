// Reloads the plugin with PlugMan while a player is online: the second instance must start cleanly and name stacks again.
// Usage: node reload.mjs <path to PlugManX.jar> [target]
import { readFileSync, readdirSync, mkdirSync, writeFileSync, copyFileSync } from 'node:fs';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { prepare, start } from './server.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const plugman = process.argv[2];
const id = process.argv[3] || 'paper-26.1.2';
const target = JSON.parse(readFileSync(join(here, 'targets.json'), 'utf8'))[id];
const java = process.env['JAVA_' + target.java] || `C:/Program Files/Java/jdk-${target.java}/bin/java.exe`;
const server = readdirSync(join(here, '.cache')).find((f) => f.startsWith(`${target.project}-${target.version}-`));
const targetDir = join(here, '..', 'target');
const plugin = readdirSync(targetDir).find((f) => /^ItemStacker-[0-9][0-9.]*\.jar$/.test(f));
const work = join(here, '.work', 'reload');
const port = 25601;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

prepare(work, join(here, '.cache', server), { 'server-port': String(port), 'level-type': target.levelType, difficulty: 'peaceful' });
mkdirSync(join(work, 'plugins'), { recursive: true });
copyFileSync(join(targetDir, plugin), join(work, 'plugins', 'ItemStacker.jar'));
copyFileSync(plugman, join(work, 'plugins', 'PlugManX.jar'));
copyFileSync(join(here, 'harness', 'target', 'ItemStackerIT.jar'), join(work, 'plugins', 'ItemStackerIT.jar'));
for (const [i, extra] of process.argv.slice(4).entries()) copyFileSync(extra, join(work, 'plugins', `extra${i}.jar`));
const run = start(work, java, ['-Xmx2G', '-Djdk.net.unixdomain.tmpdir=C:/Temp', '-DPaper.IgnoreJavaVersion=true']);
let bot;
const out = join(work, 'bot.jsonl');
try {
  await run.waitFor(/Done \(/, 600000);
  bot = spawn(process.execPath, [join(here, 'bot.mjs'), '127.0.0.1', String(port), target.bot, 'Tester', out], { cwd: here, stdio: ['pipe', 'inherit', 'inherit'] });
  await run.waitFor(/Tester.*(joined the game|logged in with entity id)/, 120000);
  await sleep(4000);
  for (let round = 1; round <= 2; round++) {
    run.send('plugman unload ItemStacker');
    await sleep(3000);
    if (round === 2) run.send('itrun stale');
    await sleep(1000);
    run.send('plugman load ItemStacker');
    await sleep(6000);
  }
  const mark = Date.now();
  run.send('execute at Tester run summon item ~ ~ ~2 {Item:{id:"minecraft:emerald",count:7},PickupDelay:32000s}');
  run.send('execute at Tester run give Tester minecraft:air 1');
  run.send('execute at Tester run summon item ~3 ~ ~ {Item:{id:"minecraft:diamond",count:5}}');
  await sleep(5000);
  writeFileSync(join(work, 'mark'), String(mark));
  const bad = run.lines.filter((l) => /Exception|could not be (started|loaded|stopped)|failed to inject|Duplicate handler/.test(l));
  const named = readFileSync(out, 'utf8').split('\n').filter((l) => l.includes('5x'));
  console.log('errors:', bad.length, bad.slice(0, 4).join(' | ').slice(0, 600));
  console.log('named stack seen by the client after the reloads:', named.length > 0);
  process.exitCode = bad.length === 0 && named.length > 0 ? 0 : 1;
} finally {
  if (bot) bot.stdin.write('quit\n');
  await run.stop();
}
