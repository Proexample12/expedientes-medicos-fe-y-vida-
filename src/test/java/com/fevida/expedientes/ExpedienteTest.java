package com.fevida.expedientes;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;

class ExpedienteTest {
    @TempDir Path dir;

    @Test
    void guardaEdadPorConsultaYPesoEnLaUnidadCapturada() throws Exception {
        var puente = new Puente(dir);
        var paciente = JsonParser.parseString(puente.crearPaciente("""
                {"nombre":"Paciente de prueba","edad":32}
                """)).getAsJsonObject();
        assertTrue(paciente.has("edad"), "La edad debe persistir en el expediente");
        assertEquals(32, paciente.get("edad").getAsInt());

        assertFalse(puente.guardarConsulta("""
                {"paciente_id":1,"fecha":"2026-11-10","edad":31,"peso":154,"peso_unidad":"lb","talla":1.70}
                """).contains("error"));
        assertFalse(puente.guardarConsulta("""
                {"paciente_id":1,"fecha":"2026-12-04","edad":32,"peso":70,"peso_unidad":"kg"}
                """).contains("error"));

        var hojas = JsonParser.parseString(new Puente(dir).listarConsultas(1)).getAsJsonArray();
        assertEquals(32, hojas.get(0).getAsJsonObject().get("edad").getAsInt());
        var hoja = hojas.get(1).getAsJsonObject();
        assertEquals(31, hoja.get("edad").getAsInt());
        assertEquals("lb", hoja.get("peso_unidad").getAsString());
        assertEquals(154, hoja.get("peso_registrado").getAsDouble());
        assertEquals(69.85322498, hoja.get("peso").getAsDouble(), 0.00001);
        assertEquals(24.2, hoja.get("imc").getAsDouble());
    }

    @Test
    void conservaExpedientesDeLaVersionAnterior() throws Exception {
        try (var db = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("expedientes.db"));
             var sql = db.createStatement()) {
            sql.execute("CREATE TABLE pacientes(id INTEGER PRIMARY KEY, nombre TEXT, fecha_nacimiento TEXT)");
            sql.execute("CREATE TABLE consultas(id INTEGER PRIMARY KEY, paciente_id INTEGER, fecha TEXT, hora TEXT, peso REAL, imc REAL)");
            sql.execute("INSERT INTO pacientes VALUES(1, 'Paciente de prueba', '2000-12-20')");
            sql.execute("INSERT INTO consultas VALUES(1, 1, '2026-12-07', '09:00', 68, 24)");
        }
        var puente = new Puente(dir);
        var hoja = JsonParser.parseString(puente.listarConsultas(1)).getAsJsonArray().get(0).getAsJsonObject();
        assertTrue(hoja.has("peso_unidad"), "La migración debe agregar la unidad original");
        assertEquals("kg", hoja.get("peso_unidad").getAsString());
        assertEquals(68, hoja.get("peso").getAsDouble());
        assertEquals(24, hoja.get("imc").getAsDouble());
        assertTrue(puente.obtenerPaciente(1).contains("2000-12-20"));
    }
}

