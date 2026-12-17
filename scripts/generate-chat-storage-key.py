"""Create a private local key-ring file. Never prints key material or overwrites a key."""
import base64
import json
import os
import pathlib
import secrets
import datetime

root=pathlib.Path(__file__).resolve().parents[1]
folder=root/'.local'
folder.mkdir(exist_ok=True)
destination=folder/'chat-storage-key-ring.json'
key_id='k'+datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%d')
data={'activeKeyId':key_id,'keys':{key_id:base64.b64encode(secrets.token_bytes(32)).decode('ascii')}}
try:
    handle=os.open(destination,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
except FileExistsError:
    raise SystemExit('Key file already exists; it was preserved. Do not regenerate or discard a key used by stored messages.')
with os.fdopen(handle,'w',encoding='utf-8') as output:
    json.dump(data,output,indent=2)
    output.write('\n')
print('Private key ring created in .local/chat-storage-key-ring.json. No key material printed.')
print('Back up privately before deployment; set Render secret variables directly, never in Git or chat.')
