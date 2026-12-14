package com.fevida.expedientes;

import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import netscape.javascript.JSObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class InterfazBorradoresTest {
    @TempDir Path dir;
    private WebEngine motor;
    private Stage ventana;
    private Puente puente;

    private <T> T fx(Callable<T> accion) throws Exception {
        var f = new CompletableFuture<T>();
        Platform.runLater(() -> { try { f.complete(accion.call()); } catch (Throwable e) { f.completeExceptionally(e); } });
        return f.get(20,TimeUnit.SECONDS);
    }
    private Object js(String codigo) throws Exception { return fx(() -> motor.executeScript(codigo)); }
    private void navegar(String codigo) throws Exception {
        var f = new CompletableFuture<Void>();
        fx(() -> {
            ChangeListener<Worker.State> listener = new ChangeListener<>() {
                public void changed(javafx.beans.value.ObservableValue<? extends Worker.State> o, Worker.State a, Worker.State b) {
                    if (b == Worker.State.FAILED) f.completeExceptionally(new AssertionError("No cargó la interfaz"));
                    if (b != Worker.State.SUCCEEDED) return;
                    motor.getLoadWorker().stateProperty().removeListener(this);
                    try {
                        ((JSObject)motor.executeScript("window")).setMember("javaApp",puente);
                        motor.executeScript("iniciar()");
                        f.complete(null);
                    } catch (Throwable e) { f.completeExceptionally(e); }
                }
            };
            motor.getLoadWorker().stateProperty().addListener(listener);
            if (codigo.equals("CARGAR_INICIO")) motor.load(App.class.getResource("/web/vista-principal.html").toExternalForm());
            else motor.executeScript(codigo);
            return null;
        });
        f.get(25,TimeUnit.SECONDS);
    }
    private int borradores() { return JsonParser.parseString(puente.listarBorradores()).getAsJsonArray().size(); }

    @Test void recuperaAltaConsultaYCorreccionesAlVolverYSinDependerDelNavegador() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException yaIniciada) { }
        Platform.setImplicitExit(false);
        puente = new Puente(dir);
        fx(() -> {
            ventana = new Stage();
            var vista = new WebView(); motor = vista.getEngine();
            motor.setUserDataDirectory(Path.of("target","borradores-web-"+java.util.UUID.randomUUID()).toFile());
            motor.setConfirmHandler(m -> true);
            motor.setOnAlert(e -> { throw new AssertionError(e.getData()); });
            ventana.setScene(new Scene(vista,1100,760));ventana.show();return null;
        });
        try {
            navegar("CARGAR_INICIO");
            js("abrir('pacientes'); nuevo(); document.getElementById('nombre').value='Paciente ficticio con borrador'; document.getElementById('app').value='Antecedente ficticio'; document.getElementById('nombre').dispatchEvent(new Event('input',{bubbles:true})); abrir('inicio'); abrir('pacientes'); document.getElementById('paciente-con-expediente').click()");
            assertEquals(1,borradores());
            assertEquals("[]",puente.buscarPacientes(""));
            js("document.querySelector('.continuar-borrador').click()");
            assertEquals("Paciente ficticio con borrador",js("document.getElementById('nombre').value"));
            assertEquals("Antecedente ficticio",js("document.getElementById('app').value"));
            js("document.getElementById('alta').dispatchEvent(new Event('submit',{cancelable:true}))");
            assertEquals(0,borradores());
            navegar("anadirConsulta()");
            js("document.getElementById('peso').value='154'; document.getElementById('peso_unidad').value='lb'; document.getElementById('glob_rojos').value='4.7'; document.getElementById('motivo').value='  Nota sin terminar  '; document.querySelector('[data-campo=dosis]').value='Dosis pendiente'; document.getElementById('motivo').dispatchEvent(new Event('input',{bubbles:true})); agregarMed(); document.querySelectorAll('[data-campo=medicamento]')[1].value='Segunda fila'; document.querySelectorAll('[data-campo=medicamento]')[1].dispatchEvent(new Event('input',{bubbles:true})); document.querySelectorAll('.medicamento button')[0].click()");
            assertEquals(1,borradores());
            assertEquals("[]",puente.listarConsultas(1));
            assertEquals("  Nota sin terminar  ",JsonParser.parseString(JsonParser.parseString(puente.obtenerBorrador("consulta",1,0)).getAsJsonObject().get("contenido").getAsString()).getAsJsonObject().getAsJsonObject("campos").get("motivo").getAsString());
            // Recrear el puente y borrar memoria del navegador simula una nueva ejecución.
            puente = new Puente(dir);
            navegar("localStorage.clear(); sessionStorage.clear(); location.href='vista-principal.html'");
            js("abrir('pacientes'); document.getElementById('paciente-con-expediente').click()");
            assertTrue(js("document.querySelector('.borradores').textContent").toString().contains("Paciente ficticio con borrador"));
            navegar("document.querySelector('.continuar-borrador').click()");
            assertEquals("  Nota sin terminar  ",js("document.getElementById('motivo').value"));
            assertEquals("154",js("document.getElementById('peso').value"));
            assertEquals("lb",js("document.getElementById('peso_unidad').value"));
            assertEquals("4.7",js("document.getElementById('glob_rojos').value"));
            assertEquals(1,((Number)js("document.querySelectorAll('.medicamento').length")).intValue());
            assertEquals("Segunda fila",js("document.querySelector('[data-campo=medicamento]').value"));
            assertTrue(js("document.getElementById('estado-autoguardado').textContent").toString().contains("recuperado"));
            navegar("guardar()");
            assertEquals(0,borradores());
            assertEquals(1,JsonParser.parseString(puente.listarConsultas(1)).getAsJsonArray().size());
            String guardada=puente.listarConsultas(1);
            navegar("modificarExpediente()");
            js("document.getElementById('motivo').value='Cambio pendiente'; document.getElementById('motivo').dispatchEvent(new Event('input',{bubbles:true}))");
            assertEquals(guardada,puente.listarConsultas(1));
            navegar("location.href='vista-principal.html'");
            js("abrir('pacientes')");
            navegar("document.querySelector('.continuar-borrador').click()");
            assertEquals("Cambio pendiente",js("document.getElementById('motivo').value"));
            js("document.getElementById('descartar-borrador').click()");
            assertEquals("Nota sin terminar",js("document.getElementById('motivo').value"));
            assertEquals(0,borradores());
            assertEquals(guardada,puente.listarConsultas(1));
            js("var apiReal=api; api=function(m,...args){if(m==='guardarBorrador')throw Error('Error de disco ficticio');return apiReal(m,...args)}; document.getElementById('motivo').value='Cambio con error de disco'; document.getElementById('motivo').dispatchEvent(new Event('input',{bubbles:true}))");
            assertEquals(false,js("salir()"));
            assertTrue(js("document.querySelector('.estado-borrador').classList.contains('error-autoguardado')").equals(true));
            assertEquals("Cambio con error de disco",js("document.getElementById('motivo').value"));
            js("api=apiReal");
            assertEquals(true,js("guardarBorradorAntesDeSalir()"));
            assertEquals(1,borradores());
        } finally { fx(() -> { ventana.close(); return null; }); }
    }
}
