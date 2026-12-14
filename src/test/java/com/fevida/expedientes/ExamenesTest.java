package com.fevida.expedientes;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class ExamenesTest {
    @TempDir Path dir;

    @Test
    void agregaYCorrigeResultadosEnLaConsultaElegida() throws Exception {
        var puente = new Puente(dir);
        puente.crearPaciente("{\"nombre\":\"Paciente ficticio\"}");
        puente.guardarConsulta("""
                {"paciente_id":1,"fecha":"2026-12-01","motivo":"Consulta previa","diagnostico":"Texto ficticio","medicamentos":[{"medicamento":"Ejemplo"}]}
                """);
        puente.guardarConsulta("""
                {"paciente_id":1,"fecha":"2026-12-07","motivo":"Otra consulta","laboratorio":{"hemoglobina":14}}
                """);
        var antes = JsonParser.parseString(puente.listarConsultas(1)).getAsJsonArray();
        assertFalse(puente.actualizarExamenes(1, """
                {"laboratorio":{"hemoglobina":13,"glob_blancos":7000},"otros_examenes":"Resultado ficticio recibido después"}
                """).contains("error"));
        var hojas = JsonParser.parseString(new Puente(dir).listarConsultas(1)).getAsJsonArray();
        assertEquals(2, hojas.size());
        assertEquals(antes.get(0), hojas.get(0));
        var anterior = hojas.get(1).getAsJsonObject();
        assertEquals("Consulta previa", anterior.get("motivo").getAsString());
        assertEquals(antes.get(1).getAsJsonObject().get("medicamentos"), anterior.get("medicamentos"));
        assertEquals(13, anterior.getAsJsonArray("laboratorio").get(0).getAsJsonObject().get("hemoglobina").getAsDouble());
        assertEquals("Resultado ficticio recibido después", anterior.get("otros_examenes").getAsString());
        assertFalse(puente.actualizarExamenes(1, """
                {"laboratorio":{"hemoglobina":12.5},"otros_examenes":null}
                """).contains("error"));
        var corregido = JsonParser.parseString(puente.listarConsultas(1)).getAsJsonArray().get(1).getAsJsonObject();
        assertEquals(1, corregido.getAsJsonArray("laboratorio").size());
        assertEquals(12.5, corregido.getAsJsonArray("laboratorio").get(0).getAsJsonObject().get("hemoglobina").getAsDouble());
        String guardado = puente.listarConsultas(1);
        assertTrue(puente.actualizarExamenes(1, "{\"laboratorio\":{\"neutrofilos\":101}}").contains("error"));
        assertEquals(guardado, puente.listarConsultas(1));
        assertTrue(puente.actualizarExamenes(999, "{\"laboratorio\":{}}").contains("error"));
        assertEquals(guardado, puente.listarConsultas(1));
    }
}

