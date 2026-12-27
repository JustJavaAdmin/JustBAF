(() => {
  'use strict';
  document.querySelectorAll('.biz-event h3').forEach(title => {
    const code = title.textContent.trim();
    title.title = code;
    title.textContent = code.replace(/([a-z])([A-Z])/g, '$1 $2').replaceAll('_', ' ');
  });
  const form=document.querySelector('.audit-filters');if(!form)return;
  const from=form.querySelector('[name=from]'),until=form.querySelector('[name=until]');
  const preset=document.createElement('select');preset.setAttribute('aria-label','UTC date range preset');
  for(const[key,title]of [['','Choose a UTC date range'],['today','Today'],['7','Last 7 days'],['30','Last 30 days']])preset.add(new Option(title,key));
  preset.addEventListener('change',()=>{if(!preset.value)return;const now=new Date(),start=new Date(now);if(preset.value==='today')start.setUTCHours(0,0,0,0);else start.setUTCDate(start.getUTCDate()-Number(preset.value));from.value=start.toISOString();until.value=now.toISOString();});form.prepend(preset);
  const input=form.querySelector('[name=actorId]');const label=document.createElement('div');label.className='field';label.append(document.createTextNode('Find an actor by name or reference'));
  const search=document.createElement('input');search.type='search';search.maxLength=120;search.placeholder='Search current directory labels';search.setAttribute('aria-label','Find an actor by name or reference');const select=document.createElement('select');select.setAttribute('aria-label','Matching audit actors');select.add(new Option('Use exact actor reference below',''));select.addEventListener('change',()=>{if(select.value)input.value=select.value;});
  const status=document.createElement('span');status.className='secondary';status.setAttribute('role','status');label.append(search,select,status);input.closest('label').after(label);
  const action=form.querySelector('[name=action]');const list=document.createElement('datalist');list.id='audit-actions';action.setAttribute('list',list.id);form.append(list);
  let generation=0,timer;
  async function load(){const current=++generation;try{const response=await fetch('/api/v1/audit/options?memberSearch='+encodeURIComponent(search.value),{headers:{Accept:'application/json'}});if(!response.ok)throw Error();const data=await response.json();if(current!==generation)return;select.replaceChildren(new Option('Use exact actor reference below',''));data.members.forEach(m=>select.add(new Option(m.name+' · '+m.id,m.id)));list.replaceChildren();data.actions.forEach(a=>{const option=document.createElement('option');option.value=a;option.label=a.replace(/([a-z])([A-Z])/g,'$1 $2');list.append(option);});status.textContent='Showing up to 50 matches; narrow the name or use an exact reference.';}catch{status.textContent='Directory choices are unavailable. Exact-reference filters remain available.';}}
  search.addEventListener('input',()=>{clearTimeout(timer);timer=setTimeout(load,250);});load();
  document.querySelectorAll('.audit-events code').forEach(code=>{const button=document.createElement('button');button.type='button';button.className='button button-secondary';button.textContent='Select reference';button.addEventListener('click',()=>{const range=document.createRange();range.selectNodeContents(code);const selection=getSelection();selection.removeAllRanges();selection.addRange(range);button.textContent='Selected — press Ctrl+C or copy';});code.after(button);});
})();
