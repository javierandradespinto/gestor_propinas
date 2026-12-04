'use strict';
const $ = id => document.getElementById(id);

function aplicarTema(oscuro){
  document.documentElement.dataset.tema=oscuro?'oscuro':'claro';
  const etiqueta=oscuro?'Activar tema claro':'Activar tema oscuro';
  $('tema').setAttribute('aria-label',etiqueta);
  $('tema').setAttribute('title',etiqueta);
  $('tema').setAttribute('aria-pressed',String(oscuro));
}
let temaGuardado=null;
try{temaGuardado=localStorage.getItem('propinas-tema');}catch(e){}
aplicarTema(temaGuardado==='oscuro' || (temaGuardado!=='claro' && window.matchMedia?.('(prefers-color-scheme: dark)').matches));
$('tema').addEventListener('click',()=>{
  const oscuro=document.documentElement.dataset.tema!=='oscuro';
  aplicarTema(oscuro);
  try{localStorage.setItem('propinas-tema',oscuro?'oscuro':'claro');}catch(e){}
});

const dinero = c => new Intl.NumberFormat('es-AR',{style:'currency',currency:'ARS'}).format(c / 100);
const nombres = ['','Lunes','Martes','Miércoles','Jueves','Viernes','Sábado','Domingo'];
let dias = [], pendiente = null, secuencia = 0, guardando = false;
let fechaImporte = null;
const token = document.querySelector('meta[name="app-token"]').content;
const partesHoy = new Intl.DateTimeFormat('en-CA',{timeZone:'America/Argentina/Buenos_Aires',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date());
const parte = tipo => partesHoy.find(p=>p.type===tipo).value;
const hoy = `${parte('year')}-${parte('month')}-${parte('day')}`;
$('mes').value = hoy.slice(0,7);

function aviso(texto, error=false){
  const mensaje=$($('ventanaImporte').open?'mensajeImporte':'mensaje');
  mensaje.textContent=texto; mensaje.className=error?'error':'';
}
function limpiarConflicto(){ pendiente=null; $('conflictoImporte').hidden=true; }

function bloquearGuardado(valor){
  guardando=valor;
  for(const id of ['mes','guardarImporte','corregirImporte','cerrarImporte','montoImporte']) $(id).disabled=valor;
  for(const boton of $('resumen').querySelectorAll('button')) boton.disabled=valor || boton.dataset.fecha>hoy;
}

function abrirDia(d){
  if(guardando || d.fecha>hoy)return;
  limpiarConflicto(); fechaImporte=d.fecha;
  $('tituloImporte').textContent=d.centavos===null?'Registrar propina':'Editar propina';
  $('fechaImporte').textContent=`${nombres[d.dia]} · ${d.fecha} · Semana ${d.semana}`;
  $('montoImporte').value=d.centavos===null?'':(d.centavos/100).toFixed(2);
  $('mensajeImporte').textContent=''; $('mensajeImporte').className='';
  $('ventanaImporte').showModal(); $('montoImporte').focus();
}
$('formularioImporte').addEventListener('submit',e=>{
  e.preventDefault(); if(guardando)return;
  limpiarConflicto(); guardar({fecha:fechaImporte,monto:$('montoImporte').value.trim()});
});
$('montoImporte').addEventListener('input',limpiarConflicto);
$('cerrarImporte').addEventListener('click',()=>{if(!guardando)$('ventanaImporte').close();});
$('ventanaImporte').addEventListener('cancel',e=>{if(guardando)e.preventDefault();});
$('ventanaImporte').addEventListener('close',()=>{fechaImporte=null; limpiarConflicto();});
$('corregirImporte').addEventListener('click',()=>{if(pendiente)guardar(pendiente.datos,pendiente.version);});

async function guardar(datos, version=null){
  if(guardando)return;
  datos={...datos};
  bloquearGuardado(true);
  try{
    const body=new URLSearchParams(datos);
    if(version!==null) body.set('version',version);
    const r=await fetch('/api/propinas',{method:version===null?'POST':'PUT',headers:{'Content-Type':'application/x-www-form-urlencoded','X-App-Token':token},body});
    const j=await r.json();
    if(r.status===409){
      pendiente={datos:{...datos},version:j.version};
      $('comparacionImporte').textContent=`${datos.fecha}: monto guardado ${dinero(j.centavos)}. Nuevo monto: $${datos.monto}. ¿Querés reemplazarlo?`;
      $('conflictoImporte').hidden=false; aviso(j.mensaje,true); return;
    }
    if(!r.ok) throw new Error(j.mensaje);
    limpiarConflicto();
    if($('ventanaImporte').open)$('ventanaImporte').close();
    aviso(j.mensaje);
    $('mes').value=datos.fecha.slice(0,7); await cargarResumen();
  }catch(e){aviso(e.message||'No se pudo conectar con el programa Java.',true);}
  finally{bloquearGuardado(false);}
}
function celda(fila,tag,texto){const c=document.createElement(tag);c.textContent=texto;fila.append(c);return c;}
function rango(semana){const ds=dias.filter(d=>d.semana===semana);return `${ds[0].fecha.slice(8)} al ${ds.at(-1).fecha.slice(8)}`;}
function dibujar(){
  const tabla=$('resumen');tabla.replaceChildren();
  const semanas=Math.max(...dias.map(d=>d.semana));
  const head=tabla.createTHead().insertRow();celda(head,'th','Día');
  for(let s=1;s<=semanas;s++){const c=celda(head,'th',`Semana ${s}`);const small=document.createElement('small');small.textContent=rango(s);c.append(small);}
  const body=tabla.createTBody();
  // Mantener el orden desde el primer día laborable en la tabla.
  for(const dia of dias.slice(0,6).map(d=>d.dia)){
    const row=body.insertRow();celda(row,'th',nombres[dia]);
    for(let s=1;s<=semanas;s++){
      const d=dias.find(d=>d.dia===dia&&d.semana===s);const td=celda(row,'td','');
      // Si no hay una fecha del mes en esta posición,
      // dejamos la celda completamente vacía.
      // Esta posición no corresponde a una fecha del mes.
      if (!d) {
        td.textContent = '—';
        continue;
      }
      const b=document.createElement('button');b.type='button';b.textContent=d.centavos===null?'Sin cargar':dinero(d.centavos);
      b.dataset.fecha=d.fecha; b.disabled=guardando || d.fecha>hoy;
      b.setAttribute('aria-label',`${d.centavos===null?'Registrar':'Editar'} propina del ${d.fecha}`);
      b.addEventListener('click',()=>abrirDia(d));
      const small=document.createElement('small');small.textContent=d.fecha.slice(8);b.append(small);td.append(b);
    }
  }
  const foot=tabla.createTFoot().insertRow();celda(foot,'th','Total');
  for(let s=1;s<=semanas;s++)celda(foot,'td',dinero(dias.filter(d=>d.semana===s).reduce((a,d)=>a+(d.centavos??0),0)));
  const cargados=dias.filter(d=>d.centavos!==null);
  $('total').textContent=`${dinero(cargados.reduce((a,d)=>a+d.centavos,0))} · ${cargados.length} días registrados`;
}
async function cargarResumen(){
  const turno=++secuencia;
  $('estadoResumen').textContent='Cargando…';
  $('resumen').replaceChildren();
  $('total').textContent='';
  dias=[];

  try{
    const r=await fetch('/api/propinas?mes='+encodeURIComponent($('mes').value));
    const j=await r.json();

    if(turno!==secuencia)return;
    if(!r.ok)throw new Error(j.mensaje);

    dias=j.dias;
    dibujar();
    $('estadoResumen').textContent='';
  }catch(e){
    if(turno===secuencia){
      $('estadoResumen').textContent=e.message||'No se pudo cargar el resumen.';
    }
  }
}
$('mes').addEventListener('change',cargarResumen);
cargarResumen();
