(() => {
  'use strict';

  // Preserve six editable rows without scripting. The working field designer can add rows on demand.
  document.addEventListener('DOMContentLoaded', () => {
    const schema = document.querySelector('#schema-fields[data-new-schema=true]');
    const count = document.getElementById('fieldCount');
    if (!schema?.querySelector('.field-toolbar') || !count) return;
    const spareRows = Array.from(schema.querySelectorAll('.field-definition')).slice(1);
    const populated = spareRows.some(row => Array.from(row.querySelectorAll('input,select')).some(control =>
      control.type === 'checkbox' ? control.checked : control.tagName === 'SELECT' ? control.selectedIndex > 0 : control.value
    ));
    if (!populated) {
      spareRows.forEach(row => row.remove());
      count.value = '1';
    }
  });

  document.querySelectorAll('.business .biz-form-field').forEach(row => {
    const visible = row.querySelector('input[name^="include."]');
    const editable = row.querySelector('input[name^="edit."]');
    if (!visible || !editable) return;
    const update = () => { editable.disabled = !visible.checked; };
    visible.addEventListener('change', update);
    window.addEventListener('pageshow', update);
    update();
  });

  document.querySelectorAll('.business form').forEach(form => {
    form.addEventListener('invalid', event => {
      const section = event.target.closest('details');
      if (section) section.open = true;
    }, true);
  });

  // These searches refine already-visible results. Server pagination remains unchanged.
  document.querySelectorAll('[data-biz-list]').forEach(list => {
    const label = list.querySelector('[data-biz-search]');
    const input = label?.querySelector('input');
    const items = Array.from(list.querySelectorAll('[data-biz-item]'));
    if (!input || items.length < 2) return;
    const message = document.createElement('p');
    message.setAttribute('role', 'status');
    message.className = 'secondary';
    label.parentElement.after(message);
    label.hidden = false;
    const entries = items.map(item => ({
      item, text: item.textContent.replace(/\s+/g, ' ').toLocaleLowerCase()
    }));
    const filter = () => {
      const query = input.value.trim().toLocaleLowerCase();
      let shown = 0;
      entries.forEach(({item, text}) => {
        item.hidden = !text.includes(query);
        if (!item.hidden) shown++;
      });
      message.hidden = !query;
      message.textContent = shown ? `Showing ${shown} of ${items.length} on this page`
        : 'No matches on this page. Try another search or clear the field.';
      const register = list.querySelector('.biz-register');
      if (register) register.hidden = shown === 0;
    };
    input.addEventListener('input', filter);
    window.addEventListener('pageshow', filter);
    filter();
  });

  // Surface the existing rejection rule before users submit an incomplete decision.
  document.querySelectorAll('form[data-biz-decision]').forEach(form => {
    const notes = form.querySelector('textarea[name=comments]');
    const radios = form.querySelectorAll('input[type=radio][name=action]');
    if (!notes || !radios.length) return;
    const state = () => {
      const rejected = form.querySelector('input[name=action]:checked')?.value === 'REJECT';
      notes.required = rejected;
      notes.setCustomValidity(rejected && !notes.value.trim() ? 'Enter a reason for rejecting this request.' : '');
    };
    radios.forEach(radio => radio.addEventListener('change', state));
    notes.addEventListener('input', state);
    window.addEventListener('pageshow', state);
    state();
  });
})();
