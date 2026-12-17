import fs from 'node:fs';
import path from 'node:path';
const [inventoryPath,outputPath]=process.argv.slice(2);
if(!inventoryPath||!outputPath)throw Error('Usage: node scripts/query-java-advisories.mjs inventory.json output.json');
const inventory=JSON.parse(fs.readFileSync(inventoryPath,'utf8'));
const components=inventory.components;
const findings=[];
for(let i=0;i<components.length;i+=100){
 const batch=components.slice(i,i+100);let pending=batch.map((c,index)=>({index,query:{package:{ecosystem:'Maven',name:`${c.group}:${c.name}`},version:c.version}}));
 while(pending.length){
  const response=await fetch('https://api.osv.dev/v1/querybatch',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({queries:pending.map(p=>p.query)}),signal:AbortSignal.timeout(30000)});
  if(!response.ok)throw Error(`OSV query failed: ${response.status}`);
  const data=await response.json();if(!Array.isArray(data.results)||data.results.length!==pending.length)throw Error('Invalid OSV response');
  const next=[];
  for(let j=0;j<pending.length;j++){
   const result=data.results[j],item=pending[j];
   if(result.vulns?.length)findings.push({component:batch[item.index].purl,advisories:result.vulns});
   if(result.next_page_token)next.push({...item,query:{...item.query,page_token:result.next_page_token}});
  }
  pending=next;
 }
}
// These two Spring advisories require features the application does not use.
// Keep matches visible. Reopening either feature automatically removes this
// applicability decision and fails the gate until its framework is upgraded.
const conditional=new Map([
 ['GHSA-j9f9-w8pj-32f8','https://spring.io/security/cve-2026-47890/'],
 ['GHSA-pc63-qcmh-9cmg','https://spring.io/security/cve-2026-47884/'],
]);
function files(dir){return fs.readdirSync(dir,{withFileTypes:true}).flatMap(e=>e.isDirectory()?files(path.join(dir,e.name)):[path.join(dir,e.name)]);}
const main=files('backend/src/main').filter(f=>/\.(java|xml|yml|yaml|properties)$/.test(f));
const unsupported=/XsltView|SseEmitter|FragmentsRendering|TEXT_EVENT_STREAM|text\/event-stream|\.view\.xslt\./;
const enabled=main.some(f=>unsupported.test(fs.readFileSync(f,'utf8')));
for(const finding of findings)for(const advisory of finding.advisories){
 if(conditional.has(advisory.id)&&!enabled){advisory.applicability='NOT_APPLICABLE_TO_CURRENT_FEATURES';advisory.reason='No XSLT views or SSE fragment rendering in main application source/configuration; source gate fails if introduced.';advisory.primarySource=conditional.get(advisory.id);}
}
const blocking=findings.filter(f=>f.advisories.some(a=>a.applicability!=='NOT_APPLICABLE_TO_CURRENT_FEATURES'));
fs.writeFileSync(outputPath,JSON.stringify({checkedAt:new Date().toISOString(),source:'https://api.osv.dev/v1/querybatch',scope:'Packaged Maven libraries; condition-dependent advisory matches remain visible with applicability evidence, not suppressed',components:components.length,unsupportedSpringFeaturesDetected:enabled,blockingComponents:blocking.length,findings},null,2)+'\n');
console.log(JSON.stringify({components:components.length,componentsWithAdvisories:findings.length,blockingComponents:blocking.length,output:outputPath}));
if(blocking.length||enabled)process.exitCode=1;
