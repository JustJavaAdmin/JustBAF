import { readFileSync } from 'node:fs';
import { Script, createContext } from 'node:vm';
import assert from 'node:assert/strict';

// Contract tests for progressive enhancement, not a browser/layout substitute.
class Element {
  constructor(tag, text='') {this.tag=tag;this.textContent=text;this.children=[];this.events={};this.value='';this.attributes={};}
  append(...children) {this.children.push(...children);}
  add(option) {if(this.children.length===0)this.value=option.value;this.children.push(option);}
  replaceChildren(...children) {this.children=children;this.value='';}
  setAttribute(key,value) {this.attributes[key]=value;}
  addEventListener(type,action) {this.events[type]=action;}
  focus() {}
  remove() {}
}
function descendants(root) {return [root,...root.children.flatMap(child=>child instanceof Element?descendants(child):[])];}
function scenarioHarness(original='[]') {
  const source=new Element('textarea'),fields=new Element('textarea'),output=new Element('textarea');
  source.value=JSON.stringify({userTasks:{review:{actions:['APPROVE','REJECT']}},endOutcomes:{approved:'APPROVED',rejected:'REJECTED'}});
  fields.value=JSON.stringify([{key:'amount',label:'Amount',type:'DECIMAL',initial:'123456789012345.1234',options:[]}]);output.value=original;
  let root;output.closest=()=>({before:element=>{root=element;}});
  const document={getElementById:id=>({'scenario-blueprint':source,'scenario-fields':fields,scenarios:output})[id],
    createElement:tag=>new Element(tag),createTextNode:text=>new Element('text',text)};
  class Option extends Element {constructor(title,value){super('option',title);this.value=value;}}
  const context=createContext({document,Option});
  new Script(readFileSync(new URL('../src/main/resources/static/js/scenario-designer.js',import.meta.url),'utf8')).runInContext(context);
  assert.ok(root,'Guided editor must initialize');
  const click=text=>{const button=descendants(root).find(e=>e.tag==='button'&&e.textContent===text);assert.ok(button,text);button.events.click();};
  return {output,click,elements:()=>descendants(root)};
}
export function verifyFrontendContracts() {
  const results=[];
  for(const file of ['experience.js','process-designer.js','model-preview.js','audit-experience.js','schema-designer.js','scenario-designer.js']) {
    new Script(readFileSync(new URL('../src/main/resources/static/js/'+file,import.meta.url),'utf8'),{filename:file});results.push(file+': syntax');
  }
  const h=scenarioHarness();h.click('Add visited task');h.click('Add scenario to test set');
  const result=JSON.parse(h.output.value)[0];assert.deepEqual(Object.keys(result).sort(),['expectedOutcome','name','startData','steps']);
  assert.equal(result.startData.amount,'123456789012345.1234');assert.equal(result.steps[0].activityId,'review');assert.equal(result.steps[0].action,'APPROVE');assert.deepEqual(result.steps[0].fields,{});results.push('Guided scenario emits the Java contract and exact decimal strings');
  const original='[{"name":"Existing","startData":{"amount":123456789012345.1234},"steps":[],"expectedOutcome":"APPROVED"}]';
  const preserved=scenarioHarness(original);preserved.click('Add scenario to test set');assert.ok(preserved.output.value.startsWith(original.slice(0,-1)));results.push('Adding a scenario preserves existing numeric JSON bytes');
  const invalid=scenarioHarness('{bad');invalid.click('Add scenario to test set');assert.equal(invalid.output.value,'{bad');results.push('Invalid existing scenario content is retained');
  const patch=scenarioHarness();patch.click('Add visited task');const patchInput=patch.elements().find(e=>e.tag==='textarea');patchInput.value='{"amount":3.14}';patch.click('Add scenario to test set');assert.equal(patch.output.value,'[]');
  patchInput.value='{"amount":"123456789012345.1234"}';patch.click('Add scenario to test set');assert.equal(JSON.parse(patch.output.value)[0].steps[0].fields.amount,'123456789012345.1234');results.push('Numeric patches require exact strings and quoted decimals survive');
  return results;
}
