#!/usr/bin/env python3
"""Read-only APK provenance inventory. Never extracts or executes package contents."""
import argparse
from collections import Counter
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import stat
import sys
import zipfile

MIB = 1024 * 1024
MAX_DEPTH = 3
MAX_ENTRY = 128 * MIB
MAX_BYTES = 1024 * MIB
MAX_ENTRIES = 40000
SENSITIVE = {'.nsp', '.nca', '.xci', '.nro', '.nso', '.romfs', '.nsz', '.xcz', '.sav', '.jks', '.keystore', '.p12', '.pfx', '.gpg', '.pem', '.key'}
CONTAINERS = {'.zip', '.apk', '.jar', '.aar', '.whl', '.pyz'}
OPAQUE = {'.tar', '.gz', '.xz', '.bz2', '.zst', '.7z', '.rar', '.tgz', '.dat', '.bin', '.pak', '.obb', '.img'}


def file_sha(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for block in iter(lambda: f.read(MIB), b''):
            h.update(block)
    return h.hexdigest()


def classify(name, head):
    low = name.lower()
    suffix = PurePosixPath(low).suffix
    base = PurePosixPath(low).name
    if suffix in SENSITIVE or base in {'prod.keys', 'title.keys', 'id_rsa', 'id_ed25519'} or b'PRIVATE KEY-----' in head:
        return 'SINAL_SENSIVEL'
    if head[:4] in (b'PK\x03\x04', b'PK\x05\x06', b'PK\x07\x08') or suffix in CONTAINERS:
        return 'ZIP_INTERNO'
    if low.startswith('assets/profiles/') or low.endswith(('.pairs', '.seed', '.profile.bin')):
        return 'PERFIL_GRAFICO'
    if head.startswith(b'\x7fELF') or suffix in {'.so', '.a', '.o'}:
        return 'BINARIO_NATIVO'
    if head.startswith(b'dex\n') or suffix in {'.dex', '.pyc'}:
        return 'CODIGO_COMPILADO'
    if suffix in OPAQUE or head.startswith((b'\x1f\x8b', b'7z\xbc\xaf\x27\x1c', b'\xfd7zXZ\x00', b'Rar!', b'BZh', b'\x28\xb5\x2f\xfd')):
        return 'FORMATO_OPACO'
    if any(x in base for x in ('license', 'licence', 'notice', 'copying', 'copyright')) or '/lumos-notices/' in low or '/licenses/' in low:
        return 'AVISO_LICENCA'
    if suffix in {'.png', '.webp', '.jpg', '.jpeg', '.gif', '.mp3', '.ogg', '.wav', '.mp4', '.ttf', '.otf'}:
        return 'MIDIA_FONTE'
    return 'OUTRO_REVISAR'


def audit(path):
    size = path.stat().st_size
    digest = file_sha(path)
    rows, issues = [], []
    consumed = 0

    def walk(z, prefix='', depth=0):
        nonlocal consumed
        names = set()
        for entry in z.infolist():
            if len(rows) >= MAX_ENTRIES:
                issues.append('LIMITE_ENTRADAS ' + prefix)
                return
            name = entry.filename
            label = prefix + name
            if name in names:
                issues.append('NOME_DUPLICADO ' + label)
            names.add(name)
            if name.startswith(('/', '\\')) or '\\' in name or '..' in PurePosixPath(name).parts or stat.S_ISLNK((entry.external_attr >> 16) & 0xffff):
                issues.append('CAMINHO_INSEGURO ' + label)
            if entry.is_dir():
                continue
            row = {'path': label, 'size': entry.file_size, 'depth': depth, 'sha256': None, 'kind': 'NAO_LIDO'}
            rows.append(row)
            if entry.flag_bits & 1 or entry.file_size > MAX_ENTRY or consumed + entry.file_size > MAX_BYTES:
                issues.append('NAO_LIDO_POR_LIMITE_OU_CRIPTOGRAFIA ' + label)
                continue
            try:
                with z.open(entry) as f:
                    head = f.read(512)
                    h = hashlib.sha256(head)
                    kind = classify(name, head)
                    row['kind'] = kind
                    data = bytearray(head) if kind == 'ZIP_INTERNO' or head[:4] in (b'PK\x03\x04', b'PK\x05\x06', b'PK\x07\x08') else None
                    actual = len(head)
                    while True:
                        block = f.read(MIB)
                        if not block:
                            break
                        actual += len(block)
                        if actual > entry.file_size or consumed + actual > MAX_BYTES:
                            raise ValueError('limite de expansao')
                        h.update(block)
                        if data is not None:
                            data.extend(block)
                    consumed += actual
                    if actual != entry.file_size:
                        raise ValueError('tamanho divergente')
                    row['sha256'] = h.hexdigest()
                if data is not None:
                    if depth >= MAX_DEPTH:
                        issues.append('ZIP_NAO_INSPECIONADO_PROFUNDIDADE ' + label)
                    else:
                        with zipfile.ZipFile(io.BytesIO(data)) as inner:
                            walk(inner, label + '!/', depth + 1)
            except (OSError, RuntimeError, ValueError, NotImplementedError, zipfile.BadZipFile) as exc:
                issues.append('ERRO_LEITURA ' + label + ': ' + type(exc).__name__)

    with zipfile.ZipFile(path) as z:
        walk(z)
    if file_sha(path) != digest:
        issues.append('APK_MUDOU_DURANTE_AUDITORIA')
    return {'sha256': digest, 'apk_bytes': size, 'rows': rows, 'issues': issues, 'bytes_lidos': consumed}


def render(report, expected=None):
    rows = report['rows']
    counts = Counter(r['kind'] for r in rows)
    sizes = Counter()
    for r in rows:
        sizes[r['kind']] += r['size']
    matches = expected is None or report['sha256'].lower() == expected.lower()
    lines = ['LUMOS AUDITORIA DE DISTRIBUICAO V2', 'SHA256_APK: ' + report['sha256'], 'BYTES_APK: ' + str(report['apk_bytes']), 'HASH_ESPERADO: ' + ('NAO_INFORMADO' if expected is None else ('IGUAL' if matches else 'DIVERGENTE')), 'ENTRADAS_APK: ' + str(sum(r['depth'] == 0 for r in rows)), 'ENTRADAS_INTERNAS: ' + str(sum(r['depth'] > 0 for r in rows)), 'BYTES_LIDOS: ' + str(report['bytes_lidos']), '']
    for k in sorted(counts):
        lines.append(f'{k}: {counts[k]} arquivos, {sizes[k]} bytes')
    lines.append('\n=== PENDENCIAS DE LEITURA ===')
    lines.extend(json.dumps(i, ensure_ascii=True) for i in report['issues'])
    lines.append('ERROS_OU_LIMITES: ' + str(len(report['issues'])))
    lines.append('\n=== INVENTARIO SHA256 (NOMES, SEM CONTEUDO) ===')
    lines.extend(json.dumps(r, ensure_ascii=True, sort_keys=True) for r in rows)
    lines += ['', 'DISTRIBUICAO: PENDENTE_DE_PROVENIENCIA_E_LICENCAS', 'Este inventario nao comprova licenca, ausencia de dados privados ou correspondencia de fonte.', 'Nenhum arquivo foi extraido, executado, removido ou alterado.']
    return '\n'.join(lines) + '\n', matches and not report['issues']


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('apk', type=Path)
    p.add_argument('--expected-sha256')
    p.add_argument('--output', type=Path, required=True)
    a = p.parse_args()
    if a.output.resolve() == a.apk.resolve():
        p.error('o relatorio nao pode sobrescrever o APK')
    if a.expected_sha256 and (len(a.expected_sha256) != 64 or any(c not in '0123456789abcdefABCDEF' for c in a.expected_sha256)):
        p.error('SHA256 esperado invalido')
    try:
        report = audit(a.apk)
        rendered, ok = render(report, a.expected_sha256)
        with a.output.open('x', encoding='utf-8') as f:
            f.write(rendered)
    except (OSError, zipfile.BadZipFile) as e:
        print('AUDITORIA_FALHOU:', type(e).__name__, file=sys.stderr)
        return 1
    print('\n'.join(rendered.splitlines()[:8]))
    print('INVENTARIO_COMPLETO' if ok else 'INVENTARIO_COM_PENDENCIAS')
    print('DISTRIBUICAO_PENDENTE; APK_INALTERADO')
    print('RELATORIO:', a.output)
    return 0 if ok else 2


if __name__ == '__main__':
    sys.exit(main())
