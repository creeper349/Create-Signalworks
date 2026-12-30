"""Generate the navigable offline manual from the project documentation."""
from html import escape
import re
import json
from pathlib import Path
from markdown_it import MarkdownIt

BOOKS = {
    'README': '设备手册',
    'docs/Exhibition': '参观手册',
    'docs/Ponder': '思索图解',
    'docs/Robots': '机器人',
    'docs/Benchmarks': '联调实测',
}


def ponder(guide):
    main = Path(__file__).resolve().parents[1]/'src/main'
    source = (main/'java/com/mcdev/signalworks/SignalPonder.java').read_text(encoding='utf-8')
    guides = re.findall(r'new Guide\("(\w+)","([^"]+)"',source)
    lang = json.loads((main/'resources/assets/signalworks/lang/zh_cn.json').read_text(encoding='utf-8'))
    count = len(set(item for _, items in guides for item in items.split()))
    chapters = ['# Create 思索图解',
                f'在物品栏指向下列任意物品，按住 **W** 查看游戏内演示。共 {len(guides)} 个场景，可从 {count} 种物品进入。下面按游戏里的顺序列出每一步，点击图片可打开原始截图。']
    for number, (key, items) in enumerate(guides, 1):
        prefix = 'signalworks.ponder.' + key + '.'
        title = lang[prefix+'header']
        parts = [lang.get('item.signalworks.'+s) or lang['block.signalworks.'+s] for s in items.split()]
        chapters += [f'## {number:02d}　{title}', '**从这些物品进入**　' + '、'.join(parts)]
        shots = []
        for suffix, moment in [('', '布置'), ('-end','完成')]:
            img = f'../ponder/{number:02d}-{key}{suffix}.png'
            assert (guide/'docs'/img).is_file()
            shots.append(f'[![{title} · {moment}]({img})]({img})')
        chapters.append(' '.join(shots))
        steps = [lang[k] for k in sorted(lang) if k.startswith(prefix+'text_')]
        chapters.append('\n'.join(f'{i}. {step}' for i, step in enumerate(steps, 1)))
    (guide/'docs/Ponder.md').write_text('\n\n'.join(chapters)+'\n',encoding='utf-8')


def render(guide, version):
    ponder(guide)
    md = MarkdownIt('commonmark', {'html': False}).enable('table')
    base = (guide/'index.html').read_text(encoding='utf-8')
    brand = re.search('<a class="brand".*?</a>',base,re.S)[0]
    for book, label in BOOKS.items():
        path = guide/(book+'.md')
        home = '../' if path.parent != guide else ''
        raw = path.read_text(encoding='utf-8')
        content = md.render(raw).replace('<img src=', '<img loading="lazy" src=')
        content = content.replace('.md">','.html">').replace('href="examples"','href="docs/Robots.html#part3"')
        content = content.replace('<table>', '<div class="tableWrap"><table>').replace('</table>', '</table></div>')
        sections = []

        def number(match):
            title = match[1]
            ident = f'part{len(sections)+1}'
            sections.append(f'<a href="#{ident}">{title}</a>')
            return f'<h2 id="{ident}">{title}</h2>'

        content = re.sub(r'<h2>(.*?)</h2>', number, content)
        top = brand.replace('href="#tour"', f'href="{home}index.html"')
        tabs = ''.join(f'<a href="{home}{name}.html" class="{"active" if key==label else ""}">{key}</a>'
                       for name,key in BOOKS.items())
        html = f"""<!doctype html>
<html lang="zh-CN"><head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{escape(label)} · 信号工坊 {version}</title>
<link rel="stylesheet" href="{home}guide.css">
<link rel="stylesheet" href="{home}book.css">
</head><body id="top">
<header>{top}<nav aria-label="手册">{tabs}</nav></header>
<main class="manual">
  <aside class="contents"><a href="{home}index.html">← 回到科技馆</a>
    <div>{''.join(sections)}</div>
    <a class="source" href="{path.name}">Markdown 原文 ↗</a>
  </aside>
  <article>
    <p class="eyebrow">SIGNALWORKS　 /　 {escape(label)}</p>
    {content}
  </article>
</main>
<footer><span>信号工坊　 /　 SIGNALWORKS {version}</span><a href="#top">回到顶部 ↑</a></footer>
</body></html>"""
        for link in re.findall(r'href="([^"]+)"',html):
            if link.startswith('#'):
                assert f'id="{link[1:]}"' in html, link
            elif '.html' not in link:
                assert (path.parent/link).is_file(), link
        path.with_suffix('.html').write_text(html,encoding='utf-8')
