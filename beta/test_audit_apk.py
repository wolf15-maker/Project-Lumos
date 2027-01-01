import hashlib
import io
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile
from audit_apk import audit, render


def archive(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, 'w', zipfile.ZIP_DEFLATED) as z:
        for name, data in entries:
            z.writestr(name, data)
    return buf.getvalue()


class AuditTest(unittest.TestCase):
    def run_audit(self, entries):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / 'sample.apk'
            original = archive(entries)
            p.write_bytes(original)
            report = audit(p)
            self.assertEqual(p.read_bytes(), original)
            self.assertEqual(report['sha256'], hashlib.sha256(original).hexdigest())
            return report

    def test_nested_and_hash(self):
        r = self.run_audit([('assets/profiles/test.seed', b'profile'), ('assets/tools.zip', archive([('lib/example.so', b'\x7fELFexample'), ('license.txt', b'notice')])), ('assets/a.bin', b'opaque')])
        self.assertEqual(len(r['rows']), 5)
        self.assertFalse(r['issues'])
        self.assertEqual(r['rows'][2]['kind'], 'BINARIO_NATIVO')
        self.assertEqual(r['rows'][2]['sha256'], hashlib.sha256(b'\x7fELFexample').hexdigest())
        output, ok = render(r, r['sha256'])
        self.assertTrue(ok)
        self.assertIn('PENDENTE_DE_PROVENIENCIA_E_LICENCAS', output)
        self.assertFalse(render(r, '0' * 64)[1])

    def test_hidden_zip_and_sensitive_name(self):
        r = self.run_audit([('assets/data.seed', archive([('key.p12', b'synthetic')]))])
        self.assertEqual([x['kind'] for x in r['rows']], ['ZIP_INTERNO', 'SINAL_SENSIVEL'])

    def test_insecure_and_broken(self):
        r = self.run_audit([('../outside', b'x'), ('assets/broken.zip', b'not zip')])
        self.assertEqual(len(r['issues']), 2)
        self.assertFalse(render(r)[1])

    def test_duplicate(self):
        with warnings.catch_warnings():
            warnings.simplefilter('ignore', UserWarning)
            r = self.run_audit([('a', b'a'), ('a', b'b')])
        self.assertTrue(any('NOME_DUPLICADO' in i for i in r['issues']))

    def test_depth(self):
        x = archive([('leaf', b'hello')])
        for _ in range(5):
            x = archive([('nested.zip', x)])
        r = self.run_audit([('outer.zip', x)])
        self.assertTrue(any('PROFUNDIDADE' in i for i in r['issues']))


if __name__ == '__main__':
    unittest.main()
