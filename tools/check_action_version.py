"""Cross-check the action audit against the exact Java Edition build in use.

Run after the client registry test. Supply the official launcher manifest JSON
to also check that the project's version is still the latest stable release.
"""
import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
FIELDS = {
    'ContainerInput': 'world.inventory',
    'CriteriaTriggers': 'advancements.triggers',
    'GameEvent': 'world.level.gameevent',
    'ItemUseAnimation': 'world.item',
    'Options': 'client',
    'ServerboundPlayerActionPacket$Action': 'network.protocol.game',
    'ServerboundPlayerCommandPacket$Action': 'network.protocol.game',
    'Stats': 'stats',
}


def verify(label, documented, current):
    if documented != current:
        raise SystemExit(f'{label} changed. Removed {sorted(documented-current)}, added {sorted(current-documented)}')
    print(f'{label} checked {len(current)} entries')


def verify_priority(version, jar, audit, actions, logs, baseline):
    """Keep the original 231 gaps traceable to real game classes and the main audit."""
    directory = ROOT/'docs/learning'
    with (directory/'action-priority.csv').open(encoding='utf-8-sig', newline='') as fp:
        header, *review = csv.reader(fp)
    if header[7] != f'{version} 核对入口':
        raise SystemExit('The action priority list must be reviewed against the current Java release')
    if baseline:
        with baseline.open(encoding='utf-8-sig', newline='') as fp:
            missing = {(r[1], r[2]) for r in csv.reader(fp) if r[0] == 'Gameplay' and r[3] == 'Missing'}
        verify('Original gameplay gaps', missing, {(r[4], r[3]) for r in review})
    html = (directory/'action-priority.html').read_text()
    if json.loads(re.search(r'^const rows=(.*);$', html, re.M)[1]) != review:
        raise SystemExit('The HTML and CSV priority rows differ')
    heard = set(json.loads(re.search(r'^const heard=(.*);$', html, re.M)[1]))
    suites = json.loads(re.search(r'^const suites=(.*);$', html, re.M)[1])
    tests = ROOT/'src/gametest/java/com/plortinus/comprehensibleinput/client'
    if set(suites) != heard:
        raise SystemExit('Playback labels and the linked client tests disagree')
    for label, suite in suites.items():
        if not re.fullmatch(r'\w+GameTest', suite) or label not in (tests / (suite + '.java')).read_text():
            raise SystemExit(f'Check playback evidence for {label} in {suite}')
    if logs:
        played = {label for path in logs for label in re.findall(r'Survival played ([A-Z_]+) ', path.read_text())}
        if heard - played:
            raise SystemExit(f'Playback labels absent from supplied client logs: {sorted(heard - played)}')
    gameplay = {(r[1], r[2]): r[3:5] for r in audit if r[0] == 'Gameplay'}
    states = {('已接入', '客户端'): 'Automatic', ('已接入', '仅单人'): 'Local only',
              ('部分覆盖', '客户端'): 'Partial', ('部分覆盖', '仅单人'): 'Partial',
              ('待补', '—'): 'Missing', ('默认安静', '—'): 'Missing'}
    with ZipFile(jar) as archive:
        classes = set(archive.namelist())
    if len(review) != 231 or len({(r[4], r[3]) for r in review}) != len(review):
        raise SystemExit('Incomplete or duplicate action review')
    for i, row in enumerate(review, 1):
        number, tier, title, action, category, status, scope, owner, labels, reason = row
        if (number != str(i) or not title or not reason or owner.replace('.', '/') + '.class' not in classes
                or not set(labels.split()) <= actions or (status, scope) not in states
                or gameplay.get((category, action)) != [states[status, scope], labels]
                or (tier == '建议安静') != (status == '默认安静') or (tier == '日常优先' and not labels)):
            raise SystemExit(f'Check priority row {i} ({action})')
    if not heard <= {label for row in review for label in row[8].split()}:
        raise SystemExit('Unknown or unrelated sound in the client playback evidence')
    daily = [r for r in review if r[1] == '日常优先']
    if logs:
        untested = [r[2] for r in daily if heard.isdisjoint(r[8].split())]
        if untested:
            raise SystemExit(f'No playback example for daily actions: {untested}')
    print(f'Playback examples for {sum(not heard.isdisjoint(r[8].split()) for r in review)} rows, '
          f'including {sum(not heard.isdisjoint(r[8].split()) for r in daily)} of {len(daily)} daily actions')
    print(f'Priority review checked {len(review)} entries and {len(heard)} playback labels')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--manifest', type=Path)
    parser.add_argument('--release-metadata', type=Path, help='Original version JSON linked by the launcher manifest')
    parser.add_argument('--baseline', type=Path, help='Previous action-audit.csv with the original 231 missing rows')
    parser.add_argument('--registry', type=Path, help='objects-registry.json from the client game test')
    parser.add_argument('--client-log', type=Path, action='append', help='Repeat for each isolated client test log')
    opts = parser.parse_args()
    if opts.release_metadata and not opts.manifest:
        parser.error('--release-metadata requires --manifest')
    version = re.search(r'^minecraft_version=(.+)$', (ROOT/'gradle.properties').read_text(), re.M)[1].strip()
    cache = Path(os.getenv('GRADLE_USER_HOME', Path.home()/'.gradle')) / 'caches/fabric-loom' / version
    metadata = json.loads((cache/'mojang_minecraft_info.json').read_text())
    if version != metadata['id']:
        raise SystemExit('Wrong cached Minecraft version')
    if opts.manifest:
        manifest = json.loads(opts.manifest.read_text())
        if version != manifest['latest']['release']:
            raise SystemExit(f"Recheck Java {manifest['latest']['release']} before using this audit for the latest release")
        if opts.release_metadata:
            # The asset index can change independently of the two game JARs.
            # Authenticate the new metadata first, then compare the actual binaries.
            entry = next(v for v in manifest['versions'] if v['id'] == version)
            raw = opts.release_metadata.read_bytes()
            if hashlib.sha1(raw).hexdigest() != entry['sha1']:
                raise SystemExit(f'Unexpected official metadata for {version}')
            metadata = json.loads(raw)
            if metadata['id'] != version:
                raise SystemExit(f'Wrong official version for {version}')
        print('Latest stable release', version)
    for artifact in ('client', 'server'):
        path = cache/f'minecraft-{artifact}.jar'
        with path.open('rb') as stream:
            digest = hashlib.file_digest(stream, 'sha1').hexdigest()
        if digest != metadata['downloads'][artifact]['sha1']:
            raise SystemExit(f'Unexpected {artifact} JAR for {version}')
    with (ROOT/'docs/action-audit.csv').open(encoding='utf-8-sig', newline='') as fp:
        rows = list(csv.reader(fp))[1:]
    html = (ROOT/'docs/action-audit.html').read_text()
    if json.loads(re.search(r'^const data=(.*);$', html, re.M)[1]) != rows:
        raise SystemExit('The HTML and CSV audit rows differ')
    jdk = Path(os.environ['JAVA_HOME'])/'bin/javap' if 'JAVA_HOME' in os.environ else 'javap'
    for name, package in FIELDS.items():
        raw = subprocess.check_output([jdk, '-public', '-classpath', cache/'minecraft-client.jar',
                                       f'net.minecraft.{package}.{name}'], text=True)
        fields = {line.strip()[:-1].split()[-1] for line in raw.splitlines()
                  if line.startswith('  public ') and line.endswith(';') and '(' not in line
                  and line.strip()[:-1].split()[-1] not in {'CODEC', 'STREAM_CODEC', 'DEFAULT_NOTIFICATION_RADIUS'}
                  and (name != 'Options' or ' net.minecraft.client.KeyMapping ' in line)}
        verify(name, {r[2] for r in rows if r[:2] == ['Game fields', name]}, fields)
    enum = (ROOT/'src/main/java/com/plortinus/comprehensibleinput/Action.java').read_text()
    # Constructor arguments can contain nested constants such as Kind.MENU.
    constants = re.sub(r'\([^)]*\)', '', enum.split('enum Action {')[1].split(';')[0])
    actions = {name.strip() for name in constants.split(',')}
    verify('Mod labels', {r[2] for r in rows if r[0] == 'Mod labels'}, actions)
    verify_priority(version, cache/'minecraft-client.jar', rows, actions, opts.client_log, opts.baseline)
    if opts.registry:
        words = json.loads((ROOT/'src/main/resources/assets/comprehensible-input/language/objects.json').read_text())
        verify('Vanilla objects', set(words), {key for key in json.loads(opts.registry.read_text()) if '/minecraft:' in key})


if __name__ == '__main__':
    main()
