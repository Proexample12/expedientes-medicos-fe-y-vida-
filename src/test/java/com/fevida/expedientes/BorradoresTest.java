package com.fevida.expedientes;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class BorradoresTest {
    @TempDir Path dir;
    private static final String PARCIAL = """
            {"campos":{"fecha":"2026-12-01","peso":"154","peso_unidad":"lb","motivo":"  Nota incompleta\nSegunda línea  ","glob_rojos":"4.7"},"medicamentos":[{"medicamento":"","dosis":"Pendiente"}]}
            """.replace("Nota incompleta\nSegunda", "Nota incompleta\\nSegunda");

    private JsonArray lista(Puente p) { return JsonParser.parseString(p.listarBorradores()).getAsJsonArray(); }
    private String contenido(Puente p, String tipo, int pacienteId, int consultaId) {
        return JsonParser.parseString(p.obtenerBorrador(tipo,pacienteId,consultaId)).getAsJsonObject().get("contenido").getAsString();
    }

    @Test void conservaCadaCambioTrasTerminarElProcesoSinCerrarNormalmente() throws Exception {
        var p = new Puente(dir);
        p.crearPaciente("{\"nombre\":\"Paciente ficticio para recuperación\"}");
        String java = Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
        var proceso = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), BorradoresTest.class.getName(), dir.toString()).redirectErrorStream(true).start();
        assertTrue(proceso.waitFor(15, TimeUnit.SECONDS));
        assertEquals(0, proceso.exitValue(), new String(proceso.getInputStream().readAllBytes()));
        var reabierto = new Puente(dir);
        assertEquals(PARCIAL, contenido(reabierto,"consulta",1,0));
        assertEquals("[]", reabierto.listarConsultas(1));
        assertEquals(1, lista(reabierto).size());
        assertTrue(reabierto.guardarBorrador("consulta",999,0,PARCIAL).contains("error"));
        assertTrue(reabierto.guardarBorrador("paciente",1,9,PARCIAL).contains("error"));
    }

    public static void main(String[] args) throws Exception {
        var p = new Puente(Path.of(args[0]));
        for (int n=0; n<10; n++) {
            String resultado = p.guardarBorrador("consulta",1,0,PARCIAL);
            if (resultado.contains("error")) throw new AssertionError(resultado);
        }
        Runtime.getRuntime().halt(0); // Sin cierre de interfaz, hooks ni guardado al salir.
    }

    @Test void separaPacientesYConsultasYConservaElBorradorSiFallaLaConsulta() throws Exception {
        var p = new Puente(dir);
        p.crearPaciente("{\"nombre\":\"Paciente ficticio A\"}");
        p.crearPaciente("{\"nombre\":\"Paciente ficticio B\"}");
        p.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2026-12-01\",\"motivo\":\"Nota guardada\"}");
        String guardadas = p.listarConsultas(1);
        p.guardarBorrador("consulta",1,0,PARCIAL);
        p.guardarBorrador("consulta",1,1,PARCIAL);
        p.guardarBorrador("consulta",2,0,PARCIAL);
        assertEquals(3, lista(new Puente(dir)).size());
        assertEquals(guardadas, p.listarConsultas(1));
        assertTrue(p.guardarBorrador("consulta",2,1,PARCIAL).contains("error"));
        assertTrue(p.actualizarConsulta(1,"{\"paciente_id\":1,\"fecha\":\"2026-12-01\",\"medicamentos\":[{\"medicamento\":\"\"}]}").contains("error"));
        assertEquals(PARCIAL, contenido(p,"consulta",1,1));
        assertEquals(guardadas, p.listarConsultas(1));
        assertFalse(p.actualizarConsulta(1,"{\"paciente_id\":1,\"fecha\":\"2026-12-01\",\"motivo\":\"Corrección final\"}").contains("error"));
        assertEquals("null", p.obtenerBorrador("consulta",1,1));
        assertEquals(2, lista(p).size());
        assertFalse(p.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2026-12-02\",\"motivo\":\"Consulta final\"}").contains("error"));
        assertEquals("null", p.obtenerBorrador("consulta",1,0));
        assertEquals(PARCIAL, contenido(p,"consulta",2,0));
        assertFalse(p.eliminarPaciente(2).contains("error"));
        assertEquals(0, lista(p).size());
    }

    @Test void losBorradoresNoMarcanAsistenciaYSeIncluyenEnLosRespaldos() throws Exception {
        var p = new Puente(dir);
        p.crearPaciente("{\"nombre\":\"Paciente ficticio\"}");
        String hoy = LocalDate.now().toString();
        p.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2025-01-01\",\"proxima_cita_fecha\":\""+hoy+"\"}");
        p.guardarBorrador("consulta",1,0,PARCIAL);
        assertEquals("pendiente_atencion", JsonParser.parseString(p.agendaMes(hoy.substring(0,7))).getAsJsonArray().get(0).getAsJsonObject().get("estado").getAsString());
        assertFalse(p.respaldar().contains("error"));
        try (var archivos = Files.list(dir.resolve("respaldos"))) {
            Path respaldo = archivos.filter(a -> a.getFileName().toString().startsWith("expedientes-")).findFirst().orElseThrow();
            try (var c = DriverManager.getConnection("jdbc:sqlite:"+respaldo); var s = c.createStatement(); var r = s.executeQuery("SELECT contenido FROM borradores")) {
                assertTrue(r.next()); assertEquals(PARCIAL,r.getString(1));
            }
        }
    }

    @Test void altaYEdicionDelPacienteLimpianSoloSuBorradorAlTerminar() throws Exception {
        var p = new Puente(dir);
        p.guardarBorrador("paciente",0,0,PARCIAL);
        assertTrue(p.crearPaciente("{\"nombre\":\"\"}").contains("error"));
        assertEquals(PARCIAL, contenido(p,"paciente",0,0));
        assertFalse(p.crearPaciente("{\"nombre\":\"Paciente ficticio\"}").contains("error"));
        assertEquals(0, lista(p).size());
        p.guardarBorrador("paciente",1,0,PARCIAL);
        assertTrue(p.actualizarPaciente(1,"{\"edad\":-1}").contains("error"));
        assertEquals(PARCIAL, contenido(p,"paciente",1,0));
        assertFalse(p.actualizarPaciente(1,"{\"app\":\"Antecedente ficticio\"}").contains("error"));
        assertEquals(0, lista(p).size());
        p.guardarBorrador("paciente",1,0,PARCIAL);
        p.eliminarBorrador("paciente",1,0);
        assertEquals(0, lista(p).size());
    }
}
