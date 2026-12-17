"""Offline release gate. Verifies signing identity, not runtime device integrity."""
import argparse
import hashlib
import pathlib
import re
import subprocess

p = argparse.ArgumentParser(description=__doc__)
p.add_argument('apk', type=pathlib.Path)
p.add_argument('--signer-sha256', required=True, help='Trusted certificate SHA-256 from the existing release owner')
p.add_argument('--apksigner-jar', required=True, type=pathlib.Path)
p.add_argument('--aapt', required=True, type=pathlib.Path)
p.add_argument('--java', default='java')
args = p.parse_args()
expected = args.signer_sha256.replace(':', '').lower()
if not re.fullmatch('[0-9a-f]{64}', expected):
    p.error('Expected signer SHA-256 must contain 64 hexadecimal characters')
signed = subprocess.run([args.java, '-jar', str(args.apksigner_jar), 'verify', '--verbose', '--print-certs', str(args.apk)], capture_output=True, text=True, check=True)
signers = re.findall(r'Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)', signed.stdout)
if len(signers) != 1 or signers[0].lower() != expected:
    raise SystemExit('FAIL: APK signer does not match the trusted release certificate')
manifest = subprocess.run([str(args.aapt), 'dump', 'xmltree', str(args.apk), 'AndroidManifest.xml'], capture_output=True, text=True, check=True).stdout
def attribute(name):
    return re.search(r'android:' + name + r'\([^\n]*\)=\(type 0x12\)(0x[0-9a-fA-F]+)', manifest)
debug = attribute('debuggable')
if debug and int(debug[1], 16) != 0:
    raise SystemExit('FAIL: development/debug APK cannot pass the release gate')
for name in ['allowBackup', 'usesCleartextTraffic']:
    value = attribute(name)
    if not value or int(value[1], 16) != 0:
        raise SystemExit('FAIL: release must explicitly disable ' + name)
print('PASS: signature verified, trusted signer matched, debugging/backup/cleartext disabled')
print('APK SHA-256:', hashlib.file_digest(args.apk.open('rb'), 'sha256').hexdigest())
print('Pending separately: R8 mapping review, installed-device tests and server-verified app attestation.')
