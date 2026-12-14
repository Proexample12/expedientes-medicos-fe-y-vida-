package com.fevida.expedientes;

import com.google.gson.*;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.print.*;
import javafx.scene.Scene;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import netscape.javascript.JSObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Prueba opcional del controlador PDF real de Windows. No usa una impresora física. */
@EnabledIfSystemProperty(named="fevida.pruebaPdf",matches="true")
class ImpresionA4Test {
    @TempDir Path dir;

    @Test void imprimeA4UnaPaginaSinPerderTextoYAdaptaLaLetra() throws Exception {
        var puente = new Puente(dir);
        puente.crearPaciente("{\"nombre\":\"Paciente ficticia de impresión\",\"edad\":42,\"alergias\":\"Alergia ficticia a penicilina\",\"app\":\"Hipertensión ficticia. Seguimiento de prueba.\"}");
        var gson = new Gson();
        for (int caso=0;caso<3;caso++) {
            var consulta = new JsonObject();
            consulta.addProperty("paciente_id",1);
            consulta.addProperty("fecha","2026-12-"+(10+caso));
            consulta.addProperty("peso",70);
            consulta.addProperty("edad",42);
            consulta.addProperty("talla",1.70);
            consulta.addProperty("pa","120/80");
            consulta.addProperty("fc",78);
            consulta.addProperty("motivo",("Nota ficticia de evolución, síntomas y observaciones para comprobar la distribución del expediente. ").repeat(caso==0?1:caso==1?35:200)+" FIN_NOTAS_"+caso);
            consulta.addProperty("diagnostico","Diagnóstico ficticio para impresión");
            consulta.addProperty("indicaciones",("Indicación ficticia de seguimiento y cuidados. ").repeat(caso==0?1:caso==1?5:20)+" FIN_INDICACIONES_"+caso);
            consulta.addProperty("otros_examenes","Resultado ficticio de laboratorio FIN_EXAMENES_"+caso);
            consulta.addProperty("proxima_cita_fecha","2027-01-12");
            consulta.add("laboratorio",JsonParser.parseString("{\"glob_rojos\":4.7,\"glob_blancos\":7400,\"hemoglobina\":13,\"neutrofilos\":60,\"linfocitos\":30,\"eosinofilos\":2,\"hematocrito\":40,\"plaquetas\":220000}"));
            var medicamentos = new JsonArray();
            for(int i=0;i<(caso==0?1:6);i++) medicamentos.add(JsonParser.parseString("{\"medicamento\":\"Medicamento ficticio "+(i+1)+"\",\"dosis\":\"Dosis de prueba\",\"frecuencia\":\"Frecuencia de prueba\",\"duracion\":\"Duración de prueba\"}"));
            consulta.add("medicamentos",medicamentos);
            assertFalse(puente.guardarConsulta(gson.toJson(consulta)).contains("error"));
        }
        try { Platform.startup(() -> {}); } catch(IllegalStateException yaIniciada) { }
        Platform.setImplicitExit(false);
        var fin = new CompletableFuture<Void>();
        Platform.runLater(() -> {
            var ventana = new Stage();
            var vista = new WebView();
            var motor = vista.getEngine();
            motor.setUserDataDirectory(Path.of("target","impresion-web-"+java.util.UUID.randomUUID()).toFile());
            ventana.setScene(new Scene(vista,1100,760));ventana.show();
            motor.getLoadWorker().stateProperty().addListener((o,a,b) -> {
                if(b!=Worker.State.SUCCEEDED)return;
                try {
                    var impresora = Printer.getAllPrinters().stream().filter(p->p.getName().equals("Microsoft Print to PDF")).findFirst().orElseThrow();
                    ((JSObject)motor.executeScript("window")).setMember("javaApp",puente);
                    motor.executeScript("iniciar()");
                    Path salida=Path.of("target","impresion-a4").toAbsolutePath();Files.createDirectories(salida);
                    double letraAnterior=Double.MAX_VALUE;
                    for(int caso=0;caso<3;caso++) {
                        motor.executeScript("ficha(1,"+(caso+1)+")");
                        var trabajo=PrinterJob.createPrinterJob(impresora);
                        assertNotNull(trabajo);
                        App.configurarA4(trabajo);
                        var pagina=trabajo.getJobSettings().getPageLayout();
                        assertEquals(Paper.A4,pagina.getPaper());
                        var medidas=JsonParser.parseString(motor.executeScript("prepararImpresion("+pagina.getPrintableWidth()*96/72+","+pagina.getPrintableHeight()*96/72+")").toString()).getAsJsonObject();
                        double escala=medidas.get("escala").getAsDouble();
                        assertTrue(medidas.get("alto").getAsDouble()*escala<=medidas.get("altoPagina").getAsDouble()+.1);
                        double letra=medidas.get("letra").getAsDouble()*escala;
                        assertTrue(letra<=letraAnterior);letraAnterior=letra;
                        System.out.println("Caso PDF "+caso+": "+medidas);
                        assertTrue(motor.executeScript("document.querySelector('#pagina-impresion').textContent").toString().contains("FIN_INDICACIONES_"+caso));
                        motor.executeScript("limpiarImpresion(); window.scrollTo(0,200)");
                        Object scroll=motor.executeScript("window.scrollY");
                        String contenido=motor.executeScript("document.querySelector('.hoja').innerHTML").toString();
                        Path destino=salida.resolve("expediente-"+caso+".pdf");
                        Files.deleteIfExists(destino);
                        trabajo.getJobSettings().setOutputFile(destino.toString());
                        App.imprimirEnA4(motor,trabajo);
                        assertTrue(trabajo.endJob());
                        assertEquals(contenido,motor.executeScript("document.querySelector('.hoja').innerHTML"));
                        assertEquals(scroll,motor.executeScript("window.scrollY"));
                        assertEquals(true,motor.executeScript("!document.getElementById('pagina-impresion') && !document.body.classList.contains('imprimiendo')"));
                    }
                    fin.complete(null);
                } catch(Throwable error) { fin.completeExceptionally(error); }
                finally { ventana.close(); }
            });
            motor.load(App.class.getResource("/web/vista-principal.html").toExternalForm());
        });
        fin.get(90,TimeUnit.SECONDS);
        for (int caso=0;caso<3;caso++) {
            Path pdf=Path.of("target","impresion-a4","expediente-"+caso+".pdf");
            String bytes="";
            for(int intento=0;intento<50;intento++) {
                if(Files.exists(pdf)) bytes=Files.readString(pdf,java.nio.charset.StandardCharsets.ISO_8859_1);
                if(bytes.contains("%%EOF"))break;
                Thread.sleep(100);
            }
            assertTrue(bytes.startsWith("%PDF"));
            assertEquals(1,java.util.regex.Pattern.compile("/Type\\s*/Page\\b").matcher(bytes).results().count(),"El controlador PDF debe generar exactamente una página");
        }
    }
}
