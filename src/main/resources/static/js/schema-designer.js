(() => {
  'use strict';
  const add = document.getElementById('add-schema-field');
  const count = document.getElementById('fieldCount');
  const container = document.getElementById('schema-fields');
  if (!add || !count || !container) return;
  function reindex() {
    const rows=Array.from(container.querySelectorAll('.field-definition'));count.value=String(rows.length);add.disabled=rows.length>=50;
    rows.forEach((row,index)=>{row.querySelector('h2').textContent='Field '+(index+1);row.querySelectorAll('[name]').forEach(input=>{input.name=input.name.replace(/^f\d+\./,'f'+index+'.');if(input.id)input.id=input.id.replace(/^f\d+-/,'f'+index+'-');});row.querySelectorAll('label[for]').forEach(label=>{label.htmlFor=label.htmlFor.replace(/^f\d+-/,'f'+index+'-');});});
  }
  function enhance(row) {
    if(!row.querySelector('.field-toolbar')) {
      const toolbar=document.createElement('div');toolbar.className='field-toolbar';
      for(const[action,title]of [['up','Move up'],['down','Move down'],['remove','Remove field']]){const button=document.createElement('button');button.type='button';button.className='button button-secondary';button.dataset.fieldAction=action;button.textContent=title;toolbar.append(button);}row.append(toolbar);
    }
    const type=row.querySelector('[name$=\".type\"]')?.value;
    const numeric=['DECIMAL','INTEGER'].includes(type);
    for(const[suffix,show]of [['maxLength',['TEXT','LONG_TEXT'].includes(type)],['scale',type==='DECIMAL'],['minimum',numeric],['maximum',numeric],['options',type==='ENUM']]) {
      const control=row.querySelector('[name$=\".'+suffix+'\"]');if(control){control.disabled=!show;control.closest('.field').hidden=!show;}
    }
  }
  container.querySelectorAll('.field-definition').forEach(enhance);
  container.addEventListener('change',event=>{if(event.target.name?.endsWith('.type'))enhance(event.target.closest('.field-definition'));});
  container.addEventListener('click',event=>{const action=event.target.dataset.fieldAction;if(!action)return;const row=event.target.closest('.field-definition');
    if(action==='remove'){if(container.children.length===1){row.querySelector('input').value='';return;}const focus=row.previousElementSibling||row.nextElementSibling;row.remove();focus.querySelector('input').focus();}
    if(action==='up'&&row.previousElementSibling)container.insertBefore(row,row.previousElementSibling);
    if(action==='down'&&row.nextElementSibling)container.insertBefore(row.nextElementSibling,row);
    reindex();
  });
  add.addEventListener('click', () => {
    const index = Number(count.value);
    if (index >= 50) return;
    const next = container.querySelector('.field-definition').cloneNode(true);
    next.querySelector('h2').textContent = `Field ${index + 1}`;
    next.querySelectorAll('[name]').forEach(input => {
      input.name = input.name.replace(/^f\d+\./, `f${index}.`);
      if (input.id) input.id = input.id.replace(/^f\d+-/, `f${index}-`);
      if (input.type === 'checkbox') input.checked = false;
      else if (input.tagName === 'SELECT') input.selectedIndex = 0;
      else input.value = '';
    });
    next.querySelectorAll('label[for]').forEach(label => {
      label.htmlFor = label.htmlFor.replace(/^f\d+-/, `f${index}-`);
    });
    next.querySelectorAll('details').forEach(details => { details.open = false; });
    container.appendChild(next);enhance(next);
    count.value = String(index + 1);
    add.disabled = index + 1 >= 50;
    next.querySelector('input').focus();
  });
})();
