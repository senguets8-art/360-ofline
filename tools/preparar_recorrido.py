#!/usr/bin/env python3
"""Incorpora un ZIP exportado por Navega360 Studio V4.8 al APK Android.

Uso: python3 tools/preparar_recorrido.py /ruta/al/recorrido.zip
No descarga ninguna foto; las copia desde el ZIP exportado localmente.
"""
import json
import re
import shutil
import sys
import zipfile
from pathlib import Path, PurePosixPath

BASE = Path(__file__).resolve().parents[1]
TARGET = BASE / 'app' / 'src' / 'main' / 'assets' / 'tour'
MAX_BYTES = 1600 * 1024 * 1024
MAX_FILE = 300 * 1024 * 1024
PAN_JS = 'https://cdn.jsdelivr.net/npm/pannellum@2.5.7/build/pannellum.js'
PAN_CSS = 'https://cdn.jsdelivr.net/npm/pannellum@2.5.7/build/pannellum.css'


def validate_media(path: str) -> str:
    if not isinstance(path, str) or not re.fullmatch(r'assets/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*', path):
        raise ValueError(f'Ruta de recurso inválida o externa: {path!r}. No se pueden almacenar URLs remotas en un APK offline.')
    return path


def main(zip_path: Path) -> None:
    if not zip_path.is_file():
        raise FileNotFoundError('No se encontró el ZIP del recorrido: ' + str(zip_path))
    with zipfile.ZipFile(zip_path) as archive:
        bad = archive.testzip()
        if bad:
            raise ValueError('El ZIP está dañado en el archivo: ' + bad)
        infos = [i for i in archive.infolist() if not i.is_dir()]
        if sum(i.file_size for i in infos) > MAX_BYTES or any(i.file_size > MAX_FILE for i in infos):
            raise ValueError('El contenido es demasiado grande para el instalador. Optimiza las fotos antes de exportar.')
        names = {i.filename for i in infos}
        for name in names:
            pure = PurePosixPath(name)
            if pure.is_absolute() or '..' in pure.parts or '\\' in name:
                raise ValueError('Ruta insegura dentro del ZIP: ' + name)
        required = ['index.html', 'viewer.css', 'viewer.js', 'tour.json']
        if not set(required).issubset(names):
            raise ValueError('Este no es el ZIP público de Navega360 V4.8. Faltan: ' +
                             ', '.join(sorted(set(required) - names)))
        manifest = json.loads(archive.read('tour.json').decode('utf-8-sig'))
        scenes = manifest.get('scenes', [])
        if not isinstance(scenes, list) or not scenes:
            raise ValueError('tour.json no contiene escenas válidas.')
        media = set()
        for scene in scenes:
            for key in ('path', 'previewPath', 'thumbPath'):
                if scene.get(key):
                    media.add(validate_media(scene[key]))
            for hotspot in scene.get('hotspots', []):
                if hotspot.get('iconPath'):
                    media.add(validate_media(hotspot['iconPath']))
        if manifest.get('music') and manifest['music'].get('path'):
            media.add(validate_media(manifest['music']['path']))
        missing = media - names
        if missing:
            raise ValueError('Faltan archivos multimedia en el ZIP: ' + ', '.join(sorted(missing)[:12]))

        html = archive.read('index.html').decode('utf-8')
        if PAN_JS not in html or PAN_CSS not in html:
            raise ValueError('No se encontró la versión esperada de Pannellum; revisa el ZIP exportado por V4.8.')
        html = html.replace(PAN_JS, './vendor/pannellum.js').replace(PAN_CSS, './vendor/pannellum.css')
        html = re.sub(r'<link\s+rel="preconnect"\s+href="https://cdn\.jsdelivr\.net"\s*/?>', '', html)
        html = html.replace('/publicador/viewer.css', './viewer.css').replace('/publicador/viewer.js', './viewer.js')
        if '<meta name="navega-static" content="true">' not in html:
            html = html.replace('</head>', '<meta name="navega-static" content="true">\n</head>')
        # Rechazar dependencias remotas de ejecución no contempladas (los enlaces de hotspots son datos, no dependencias).
        if re.search(r'<(?:script|link)[^>]+(?:src|href)\s*=\s*["\']https?://', html, flags=re.IGNORECASE):
            raise ValueError('El visor exportado todavía tiene dependencias web externas.')
        vendor = TARGET / 'vendor'
        for dependency in ('pannellum.js', 'pannellum.css'):
            if not (vendor / dependency).is_file():
                raise ValueError('Falta ' + dependency + ': el workflow debe descargar la biblioteca ANTES de importar el ZIP.')
        for file in ('index.html', 'viewer.css', 'viewer.js', 'tour.json'):
            output = TARGET / file
            output.parent.mkdir(parents=True, exist_ok=True)
            if file == 'index.html':
                output.write_text(html, encoding='utf-8')
            else:
                with archive.open(file) as source, output.open('wb') as dest:
                    shutil.copyfileobj(source, dest)
        for name in sorted(media):
            destination = TARGET / name
            destination.parent.mkdir(parents=True, exist_ok=True)
            with archive.open(name) as source, destination.open('wb') as dest:
                shutil.copyfileobj(source, dest, length=2 * 1024 * 1024)
        size = sum(archive.getinfo(n).file_size for n in media)
        print(f'RECORRIDO OFFLINE PREPARADO: {len(scenes)} escenas, {len(media)} recursos, {size/1024/1024:.1f} MiB.')
        print('Los hotspots y la música son locales. Los enlaces web externos solo funcionan con internet.')
        print('Página de inicio en el APK: app/src/main/assets/tour/index.html')


if __name__ == '__main__':
    if len(sys.argv) != 2:
        sys.exit('Uso: python tools/preparar_recorrido.py recorrido.zip')
    try:
        main(Path(sys.argv[1]))
    except (OSError, ValueError, zipfile.BadZipFile, json.JSONDecodeError) as ex:
        sys.exit('ERROR: ' + str(ex))
