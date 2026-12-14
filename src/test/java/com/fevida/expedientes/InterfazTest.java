package com.fevida.expedientes;

import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import netscape.javascript.JSObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class InterfazTest {
    @TempDir Path dir;

    private void pulsar(WebView vista, javafx.scene.input.KeyCode tecla, boolean shift) {
        vista.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", tecla, shift, false, false, false));
        vista.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_RELEASED, "", "", tecla, shift, false, false, false));
    }

    private CompletableFuture<Void> esperarAnimacion(int milisegundos) {
        var terminado = new CompletableFuture<Void>();
        var pausa = new javafx.animation.PauseTransition(javafx.util.Duration.millis(milisegundos));
        pausa.setOnFinished(evento -> terminado.complete(null));
        pausa.play();
        return terminado;
    }

    @Test
    void registroConsultaHojaAgendaReportesYRespaldoEnWebView() throws Exception {
        var resultado = new CompletableFuture<Void>();
        var puente = new Puente(dir);
        try { Platform.startup(() -> {}); } catch (IllegalStateException yaIniciada) { }
        Platform.setImplicitExit(false);
        Platform.runLater(() -> {
            var stage = new Stage();
            var view = new WebView();
            var motor = view.getEngine();
            App.conectarAtajos(view);
            var impresiones = new java.util.concurrent.atomic.AtomicInteger();
            puente.configurarImpresion(() -> {
                String texto = motor.executeScript("document.querySelector('.hoja').textContent").toString();
                assertTrue(texto.contains(impresiones.get() == 0 ? "Control ficticio actual" : "Control ficticio previo"));
                var ajuste = com.google.gson.JsonParser.parseString(motor.executeScript("prepararImpresion(714,1044)").toString()).getAsJsonObject();
                assertTrue(ajuste.get("alto").getAsDouble() <= ajuste.get("altoPagina").getAsDouble());
                assertTrue(motor.executeScript("document.getElementById('pagina-impresion').textContent").toString().contains("Antecedente ficticio inicial"));
                motor.executeScript("limpiarImpresion()");
                impresiones.incrementAndGet();
                return "";
            });
            motor.setUserDataDirectory(Path.of("target", "web-test-" + java.util.UUID.randomUUID()).toFile());
            motor.setOnAlert(e -> resultado.completeExceptionally(new AssertionError(e.getData())));
            motor.setConfirmHandler(message -> true);
            stage.setScene(new Scene(view, 1300, 900));
            stage.show();
            int[] paso = {0};
            motor.getLoadWorker().stateProperty().addListener((observable, anterior, estado) -> {
                if (estado != Worker.State.SUCCEEDED) return;
                try {
                    ((JSObject) motor.executeScript("window")).setMember("javaApp", puente);
                    motor.executeScript("iniciar()");
                    if (paso[0] == 0) {
                        assertEquals("Bienvenida, Dra. Herrera", motor.executeScript("document.querySelector('h1').textContent"));
                        assertEquals(4, ((Number) motor.executeScript("document.querySelectorAll('.menu-inicio .opcion-inicio').length")).intValue());
                        for (String destino : new String[]{"pacientes", "agenda", "reportes", "respaldo"}) {
                            motor.executeScript("document.querySelector('.opcion-inicio[data-destino=" + destino + "]').click()");
                            assertEquals("#" + destino, motor.executeScript("location.hash"));
                            assertEquals(0, ((Number) motor.executeScript("document.querySelectorAll('.menu-inicio .opcion-inicio').length")).intValue());
                            motor.executeScript("document.querySelector('[data-vista=inicio]').click()");
                            assertEquals(4, ((Number) motor.executeScript("document.querySelectorAll('.menu-inicio .opcion-inicio').length")).intValue());
                        }
                        motor.executeScript("""
                                abrir('pacientes');
                                document.getElementById('paciente-nuevo').click();
                                document.getElementById('nombre').value='Paciente Ficticia de Prueba';
                                document.getElementById('edad').value='32';
                                document.getElementById('app').value='Antecedente ficticio inicial';
                                """);
                        pulsar(view, javafx.scene.input.KeyCode.ENTER, false);
                        assertEquals("edad", motor.executeScript("document.activeElement.id"));
                        assertEquals(true, motor.executeScript("document.getElementById('buscar').getClientRects().length > 0"));
                        motor.executeScript("document.getElementById('buscar').value='Búsqueda de prueba'; buscar()");
                        assertEquals("Paciente Ficticia de Prueba", motor.executeScript("document.getElementById('nombre').value"));
                        motor.executeScript("document.getElementById('edad').focus()");
                        assertEquals("[]", puente.buscarPacientes(""));
                        pulsar(view, javafx.scene.input.KeyCode.UP, false);
                        assertEquals("nombre", motor.executeScript("document.activeElement.id"));
                        pulsar(view, javafx.scene.input.KeyCode.DOWN, false);
                        assertEquals("edad", motor.executeScript("document.activeElement.id"));
                        assertEquals("32", motor.executeScript("document.getElementById('edad').value"));
                        pulsar(view, javafx.scene.input.KeyCode.ENTER, true);
                        assertEquals("nombre", motor.executeScript("document.activeElement.id"));
                        motor.executeScript("document.getElementById('alta').dispatchEvent(new Event('submit',{cancelable:true}))");
                        assertTrue(motor.executeScript("document.getElementById('visor').textContent").toString().contains("El expediente está listo"));
                        assertEquals(true, motor.executeScript("document.getElementById('imprimir-hoja').disabled"));
                        puente.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2026-11-01\",\"edad\":31,\"motivo\":\"Control ficticio previo\"}");
                        for (int numero = 0; numero < 55; numero++) {
                            puente.crearPaciente("{\"nombre\":\"Paciente adicional ficticio " + numero + "\"}");
                        }
                        motor.executeScript("abrir('pacientes')");
                        assertEquals("PACIENTE NUEVO", motor.executeScript("document.querySelector('#paciente-nuevo .opcion-titulo').textContent"));
                        assertEquals("PACIENTE CON EXPEDIENTE", motor.executeScript("document.querySelector('#paciente-con-expediente .opcion-titulo').textContent"));
                        assertEquals(true, motor.executeScript("document.getElementById('resultados-pacientes').hidden"));
                        motor.executeScript("document.getElementById('paciente-con-expediente').click()");
                        assertEquals("buscar", motor.executeScript("document.activeElement.id"));
                        assertEquals(50, ((Number) motor.executeScript("document.querySelectorAll('#tabla tr').length")).intValue());
                        motor.executeScript("buscar(1)");
                        assertEquals(6, ((Number) motor.executeScript("document.querySelectorAll('#tabla tr').length")).intValue());
                        assertTrue(motor.executeScript("document.getElementById('paginacion').textContent").toString().contains("51–56 de 56 pacientes"));
                        motor.executeScript("document.getElementById('buscar').value='Ficticia de Prueba'; buscar()");
                        assertEquals(1, ((Number) motor.executeScript("document.querySelectorAll('#tabla tr').length")).intValue());
                        motor.executeScript("ficha(1)");
                        assertEquals(true, motor.executeScript("document.getElementById('buscar').getClientRects().length > 0"));
                        assertEquals(true, motor.executeScript("document.getElementById('resultados-pacientes').hidden"));
                        paso[0] = 1;
                        motor.load(App.class.getResource("/web/nueva-consulta.html").toExternalForm());
                    } else if (paso[0] == 1) {
                        assertEquals(true, motor.executeScript("document.getElementById('signos-vitales').nextElementSibling.id === 'antecedentes-consulta'"));
                        assertTrue(motor.executeScript("document.getElementById('antecedentes-consulta').textContent").toString().contains("Antecedente ficticio inicial"));
                        assertEquals(java.time.LocalDate.now().toString(), motor.executeScript("document.getElementById('fecha').value"));
                        motor.executeScript("document.getElementById('fecha').parentElement.querySelector('button').click(); document.querySelector('#calendario-fecha .selector-ano').value='2025'; document.querySelector('#calendario-fecha .selector-ano').dispatchEvent(new Event('change')); document.querySelector('#calendario-fecha .selector-mes').value='8'; document.querySelector('#calendario-fecha .selector-mes').dispatchEvent(new Event('change')); document.querySelector('#calendario-fecha [data-fecha=\\\"2025-08-15\\\"]').click()");
                        assertEquals("2025-08-15", motor.executeScript("document.getElementById('fecha').value"));
                        assertEquals(true, motor.executeScript("document.getElementById('calendario-fecha').hidden"));
                        motor.executeScript("document.getElementById('fecha').parentElement.querySelector('button').click(); document.querySelector('#calendario-fecha .selector-ano').value='2026'; document.querySelector('#calendario-fecha .selector-ano').dispatchEvent(new Event('change')); document.querySelector('#calendario-fecha .selector-mes').value='12'; document.querySelector('#calendario-fecha .selector-mes').dispatchEvent(new Event('change')); document.querySelector('#calendario-fecha [data-fecha=\\\"2026-12-01\\\"]').click()");
                        motor.executeScript("document.getElementById('peso').focus()");
                        pulsar(view, javafx.scene.input.KeyCode.ENTER, false);
                        assertEquals("peso_unidad", motor.executeScript("document.activeElement.id"));
                        assertEquals(false, motor.executeScript("atajoFormulario('ArrowDown',false,false)"));
                        pulsar(view, javafx.scene.input.KeyCode.ENTER, false);
                        assertEquals("talla", motor.executeScript("document.activeElement.id"));
                        pulsar(view, javafx.scene.input.KeyCode.ENTER, false);
                        assertEquals("pa", motor.executeScript("document.activeElement.id"));
                        pulsar(view, javafx.scene.input.KeyCode.UP, false);
                        assertEquals("talla", motor.executeScript("document.activeElement.id"));
                        motor.executeScript("document.getElementById('motivo').value='Primera línea de prueba'; document.getElementById('motivo').focus(); document.getElementById('motivo').setSelectionRange(5,5)");
                        assertEquals(false, motor.executeScript("atajoFormulario('ArrowUp',false,false)"));
                        assertEquals(false, motor.executeScript("atajoFormulario('Enter',true,false)"));
                        pulsar(view, javafx.scene.input.KeyCode.ENTER, false);
                        assertEquals("diagnostico", motor.executeScript("document.activeElement.id"));
                        motor.executeScript("document.getElementById('proxima_cita_hora').focus()");
                        pulsar(view, javafx.scene.input.KeyCode.ENTER, false);
                        assertEquals("proxima_cita_hora", motor.executeScript("document.activeElement.id"));
                        assertEquals("[]", puente.listarConsultas(2));
                        motor.executeScript("""
                                document.getElementById('peso').value='154';
                                document.getElementById('talla').value='1.70';
                                calcularIMC();
                                """);
                        assertEquals("24.2", motor.executeScript("document.getElementById('imc').value"));
                        motor.executeScript("""
                                document.getElementById('motivo').value='Control ficticio actual';
                                document.getElementById('hemoglobina').value='13';
                                document.getElementById('glob_rojos').value='4.7';
                                document.querySelector('[data-campo=medicamento]').value='Tratamiento ficticio';
                                document.getElementById('proxima_cita_fecha').value='2027-01-01';
                                document.getElementById('proxima_cita_fecha').parentElement.querySelector('button').click();
                                document.querySelector('#calendario-proxima_cita_fecha [data-fecha="2027-01-10"]').click();
                                document.getElementById('proxima_cita_hora').value='09:30';
                                """);
                        paso[0] = 2;
                        assertEquals("2027-01-10", motor.executeScript("document.getElementById('proxima_cita_fecha').value"));
                        assertEquals(true, motor.executeScript("document.getElementById('calendario-proxima_cita_fecha').hidden"));
                        motor.executeScript("guardar()");
                    } else if (paso[0] == 2) {
                        assertEquals("2026-12-01", motor.executeScript("consultas[0].fecha"));
                        assertEquals(2, ((Number) motor.executeScript("consultas.length")).intValue());
                        String hoja = motor.executeScript("document.querySelector('.hoja').textContent").toString();
                        assertTrue(hoja.contains("154 lb"), hoja);
                        assertTrue(hoja.contains("Glóbulos rojos") && hoja.contains("4.7"), hoja);
                        assertTrue(hoja.contains("APP — Antecedentes patológicos personales") && hoja.contains("Antecedente ficticio inicial"), hoja);
                        assertTrue(hoja.contains("Control ficticio actual"), hoja);
                        assertTrue(hoja.contains("Tratamiento ficticio"), hoja);
                        motor.executeScript("document.getElementById('imprimir-hoja').focus()");
                        view.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.LEFT, false, false, false, false));
                        assertEquals(1, ((Number) motor.executeScript("indice")).intValue(), "La flecha física izquierda debe llegar desde JavaFX a la hoja");
                        view.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_RELEASED, "", "", javafx.scene.input.KeyCode.LEFT, false, false, false, false));
                        view.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.RIGHT, false, false, false, false));
                        assertEquals(0, ((Number) motor.executeScript("indice")).intValue(), "La flecha física derecha debe llegar desde JavaFX a la hoja");
                        view.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_RELEASED, "", "", javafx.scene.input.KeyCode.RIGHT, false, false, false, false));
                        motor.executeScript("var motivoOriginal=consultas[0].motivo; consultas[0].motivo+=Array(60).fill('Nota ficticia extensa de prueba').join(String.fromCharCode(10)); mostrarHoja(); document.getElementById('imprimir-hoja').focus(); window.scrollTo(0,600)");
                        double posicion = ((Number) motor.executeScript("window.scrollY")).doubleValue();
                        assertTrue(posicion > 0);
                        assertEquals(true, motor.executeScript("var tecla=new KeyboardEvent('keydown',{key:'ArrowLeft',bubbles:true,cancelable:true}); document.dispatchEvent(tecla); tecla.defaultPrevented"));
                        assertEquals(1, ((Number) motor.executeScript("indice")).intValue());
                        assertEquals(posicion, ((Number) motor.executeScript("window.scrollY")).doubleValue(), 1);
                        assertEquals("imprimir-hoja", motor.executeScript("document.activeElement.id"));
                        motor.executeScript("document.dispatchEvent(new KeyboardEvent('keydown',{key:'ArrowLeft',bubbles:true,cancelable:true}))");
                        assertEquals(1, ((Number) motor.executeScript("indice")).intValue());
                        motor.executeScript("document.dispatchEvent(new KeyboardEvent('keydown',{key:'ArrowRight',ctrlKey:true,bubbles:true,cancelable:true}))");
                        assertEquals(1, ((Number) motor.executeScript("indice")).intValue());
                        motor.executeScript("document.dispatchEvent(new KeyboardEvent('keydown',{key:'ArrowRight',bubbles:true,cancelable:true}))");
                        assertEquals(0, ((Number) motor.executeScript("indice")).intValue());
                        assertEquals(posicion, ((Number) motor.executeScript("window.scrollY")).doubleValue(), 1);
                        motor.executeScript("consultas[0].motivo=motivoOriginal; mostrarHoja()");
                        motor.executeScript("document.getElementById('imprimir-hoja').click()");
                        assertEquals(1, impresiones.get());
                        motor.executeScript("pasar(1)");
                        assertTrue(motor.executeScript("document.querySelector('.hoja').textContent").toString().contains("Control ficticio previo"));
                        motor.executeScript("document.getElementById('imprimir-hoja').click()");
                        assertEquals(2, impresiones.get());
                        assertTrue(motor.executeScript("document.querySelector('.hoja .antecedentes').textContent").toString().contains("Antecedente ficticio inicial"));
                        paso[0] = 3;
                        motor.executeScript("document.getElementById('modificar-expediente').click()");
                    } else if (paso[0] == 3) {
                        assertEquals("Modificar expediente", motor.executeScript("document.querySelector('h1').textContent"));
                        assertEquals("Control ficticio previo", motor.executeScript("document.getElementById('motivo').value"));
                        assertEquals("31", motor.executeScript("document.getElementById('edad').value"));
                        motor.executeScript("document.getElementById('motivo').value='Control ficticio previo corregido'; document.getElementById('diagnostico').value='Diagnóstico corregido de prueba'; document.getElementById('hemoglobina').value='12.5'; document.getElementById('otros_examenes').value='Resultados recibidos después'; document.querySelector('[data-campo=medicamento]').value='Medicamento ficticio corregido'");
                        paso[0] = 4;
                        motor.executeScript("guardar()");
                    } else {
                        assertEquals(2, ((Number) motor.executeScript("consultas.length")).intValue());
                        assertEquals(1, ((Number) motor.executeScript("indice")).intValue());
                        assertTrue(motor.executeScript("document.querySelector('.hoja').textContent").toString().contains("Diagnóstico corregido de prueba"));
                        assertTrue(motor.executeScript("document.querySelector('.hoja').textContent").toString().contains("Medicamento ficticio corregido"));
                        assertEquals(12.5, ((Number) motor.executeScript("consultas[indice].laboratorio[0].hemoglobina")).doubleValue());
                        motor.executeScript("document.getElementById('editar-paciente').click()");
                        assertEquals("Paciente Ficticia de Prueba", motor.executeScript("document.getElementById('nombre').value"));
                        motor.executeScript("document.getElementById('alergias').value='Cambio cancelado'; document.getElementById('cancelar-paciente').click()");
                        assertFalse(motor.executeScript("document.querySelector('.hoja').textContent").toString().contains("Cambio cancelado"));
                        motor.executeScript("document.getElementById('editar-paciente').click(); document.getElementById('alergias').value='Alergia ficticia de prueba'; document.getElementById('app').value='Antecedente ficticio actualizado'; document.getElementById('telefono').value='0000-0000'; document.getElementById('alta').dispatchEvent(new Event('submit',{cancelable:true}))");
                        assertTrue(motor.executeScript("document.querySelector('.hoja').textContent").toString().contains("Alergia ficticia de prueba"));
                        assertTrue(motor.executeScript("document.querySelector('.hoja .antecedentes').textContent").toString().contains("Antecedente ficticio actualizado"));
                        motor.executeScript("document.getElementById('editar-paciente').click()");
                        assertEquals("Antecedente ficticio actualizado", motor.executeScript("document.getElementById('app').value"));
                        motor.executeScript("document.getElementById('cancelar-paciente').click()");
                        assertTrue(motor.executeScript("document.querySelector('.hoja').textContent").toString().contains("Control ficticio previo"));
                        assertEquals(2, ((Number) motor.executeScript("consultas.length")).intValue());
                        motor.executeScript("pasar(-1); abrir('agenda'); document.getElementById('dia').value='2027-01-10'; cargarAgenda()");
                        int eliminarId = com.google.gson.JsonParser.parseString(puente.crearPaciente("{\"nombre\":\"Paciente ficticio para eliminar\"}")).getAsJsonObject().get("id").getAsInt();
                        puente.guardarConsulta("{\"paciente_id\":" + eliminarId + ",\"fecha\":\"2025-01-01\",\"motivo\":\"Consulta ficticia para eliminar\"}");
                        motor.executeScript("ficha(" + eliminarId + "); document.getElementById('eliminar-expediente').click()");
                        assertEquals("cancelar-eliminacion", motor.executeScript("document.activeElement.id"));
                        assertTrue(motor.executeScript("document.querySelector('[role=alertdialog]').textContent").toString().contains("Paciente ficticio para eliminar"));
                        motor.executeScript("document.getElementById('cancelar-eliminacion').click()");
                        assertFalse(puente.obtenerPaciente(eliminarId).contains("error"));
                        assertEquals("eliminar-expediente", motor.executeScript("document.activeElement.id"));
                        motor.executeScript("document.getElementById('eliminar-expediente').click(); document.getElementById('cancelar-eliminacion').dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}))");
                        assertEquals(true,motor.executeScript("document.getElementById('confirmacion-eliminar') === null"));
                        motor.executeScript("document.getElementById('eliminar-expediente').click(); document.getElementById('confirmar-eliminacion').click()");
                        assertTrue(puente.obtenerPaciente(eliminarId).contains("error"));
                        assertEquals("[]",puente.listarConsultas(eliminarId));
                        assertEquals("Pacientes",motor.executeScript("document.querySelector('h1').textContent"));
                        assertEquals(true,motor.executeScript("localStorage.getItem('paciente') === null"));
                        motor.executeScript("abrir('agenda'); document.getElementById('dia').value='2027-01-10'; cargarAgenda()");
                        assertTrue(motor.executeScript("document.getElementById('citas').textContent").toString().contains("09:30"));
                        assertEquals(31, ((Number) motor.executeScript("document.querySelectorAll('[data-dia]').length")).intValue());
                        motor.executeScript("document.querySelector('[data-dia=\\\"2027-01-11\\\"]').click()");
                        assertTrue(motor.executeScript("document.getElementById('citas').textContent").toString().contains("No hay citas"));
                        puente.guardarConsulta("{\"paciente_id\":2,\"fecha\":\"2025-01-01\",\"motivo\":\"Cita ficticia\",\"proxima_cita_fecha\":\"" + java.time.LocalDate.now() + "\",\"proxima_cita_hora\":\"12:00\"}");
                        motor.executeScript("seleccionarDiaAgenda(hoy()); document.querySelector('.marcar-asistencia').click()");
                        assertTrue(motor.executeScript("document.getElementById('citas').textContent").toString().contains("No se presentó"));
                        motor.executeScript("ficha(2)");
                        assertTrue(motor.executeScript("document.getElementById('notas-asistencia').textContent").toString().contains("No se presentó"));
                        motor.executeScript("document.querySelector('.corregir-inasistencia').click()");
                        assertEquals(true,motor.executeScript("document.getElementById('notas-asistencia').hidden"));
                        motor.executeScript("abrir('agenda')");
                        assertTrue(motor.executeScript("document.getElementById('citas').textContent").toString().contains("Pendiente de atención"));
                        assertEquals(0, ((Number) motor.executeScript("document.querySelectorAll('.marcar-atendido').length")).intValue());
                        motor.executeScript("abrir('reportes'); document.getElementById('desde').value='2026-01-01'; document.getElementById('hasta').value='2027-12-31'; cargarReporte()");
                        assertEquals(2, ((Number) motor.executeScript("document.querySelectorAll('#resultado tbody tr').length")).intValue());
                        motor.executeScript("abrir('respaldo'); respaldar()");
                        assertTrue(java.nio.file.Files.exists(dir.resolve("ultimo-respaldo.txt")));
                        motor.executeScript("abrir('agenda'); document.getElementById('aviso').textContent=''");
                        esperarAnimacion(300).thenRun(() -> {
                            motor.executeScript("window.scrollTo(0,0); seleccionarDiaAgenda(hoy())");
                            if (!Boolean.TRUE.equals(motor.executeScript("movimientoReducido()"))) {
                                assertEquals(0, ((Number) motor.executeScript("window.scrollY")).doubleValue(), 1);
                            }
                        }).thenCompose(ignorado -> esperarAnimacion(220)).thenRun(() -> {
                            assertTrue(((Number) motor.executeScript("window.scrollY")).doubleValue() > 0);
                        }).thenCompose(ignorado -> esperarAnimacion(400)).thenRun(() -> {
                            assertEquals("panel-citas", motor.executeScript("document.activeElement.id"));
                            assertEquals(true, motor.executeScript("cuadroDesplazamiento === null"));
                            assertEquals(true, motor.executeScript("document.getElementById('panel-citas').getBoundingClientRect().bottom <= window.innerHeight + 2"));
                            motor.executeScript("window.scrollTo(0,0); seleccionarDiaAgenda(hoy()); window.dispatchEvent(new WheelEvent('wheel',{deltaY:-100}))");
                        }).thenCompose(ignorado -> esperarAnimacion(550)).thenRun(() -> {
                            if (!Boolean.TRUE.equals(motor.executeScript("movimientoReducido()"))) {
                                assertEquals(0, ((Number) motor.executeScript("window.scrollY")).doubleValue(), 1);
                            }
                            assertEquals(true, motor.executeScript("cuadroDesplazamiento === null"));
                            motor.executeScript("seleccionarDiaAgenda(hoy()); seleccionarDiaAgenda('2027-01-11')");
                        }).thenCompose(ignorado -> esperarAnimacion(550)).thenRun(() -> {
                            assertEquals("2027-01-11", motor.executeScript("document.getElementById('dia').value"));
                            assertEquals("panel-citas", motor.executeScript("document.activeElement.id"));
                            assertTrue(motor.executeScript("document.getElementById('citas').textContent").toString().contains("No hay citas"));
                            motor.executeScript("window.scrollTo(0,0); moverAgenda(1)");
                            assertEquals(true, motor.executeScript("cuadroDesplazamiento === null"));
                            motor.executeScript("seleccionarDiaAgenda(hoy())");
                        }).thenCompose(ignorado -> esperarAnimacion(550)).thenRun(() -> {
                            motor.executeScript("volverAlCalendario()");
                        }).thenCompose(ignorado -> esperarAnimacion(550)).thenRun(() -> {
                            assertEquals("panel-calendario", motor.executeScript("document.activeElement.id"));
                            assertEquals(true, motor.executeScript("document.getElementById('panel-calendario').getBoundingClientRect().top >= 0"));
                            motor.executeScript("seleccionarDiaAgenda(hoy())");
                        }).thenCompose(ignorado -> esperarAnimacion(550)).thenRun(() -> {
                            motor.executeScript("abrir('pacientes'); document.getElementById('contenido').classList.remove('vista-entrando')");
                        }).thenCompose(ignorado -> esperarAnimacion(200)).whenComplete((ignorado, errorAnimacion) -> {
                            if (errorAnimacion != null) {
                                resultado.completeExceptionally(errorAnimacion);
                                stage.close();
                                return;
                            }

                        Platform.runLater(() -> {
                        try {
                        view.applyCss(); view.layout();
                        var imagen = view.snapshot(null, null);
                        var salida = new java.awt.image.BufferedImage((int)imagen.getWidth(), (int)imagen.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                        for (int y=0; y<salida.getHeight(); y++)
                            for (int x=0; x<salida.getWidth(); x++) salida.setRGB(x,y,imagen.getPixelReader().getArgb(x,y));
                        java.nio.file.Files.createDirectories(Path.of("target"));
                        javax.imageio.ImageIO.write(salida,"png",Path.of("target","pacientes-prueba.png").toFile());
                        resultado.complete(null);
                        stage.close();
                        } catch (Throwable error) { resultado.completeExceptionally(error); stage.close(); }
                        });
                        });

                    }
                } catch (Throwable error) {
                    resultado.completeExceptionally(error);
                    stage.close();
                }
            });
            motor.load(App.class.getResource("/web/vista-principal.html").toExternalForm());
        });
        resultado.get(40, TimeUnit.SECONDS);
    }
}

