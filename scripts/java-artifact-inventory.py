"""Inventory the actual executable JAR; no connection strings or secrets are read."""
import argparse, hashlib, io, json, zipfile, datetime
from pathlib import Path
from urllib.parse import quote

p=argparse.ArgumentParser();p.add_argument('jar',type=Path);p.add_argument('--repository',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
index={}
for item in a.repository.rglob('*.jar'):
 parts=item.relative_to(a.repository).parts
 if len(parts)>=4:index.setdefault(item.name,[]).append(('.'.join(parts[:-3]),parts[-3],parts[-2]))
components=[];unknown=[]
with zipfile.ZipFile(a.jar) as executable:
 for name in executable.namelist():
  if not(name.startswith('BOOT-INF/lib/') and name.endswith('.jar')):continue
  data=executable.read(name);coords=index.get(Path(name).name,[])
  if Path(name).name.startswith('spring-boot-jarmode-tools-'):
   coords=[('org.springframework.boot','spring-boot-jarmode-tools',Path(name).name.removeprefix('spring-boot-jarmode-tools-').removesuffix('.jar'))]
  if len(coords)!=1:
   with zipfile.ZipFile(io.BytesIO(data)) as library:
    props=[n for n in library.namelist() if n.endswith('/pom.properties')]
    if len(props)==1:
     values=dict(line.split('=',1) for line in library.read(props[0]).decode().splitlines() if '=' in line and not line.startswith('#'))
     coords=[(values['groupId'],values['artifactId'],values['version'])]
  if len(coords)!=1:unknown.append(name);continue
  group,artifact,version=coords[0];purl=f'pkg:maven/{quote(group)}/{quote(artifact)}@{quote(version)}'
  components.append({'type':'library','group':group,'name':artifact,'version':version,'purl':purl,'bom-ref':purl,'hashes':[{'alg':'SHA-256','content':hashlib.sha256(data).hexdigest()}]})
bom={'bomFormat':'CycloneDX','specVersion':'1.6','version':1,'metadata':{'timestamp':datetime.datetime.now(datetime.timezone.utc).isoformat(),'component':{'type':'application','name':a.jar.name,'version':'working-tree','hashes':[{'alg':'SHA-256','content':hashlib.sha256(a.jar.read_bytes()).hexdigest()}]}},'components':components}
a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(bom,indent=2),encoding='utf-8')
a.output.with_suffix('.coverage.json').write_text(json.dumps({'jar':str(a.jar),'mapped':len(components),'unmapped_libraries':unknown},indent=2),encoding='utf-8')
print(json.dumps({'mapped_libraries':len(components),'unmapped':len(unknown),'output':str(a.output)}))
if unknown:raise SystemExit(1)
