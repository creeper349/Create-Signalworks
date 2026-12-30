"""Package the playable files, editable project, and the original in-game captures."""
import argparse
import json
import re
import shutil
import struct
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

from tour import BUNDLE, TITLE, ROOT, VERSION

DIST = ROOT/'build/distributions'
BASE = 'Signalworks-'+VERSION
JAR = ROOT/'build/libs'/f'signalworks-{VERSION}.jar'
ZH = DIST/f'Signalworks-zh_CN-{VERSION}.zip'
GUIDE = DIST/(BASE+'-Guide')
WRAPPER = ['gradlew', 'gradlew.bat', 'gradle/wrapper/gradle-wrapper.jar', 'gradle/wrapper/gradle-wrapper.properties']
WELCOME = f"""信号工坊 {VERSION}  /  光网科技馆

1. 使用 Minecraft 1.21.1、Java 21、NeoForge 21.1.249。
2. 在同一实例的 mods 中安装 Create 6.0.9 或 6.0.10，以及 Create Electro Energetics 1.1.1。
3. 把 mods 里的 {JAR.name} 放入实例的 mods。升级时先备份旧存档并移出旧版信号工坊。
4. 将 saves 下的 {TITLE} 整个文件夹放到实例的 saves 中。若已有同名存档，可给新文件夹改名保存两份。
5. 进入单人游戏，选择光网科技馆。第 1 格是导览机，第 2 格是导览书。对空右击导览机，打开「设备」，查找 C07，点「查看」。按 F 看全屏。
6. 在物品栏指向设备，按住 W 查看 Create 思索。JourneyMap 6.0.7 或 6.0.9 提供可选的基站地图。可在资源包里开启「Signalworks · 城乡配电设施」。

简体中文已内置。可将 resourcepacks 中的独立汉化包放入实例的同名目录，在资源包菜单启用。
随包手册位于 Signalworks-{VERSION}/docs，机器人脚本示例位于 Signalworks-{VERSION}/examples。
模组和存档由本项目提供，游戏与前置模组需在实例中单独安装。

English · Create: Signalworks {VERSION}

Use Java 21, Minecraft 1.21.1 and NeoForge 21.1.249 with Create 6.0.9 or 6.0.10 and Create Electro Energetics 1.1.1.
Put {JAR.name} in mods and the {TITLE} folder in saves. Back up existing worlds before upgrading.
Select the science center in Singleplayer. Use the handset in slot 1, open Devices and look for C07.
English and Simplified Chinese are built in. The Chinese resource pack is optional.
See Signalworks-{VERSION}/README.en.md for setup and links to the English guides.
"""


def files(folder):
    for path in sorted(folder.rglob('*')):
        if path.is_file() and '__pycache__' not in path.parts and path.suffix not in ('.bak', '.pyc', '.tmp'):
            yield path


def manual():
    yield Path('README.md')
    yield Path('README.en.md')
    for folder in ('docs', 'examples'):
        for file in files(ROOT/folder):
            yield file.relative_to(ROOT)
    for name in ('AcFixture', 'CableLab', 'WirePerfQa'):
        yield Path('src/gameTest/java/com/mcdev/signalworks')/(name+'.java')


def zipped(name):
    return ZipFile(DIST/(BASE+'-'+name+'.zip'), 'w', compression=ZIP_DEFLATED, compresslevel=6)


def language_pack():
    key = 'assets/signalworks/lang/zh_cn.json'
    description = f'机械动力：信号工坊 {VERSION} · 简体中文 / Simplified Chinese'
    metadata = {'pack': {'pack_format': 34, 'description': description}}
    DIST.mkdir(parents=True, exist_ok=True)
    with ZipFile(JAR) as jar, ZipFile(ZH, 'w', compression=ZIP_DEFLATED) as pack:
        chinese = jar.read(key)
        english = jar.read(key.replace('zh_cn', 'en_us'))
        assert json.loads(chinese).keys() == json.loads(english).keys()
        assert chinese == (ROOT/'src/main/resources'/key).read_bytes()
        pack.writestr('pack.mcmeta', json.dumps(metadata, ensure_ascii=False, indent=2))
        pack.writestr('pack.png', jar.read('assets/signalworks/textures/item/handset.png'))
        pack.writestr(key, chinese)
    print('ZH', ZH, len(json.loads(chinese)), 'translations')


def play():
    with ZipFile(JAR) as jar:
        entries = jar.namelist()
        config = json.loads(jar.read('signalworks.mixins.json'))
        for group in ('mixins', 'client', 'server'):
            for name in config.get(group, []):
                path = (config['package'] + '.' + name).replace('.', '/') + '.class'
                assert path in entries, f'Missing mixin: {path}'
        assert 'com/mcdev/signalworks/Signalworks.class' in entries
        assert 'com/mcdev/signalworks/SignalPonder.class' in entries
        assert f'version="{VERSION}"' in jar.read('META-INF/neoforge.mods.toml').decode()
        assert not any('/swprobe/' in n or n.endswith(('Qa.class','Tests.class','Lab.class')) for n in entries)
        assert not any(n.startswith(('com/simibubi/', 'net/minecraft/', 'com/george_vi/')) for n in entries)
    with zipped('Play') as out, ZipFile(BUNDLE) as world:
        out.writestr(BASE+'/开始游玩.txt', WELCOME.encode('utf-8-sig'))
        out.write(JAR,'mods/'+JAR.name)
        out.write(ZH,'resourcepacks/'+ZH.name)
        assert TITLE+'/level.dat' in world.namelist()
        for name in world.namelist():
            assert name.startswith(TITLE+'/') and '..' not in name
            out.writestr('saves/'+name,world.read(name))
        for rel in manual():
            out.write(ROOT/rel,BASE+'/'+rel.as_posix())
    with ZipFile(DIST/(BASE+'-Play.zip')) as archive:
        assert archive.read('mods/'+JAR.name) == JAR.read_bytes()
        assert archive.testzip() is None
        print('PLAY',archive.filename,'entries',len(archive.namelist()),'jar',JAR.stat().st_size)


def documentation():
    with zipped('Docs') as out:
        for rel in manual():
            out.write(ROOT/rel, BASE+'/'+rel.as_posix())


def project():
    with zipped('Source') as out:
        out.write(BUNDLE, BASE+'/dist/'+BUNDLE.name)
        for path in WRAPPER:
            out.write(ROOT/path, BASE+'/'+path)
        paths = [ROOT / f for f in ('.gitignore', '.gitattributes', 'build.gradle', 'settings.gradle', 'gradle.properties', 'README.md', 'README.en.md')]
        for folder in ['src','tools','docs','examples']:
            paths.extend(files(ROOT/folder))
        for path in paths:
            out.write(path, BASE+'/'+path.relative_to(ROOT).as_posix())
    with ZipFile(DIST/(BASE+'-Source.zip')) as archive:
        assert archive.testzip() is None
        assert not any(name.endswith(('.class','.log','.mca')) for name in archive.namelist())
        print('SOURCE',archive.filename,'files',len(archive.namelist()))


def read_log(name):
    return (ROOT/'build'/(name+'.txt')).read_text(encoding='utf-8',errors='replace')


def capture_dir(name, marker):
    line = next(s for s in read_log(name).splitlines() if s.startswith(marker))
    directory = Path(line.removeprefix(marker).strip())
    assert directory.resolve().is_relative_to((ROOT/'run').resolve())
    return directory


def copy_images(src, group, mask='[0-9]*.png'):
    output = GUIDE/group
    output.mkdir(exist_ok=True,parents=True)
    for path in sorted(src.glob(mask)):
        shutil.copyfile(path,output/path.name)


def journal(name, jobs):
    lines=[]
    for job in jobs:
        rows=read_log(job).splitlines()
        lines.append('===== '+job+' =====')
        for line in rows:
            important = re.search(r'(SW_[A-Z]+[ =]|All \d+ required tests passed|Camera QA passed|BUILD SUCCESSFUL)',line)
            if important:
                row=line[important.start():].replace(str(ROOT),'.')
                row=re.sub(r'\b[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}\b','<test-id>',row)
                lines.append(row)
        lines.append('')
    (GUIDE/'logs'/(name+'.txt')).write_text('\n'.join(lines),encoding='utf-8')

def guide(args):
    import handbook
    compact = capture_dir(args.compact,'SW_VISIT visit ')
    assert 'SW_VISIT complete compact' in read_log(args.compact)
    assert (compact/'mods'/JAR.name).read_bytes() == JAR.read_bytes(), 'Small-window test used a different build'
    visit = capture_dir(args.visit,'SW_VISIT visit ')
    duo = capture_dir(args.duo,'Local client test ')
    assert 'SW_VISIT complete all' in read_log(args.visit)
    assert 'SW_PAIR verified TCP' in read_log(args.duo)
    assert 'SW_HALL complete' in read_log(args.hall)
    assert 'All 37 required tests passed' in read_log(args.server)
    assert (visit/'mods'/JAR.name).read_bytes() == JAR.read_bytes(), 'Guest used a different build'
    assert (duo/'guestQa/mods'/JAR.name).read_bytes() == JAR.read_bytes(), 'Two-player build changed'
    GUIDE.mkdir(exist_ok=True,parents=True)
    for path in (ROOT/'tools/guide').iterdir():
        if path.is_file():
            text = path.read_text(encoding='utf-8').replace('__VERSION__', VERSION)
            (GUIDE/path.name).write_text(text,encoding='utf-8')
    for rel in manual():
        target = GUIDE/rel
        target.parent.mkdir(exist_ok=True,parents=True)
        shutil.copyfile(ROOT/rel,target)
    for group,run in [('hall','exhibitionQa'),('wild','wildQa'),('wired','cameraQa'),('cable','cableQa'),
                      ('industry','industryQa'),('line','lineQa'),('smart','smartQa'),('ponder','ponderQa')]:
        copy_images(ROOT/'run'/run/'screenshots',group)
    copy_images(visit/'screenshots','visit')
    handbook.render(GUIDE, VERSION)
    copy_images(compact/'screenshots','compact')
    copy_images(duo/'guestQa/screenshots','duo')
    for pos,zone in [('0--34','lake'),('0-1','atrium'),('2-0','robots'),('-2--2','range')]:
        photo, = (visit/'screenshots').glob('signalworks-camera-'+pos+'-*.png')
        shutil.copyfile(photo,GUIDE/'visit'/('photo-'+zone+'.png'))
    for zone,radius in [('radius2',2),('radius6',6)]:
        path = ROOT/'build'/('camera-radius-'+str(radius))
        if path.exists():
            copy_images(path,zone)
    (GUIDE/'logs').mkdir(exist_ok=True)
    journal('visit',[args.visit,args.compact])
    journal('world',[args.hall])
    journal('workshop',[args.server,'ponder50a','smart50a','line50a','industry50a','cable50a'])
    journal('camera',[args.duo,'lens50a','wild50a','wild15g','wild16b'])
    journal('power',['rotor1','ac1e','heat1d','heat4d','heat8d','adapt1a','adapt4a'])
    journal('cable',['openbent1','openbent2','openbent3','hiddenbent1','hiddenbent2','hiddenbent3','wireFrame15a'])
    references = set(re.findall(r"'([a-z]+/[a-zA-Z0-9_-]+)'",(GUIDE/'guide.js').read_text(encoding='utf-8')))
    assert len(references) >= 55
    for name in references:
        file = GUIDE/(name+'.png')
        with file.open('rb') as image:
            header=image.read(24)
        expected = (960,720) if name.startswith('compact/') else (1920,1080)
        assert header[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II',header[16:])==expected, file
    for name in re.findall(r'(?:src|href)="([^"]+)"',(GUIDE/'index.html').read_text(encoding='utf-8')):
        if not name.startswith('#'):
            assert (GUIDE/name).is_file(), name
    with zipped('Guide') as out:
        for path in files(GUIDE):
            out.write(path, GUIDE.name+'/'+path.relative_to(GUIDE).as_posix())
    print('GUIDE', GUIDE/'index.html', 'linked',len(references),'original PNGs',len(list(GUIDE.rglob('*.png'))))


def publish(include_guide):
    output = ROOT/'releases'/VERSION
    output.mkdir(parents=True, exist_ok=False)
    for artifact in [JAR, BUNDLE, ZH, DIST/(BASE+'-Play.zip'), DIST/(BASE+'-Source.zip'), DIST/(BASE+'-Docs.zip')]:
        shutil.copy2(artifact,output)
    if include_guide:
        shutil.copy2(DIST/(BASE+'-Guide.zip'),output)
        shutil.copytree(GUIDE,output/GUIDE.name)
    (output/'开始游玩.txt').write_text(WELCOME,encoding='utf-8-sig')
    print('RELEASE',output)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--visit',help='Name of complete packaged tour log under build, without .txt')
    parser.add_argument('--compact',help='Name of compact 960x720 visitor log under build')
    parser.add_argument('--duo',help='Name of two-client test log under build')
    parser.add_argument('--hall',help='Name of exhibition construction log under build')
    parser.add_argument('--server',help='Name of passing GameTest log under build')
    parser.add_argument('--export',action='store_true',help='Also copy the artifacts to a new releases/<version> directory')
    options = parser.parse_args()
    if options.visit and not all((options.compact, options.duo, options.hall, options.server)):
        parser.error('A gallery also requires --compact --duo --hall --server')
    language_pack()
    if not BUNDLE.exists():
        shutil.copy2(ROOT/'dist'/BUNDLE.name, BUNDLE)
    play()
    documentation()
    project()
    if options.visit:
        guide(options)
    if options.export:
        publish(bool(options.visit))
