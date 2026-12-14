'use strict';
let pacienteId=Number(localStorage.getItem('paciente')), paciente, modificado=false, guardando=false;
const consultaId=Number(new URLSearchParams(location.search).get('consulta'))||null;
const labCampos=[['glob_rojos','Glóbulos rojos'],['glob_blancos','Glóbulos blancos'],['neutrofilos','Neutrófilos (%)'],['linfocitos','Linfocitos (%)'],['eosinofilos','Eosinófilos (%)'],['hemoglobina','Hemoglobina (g/dL)'],['hematocrito','Hematocrito (%)'],['plaquetas','Plaquetas']];
function iniciar(){
    seguro(()=>{
        paciente=api('obtenerPaciente',pacienteId);
        const ahora=new Date(),hora=String(ahora.getHours()).padStart(2,'0')+':'+String(ahora.getMinutes()).padStart(2,'0');
        document.getElementById('contenido').innerHTML='<header class="top"><div><h1>Añadir consulta</h1><p class="paciente">'+esc(paciente.nombre)+'</p></div></header><p class="ayuda" id="atajos-formulario">Enter avanza · ↑ y ↓ recorren los campos · Shift+Enter agrega un renglón en las notas</p><form id="consulta" aria-describedby="atajos-formulario"><section class="panel"><h2>Datos de la atención</h2><div class="grid">'+campo('fecha','Fecha de atención','date','required value="'+hoy()+'"')+campo('hora','Hora','time','value="'+hora+'"')+campo('edad','Edad en esta consulta (años)','number','min="0" max="130" step="1"')+'</div></section><section id="signos-vitales" class="panel"><h2>Signos vitales</h2><div class="grid"><div><label for="peso">Peso</label><div class="unidad"><input name="peso" id="peso" type="number" min="0.01" step="any"><select name="peso_unidad" id="peso_unidad" aria-label="Unidad del peso"><option value="lb">Libras</option><option value="kg">kg</option></select></div></div>'+campo('talla','Talla (metros)','number','min="0.01" step="any" placeholder="1.65"')+campo('imc','IMC','text','readonly placeholder="Se calcula solo"')+campo('pa','Presión arterial (mmHg)','text','placeholder="120/80"')+campo('fc','Frecuencia cardíaca (lpm)','number','min="1" step="1"')+campo('fr','Frecuencia respiratoria (rpm)','number','min="1" step="1"')+campo('temperatura','Temperatura (°C)','number','min="0" step="0.1"')+campo('spo2','Saturación O₂ (%)','number','min="0" max="100" step="1"')+'</div></section><section id="antecedentes-consulta" class="panel"><h2>Alergias y antecedentes</h2><p class="alergias"><b>Alergias conocidas</b> '+esc(paciente.alergias||'Sin registrar')+'</p><div class="antecedentes"><b>APP — Antecedentes patológicos personales</b><p class="texto-clinico">'+esc(paciente.app||'Sin registrar')+'</p></div></section><section class="panel"><h2>Notas de evolución médica</h2><div class="grid">'+texto('motivo','Motivo y síntomas')+texto('diagnostico','Diagnóstico')+'</div></section><section class="panel"><h2>Exámenes de laboratorio</h2><div class="grid">'+labCampos.map(l=>campo(l[0],l[1],'number','min="0" step="any"')).join('')+texto('otros_examenes','Otros exámenes')+'</div></section><section class="panel"><h2>Plan de tratamiento</h2><div id="medicamentos"></div><button type="button" class="secundario" onclick="agregarMed()">+ Agregar medicamento</button><div style="margin-top:20px">'+texto('indicaciones','Indicaciones')+'</div></section><section class="panel"><h2>Próxima cita <small>(opcional)</small></h2><div class="grid dos">'+campo('proxima_cita_fecha','Fecha','date')+campo('proxima_cita_hora','Hora','time')+'</div></section><div class="guardar"><button type="button" class="secundario" onclick="if(salir())volver()">Volver al expediente</button><button id="guardar" type="submit">Guardar consulta y ver hoja clínica</button></div></form>';
        const previas=api('listarConsultas',pacienteId);
        const edad=paciente.edad!=null?paciente.edad:(paciente.fecha_nacimiento?edadPaciente(paciente):(previas.length && previas[0].edad!=null?previas[0].edad:null));
        document.getElementById('edad').value=edad==null?'':edad;
        agregarMed();
        if(consultaId){
            const consulta=previas.find(consulta=>consulta.id===consultaId);
            if(!consulta)throw Error('No se encontró la consulta de este paciente.');
            cargarConsulta(consulta);
        }
        activarSelectorFecha('fecha', 'Elegir fecha de atención');
        activarSelectorFecha('proxima_cita_fecha', 'Elegir fecha de próxima cita');
        animarEntrada(document.getElementById('contenido'));
        document.getElementById('consulta').addEventListener('input',()=>{modificado=true;calcularIMC();});
        document.getElementById('peso_unidad').addEventListener('change',()=>{modificado=true;calcularIMC();});
        document.getElementById('consulta').onsubmit=e=>{e.preventDefault();seguro(guardar);};
        activarBorrador(document.getElementById('consulta'), 'consulta', pacienteId, consultaId||0, {
            leerMedicamentos: leerMedicamentos,
            restaurarMedicamentos: restaurarMedicamentos,
            alRestaurar: calcularIMC
        });
    });
}
function agregarMed(){
    const fila=document.createElement('div');
    fila.className='medicamento';
    ['Medicamento','Dosis','Frecuencia','Duración'].forEach((titulo,i)=>{
        const etiqueta=document.createElement('label');
        etiqueta.textContent=titulo;
        const input=document.createElement('input');
        input.dataset.campo=['medicamento','dosis','frecuencia','duracion'][i];
        etiqueta.appendChild(input);fila.appendChild(etiqueta);
    });
    const quitar=document.createElement('button');
    quitar.type='button';quitar.className='secundario';quitar.textContent='×';quitar.setAttribute('aria-label','Quitar medicamento');
    quitar.onclick=()=>{fila.remove();modificado=true;registrarCambioBorrador();};
    fila.appendChild(quitar);document.getElementById('medicamentos').appendChild(fila);
    registrarCambioBorrador();
}
function leerMedicamentos() {
    return Array.from(document.querySelectorAll('.medicamento')).map(fila => {
        const datos = {};
        fila.querySelectorAll('input').forEach(input => datos[input.dataset.campo] = input.value);
        return datos;
    });
}
function restaurarMedicamentos(medicamentos) {
    document.getElementById('medicamentos').innerHTML = '';
    medicamentos.forEach(medicamento => {
        agregarMed();
        document.getElementById('medicamentos').lastElementChild.querySelectorAll('input').forEach(input => {
            input.value = medicamento[input.dataset.campo] || '';
        });
    });
}
function calcularIMC(){
    const peso=Number(document.getElementById('peso').value),talla=Number(document.getElementById('talla').value);
    const kg=document.getElementById('peso_unidad').value==='lb'?peso*0.45359237:peso;
    document.getElementById('imc').value=peso>0&&talla>0?(kg/(talla*talla)).toFixed(1):'';
}
function salir(){return guardarBorradorAntesDeSalir();}
function volver(){sessionStorage.setItem('volverPaciente',pacienteId);if(consultaId)sessionStorage.setItem('volverConsulta',consultaId);location.href='vista-principal.html';}
function guardar(){
    if(guardando)return;
    if(!guardarBorradorAntesDeSalir())return;
    const formulario=document.getElementById('consulta');
    if(!formulario.reportValidity())return;
    const datos={paciente_id:pacienteId,laboratorio:{},medicamentos:[]};
    new FormData(formulario).forEach((valor,llave)=>datos[llave]=valor.trim()||null);
    labCampos.forEach(l=>{datos.laboratorio[l[0]]=datos[l[0]];delete datos[l[0]];});
    document.querySelectorAll('.medicamento').forEach(fila=>{
        const medicamento={};
        fila.querySelectorAll('input').forEach(input=>medicamento[input.dataset.campo]=input.value.trim());
        if(Object.values(medicamento).some(Boolean))datos.medicamentos.push(medicamento);
    });
    if(datos.medicamentos.some(m=>!m.medicamento))throw Error('Escriba el nombre de cada medicamento.');
    if(datos.proxima_cita_hora&&!datos.proxima_cita_fecha)throw Error('Seleccione la fecha de la próxima cita.');
    if(datos.proxima_cita_fecha&&datos.proxima_cita_fecha<datos.fecha)throw Error('La próxima cita debe ser posterior o igual a la fecha de atención.');
    const clinicos=['peso','talla','pa','fc','fr','temperatura','spo2','motivo','diagnostico','otros_examenes','indicaciones'];
    if(!clinicos.some(k=>datos[k])&&!Object.values(datos.laboratorio).some(Boolean)&&!datos.medicamentos.length&&!confirm('La consulta está vacía. ¿Desea guardarla?'))return;
    guardando=true;document.getElementById('guardar').disabled=true;
    try{consultaId?api('actualizarConsulta',consultaId,JSON.stringify(datos)):api('guardarConsulta',JSON.stringify(datos));terminarBorrador();modificado=false;volver();}
    finally{guardando=false;document.getElementById('guardar').disabled=false;}
}


function cargarConsulta(consulta) {
    document.querySelector('h1').textContent='Modificar expediente';
    document.getElementById('guardar').textContent='Guardar cambios y ver hoja clínica';
    document.title='Modificar expediente · Fe y Vida';
    ['fecha','hora','edad','talla','pa','fc','fr','temperatura','spo2','motivo','diagnostico','indicaciones','otros_examenes','proxima_cita_fecha','proxima_cita_hora'].forEach(campo=>{
        document.getElementById(campo).value=consulta[campo]==null?'':consulta[campo];
    });
    document.getElementById('peso').value=consulta.peso_registrado==null?(consulta.peso==null?'':consulta.peso):consulta.peso_registrado;
    document.getElementById('peso_unidad').value=consulta.peso_unidad||'kg';
    const laboratorio=(consulta.laboratorio||[])[0]||{};
    labCampos.forEach(([campo])=>{
        document.getElementById(campo).value=laboratorio[campo]==null?'':laboratorio[campo];
    });
    document.getElementById('medicamentos').innerHTML='';
    (consulta.medicamentos||[]).forEach(medicamento=>{
        agregarMed();
        const fila=document.getElementById('medicamentos').lastElementChild;
        fila.querySelectorAll('input').forEach(input=>{
            input.value=medicamento[input.dataset.campo]||'';
        });
    });
    if(!consulta.medicamentos || !consulta.medicamentos.length)agregarMed();
    calcularIMC();
}

