(() => {
  'use strict';
  const search = document.querySelector('[data-assignment-search]');
  if (!search) return;
  const input = search.querySelector('input');
  const status = document.querySelector('[data-assignment-status]');
  const tenants = Array.from(document.querySelectorAll('#assigned-tenants .pf-assignment'), card => ({
    card, name: card.querySelector('h3').textContent.toLocaleLowerCase()
  }));
  function filterAssignments() {
    const value = input.value.trim().toLocaleLowerCase();
    let visible = 0;
    for (const { card, name } of tenants) {
      card.hidden = !name.includes(value);
      if (!card.hidden) visible++;
    }
    status.textContent = !value ? '' : visible === 0 ? 'No matching tenants. Try a different name.'
      : visible === 1 ? '1 matching tenant' : visible + ' matching tenants';
  }
  search.hidden = false;
  input.addEventListener('input', filterAssignments);
  addEventListener('pageshow', filterAssignments);
  filterAssignments();
})();
