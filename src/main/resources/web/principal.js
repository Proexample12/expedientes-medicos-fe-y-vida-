'use strict';
let pacienteActual, consultas=[], indice=0, pausa, paginaActual=0;
let fechaEstadosVisibles = hoy();
const contenido=()=>document.getElementById('contenido');
function iniciar() {
    setInterval(() => seguro(refrescarEstadosDelDia), 60000);
    window.addEventListener('focus', () => seguro(refrescarEstadosDelDia));
    document.addEventListener('keydown', navegarConsultas);
    document.querySelectorAll('[data-vista]').forEach(a=>a.onclick=e=>{e.preventDefault();abrir(a.dataset.vista);});
    const volver=sessionStorage.getItem('volverPaciente');
    const consultaVolver=Number(sessionStorage.getItem('volverConsulta'))||null;
    sessionStorage.removeItem('volverConsulta');
    sessionStorage.removeItem('volverPaciente');
    if(volver) seguro(()=>ficha(Number(volver),consultaVolver)); else abrir(location.hash.slice(1)||'inicio');
}
function refrescarEstadosDelDia() {
    if (fechaEstadosVisibles === hoy() || document.getElementById('confirmacion-eliminar')) return;
    if (document.getElementById('calendario-agenda')) cargarAgenda();
    else if (pacienteActual && document.getElementById('notas-asistencia')) mostrarInasistencias();
    fechaEstadosVisibles = hoy();
}
function abrir(vista) {
    if (!guardarBorradorAntesDeSalir()) return;
    terminarBorrador();
    detenerDesplazamiento();
    document.querySelectorAll('[data-vista]').forEach(a=>a.classList.toggle('activo',a.dataset.vista===vista));
    location.hash=vista;
    seguro(()=>{
        if(vista==='agenda') agenda();
        else if(vista==='reportes') reportes();
        else if(vista==='respaldo') respaldo();
        else if(vista==='pacientes') pacientes();
        else inicio();
    });
    contenido().focus({ preventScroll: true });
    window.scrollTo(0,0);
    animarEntrada(contenido());
}
function inicio() {
    const opciones = [
        { destino: 'pacientes', titulo: 'Pacientes', descripcion: 'Buscar expedientes y registrar pacientes' },
        { destino: 'agenda', titulo: 'Agenda', descripcion: 'Ver las citas programadas' },
        { destino: 'reportes', titulo: 'Reportes', descripcion: 'Consultar las atenciones por fecha' },
        { destino: 'respaldo', titulo: 'Respaldo', descripcion: 'Guardar una copia de los expedientes' }
    ];
    contenido().innerHTML = '<header class="top"><div><h1>Bienvenida, Dra. Herrera</h1><p class="muted">¿Qué desea hacer?</p></div><p class="muted">' +
        esc(new Date().toLocaleDateString('es', { day: 'numeric', month: 'long', year: 'numeric' })) +
        '</p></header><div class="menu-inicio" aria-label="Opciones del menú principal">' +
        opciones.map(opcion => '<button class="opcion-inicio" data-destino="' + opcion.destino + '"><span class="opcion-titulo">' +
            opcion.titulo + '</span><span class="opcion-descripcion">' + opcion.descripcion + '</span></button>').join('') + '</div>';
    document.querySelectorAll('.opcion-inicio').forEach(boton => {
        boton.onclick = () => abrir(boton.dataset.destino);
    });
    contenido().insertAdjacentHTML('beforeend','<section id="borradores-pendientes" class="panel borradores" hidden></section>');
    mostrarBorradores();
}
function pacientes() {
    clearTimeout(pausa);
    contenido().innerHTML = '<header class="top encabezado-pacientes"><h1>Pacientes</h1></header>' +
        '<section class="busqueda-pacientes" aria-label="Búsqueda de expedientes"><label for="buscar">Buscar expediente por nombre</label>' +
        '<input class="buscador" id="buscar" type="search" placeholder="Escriba el nombre del paciente…" oninput="filtrar()"></section>' +
        '<div id="opciones-pacientes" class="opciones-pacientes">' +
        '<button id="paciente-nuevo" class="opcion-inicio" onclick="nuevo()"><span class="opcion-titulo">PACIENTE NUEVO</span>' +
        '<span class="opcion-descripcion">Crear su expediente</span></button>' +
        '<button id="paciente-con-expediente" class="opcion-inicio" onclick="pacientesConExpediente()"><span class="opcion-titulo">PACIENTE CON EXPEDIENTE</span>' +
        '<span class="opcion-descripcion">Buscar y abrir su hoja clínica</span></button></div>' +
        '<section id="resultados-pacientes" class="panel" hidden><table class="lista"><thead><tr><th>Paciente</th><th>Última consulta</th><th></th></tr></thead>' +
        '<tbody id="tabla"></tbody></table><div id="paginacion" class="pager" aria-label="Páginas de pacientes"></div></section>' +
        '<section id="borradores-pendientes" class="panel borradores" hidden></section><div id="trabajo-paciente"></div>';
    mostrarBorradores();
}
function pacientesConExpediente() {
    seguro(buscar);
    seguro(mostrarBorradores);
    document.getElementById('buscar').focus();
}
function zonaPaciente() {
    if (!guardarBorradorAntesDeSalir()) throw Error('No se pudo conservar lo escrito. Mantenga el formulario abierto y vuelva a intentar.');
    terminarBorrador();
    clearTimeout(pausa);
    if (!document.getElementById('trabajo-paciente')) pacientes();
    document.getElementById('resultados-pacientes').hidden = true;
    document.getElementById('opciones-pacientes').hidden = true;
    document.getElementById('borradores-pendientes').hidden = true;
    return document.getElementById('trabajo-paciente');
}

function filtrar(){clearTimeout(pausa);pausa=setTimeout(()=>seguro(buscar),250);}
function buscar(pagina=0){
    if(!document.getElementById('buscar'))return;
    document.getElementById('resultados-pacientes').hidden=false;
    const resultado=api('paginaPacientes',document.getElementById('buscar').value.trim(),pagina);
    paginaActual=resultado.pagina;
    const lista=resultado.pacientes;
    const inicio=resultado.total ? paginaActual*50+1 : 0;
    const fin=Math.min((paginaActual+1)*50,resultado.total);
    document.getElementById('paginacion').innerHTML=
        '<button class="secundario" onclick="seguro(()=>buscar(paginaActual-1))" '+(paginaActual===0?'disabled':'')+'>← Anterior</button>'+
        '<span aria-live="polite">'+inicio+'–'+fin+' de '+resultado.total+' pacientes</span>'+
        '<button class="secundario" onclick="seguro(()=>buscar(paginaActual+1))" '+(fin>=resultado.total?'disabled':'')+'>Siguiente →</button>';
    document.getElementById('tabla').innerHTML=lista.map(p=>'<tr class="fila"><td><span class="nombre">'+esc(p.nombre)+'</span><br><small>'+esc(p.telefono||'')+'</small></td><td>'+fecha(p.ultima)+'</td><td><button class="secundario" onclick="seguro(()=>ficha('+p.id+'))" aria-label="Abrir expediente de '+esc(p.nombre)+'">Abrir expediente →</button></td></tr>').join('')||'<tr><td colspan="3" class="vacio">No se encontraron pacientes.</td></tr>';
}
function nuevo(paciente=null,consultaId=null){
    detenerDesplazamiento();
    const zona=zonaPaciente();
    const editando=paciente!==null;
    zona.innerHTML='<button class="enlace volver" id="volver-paciente">← '+(editando?'Expediente':'Pacientes')+'</button><header class="top"><h2 class="titulo-paciente">'+(editando?'Editar datos del paciente':'Paciente nuevo')+'</h2></header><p class="ayuda" id="atajos-formulario">Enter avanza · ↑ y ↓ recorren los campos · Shift+Enter agrega un renglón en las notas</p><form id="alta" aria-describedby="atajos-formulario"><section class="panel"><div class="grid dos">'+campo('nombre','Nombre completo','text','required maxlength="200"')+campo('edad','Edad (años)','number','min="0" max="130" step="1"')+campo('telefono','Teléfono','tel')+campo('direccion','Dirección')+texto('alergias','Alergias conocidas')+texto('app','APP — Antecedentes patológicos personales (enfermedades crónicas)')+'</div></section><div class="acciones"><button>'+(editando?'Guardar cambios':'Guardar paciente y abrir expediente')+'</button><button type="button" id="cancelar-paciente" class="secundario">Volver sin terminar</button></div></form>';
    const edadInicial=editando?edadPaciente(paciente):null;
    if(editando){
        ['nombre','telefono','direccion','alergias','app'].forEach(campo=>{
            document.getElementById(campo).value=paciente[campo]||'';
        });
        document.getElementById('edad').value=edadInicial==null?'':edadInicial;
    }
    const volver=()=>seguro(()=>editando?ficha(paciente.id,consultaId):abrir('pacientes'));
    document.getElementById('volver-paciente').onclick=volver;
    document.getElementById('cancelar-paciente').onclick=volver;
    document.getElementById('nombre').focus();
    animarEntrada(zona);
    document.getElementById('alta').onsubmit=e=>{
        e.preventDefault();
        if(!guardarBorradorAntesDeSalir())return;
        if(!e.target.reportValidity())return;
        seguro(()=>{
            const datos={};
            new FormData(e.target).forEach((v,k)=>datos[k]=v.trim()||null);
            if(editando && String(datos.edad==null?'':datos.edad)===String(edadInicial==null?'':edadInicial)){
                delete datos.edad;
            }
            const guardado=editando
                ?api('actualizarPaciente',paciente.id,JSON.stringify(datos))
                :api('crearPaciente',JSON.stringify(datos));
            terminarBorrador();
            ficha(guardado.id,consultaId);
            aviso(editando?'Datos del paciente actualizados':'Paciente guardado');
        });
    };
    activarBorrador(document.getElementById('alta'),'paciente',editando?paciente.id:0,0);
}
function editarPaciente(){
    seguro(()=>{
        const consultaId=consultas.length?consultas[indice].id:null;
        nuevo(api('obtenerPaciente',pacienteActual.id),consultaId);
    });
}

function ficha(id,consultaId){
    detenerDesplazamiento();
    const zona=zonaPaciente();
    pacienteActual=api('obtenerPaciente',id);
    consultas=api('listarConsultas',id);
    indice=consultaId?Math.max(0,consultas.findIndex(c=>c.id===consultaId)):0;
    localStorage.setItem('paciente',id);
    document.querySelectorAll('[data-vista]').forEach(a=>a.classList.toggle('activo',a.dataset.vista==='pacientes'));
    zona.innerHTML='<button class="enlace volver" onclick="abrir(\'pacientes\')">← Pacientes</button><header class="top"><div><h2 class="titulo-paciente">'+esc(pacienteActual.nombre)+'</h2><p class="muted">Expediente clínico</p></div><button onclick="anadirConsulta()">+ Añadir consulta</button></header><div class="acciones"><button id="editar-paciente" class="secundario" onclick="editarPaciente()">Editar datos del paciente</button><button id="modificar-expediente" class="secundario" onclick="modificarExpediente()">Modificar expediente</button><button id="imprimir-hoja" class="secundario" onclick="seguro(imprimirHoja)">Imprimir hoja</button></div><div class="acciones acciones-eliminar"><button class="peligro" id="eliminar-expediente" onclick="confirmarEliminarExpediente()">Eliminar expediente</button></div><section id="notas-asistencia" class="notas-asistencia" hidden></section><div id="visor"></div>';
    zona.insertAdjacentHTML('afterbegin','<section id="borradores-expediente" class="panel borradores" hidden></section>');
    mostrarBorradores('borradores-expediente',id);
    mostrarInasistencias();mostrarHoja();window.scrollTo(0,0);
    animarEntrada(zona);
}
function anadirConsulta(){location.href='nueva-consulta.html';}
function navegarConsultas(evento) {
    if (evento.defaultPrevented || evento.altKey || evento.ctrlKey || evento.metaKey) return;
    const anterior = evento.key === 'ArrowLeft' || evento.key === 'Left';
    const siguiente = evento.key === 'ArrowRight' || evento.key === 'Right';
    if (!anterior && !siguiente) return;
    if (evento.shiftKey) return;
    if (!document.querySelector('.hoja') || document.getElementById('confirmacion-eliminar')) return;
    const destino = evento.target;
    if (destino.closest && destino.closest('input, textarea, select, [contenteditable]:not([contenteditable="false"]), [role="textbox"]')) return;
    evento.preventDefault();
    pasar(anterior ? 1 : -1);
    return true;
}
function atajoConsulta(tecla) {
    return navegarConsultas({ key: tecla, target: document.activeElement, preventDefault() {} }) === true;
}
function pasar(direccion) {
    const siguiente = Math.max(0, Math.min(consultas.length - 1, indice + direccion));
    if (siguiente === indice || !consultas.length) return;
    const visor = document.getElementById('visor');
    const posicionX = window.scrollX;
    const posicionY = window.scrollY;
    const enfoque = document.activeElement;
    const enfoqueEnVisor = visor.contains(enfoque);
    const idEnfoque = enfoque.id;
    // Mantener la altura evita que una hoja más corta desplace la pantalla hacia arriba.
    visor.style.minHeight = visor.getBoundingClientRect().height + 'px';
    indice = siguiente;
    mostrarHoja();
    if (enfoqueEnVisor) {
        const reemplazo = document.getElementById(idEnfoque);
        const destino = reemplazo && !reemplazo.disabled ? reemplazo : visor.querySelector('.pager');
        destino.focus({ preventScroll: true });
    }
    window.scrollTo(posicionX, posicionY);
}
function mostrarHoja(){
    const visor=document.getElementById('visor'),p=pacienteActual;
    document.getElementById('modificar-expediente').disabled=consultas.length===0;
    document.getElementById('imprimir-hoja').disabled=consultas.length===0;
    if(!consultas.length){visor.innerHTML='<section class="panel vacio"><h2>El expediente está listo</h2><p>Registre la primera atención de '+esc(p.nombre)+'.</p><button onclick="anadirConsulta()">Añadir primera consulta</button></section>';return;}
    const c=consultas[indice],lab=(c.laboratorio||[])[0]||{};
    const edad=c.edad==null?(p.fecha_nacimiento?edadPaciente(p,c.fecha):null):c.edad;
    const dato=(v,u)=>v==null||v===''?'—':esc(v)+(u?' '+u:'');
    const vitales=[['Fecha',fecha(c.fecha)],['Hora',dato(c.hora)],['Peso',dato(c.peso_registrado==null?c.peso:c.peso_registrado,c.peso_unidad||'kg')],['Talla',dato(c.talla,'m')],['IMC',dato(c.imc)],['Presión arterial',dato(c.pa,'mmHg')],['Frecuencia cardíaca',dato(c.fc,'lpm')],['Frecuencia respiratoria',dato(c.fr,'rpm')],['Temperatura',dato(c.temperatura,'°C')],['Saturación O₂',dato(c.spo2,'%')]];
    const laboratorios=[['Glóbulos rojos','glob_rojos',''],['Glóbulos blancos','glob_blancos',''],['Neutrófilos','neutrofilos','%'],['Linfocitos','linfocitos','%'],['Eosinófilos','eosinofilos','%'],['Hemoglobina','hemoglobina','g/dL'],['Hematocrito','hematocrito','%'],['Plaquetas','plaquetas','']];
    visor.innerHTML='<div class="pager" tabindex="-1" aria-label="Consultas del paciente"><button id="consulta-anterior" class="secundario" aria-keyshortcuts="ArrowLeft" title="Consulta anterior (flecha izquierda)" onclick="pasar(1)" '+(indice===consultas.length-1?'disabled':'')+'>← Anterior</button><span>Consulta '+(consultas.length-indice)+' de '+consultas.length+'<br><small>'+fecha(c.fecha)+'</small><br><small>Use ← y → para comparar</small></span><button id="consulta-siguiente" class="secundario" aria-keyshortcuts="ArrowRight" title="Consulta siguiente (flecha derecha)" onclick="pasar(-1)" '+(indice===0?'disabled':'')+'>Siguiente →</button></div><article class="hoja"><header class="membrete"><img src="assets/logo-consultorio.jpg" alt="Fe y Vida"><div><h2>Consultorio Médico Fe y Vida</h2><p>Dra. Shirley Karina Herrera Vallejos<br>Médico y cirujano</p></div></header><h2 class="titulo-hoja">HOJA DE EVOLUCIÓN CLÍNICA</h2><div class="datos-paciente"><p><b>Nombre</b> '+esc(p.nombre)+'</p><p><b>Edad</b> '+dato(edad,'años')+'</p><p><b>Dirección</b> '+dato(p.direccion)+'</p><p><b>Teléfono</b> '+dato(p.telefono)+'</p></div><div class="alergias"><b>Alergias conocidas</b> '+dato(p.alergias)+'</div><div class="antecedentes"><b>APP — Antecedentes patológicos personales</b><p class="texto-clinico">'+dato(p.app)+'</p></div><div class="papel"><section><h3>Datos de la consulta</h3><dl>'+vitales.map(v=>'<dt>'+v[0]+'</dt><dd>'+v[1]+'</dd>').join('')+'</dl></section><section><h3>Notas de evolución médica</h3><b>Motivo y síntomas</b><p class="texto-clinico">'+dato(c.motivo)+'</p><b>Diagnóstico</b><p class="texto-clinico">'+dato(c.diagnostico)+'</p><h3>Exámenes de laboratorio</h3><div class="resultados-laboratorio">'+laboratorios.filter(l=>lab[l[1]]!=null).map(l=>'<p><b>'+l[0]+'</b> '+dato(lab[l[1]],l[2])+'</p>').join('')+'</div><p class="texto-clinico">'+dato(c.otros_examenes)+'</p></section><section><h3>Plan de tratamiento</h3><ol>'+(c.medicamentos||[]).map(m=>'<li><b>'+esc(m.medicamento)+'</b><br>'+[m.dosis,m.frecuencia,m.duracion].filter(Boolean).map(esc).join(' · ')+'</li>').join('')+'</ol><b>Indicaciones</b><p class="texto-clinico">'+dato(c.indicaciones)+'</p></section></div><p class="pie-hoja"><b>Próxima cita</b> '+fecha(c.proxima_cita_fecha)+' '+esc(c.proxima_cita_hora||'')+'</p></article>';
}

let mesAgenda = hoy().slice(0,7);
let citasDelMes = [];
function agenda() {
    contenido().innerHTML = '<header class="top"><div><h1>Agenda</h1><p class="muted">Seleccione un día para ver sus pacientes.</p></div></header>' +
        '<section id="panel-calendario" class="panel" tabindex="-1" aria-label="Calendario mensual"><div class="cabecera-calendario"><button class="secundario" onclick="moverAgenda(-1)" aria-label="Mes anterior">←</button>' +
        '<h2 id="mes-agenda"></h2><button class="secundario" onclick="moverAgenda(1)" aria-label="Mes siguiente">→</button>' +
        '<button class="secundario" onclick="seleccionarDiaAgenda(hoy())">Hoy</button></div><div id="calendario-agenda" class="calendario-mes"></div></section>' +
        '<section id="panel-citas" class="panel panel-citas" tabindex="-1" aria-label="Pacientes del día seleccionado"><div class="cabecera-citas"><button class="secundario" onclick="volverAlCalendario()">↑ Volver al calendario</button></div><label for="dia">Día seleccionado</label><input id="dia" type="date" value="' + hoy() +
        '" onchange="seguro(()=>cargarAgenda(true))" style="max-width:240px"><div id="citas"></div></section>';
    cargarAgenda();
}
function volverAlCalendario() {
    desplazarHasta(document.getElementById('panel-calendario'));
}
function moverAgenda(desplazamiento) {
    seleccionarDiaAgenda(cambiarMes(mesAgenda, desplazamiento) + '-01', false);
    animarEntrada(document.getElementById('calendario-agenda'), 'calendario-actualizado');
}
function seleccionarDiaAgenda(dia, desplazar = true) {
    detenerDesplazamiento();
    document.getElementById('dia').value = dia;
    seguro(() => cargarAgenda(desplazar));
}
function cargarAgenda(desplazar = false) {
    const dia = document.getElementById('dia').value;
    if (!dia) return;
    mesAgenda = dia.slice(0,7);
    citasDelMes = api('agendaMes', mesAgenda);
    document.getElementById('mes-agenda').textContent = nombreMes(mesAgenda);
    document.getElementById('calendario-agenda').innerHTML = rejillaMes(mesAgenda, (fechaDia, numero) => {
        const citas = citasDelMes.filter(cita => cita.fecha === fechaDia);
        const etiqueta = citas.length ? citas.length + (citas.length === 1 ? ' cita' : ' citas') : '';
        return '<button class="dia-agenda ' + (fechaDia === dia ? 'seleccionado' : '') + (fechaDia === hoy() ? ' hoy' : '') +
            '" data-dia="' + fechaDia + '" aria-pressed="' + (fechaDia === dia) + '" aria-label="' + fecha(fechaDia) + ', ' + (etiqueta || 'sin citas') +
            '"><strong>' + numero + '</strong><span class="cantidad-citas">' + etiqueta + '</span>' +
            citas.slice(0,2).map(cita => '<small>' + esc(cita.nombre) + '</small>').join('') +
            (citas.length > 2 ? '<small>y ' + (citas.length - 2) + ' más</small>' : '') + '</button>';
    });
    document.querySelectorAll('[data-dia]').forEach(boton => boton.onclick = () => seleccionarDiaAgenda(boton.dataset.dia));
    const lista = citasDelMes.filter(cita => cita.fecha === dia);
    document.getElementById('citas').innerHTML = '<h2 class="titulo-citas">Pacientes del ' + fecha(dia) + '</h2>' +
        (lista.length ? lista.map(cita => {
            const ausente = cita.estado === 'no_se_presento';
            const atendido = cita.estado === 'atendido';
            const estados = {
                pendiente: ['Programada', 'muted'],
                pendiente_atencion: ['Pendiente de atención', 'estado-sin-marcar'],
                atendido: ['Atendido', 'estado-atendido'],
                no_se_presento: ['No se presentó', 'estado-ausente']
            };
            const estado = estados[cita.estado];
            const datos = ' data-consulta="' + cita.consulta_id + '" data-fecha="' + cita.fecha + '" data-hora="' + esc(cita.hora || '') + '"';
            const futuro = dia > hoy() ? ' disabled title="Disponible el día de la cita"' : '';
            const marcarAusente = atendido || (ausente && cita.origen_inasistencia === 'automatica') ? '' : '<button class="secundario marcar-asistencia"' + datos + ' data-ausente="' + ausente + '"' +
                futuro + '>' + (ausente ? 'Corregir marca' : 'Marcar no se presentó') + '</button>';
            return '<article class="cita-fila"><div><strong>' + esc(cita.hora || 'Sin hora') + '</strong><p class="nombre">' + esc(cita.nombre) +
                '</p><span class="' + estado[1] + '">' + estado[0] +
                '</span></div><div class="acciones"><button class="secundario" onclick="seguro(()=>ficha(' + cita.paciente_id + '))">Abrir expediente</button>' +
                marcarAusente + '</div></article>';

        }).join('') : '<p class="vacio">No hay citas para este día.</p>');
    if (desplazar) desplazarHasta(document.getElementById('panel-citas'));
    document.querySelectorAll('.marcar-asistencia').forEach(boton => boton.onclick = () => seguro(() => {
        const respuesta = api('registrarInasistencia', Number(boton.dataset.consulta), boton.dataset.fecha, boton.dataset.hora, boton.dataset.ausente !== 'true');
        cargarAgenda(); aviso(respuesta.mensaje);
    }));
}
function mostrarInasistencias() {
    const notas = api('inasistenciasPaciente', pacienteActual.id);
    const panel = document.getElementById('notas-asistencia');
    panel.innerHTML = notas.length ? '<h2>Registro de asistencia</h2>' + notas.map(nota => {
        const automatica = nota.origen === 'automatica';
        return '<div class="nota-inasistencia"><div><strong>No se presentó</strong><br>Cita del ' + fecha(nota.fecha) +
            (nota.hora ? ' a las ' + esc(nota.hora) : '') +
            (automatica ? '<br><small>Registro automático. No hay una consulta guardada para esa fecha.</small>' : '') +
            '</div>' + (automatica ? '' : '<button class="secundario corregir-inasistencia" data-consulta="' +
            nota.consulta_id + '" data-fecha="' + nota.fecha + '" data-hora="' + esc(nota.hora) + '">Corregir marca</button>') + '</div>';
    }).join('') : '';
    panel.hidden = !notas.length;
    panel.querySelectorAll('.corregir-inasistencia').forEach(boton => boton.onclick = () => seguro(() => {
        api('registrarInasistencia', Number(boton.dataset.consulta), boton.dataset.fecha, boton.dataset.hora, false);
        mostrarInasistencias(); aviso('Marca de inasistencia corregida.');
    }));
}

function reportes(){
    contenido().innerHTML='<header class="top"><h1>Reportes de consultas</h1></header><section class="panel"><form id="filtroReporte"><div class="grid dos">'+campo('desde','Desde','date','required value="'+hoy().slice(0,8)+'01"')+campo('hasta','Hasta','date','required value="'+hoy()+'"')+'</div><div class="acciones"><button>Ver consultas</button></div></form><div id="resultado"></div></section>';
    document.getElementById('filtroReporte').onsubmit=e=>{e.preventDefault();seguro(cargarReporte);};cargarReporte();
}
function cargarReporte(){
    const desde=document.getElementById('desde').value,hasta=document.getElementById('hasta').value;
    if(!desde||!hasta||desde>hasta)throw Error('Revise las fechas del período.');
    const lista=api('reporteConsultas',desde,hasta);
    document.getElementById('resultado').innerHTML='<div class="stats"><div><strong>'+lista.length+'</strong>Consultas</div><div><strong>'+new Set(lista.map(c=>c.paciente_id)).size+'</strong>Pacientes atendidos</div></div>'+(lista.length?'<table class="lista"><thead><tr><th>Fecha</th><th>Paciente</th><th></th></tr></thead><tbody>'+lista.map(c=>'<tr><td>'+fecha(c.fecha)+'</td><td>'+esc(c.nombre)+'</td><td><button class="secundario" onclick="seguro(()=>ficha('+c.paciente_id+','+c.consulta_id+'))">Ver hoja clínica</button></td></tr>').join('')+'</tbody></table>':'<p class="vacio">No hay consultas en este período.</p>');
}
function respaldo(){
    const estado=api('estadoRespaldo');
    contenido().innerHTML='<header class="top"><h1>Respaldo</h1></header><section class="panel"><h2>Copia de los expedientes</h2><p>Último respaldo realizado <b>'+fecha(estado.fecha)+'</b></p><p class="muted">Se crea una copia automática cada día al abrir el sistema.</p><label>Carpeta de respaldo</label><p class="ruta">'+esc(estado.carpeta)+'</p><button onclick="seguro(respaldar)">Crear respaldo ahora</button></section>';
}
function respaldar(){const resultado=api('respaldar');respaldo();aviso(resultado.mensaje);}


function imprimirHoja() {
    if (!document.querySelector('.hoja') || document.getElementById('confirmacion-eliminar')) return;
    const resultado = api('imprimirHoja');
    if (resultado.mensaje) aviso(resultado.mensaje);
}

let estadoAntesDeImprimir = null;
function limpiarImpresion() {
    document.getElementById('pagina-impresion')?.remove();
    document.body.classList.remove('imprimiendo');
    if (estadoAntesDeImprimir) {
        void document.body.offsetHeight;
        if (estadoAntesDeImprimir.enfoque?.isConnected) estadoAntesDeImprimir.enfoque.focus({preventScroll:true});
        window.scrollTo(estadoAntesDeImprimir.x,estadoAntesDeImprimir.y);
        estadoAntesDeImprimir = null;
    }
}

function prepararImpresion(ancho, alto) {
    limpiarImpresion();
    const original = document.querySelector('.hoja');
    if (!original) throw Error('Abra una consulta antes de imprimir.');
    estadoAntesDeImprimir = {x:window.scrollX,y:window.scrollY,enfoque:document.activeElement};
    const pagina = document.createElement('div');
    pagina.id = 'pagina-impresion';
    pagina.setAttribute('aria-hidden','true');
    // Un pequeño margen adicional evita páginas vacías por redondeos del controlador.
    ancho = Math.floor(ancho) - 4;
    alto = Math.floor(alto) - 4;
    if (ancho < 100 || alto < 100) throw Error('La impresora no tiene un área A4 válida.');
    pagina.style.width = ancho + 'px';
    pagina.style.height = alto + 'px';
    const hoja = original.cloneNode(true);
    hoja.classList.add('hoja-impresion');
    hoja.style.width = ancho + 'px';
    const historia = document.createElement('div');
    historia.className = 'historia-impresion';
    hoja.querySelector('.datos-paciente').after(historia);
    hoja.querySelectorAll('.alergias,.antecedentes').forEach(nodo => historia.appendChild(nodo));
    const signos = hoja.querySelector('.papel > section');
    signos.className = 'signos-impresion';
    hoja.querySelector('.papel').before(signos);
    const lista = signos.querySelector('dl');
    Array.from(lista.querySelectorAll('dt')).forEach(etiqueta => {
        const valor = etiqueta.nextElementSibling;
        const par = document.createElement('div');
        par.append(etiqueta,valor);
        lista.appendChild(par);
    });
    pagina.appendChild(hoja);
    document.body.appendChild(pagina);
    const medir = () => ({alto:Math.ceil(hoja.getBoundingClientRect().height), ancho:Math.max(hoja.scrollWidth,Math.ceil(hoja.getBoundingClientRect().width))});
    let elegido = null;
    for (let letra = 20; letra >= 10 && !elegido; letra -= .5) {
        for (const disposicion of ['columnas','continuo']) {
            hoja.dataset.disposicion = disposicion;
            hoja.style.fontSize = letra + 'px';
            const medida = medir();
            if (medida.alto <= alto && medida.ancho <= ancho) { elegido = {letra,disposicion,...medida,escala:1}; break; }
        }
    }
    if (!elegido) {
        // Reducir la fuente conservando todo el ancho permite aprovechar también notas extensas.
        for (const disposicion of ['columnas','continuo']) {
            hoja.dataset.disposicion = disposicion;
            let minimo = .5, maximo = 10;
            for (let paso = 0; paso < 12; paso++) {
                const letra = (minimo + maximo) / 2;
                hoja.style.fontSize = letra + 'px';
                const medida = medir();
                if (medida.alto <= alto && medida.ancho <= ancho) {
                    minimo = letra;
                    if (!elegido || letra > elegido.letra) elegido = {letra,disposicion,...medida,escala:1};
                } else maximo = letra;
            }
        }
    }
    if (!elegido) throw Error('No se pudo acomodar el contenido para imprimir.');
    hoja.dataset.disposicion = elegido.disposicion;
    hoja.style.fontSize = elegido.letra + 'px';
    hoja.style.transform = 'scale(' + elegido.escala + ')';
    pagina.dataset.letra = elegido.letra * elegido.escala;
    pagina.dataset.escala = elegido.escala;
    document.body.classList.add('imprimiendo');
    return JSON.stringify({...elegido,anchoPagina:ancho,altoPagina:alto});
}

function modificarExpediente() {
    if (!consultas.length) return;
    location.href = 'nueva-consulta.html?consulta=' + consultas[indice].id;
}

function confirmarEliminarExpediente() {
    if (!pacienteActual || document.getElementById('confirmacion-eliminar')) return;
    detenerDesplazamiento();
    const paciente = pacienteActual;
    const origen = document.getElementById('eliminar-expediente') || document.activeElement;
    const desplazamiento = window.scrollY;
    const overflow = document.body.style.overflow;
    const fondo = document.createElement('div');
    fondo.id = 'confirmacion-eliminar';
    fondo.className = 'fondo-modal';
    fondo.innerHTML = '<section class="ventana-eliminar" role="alertdialog" aria-modal="true" aria-labelledby="titulo-eliminar" aria-describedby="advertencia-eliminar">' +
        '<h2 id="titulo-eliminar">Eliminar expediente completo</h2>' +
        '<p id="advertencia-eliminar" class="advertencia-eliminar">¿Seguro que deseas eliminar este expediente? Se eliminará con todo y paciente.</p>' +
        '<p class="nombre">' + esc(paciente.nombre) + '</p>' +
        '<p>Se borrarán sus datos, consultas, exámenes, medicamentos, citas y registros de asistencia.</p>' +
        '<p id="error-eliminar" class="advertencia-eliminar" role="alert"></p>' +
        '<div class="acciones"><button id="cancelar-eliminacion" class="secundario">Cancelar</button>' +
        '<button id="confirmar-eliminacion" class="peligro">Sí, eliminar expediente</button></div></section>';
    document.body.appendChild(fondo);
    document.body.style.overflow = 'hidden';
    contenido().setAttribute('aria-hidden','true');
    document.querySelector('aside').setAttribute('aria-hidden','true');
    const cancelar = document.getElementById('cancelar-eliminacion');
    const confirmar = document.getElementById('confirmar-eliminacion');
    let eliminando = false;
    const cerrar = () => {
        if (eliminando) return;
        fondo.remove();
        document.body.style.overflow = overflow;
        contenido().removeAttribute('aria-hidden');
        document.querySelector('aside').removeAttribute('aria-hidden');
        if (origen && origen.isConnected) origen.focus({ preventScroll:true });
        window.scrollTo(window.scrollX,desplazamiento);
    };
    cancelar.onclick = cerrar;
    fondo.onclick = evento => { if (evento.target === fondo) cerrar(); };
    fondo.onkeydown = evento => {
        if (evento.key === 'Escape') { evento.preventDefault(); cerrar(); }
        if (evento.key === 'Tab') {
            evento.preventDefault();
            (document.activeElement === cancelar ? confirmar : cancelar).focus();
        }
    };
    confirmar.onclick = () => {
        if (eliminando) return;
        eliminando = true;
        cancelar.disabled = true; confirmar.disabled = true;
        confirmar.textContent = 'Eliminando…';
        try {
            const respuesta = api('eliminarPaciente', paciente.id);
            eliminando = false;
            cerrar();
            localStorage.removeItem('paciente');
            sessionStorage.removeItem('volverPaciente');
            sessionStorage.removeItem('volverConsulta');
            pacienteActual = null; consultas = []; indice = 0;
            abrir('pacientes');
            aviso(respuesta.mensaje);
        } catch (error) {
            eliminando = false;
            cancelar.disabled = false; confirmar.disabled = false;
            confirmar.textContent = 'Sí, eliminar expediente';
            document.getElementById('error-eliminar').textContent = error.message;
            cancelar.focus();
        }
    };
    cancelar.focus({ preventScroll:true });
}

