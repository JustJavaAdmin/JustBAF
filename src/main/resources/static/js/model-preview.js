(() => {
  'use strict';
  const source=document.getElementById('review-bpmn');if(!source)return;
  try {
    const xml=new DOMParser().parseFromString(source.textContent,'application/xml');const ns='http://www.omg.org/spec/BPMN/20100524/MODEL';
    const elements=Array.from(xml.getElementsByTagName('*')).filter(e=>e.namespaceURI===ns&&['startEvent','endEvent','userTask','serviceTask','exclusiveGateway'].includes(e.localName));
    if(!elements.length||elements.length>200)return;
    const edges=Array.from(xml.getElementsByTagNameNS(ns,'sequenceFlow'));if(edges.length>2000)return;
    const positions=new Map();elements.forEach((e,i)=>positions.set(e.getAttribute('id'),{x:40+(i%4)*260,y:50+Math.floor(i/4)*150}));
    const svgNS='http://www.w3.org/2000/svg';const make=(tag,attrs,text)=>{const e=document.createElementNS(svgNS,tag);for(const[k,v]of Object.entries(attrs))e.setAttribute(k,String(v));if(text)e.textContent=text;return e;};
    const section=document.createElement('section');section.className='card studio-section';const title=document.createElement('h2');title.textContent='Process route overview';
    const help=document.createElement('p');help.textContent='Connected activity overview; original designer layout is not reproduced. Read the original BPMN and exact bindings below for conditions and full semantics.';
    const viewport=document.createElement('div');viewport.className='model-preview';viewport.tabIndex=0;viewport.setAttribute('role','region');viewport.setAttribute('aria-label','Scrollable process route overview');
    const svg=make('svg',{width:1080,height:Math.ceil(elements.length/4)*150+40,role:'img','aria-label':'Process activities and sequence-flow connections'});
    svg.append(make('title',{},'Process route overview; the activity inventory and original BPMN provide a text alternative.'));
    const defs=make('defs',{}),marker=make('marker',{id:'route-arrow',viewBox:'0 0 10 10',refX:9,refY:5,markerWidth:7,markerHeight:7,orient:'auto-start-reverse'});marker.append(make('path',{d:'M 0 0 L 10 5 L 0 10 z',fill:'#526579'}));defs.append(marker);svg.append(defs);
    edges.forEach(edge=>{const a=positions.get(edge.getAttribute('sourceRef')),b=positions.get(edge.getAttribute('targetRef'));if(a&&b)svg.append(make('line',{x1:a.x+200,y1:a.y+45,x2:b.x,y2:b.y+45,stroke:'#526579','stroke-width':2,'marker-end':'url(#route-arrow)'}));});
    elements.forEach(e=>{const p=positions.get(e.getAttribute('id'));svg.append(make('rect',{x:p.x,y:p.y,width:200,height:90,rx:e.localName.endsWith('Event')?30:10,fill:'#eef8f6',stroke:'#087f85','stroke-width':2}));const text=make('text',{x:p.x+12,y:p.y+28,fill:'#15364d','font-size':13});text.append(make('tspan',{x:p.x+12,dy:0},(e.getAttribute('name')||e.getAttribute('id')).slice(0,25)));text.append(make('tspan',{x:p.x+12,dy:23},e.localName));text.append(make('title',{},(e.getAttribute('name')||e.getAttribute('id'))+' · '+e.getAttribute('id')));svg.append(text);});
    viewport.append(svg);section.append(title,help,viewport);source.closest('section').before(section);
  } catch {/* The full, escaped BPMN and activity inventory remain available. */}
})();
