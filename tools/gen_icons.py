"""Material Symbols Rounded SVG 폴더를 Icons.kt 로 옮긴다. 사용: python gen_icons.py <svg폴더> <Icons.kt 경로>"""
import glob, io, os, re, sys

src, dst = sys.argv[1], sys.argv[2]
out = ['package com.personal.photocoach.ui', '',
       'import androidx.compose.foundation.Image',
       'import androidx.compose.foundation.layout.size',
       'import androidx.compose.runtime.Composable',
       'import androidx.compose.ui.Modifier',
       'import androidx.compose.ui.graphics.Color',
       'import androidx.compose.ui.graphics.ColorFilter',
       'import androidx.compose.ui.graphics.SolidColor',
       'import androidx.compose.ui.graphics.vector.ImageVector',
       'import androidx.compose.ui.graphics.vector.addPathNodes',
       'import androidx.compose.ui.graphics.vector.rememberVectorPainter',
       'import androidx.compose.ui.unit.Dp',
       'import androidx.compose.ui.unit.dp', '',
       '/**',
       ' * Material Symbols Rounded 아이콘 (Google, Apache-2.0, github.com/google/material-design-icons).',
       ' * 아이콘 라이브러리를 통째로 넣지 않고 쓰는 것만 경로 글자로 옮겼다.',
       ' * 새 아이콘: 같은 저장소 symbols/web/<이름>/materialsymbolsrounded/<이름>_24px.svg 를 받아',
       ' * tools/gen_icons.py 로 다시 만들거나, path 를 sym(...) 으로 한 줄 더한다.',
       ' */',
       'object Ic {']
for f in sorted(glob.glob(os.path.join(src, '*.svg'))):
    n = os.path.splitext(os.path.basename(f))[0]
    s = io.open(f, encoding='utf-8').read()
    paths = re.findall(r'<path d="([^"]+)"', s)
    assert len(paths) == 1, f
    big = 'viewBox="0 -960 960 960"' in s
    camel = ''.join(p.capitalize() for p in n.split('_'))
    out.append('    val %s: ImageVector by lazy { %s("%s") }' % (camel, 'sym' if big else 'sym24', paths[0]))
out += ['}', '',
        '/** 새 Material Symbols (viewBox 0 -960 960 960) */',
        'private fun sym(d: String): ImageVector =',
        '    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 960f, viewportHeight = 960f)',
        '        .addGroup(translationY = 960f)',
        '        .addPath(addPathNodes(d), fill = SolidColor(Color.White))',
        '        .clearGroup()',
        '        .build()', '',
        '/** 옛 24칸 아이콘 (viewBox 없이 24x24) */',
        'private fun sym24(d: String): ImageVector =',
        '    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)',
        '        .addPath(addPathNodes(d), fill = SolidColor(Color.White))',
        '        .build()', '',
        '/** 아이콘 하나. 색은 tint 로 */',
        '@Composable',
        'fun Icon(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Ink.Text, size: Dp = 24.dp) {',
        '    Image(',
        '        painter = rememberVectorPainter(icon),',
        '        contentDescription = null,',
        '        modifier = modifier.size(size),',
        '        colorFilter = ColorFilter.tint(tint),',
        '    )',
        '}', '']
io.open(dst, 'w', encoding='utf-8', newline='\n').write('\n'.join(out))
print('icons', sum(1 for l in out if l.startswith('    val ')))
