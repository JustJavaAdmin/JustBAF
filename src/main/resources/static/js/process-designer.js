(() => {
  'use strict';
  const file = document.getElementById('modelFile');
  if (!file) return;
  const userJson = document.getElementById('userTasks'), serviceJson = document.getElementById('serviceTasks'), endJson = document.getElementById('endOutcomes');
  const guide = document.createElement('section'); guide.className = 'notice';
  const heading = document.createElement('h2'); heading.textContent = 'Guided activity bindings';
  const help = document.createElement('p'); help.textContent = 'Choose a BPMN file to list its activities. Use the controls below, or edit the advanced JSON directly. Server validation remains authoritative.';
  const status = document.createElement('p'); status.setAttribute('role', 'status');
  const rows = document.createElement('div'); guide.append(heading, help, status, rows); file.closest('.field').after(guide);
  function choice(label, options, value) {
    const wrapper = document.createElement('label'); wrapper.className = 'field';wrapper.append(document.createTextNode(label));
    const select = document.createElement('select'); for (const [key, title] of options) select.add(new Option(title, key));select.value = value;
    wrapper.append(select);return [wrapper, select];
  }
  function text(label, value) {const wrapper=document.createElement('label');wrapper.className='field';wrapper.append(document.createTextNode(label));const input=document.createElement('input');input.value=value;wrapper.append(input);return [wrapper,input];}
  let reading = 0;
  file.addEventListener('change', async () => {
    const generation = ++reading;rows.replaceChildren();const selected = file.files[0];if (!selected) return;
    if(selected.size>1048576){status.textContent='Choose a BPMN file no larger than 1 MiB.';return;}
    try {
      const source = await selected.text();if(/<!(DOCTYPE|ENTITY)/i.test(source))throw Error('DTD and entity declarations are not allowed.');const xml = new DOMParser().parseFromString(source, 'application/xml');if(generation!==reading)return;
      if(xml.querySelector('parsererror'))throw Error('The file is not valid XML.');
      const ns='http://www.omg.org/spec/BPMN/20100524/MODEL';
      const forms=Array.from(document.querySelectorAll('#startFormId option')).filter(o=>o.value).map(o=>[o.value,o.textContent]);
      const tasks=Array.from(xml.getElementsByTagNameNS(ns,'userTask')),services=Array.from(xml.getElementsByTagNameNS(ns,'serviceTask')),ends=Array.from(xml.getElementsByTagNameNS(ns,'endEvent'));
      if(tasks.length+services.length+ends.length>200)throw Error('The model contains too many activities for this editor.');
      let previousUsers={},previousServices={},previousEnds={};try{previousUsers=JSON.parse(userJson.value);previousServices=JSON.parse(serviceJson.value);previousEnds=JSON.parse(endJson.value);}catch{/* Keep invalid expert text intact until a guided control changes. */}
      const users=Object.create(null),serviceBindings=Object.create(null),endBindings=Object.create(null);
      tasks.forEach((task,index)=>{
        const id=task.getAttribute('id'),prior=Object.hasOwn(previousUsers,id)?previousUsers[id]:{};const group=document.createElement('fieldset');const legend=document.createElement('legend');legend.textContent=(task.getAttribute('name')||id)+' · '+id;group.append(legend);
        const [formLabel,form]=choice('Form version',forms,prior.formId||document.getElementById('startFormId').value||forms[0]?.[0]||'');
        const [assignmentLabel,assignment]=choice('Who acts?', [['AUTHORITY_BASED','Independent authority holder'],['INITIATOR','Person who started the request']],prior.assignment||'AUTHORITY_BASED');
        const [authorityLabel,authority]=text('Required decision authority',prior.authorityAction||'expense.approve');
        const [amountLabel,amount]=text('Amount field key',prior.amountField||'amount');const [currencyLabel,currency]=text('Currency field key',prior.currencyField||'currency');
        const [outputLabel,output]=text('Boolean routing variable used by the BPMN conditions',prior.outcomeVariable||(index===0?'approved':'decision'+index));
        group.append(formLabel,assignmentLabel,authorityLabel,amountLabel,currencyLabel,outputLabel);
        users[id]=()=>({formId:form.value,assignment:assignment.value,authorityAction:assignment.value==='INITIATOR'?null:authority.value,amountField:assignment.value==='INITIATOR'?null:amount.value,currencyField:assignment.value==='INITIATOR'?null:currency.value,actions:assignment.value==='INITIATOR'?['COMPLETE']:['APPROVE','REJECT'],outcomeVariable:output.value,preventSelfApproval:assignment.value==='AUTHORITY_BASED'});
        group.addEventListener('change',()=>{userJson.value=JSON.stringify(Object.fromEntries(Object.entries(users).map(([key,value])=>[key,value()])),null,2);});rows.append(group);
      });
      services.forEach(task=>{const id=task.getAttribute('id');const [label,control]=choice('Service '+(task.getAttribute('name')||id),[['notification.enqueue','Queue a notification request']],previousServices[id]||'notification.enqueue');serviceBindings[id]=control;control.addEventListener('change',()=>{serviceJson.value=JSON.stringify(Object.fromEntries(Object.entries(serviceBindings).map(([key,value])=>[key,value.value])),null,2);});rows.append(label);});
      ends.forEach(end=>{const id=end.getAttribute('id');const [label,control]=choice('Outcome at '+(end.getAttribute('name')||id),[['COMPLETED','Completed'],['APPROVED','Approved'],['REJECTED','Rejected']],previousEnds[id]||'COMPLETED');endBindings[id]=control;control.addEventListener('change',()=>{endJson.value=JSON.stringify(Object.fromEntries(Object.entries(endBindings).map(([key,value])=>[key,value.value])),null,2);});rows.append(label);});
      const apply=document.createElement('button');apply.type='button';apply.className='button button-secondary';apply.textContent='Apply guided bindings to package';apply.addEventListener('click',()=>{userJson.value=JSON.stringify(Object.fromEntries(Object.entries(users).map(([key,value])=>[key,value()])),null,2);serviceJson.value=JSON.stringify(Object.fromEntries(Object.entries(serviceBindings).map(([key,value])=>[key,value.value])),null,2);endJson.value=JSON.stringify(Object.fromEntries(Object.entries(endBindings).map(([key,value])=>[key,value.value])),null,2);status.textContent='Guided bindings applied. Review the routing variable names and end outcomes before saving.';});rows.append(apply);
      status.textContent=`${tasks.length} human tasks, ${services.length} service tasks and ${ends.length} ends found. Guided changes are applied explicitly; existing JSON is retained until you apply or change a control.`;
    } catch(error) {status.textContent=error.message||'The model could not be read. Use the advanced fields or choose a valid BPMN file.';}
  });
})();
