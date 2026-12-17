from pathlib import Path
import json,re,os
root=Path.cwd().resolve();docs=root/'docs'
moves={n:'docs/'+n for n in ['EMAIL_OTP_SETUP.md','LOCAL_SETUP.md','PHASE_SETUP.md','PRODUCT_PORTFOLIO.txt','PRODUCTION_READINESS_TRACKER.md','SETUP.md','TP_cred.txt']}
moves.update({'output/pdf/FlexiRides_Development_Estimate.pdf':'docs/shareable/FlexiRides_Development_Estimate.pdf','tmp/pdfs/create_estimate.py':'scripts/create-development-estimate-pdf.py'})
updated=[]
for path in [root/'README.md',root/'SECURITY.md',root/'mobile/README.md']+list(docs.rglob('*.md'))+list(docs.rglob('*.txt')):
 if not path.exists():continue
 raw=path.read_bytes()
 try:text=raw.decode('utf-8-sig');encoding='utf-8'
 except UnicodeDecodeError:text=raw.decode('cp1252');encoding='cp1252'
 original=text;target=root/moves.get(path.relative_to(root).as_posix(),path.relative_to(root).as_posix())
 def link(m):
  label,url=m.groups()
  if '://' in url or url.startswith(('#','mailto:')):return m.group(0)
  pure,sep,anchor=url.partition('#');resolved=(path.parent/pure).resolve()
  try:rel=resolved.relative_to(root).as_posix()
  except ValueError:return m.group(0)
  if rel in moves:resolved=root/moves[rel]
  elif target==path:return m.group(0)
  if not resolved.exists() and rel not in moves:return m.group(0)
  return f'[{label}]({os.path.relpath(resolved,target.parent).replace(chr(92),"/")}{sep}{anchor})'
 text=re.sub(r'\[([^\]]+)\]\(([^)]+)\)',link,text)
 if text!=original:path.write_text(text,encoding=encoding);updated.append(path.relative_to(root).as_posix())
actual={}
for old,new in moves.items():
 src=root/old;dst=root/new
 if not src.exists():continue
 if dst.exists():raise RuntimeError(new)
 dst.parent.mkdir(parents=True,exist_ok=True);src.rename(dst);actual[old]=new
p=root/'scripts/create-development-estimate-pdf.py'
if p.exists():
 s=p.read_text(encoding='utf-8-sig').replace("root/'output/pdf/FlexiRides_Development_Estimate.pdf'","root/'docs/shareable/FlexiRides_Development_Estimate.pdf'").replace('root=Path.cwd()',"root=Path(__file__).resolve().parents[1]")
 p.write_text(s,encoding='utf-8')
candidates=[root/'hoopr-web-build.zip',root/'output/apk/FlexiRides-0.2.9-new-key.apk']+list((root/'.tools').glob('*.zip'))+list((root/'.local').glob('*.apk'))+list((root/'.local').glob('apk028-part-*'))+list((root/'tmp/pdfs').glob('*.png'))
deleted=[]
for path in candidates:
 if not path.resolve().is_relative_to(root) or not path.is_file():continue
 deleted.append({'path':path.relative_to(root).as_posix(),'bytes':path.stat().st_size});path.unlink()
report={'date':'2026-12-11','moves':actual,'updated_link_files':updated,'deleted':deleted,'reclaimed_bytes':sum(x['bytes'] for x in deleted)}
(docs/'maintenance').mkdir(exist_ok=True)
(docs/'maintenance/cleanup-2026-12-11.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
print(f'Moved {len(actual)} files; deleted {len(deleted)} files; reclaimed {report["reclaimed_bytes"]/1024**2:.1f} MiB.')
