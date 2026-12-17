import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
import ts from 'typescript';

const jsx=(type,props)=>({type,props:props||{}});
const native={View:'View',ScrollView:'ScrollView',Pressable:'Pressable',Modal:'NativeModal',Text:'NativeText',TextInput:function NativeInput(){},Platform:{OS:'android'},StyleSheet:{flatten:styles=>Object.assign({},...[styles].flat(Infinity).filter(Boolean))}};
const states=[];
function load(name, overrides={}) {
  const output=ts.transpileModule(readFileSync(new URL(`../src/${name}.tsx`,import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.CommonJS,jsx:ts.JsxEmit.ReactJSX,target:ts.ScriptTarget.ES2022}}).outputText;
  const exports={};
  vm.runInNewContext(output,{exports,require:module=>{
    if(module in overrides)return overrides[module];
    if(module==='react')return {forwardRef:fn=>fn,useState:initial=>[initial,v=>states.push(v)]};
    if(module==='react/jsx-runtime')return {jsx,jsxs:jsx,Fragment:'Fragment'};
    if(module==='react-native')return native;
    if(module==='@expo/vector-icons')return {Ionicons:'Icon'};
    if(module==='./Typography')return {Text:'Text'};
    if(module==='./AppModal')return {Modal:'Modal'};
    if(module==='./ui')return {Button:'Button'};
    throw new Error(`Unexpected dependency ${module}`);
  }});
  return exports;
}
function nodes(tree){if(!tree||typeof tree!=='object')return [];return [tree,...[tree.props?.children].flat(Infinity).flatMap(nodes)];}
const select=load('SelectField').SelectField;
test('dropdown renders named route options and selecting one returns its value and closes',()=>{
  let chosen;
  const tree=select({label:'Choose a ride',value:'',options:[{value:'',label:'Choose a ride'},{value:'office',label:'Indore → Ujjain'},{value:'home',label:'Ujjain → Indore'}],onChange:v=>{chosen=v;}});
  const rows=nodes(tree).filter(n=>n.props.accessibilityRole==='radio');
  assert.deepEqual(rows.map(n=>n.props.accessibilityLabel),['Choose a ride','Indore → Ujjain','Ujjain → Indore']);
  assert.equal(nodes(rows[1]).find(n=>n.type==='Text').props.style.color,'#142D4E');
  rows[1].props.onPress();assert.equal(chosen,'office');assert.equal(states.at(-1),false);
});
test('blank option labels get visible fallbacks and duplicate values are removed',()=>{
  const tree=select({label:'Boarding point',value:'Nanakheda',options:[{value:'',label:' '},{value:'Nanakheda',label:''},{value:'Nanakheda',label:'Duplicate'}],onChange:()=>{}});
  const rows=nodes(tree).filter(n=>n.props.accessibilityRole==='radio');
  assert.deepEqual(rows.map(n=>n.props.accessibilityLabel),['Select boarding point','Nanakheda']);
  assert.equal(rows[1].props.accessibilityState.selected,true);
});
test('empty dropdown shows a message and retains Close',()=>{
  const tree=select({label:'Vehicle',value:'',options:[],onChange:()=>{}});
  assert.ok(nodes(tree).some(n=>n.props.children==='No options available.'));
  assert.ok(nodes(tree).some(n=>n.type==='Button'&&n.props.label==='Close'));
});
test('legacy dropdown delegates to the same labeled selector',()=>{
  const Dropdown=load('dropdown',{'./SelectField':{SelectField:'SelectField'}}).Dropdown;
  const tree=Dropdown({label:'Point',values:['',' Nanakheda ','Nanakheda'],selected:'',change:()=>{}});
  assert.deepEqual(Array.from(tree.props.options,o=>o.label),['Any','Nanakheda']);
});
test('Android popups use hardware acceleration without the fade layer',()=>{
  const Modal=load('AppModal').Modal;
  const tree=Modal({visible:true,animationType:'fade',children:'content'});
  assert.equal(tree.type,'NativeModal');assert.equal(tree.props.hardwareAccelerated,true);
  assert.equal(tree.props.animationType,'none');assert.equal(tree.props.children,'content');
});
test('text has readable defaults even without inherited modal typography',()=>{
  native.TextInput.State={};
  const Text=load('Typography').Text;
  for(const style of [undefined,{color:'#fff',fontSize:14,fontWeight:'600'}]){
    const tree=Text({style,children:'Visible option'},null);
    const result=native.StyleSheet.flatten(tree.props.style);
    assert.equal(result.color,'#142D4E');assert.ok(result.fontSize>=14);
    assert.equal(result.fontFamily,style?'InterSemiBold':'Inter');
  }
});
test('Find Ride contains no boarding/drop-off selectors while booking retains both',()=>{
  const source=readFileSync(new URL('../src/rides.tsx',import.meta.url),'utf8');
  const search=source.slice(source.indexOf('export function Rides('),source.indexOf('export function Route('));
  assert.doesNotMatch(search,/label=["'](?:Boarding|Dropping) point/);
  const booking=readFileSync(new URL('../src/seatBooking.tsx',import.meta.url),'utf8');
  assert.match(booking,/label="Boarding point"/);assert.match(booking,/label="Dropping point"/);
});

