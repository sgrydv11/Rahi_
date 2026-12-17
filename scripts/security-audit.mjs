import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import {execFileSync} from 'node:child_process';
import {createRequire} from 'node:module';

const root=path.resolve(import.meta.dirname,'..');
const failures=[];
const check=(ok,message)=>{if(!ok)failures.push(message);};
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
// Only tracked/non-ignored working files. Never print credential values.
const files=[...new Set(execFileSync('git',['ls-files','--cached','--others','--exclude-standard','-z'],{cwd:root,encoding:'utf8'}).split('\0').filter(Boolean))];
const secretPatterns=[
 ['private key',/-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----/],
 ['Brevo private key',/xkeysib-[a-zA-Z0-9]{30,}-[a-zA-Z0-9]+/],
 ['Stripe live secret',/sk_live_[a-zA-Z0-9]{16,}/],
 ['Google service account',/"type"\s*:\s*"service_account"/],
];
for(const file of files){
 const absolute=path.join(root,file);
 if(!fs.existsSync(absolute)||!fs.statSync(absolute).isFile())continue;
 check(!/\.(?:jks|keystore)$/i.test(file)&&!/(?:^|\/)credentials\.json$/.test(file),`Signing credential must not be tracked: ${file}`);
 if(fs.statSync(absolute).size>2_000_000)continue;
 const data=fs.readFileSync(absolute);if(data.includes(0))continue;
 const text=data.toString('utf8');
 for(const [label,re] of secretPatterns)check(!re.test(text),`${label} detected in ${file}; redact and rotate outside this tool`);
}
const require=createRequire(import.meta.url);
const config=require('../mobile/app.config.js')({config:JSON.parse(read('mobile/app.json')).expo});
const properties=config.plugins.find(p=>Array.isArray(p)&&p[0]==='expo-build-properties')?.[1]?.android;
check(properties?.enableMinifyInReleaseBuilds===true,'Release R8 minification must be enabled');
check(properties?.enableShrinkResourcesInReleaseBuilds===true,'Release resource shrinking must be enabled');
check(properties?.usesCleartextTraffic===false,'Release cleartext traffic must be disabled');
check(config.android.allowBackup===false,'Android app backup must be disabled');
check(config.jsEngine==='hermes','Native bundle must use Hermes');
const vite=read('frontend/vite.config.ts');
check(/sourcemap:\s*false/.test(vite),'Web production source maps must be disabled');
const eas=JSON.parse(read('mobile/eas.json'));
for(const profile of ['preview','production'])check(eas.build[profile]?.developmentClient!==true,`${profile} must not distribute a development client`);
for(const profile of ['preview','production'])check(/^https:\/\//.test(eas.build[profile]?.env?.EXPO_PUBLIC_API_BASE_URL||''),`${profile} requires an explicit HTTPS API`);
const out=path.join(root,'frontend/dist');
function walk(dir){return fs.existsSync(dir)?fs.readdirSync(dir,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(dir,e.name)):[path.join(dir,e.name)]):[];}
for(const file of walk(out)){
 check(!file.endsWith('.map'),`Public source map: ${path.relative(root,file)}`);
 check(!/\.(pem|jks|keystore|sql)$/i.test(file),`Private artifact in web assets: ${path.relative(root,file)}`);
}
if(process.argv.includes('--inventory')){
 const inventory={generatedAt:new Date().toISOString(),scope:'npm lockfile package metadata; not a legal clearance or native/Maven transitive license audit',packages:[],assets:[]};
 for(const client of ['frontend','mobile']){
  const lock=JSON.parse(read(`${client}/package-lock.json`));
  for(const [location,pkg] of Object.entries(lock.packages||{}))if(location){
   let license=pkg.license,licenseSource='lockfile';
   const manifest=path.join(root,client,location,'package.json');
   if(!license&&fs.existsSync(manifest)){
    const installed=JSON.parse(fs.readFileSync(manifest,'utf8'));
    if(installed.version===pkg.version){
     license=installed.license||installed.licenses;
     if(Array.isArray(license))license=license.map(l=>typeof l==='string'?l:l.type).join(' OR ');
     licenseSource='installed package metadata; manual notice review required';
    }
   }
   inventory.packages.push({client,location,version:pkg.version,license:license||'REVIEW_REQUIRED',licenseSource,dev:!!pkg.dev});
  }
 }
 for(const dir of ['frontend/public','mobile/assets'])for(const absolute of walk(path.join(root,dir))){
  const data=fs.readFileSync(absolute);inventory.assets.push({path:path.relative(root,absolute).replaceAll('\\','/'),bytes:data.length,sha256:crypto.createHash('sha256').update(data).digest('hex')});
 }
 fs.mkdirSync(path.join(root,'docs/security'),{recursive:true});
 fs.writeFileSync(path.join(root,'docs/security/dependency-and-asset-inventory.json'),JSON.stringify(inventory,null,2)+'\n');
 console.log(`Inventory: ${inventory.packages.length} dependency entries, ${inventory.assets.length} assets; ${inventory.packages.filter(p=>p.license==='REVIEW_REQUIRED').length} licenses need review.`);
}
if(failures.length){console.error(failures.join('\n'));process.exitCode=1;}
else console.log(`Security source/artifact baseline passed (${files.length} files). This is not a penetration test or runtime attestation.`);
