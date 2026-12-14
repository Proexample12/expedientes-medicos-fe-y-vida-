'use strict';
function esc(valor) {
    return String(valor == null ? '' : valor).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
}
function api(metodo, ...args) {
    const resultado = JSON.parse(javaApp[metodo](...args));
    if (resultado && resultado.error) throw Error(resultado.error);
    return resultado;
}
function seguro(accion) {
    try { return accion(); } catch (error) { alert(error.message); }
}
function fecha(valor) { return valor ? valor.split('-').reverse().join('/') : '—'; }
function hoy() {
    const ahora = new Date();
    return ahora.getFullYear() + '-' + String(ahora.getMonth()+1).padStart(2,'0') + '-' + String(ahora.getDate()).padStart(2,'0');
}
function edadPaciente(paciente, dia) {
    if (paciente.fecha_nacimiento) {
        const nacimiento = paciente.fecha_nacimiento.split('-').map(Number);
        const actual = (dia || hoy()).split('-').map(Number);
        return actual[0]-nacimiento[0] - (actual[1]<nacimiento[1] || (actual[1]===nacimiento[1] && actual[2]<nacimiento[2]) ? 1 : 0);
    }
    return paciente.edad == null ? null : paciente.edad;
}
function campo(id, titulo, tipo, opciones) {
    return '<div><label for="'+id+'">'+titulo+'</label><input id="'+id+'" name="'+id+'" type="'+(tipo||'text')+'" '+(opciones||'')+'></div>';
}
function texto(id, titulo) {
    return '<div class="ancho"><label for="'+id+'">'+titulo+'</label><textarea id="'+id+'" name="'+id+'"></textarea></div>';
}
let borradorActivo = null;
function terminarBorrador() { borradorActivo = null; }
function guardarBorradorAntesDeSalir() {
    return !borradorActivo || !borradorActivo.formulario.isConnected || borradorActivo.guardar();
}
function registrarCambioBorrador() {
    if (borradorActivo && borradorActivo.formulario.isConnected) borradorActivo.guardar();
}
function activarBorrador(formulario, tipo, pacienteId, consultaId, opciones={}) {
    const leer = () => {
        const campos = {};
        new FormData(formulario).forEach((valor, llave) => campos[llave] = valor);
        return { campos, medicamentos: opciones.leerMedicamentos ? opciones.leerMedicamentos() : [] };
    };
    const original = leer();
    const panel = document.createElement('div');
    panel.className = 'estado-borrador';
    panel.innerHTML = '<p id="estado-autoguardado" role="status" aria-live="polite"></p><button type="button" class="secundario" id="descartar-borrador" hidden>Descartar borrador</button>';
    formulario.before(panel);
    const etiqueta = panel.querySelector('p');
    const descartar = panel.querySelector('button');
    const estado = { formulario, restaurando:false, ultimo:JSON.stringify(original), error:false };
    const informar = (mensaje, error=false) => {
        if (etiqueta.textContent !== mensaje) etiqueta.textContent = mensaje;
        panel.classList.toggle('error-autoguardado', error);
        estado.error = error;
    };
    const restaurar = datos => {
        estado.restaurando = true;
        try {
            formulario.querySelectorAll('[name]').forEach(input => {
                if (Object.prototype.hasOwnProperty.call(datos.campos, input.name)) input.value = datos.campos[input.name];
            });
            if (opciones.restaurarMedicamentos) opciones.restaurarMedicamentos(datos.medicamentos || []);
            if (opciones.alRestaurar) opciones.alRestaurar();
        } finally { estado.restaurando = false; }
    };
    estado.guardar = () => {
        if (estado.restaurando) return true;
        const contenido = JSON.stringify(leer());
        if (contenido === estado.ultimo && !estado.error) return true;
        try {
            api('guardarBorrador', tipo, pacienteId, consultaId, contenido);
            estado.ultimo = contenido;
            descartar.hidden = false;
            informar('Borrador guardado automáticamente. Puede salir y continuar después.');
            return true;
        } catch (error) {
            informar('No se pudo guardar el borrador. Mantenga esta ventana abierta y vuelva a intentar.', true);
            return false;
        }
    };
    try {
        const guardado = api('obtenerBorrador', tipo, pacienteId, consultaId);
        if (guardado) {
            restaurar(JSON.parse(guardado.contenido));
            estado.ultimo = JSON.stringify(leer());
            descartar.hidden = false;
            informar('Borrador recuperado. Continúe donde lo dejó; aún no es una consulta terminada.');
        } else informar('Guardado automático activado. Lo que escriba se conservará como borrador.');
    } catch (error) {
        // No permitir que un formulario vacío reemplace un borrador que no se pudo leer.
        formulario.querySelectorAll('input,textarea,select,button').forEach(input => input.disabled = true);
        informar('No se pudo recuperar el borrador. Vuelva al expediente e intente abrirlo de nuevo.', true);
        throw error;
    }
    descartar.onclick = () => seguro(() => {
        if (!confirm('¿Descartar lo escrito en este borrador? Los datos ya guardados del expediente se conservan.')) return;
        api('eliminarBorrador', tipo, pacienteId, consultaId);
        restaurar(original);
        estado.ultimo = JSON.stringify(leer());
        descartar.hidden = true;
        informar('Borrador descartado. Guardado automático activado.');
    });
    formulario.addEventListener('input', estado.guardar);
    formulario.addEventListener('change', estado.guardar);
    borradorActivo = estado;
}
window.addEventListener('pagehide', guardarBorradorAntesDeSalir);
window.addEventListener('blur', guardarBorradorAntesDeSalir);
setInterval(() => {
    if (borradorActivo && borradorActivo.error) guardarBorradorAntesDeSalir();
}, 5000);

function mostrarBorradores(destino='borradores-pendientes', pacienteId=null) {
    const panel = document.getElementById(destino);
    if (!panel) return;
    const borradores = api('listarBorradores').filter(b => pacienteId == null || b.paciente_id === pacienteId);
    panel.hidden = !borradores.length;
    panel.innerHTML = borradores.length ? '<h2>Continuar lo que dejó pendiente</h2>' + borradores.map((b,i) => {
        const datos = JSON.parse(b.contenido);
        const nombre = b.nombre || datos.campos.nombre || 'Paciente nuevo';
        const titulo = b.tipo === 'paciente' ? 'Datos del paciente' : b.consulta_id ? 'Modificación de consulta' : 'Consulta sin terminar';
        const ultima = new Date(b.actualizado).toLocaleString('es', {day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'});
        return '<div class="fila-borrador"><div><strong>' + esc(nombre) + '</strong><br><span>' + titulo + '</span><br><small>Último guardado ' + esc(ultima) + '</small></div>' +
            '<button type="button" class="continuar-borrador" data-indice="' + i + '">Continuar ' + (b.tipo === 'paciente' ? 'datos del paciente' : 'consulta') + '</button></div>';
    }).join('') : '';
    panel.querySelectorAll('.continuar-borrador').forEach(boton => boton.onclick = () => seguro(() => {
        if (!guardarBorradorAntesDeSalir()) return;
        const b = borradores[Number(boton.dataset.indice)];
        if (b.tipo === 'paciente') nuevo(b.paciente_id ? api('obtenerPaciente',b.paciente_id) : null);
        else {
            localStorage.setItem('paciente',b.paciente_id);
            location.href = 'nueva-consulta.html' + (b.consulta_id ? '?consulta=' + b.consulta_id : '');
        }
    }));
}
let temporizadorAviso;
function aviso(mensaje) {
    clearTimeout(temporizadorAviso);
    const elemento = document.getElementById('aviso');
    elemento.textContent = mensaje;
    animarEntrada(elemento, 'aviso-entrando');
    temporizadorAviso = setTimeout(() => { elemento.textContent = ''; }, 5000);
}


function cambiarMes(mes, desplazamiento) {
    const [ano, numero] = mes.split('-').map(Number);
    const fecha = new Date(ano, numero - 1 + desplazamiento, 1, 12);
    return fecha.getFullYear() + '-' + String(fecha.getMonth() + 1).padStart(2, '0');
}
function nombreMes(mes) {
    const [ano, numero] = mes.split('-').map(Number);
    return new Date(ano, numero - 1, 1, 12).toLocaleDateString('es', { month: 'long', year: 'numeric' });
}
function rejillaMes(mes, dibujarDia) {
    const [ano, numero] = mes.split('-').map(Number);
    const inicio = (new Date(ano, numero - 1, 1, 12).getDay() + 6) % 7;
    const cantidad = new Date(ano, numero, 0, 12).getDate();
    let html = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'].map(dia => '<div class="nombre-dia">' + dia + '</div>').join('');
    for (let hueco = 0; hueco < inicio; hueco++) html += '<div aria-hidden="true"></div>';
    for (let dia = 1; dia <= cantidad; dia++) html += dibujarDia(mes + '-' + String(dia).padStart(2, '0'), dia);
    return html;
}
function activarSelectorFecha(id, titulo = 'Elegir fecha') {
    const input = document.getElementById(id);
    const contenedor = document.createElement('div');
    contenedor.className = 'contenedor-fecha';
    input.parentNode.insertBefore(contenedor, input);
    contenedor.appendChild(input);
    const boton = document.createElement('button');
    boton.type = 'button';
    boton.className = 'secundario';
    boton.textContent = 'Elegir fecha';
    boton.setAttribute('aria-expanded', 'false');
    const popup = document.createElement('div');
    popup.id = 'calendario-' + id;
    popup.className = 'selector-fecha';
    popup.hidden = true;
    popup.setAttribute('role', 'dialog');
    popup.setAttribute('aria-label', titulo);
    boton.setAttribute('aria-controls', popup.id);
    let mes = (input.value || hoy()).slice(0, 7);
    const cerrar = () => { popup.hidden = true; boton.setAttribute('aria-expanded', 'false'); };
    const dibujar = () => {
        const [anoActual, mesActual] = mes.split('-').map(Number);
        const meses = Array.from({ length: 12 }, (_, indice) => new Date(2000, indice, 1).toLocaleDateString('es', { month: 'long' }));
        popup.innerHTML = '<div class="cabecera-calendario"><button type="button" class="secundario mes-anterior" aria-label="Mes anterior">←</button>' +
            '<div class="salto-fecha"><select class="selector-mes" aria-label="Mes">' + meses.map((nombre, indice) =>
                '<option value="' + (indice + 1) + '" ' + (indice + 1 === mesActual ? 'selected' : '') + '>' + esc(nombre) + '</option>').join('') +
            '</select><input class="selector-ano" type="number" min="1" max="9999" step="1" aria-label="Año" value="' + anoActual + '"></div>' +
            '<button type="button" class="secundario mes-siguiente" aria-label="Mes siguiente">→</button></div><div class="rejilla-fechas">' +
            rejillaMes(mes, (fechaDia, dia) => '<button type="button" data-fecha="' + fechaDia + '" class="dia-fecha ' +
                (fechaDia === input.value ? 'seleccionado' : '') + '" aria-label="' + fecha(fechaDia) + '">' + dia + '</button>') + '</div>';
        popup.querySelector('.mes-anterior').onclick = () => { mes = cambiarMes(mes, -1); dibujar(); };
        popup.querySelector('.mes-siguiente').onclick = () => { mes = cambiarMes(mes, 1); dibujar(); };
        const saltar = clase => {
            const ano = popup.querySelector('.selector-ano');
            if (!ano.reportValidity() || !ano.value) return;
            mes = String(Number(ano.value)).padStart(4, '0') + '-' + popup.querySelector('.selector-mes').value.padStart(2, '0');
            dibujar();
            popup.querySelector(clase).focus({ preventScroll: true });
        };
        popup.querySelector('.selector-mes').onchange = () => saltar('.selector-mes');
        popup.querySelector('.selector-ano').onchange = () => saltar('.selector-ano');
        popup.querySelector('.selector-ano').onkeydown = evento => {
            if (evento.key === 'Enter') { evento.preventDefault(); saltar('.selector-ano'); }
        };
        popup.querySelectorAll('[data-fecha]').forEach(dia => dia.onclick = () => {
            input.value = dia.dataset.fecha;
            input.dispatchEvent(new Event('input', { bubbles: true }));
            input.dispatchEvent(new Event('change', { bubbles: true }));
            cerrar();
            boton.focus({ preventScroll: true });
        });
    };
    boton.onclick = () => {
        if (!popup.hidden) { cerrar(); return; }
        mes = (input.value || hoy()).slice(0, 7);
        dibujar(); popup.classList.remove('arriba'); popup.hidden = false; boton.setAttribute('aria-expanded', 'true');
        const posicion = popup.getBoundingClientRect();
        if (posicion.bottom > window.innerHeight && contenedor.getBoundingClientRect().top > posicion.height) {
            popup.classList.add('arriba');
        }
        (popup.querySelector('.seleccionado') || popup.querySelector('[data-fecha]')).focus({ preventScroll: true });
    };
    contenedor.onkeydown = evento => {
        if (evento.key === 'Escape' && !popup.hidden) {
            evento.preventDefault(); cerrar(); boton.focus({ preventScroll: true });
        }
    };
    contenedor.addEventListener('focusout', evento => {
        if (evento.relatedTarget && !contenedor.contains(evento.relatedTarget)) cerrar();
    });
    contenedor.appendChild(boton);
    contenedor.appendChild(popup);
}


let cuadroDesplazamiento = null;
let resolverDesplazamiento = null;
function detenerDesplazamiento() {
    if (cuadroDesplazamiento !== null) cancelAnimationFrame(cuadroDesplazamiento);
    cuadroDesplazamiento = null;
    if (resolverDesplazamiento) resolverDesplazamiento(false);
    resolverDesplazamiento = null;
}
function movimientoReducido() {
    return true;
}
function animarEntrada(elemento, clase = 'vista-entrando') {
    if (!elemento) return;
    elemento.classList.remove(clase);
    if (movimientoReducido()) return;
    elemento.classList.add(clase);
}
function desplazarHasta(elemento) {
    detenerDesplazamiento();
    if (!elemento) return Promise.resolve(false);
    return new Promise(resolve => {
        resolverDesplazamiento = resolve;
        const inicio = window.scrollY;
        const inicioX = window.scrollX;
        const comienzo = performance.now();
        const destino = () => Math.max(0, Math.min(
            window.scrollY + elemento.getBoundingClientRect().top - 20,
            Math.max(document.documentElement.scrollHeight, document.body.scrollHeight) - window.innerHeight
        ));
        const terminar = () => {
            cuadroDesplazamiento = null;
            resolverDesplazamiento = null;
            elemento.focus({ preventScroll: true });
            animarEntrada(elemento, 'citas-destacadas');
            resolve(true);
        };
        if (movimientoReducido() || Math.abs(destino() - inicio) < 2) {
            window.scrollTo(inicioX, destino());
            terminar();
            return;
        }
        const paso = ahora => {
            if (!elemento.isConnected) { detenerDesplazamiento(); return; }
            const progreso = Math.min(1, (ahora - comienzo) / 480);
            const avance = progreso < 0.5 ? 4 * progreso * progreso * progreso : 1 - Math.pow(-2 * progreso + 2, 3) / 2;
            window.scrollTo(inicioX, inicio + (destino() - inicio) * avance);
            if (progreso < 1) cuadroDesplazamiento = requestAnimationFrame(paso);
            else { window.scrollTo(inicioX, destino()); terminar(); }
        };
        cuadroDesplazamiento = requestAnimationFrame(paso);
    });
}
window.addEventListener('wheel', detenerDesplazamiento, { passive: true });
window.addEventListener('touchstart', detenerDesplazamiento, { passive: true });
window.addEventListener('pointerdown', detenerDesplazamiento, { passive: true });
window.addEventListener('keydown', evento => {
    if (['ArrowUp','ArrowDown','PageUp','PageDown','Home','End','Escape','Tab',' '].includes(evento.key)) detenerDesplazamiento();
});


function navegarFormulario(evento) {
    if (evento.defaultPrevented || evento.isComposing || evento.altKey || evento.metaKey) return false;
    const actual = evento.target;
    if (!actual.matches) return false;
    if (actual.matches('button[type=submit], input[type=submit]') && (evento.key === 'Enter' || evento.key === ' ')) { evento.preventDefault(); return true; }
    if (!actual.matches('input, textarea, select')) return false;
    const formulario = actual.closest('form');
    if (!formulario || actual.readOnly || actual.disabled) return false;
    let direccion;
    if (evento.key === 'Enter') {
        if (evento.shiftKey && actual.tagName === 'TEXTAREA') return false;
        direccion = evento.shiftKey ? -1 : 1;
    } else if ((evento.key === 'ArrowUp' || evento.key === 'ArrowDown') && !evento.ctrlKey && !evento.shiftKey) {
        if (actual.tagName === 'SELECT') return false;
        if (actual.tagName === 'TEXTAREA') {
            if (actual.selectionStart !== actual.selectionEnd) return false;
            if (evento.key === 'ArrowUp' && actual.selectionStart !== 0) return false;
            if (evento.key === 'ArrowDown' && actual.selectionEnd !== actual.value.length) return false;
        }
        direccion = evento.key === 'ArrowUp' ? -1 : 1;
    } else {
        return false;
    }
    const campos = Array.from(formulario.querySelectorAll('input:not([type=submit]):not([type=button]), textarea, select')).filter(campo =>
        !campo.disabled && !campo.readOnly && campo.tabIndex >= 0 && campo.getClientRects().length > 0 &&
        !campo.closest('[hidden], .selector-fecha')
    );
    const indice = campos.indexOf(actual);
    if (indice < 0) return false;
    evento.preventDefault();
    const siguiente = campos[Math.max(0, Math.min(campos.length - 1, indice + direccion))];
    siguiente.focus({ preventScroll: true });
    const posicion = siguiente.getBoundingClientRect();
    if (posicion.top < 24) window.scrollBy(0, posicion.top - 24);
    else if (posicion.bottom > window.innerHeight - 96) window.scrollBy(0, posicion.bottom - window.innerHeight + 96);
    return true;
}
function atajoFormulario(tecla, shift, control) {
    return navegarFormulario({
        key: tecla, shiftKey: shift, ctrlKey: control, target: document.activeElement, preventDefault() {}
    });
}
document.addEventListener('keydown', navegarFormulario);

