const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

class Element {
  constructor(tag = '') {
    this.tag = tag; this.value = ''; this.textContent = ''; this.disabled = false;
    this.hidden = true; this.children = []; this.handlers = {};
    this.dataset = {}; this.open = false;
    this.attributes = {};
  }
  addEventListener(event, handler) { this.handlers[event] = handler; }
  append(child) { this.children.push(child); }
  replaceChildren() { this.children = []; }
  setAttribute(name, value) { this.attributes[name] = value; }
  focus() {}
  showModal() { this.open = true; }
  close() { this.open = false; this.handlers.close?.(); }
  click() { if (!this.disabled) return this.handlers.click?.(); }
  input(value) { if (!this.disabled) { this.value = value; this.handlers.input?.(); } }
  insertRow() { const row = new Element('tr'); this.append(row); return row; }
  createTHead() { this.head = new Element('thead'); this.append(this.head); return this.head; }
  createTBody() { this.body = new Element('tbody'); this.append(this.body); return this.body; }
  createTFoot() { this.foot = new Element('tfoot'); this.append(this.foot); return this.foot; }
  querySelectorAll(tag) {
    return this.children.flatMap(c => [...(c.tag === tag ? [c] : []), ...c.querySelectorAll(tag)]);
  }
}

function app({storage = new Map(), darkSystem = false, storageBlocked = false} = {}) {
  const elements = new Map(), requests = [];
  const root = new Element('html');
  const html = fs.readFileSync(path.join(__dirname, '../../main/resources/web/index.html'), 'utf8');
  const ids = new Set([...html.matchAll(/id="([^"]+)"/g)].map(m => m[1]));
  const get = id => {
    if (!ids.has(id)) return null;
    if (!elements.has(id)) elements.set(id, new Element());
    return elements.get(id);
  };
  const context = vm.createContext({
    Intl, Date, Number, Math, URLSearchParams,
    window: {matchMedia: () => ({matches: darkSystem})},
    localStorage: {
      getItem(key) { if(storageBlocked) throw new Error('Storage blocked'); return storage.get(key) ?? null; },
      setItem(key, value) { if(storageBlocked) throw new Error('Storage blocked'); storage.set(key, value); }
    },
    document: {documentElement: root, getElementById: get, querySelector: () => ({content: 'test-token'}), createElement: tag => new Element(tag)},
    fetch: (url, options) => new Promise((resolve, reject) => requests.push({url, options, resolve, reject}))
  });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/web/app.js'), 'utf8'), context);
  return {get, requests, root, run: code => vm.runInContext(code, context)};
}

const reply = (request, status, data) => request.resolve({status, ok: status < 400, json: async () => data});
const tick = () => new Promise(resolve => setImmediate(resolve));

test('el tema sigue al sistema inicialmente y conserva la elección al recargar', () => {
  const storage = new Map();
  const a = app({storage, darkSystem: true});
  assert.equal(a.root.dataset.tema, 'oscuro');
  assert.equal(a.get('tema').attributes['aria-label'], 'Activar tema claro');
  assert.equal(a.get('tema').attributes['aria-pressed'], 'true');
  a.get('tema').click();
  assert.equal(a.root.dataset.tema, 'claro');
  assert.equal(storage.get('propinas-tema'), 'claro');
  const reload = app({storage, darkSystem: true});
  assert.equal(reload.root.dataset.tema, 'claro');
  assert.equal(reload.get('tema').attributes['aria-pressed'], 'false');
  assert.equal(reload.get('tema').attributes['title'], 'Activar tema oscuro');
  reload.get('tema').click();
  assert.equal(app({storage}).root.dataset.tema, 'oscuro');
});

test('bloquear el almacenamiento no impide cambiar de tema ni consultar las propinas', () => {
  const a = app({storageBlocked: true});
  assert.equal(a.root.dataset.tema, 'claro');
  a.get('tema').click();
  assert.equal(a.root.dataset.tema, 'oscuro');
  assert.equal(a.requests.length, 1);
  assert.match(a.requests[0].url, /api\/propinas/);
});
function octubre() {
  const dates = [1, 2, 3, 4, 6, 7, 8, 9, 10, 11, 13, 14, 15, 16, 17, 18, 20, 21, 22, 23, 24, 25, 27, 28, 29, 30, 31];
  return dates.map((d, i) => ({fecha: `2026-10-${String(d).padStart(2, '0')}`,
    dia: [4, 5, 6, 7, 2, 3][i % 6], semana: Math.floor(i / 6) + 1,
    centavos: d === 1 ? 10000 : null, version: d === 1 ? 1 : null}));
}

test('la tabla conserva el orden de los bloques, los totales y la edición', async () => {
  const a = app(); a.get('mes').value = '2026-10';
  reply(a.requests[0], 200, {dias: octubre()}); await tick();
  assert.deepEqual(a.get('resumen').body.children.map(row => row.children[0].textContent),
    ['Jueves', 'Viernes', 'Sábado', 'Domingo', 'Martes', 'Miércoles']);
  const edit = a.get('resumen').querySelectorAll('button')[0];
  const save = a.run("guardar({fecha:'2026-10-08',monto:'100'})");
  assert.equal(a.get('ventanaImporte').open, false);
  assert.equal(edit.disabled, true);
  edit.click(); assert.equal(a.get('ventanaImporte').open, false);
  // También evita una edición invocada programáticamente durante la solicitud.
  edit.handlers.click(); assert.equal(a.get('ventanaImporte').open, false);
  reply(a.requests[1], 400, {mensaje: 'Prueba'}); await save;
  assert.equal(edit.disabled, false);
  edit.click(); assert.equal(a.get('ventanaImporte').open, true);
  assert.equal(a.get('montoImporte').value, '100.00');
  assert.match(a.get('fechaImporte').textContent, /2026-10-01/);
  a.get('cerrarImporte').click();
  const moneda = c => new Intl.NumberFormat('es-AR', {style: 'currency', currency: 'ARS'}).format(c / 100);
  assert.deepEqual(a.get('resumen').foot.children[0].children.map(c => c.textContent),
    ['Total', moneda(10000), moneda(0), moneda(0), moneda(0), moneda(0)]);
  assert.equal(a.get('total').textContent, `${moneda(10000)} · 1 días registrados`);
  // Reconsultar debe conservar centavos y contar el cero como registro, sin contar ausencias.
  const actualizados = octubre();
  actualizados[0].centavos = 10050;
  actualizados[1].centavos = 0; actualizados[1].version = 1;
  const recarga = a.run('cargarResumen()');
  reply(a.requests[2], 200, {dias: actualizados}); await recarga;
  assert.equal(a.get('resumen').foot.children[0].children[1].textContent, moneda(10050));
  assert.equal(a.get('total').textContent, `${moneda(10050)} · 2 días registrados`);
  const botones = a.get('resumen').querySelectorAll('button');
  const cero = botones.find(b => b.dataset.fecha === '2026-10-02');
  assert.equal(cero.textContent, moneda(0));
  assert.equal(botones.find(b => b.dataset.fecha === '2026-10-03').textContent, 'Sin cargar');
  cero.click();
  assert.equal(a.get('tituloImporte').textContent, 'Editar propina');
  assert.equal(a.get('montoImporte').value, '0.00');
});

test('un día sin cargar abre una ventana, guarda y actualiza el resumen', async () => {
  const a = app();
  reply(a.requests[0], 200, {dias: octubre()}); await tick();
  const day = a.get('resumen').querySelectorAll('button').find(b => b.dataset.fecha === '2026-10-02');
  day.click();
  assert.equal(a.get('ventanaImporte').open, true);
  assert.equal(a.get('montoImporte').value, '');
  a.get('montoImporte').input('8500,50');
  a.get('formularioImporte').handlers.submit({preventDefault() {}});
  assert.equal(a.requests[1].options.method, 'POST');
  assert.equal(a.requests[1].options.body.get('fecha'), '2026-10-02');
  assert.equal(a.requests[1].options.body.get('monto'), '8500,50');
  a.get('cerrarImporte').click(); assert.equal(a.get('ventanaImporte').open, true);
  let prevented = false;
  a.get('ventanaImporte').handlers.cancel({preventDefault() { prevented = true; }});
  assert.equal(prevented, true);
  reply(a.requests[1], 201, {mensaje: 'Guardada'}); await tick();
  assert.equal(a.get('ventanaImporte').open, false);
  const updated = octubre(); updated.find(d => d.fecha === '2026-10-02').centavos = 850050;
  reply(a.requests[2], 200, {dias: updated}); await tick();
  assert.match(a.get('total').textContent, /2 días registrados/);
  assert.equal(a.get('montoImporte').disabled, false);
});

test('la ventana confirma correcciones y exige reconfirmar si cambia la versión', async () => {
  const a = app(); reply(a.requests[0], 200, {dias: octubre()}); await tick();
  a.get('resumen').querySelectorAll('button')[0].click();
  a.get('montoImporte').input('200');
  a.get('formularioImporte').handlers.submit({preventDefault() {}});
  reply(a.requests[1], 409, {centavos: 10000, version: 1, mensaje: 'Revisá el monto'}); await tick();
  assert.equal(a.get('conflictoImporte').hidden, false);
  assert.equal(a.get('ventanaImporte').open, true);
  a.get('corregirImporte').click();
  assert.equal(a.requests[2].options.method, 'PUT');
  assert.equal(a.requests[2].options.body.get('version'), '1');
  reply(a.requests[2], 409, {centavos: 30000, version: 2, mensaje: 'Cambió la versión'}); await tick();
  assert.match(a.get('comparacionImporte').textContent, /300/);
  a.get('corregirImporte').click();
  assert.equal(a.requests[3].options.body.get('version'), '2');
  reply(a.requests[3], 200, {mensaje: 'Guardada'}); await tick();
  reply(a.requests[4], 200, {dias: octubre()}); await tick();
  assert.equal(a.get('ventanaImporte').open, false);
});

test('cancelar no escribe y los errores permanecen en la ventana con el importe', async () => {
  const a = app(); reply(a.requests[0], 200, {dias: octubre()}); await tick();
  const day = a.get('resumen').querySelectorAll('button')[0];
  day.click(); a.get('cerrarImporte').click();
  assert.equal(a.get('ventanaImporte').open, false);
  assert.equal(a.requests.length, 1);
  day.click(); a.get('montoImporte').input('incorrecto');
  a.get('formularioImporte').handlers.submit({preventDefault() {}});
  reply(a.requests[1], 400, {mensaje: 'Monto inválido'}); await tick();
  assert.equal(a.get('ventanaImporte').open, true);
  assert.equal(a.get('montoImporte').value, 'incorrecto');
  assert.equal(a.get('mensajeImporte').textContent, 'Monto inválido');
  assert.equal(a.get('montoImporte').disabled, false);
  a.get('cerrarImporte').click();
});

test('las fechas futuras permanecen bloqueadas después de una solicitud', async () => {
  const a = app();
  const future = octubre().map(d => ({...d, fecha: d.fecha.replace('2026', '9999')}));
  reply(a.requests[0], 200, {dias: future}); await tick();
  const buttons = a.get('resumen').querySelectorAll('button');
  assert.equal(buttons.every(b => b.disabled), true);
  buttons[0].handlers.click(); assert.equal(a.get('ventanaImporte').open, false);
  const save = a.run("guardar({fecha:'2026-10-01',monto:'100'})");
  reply(a.requests[1], 400, {mensaje: 'Prueba'}); await save;
  assert.equal(buttons.every(b => b.disabled), true);
});

test('la ventana impide envíos duplicados y conserva el importe ante un error de conexión', async () => {
  const a = app(); reply(a.requests[0], 200, {dias: octubre()}); await tick();
  a.get('resumen').querySelectorAll('button')[0].click();
  a.get('montoImporte').input('250');
  a.get('formularioImporte').handlers.submit({preventDefault() {}});
  a.get('formularioImporte').handlers.submit({preventDefault() {}});
  a.get('montoImporte').input('999');
  assert.equal(a.requests.length, 2);
  assert.equal(a.get('montoImporte').value, '250');
  for (const id of ['mes','montoImporte','guardarImporte','cerrarImporte','corregirImporte']) assert.equal(a.get(id).disabled, true);
  a.requests[1].reject(new Error('Sin conexión')); await tick();
  assert.equal(a.get('ventanaImporte').open, true);
  assert.equal(a.get('montoImporte').value, '250');
  assert.equal(a.get('mensajeImporte').textContent, 'Sin conexión');
  for (const id of ['mes','montoImporte','guardarImporte','cerrarImporte','corregirImporte']) assert.equal(a.get(id).disabled, false);
});
