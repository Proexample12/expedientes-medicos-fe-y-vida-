package com.fevida.expedientes;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class EdicionConsultaTest {
    @TempDir Path dir;

    @Test
    void modificaLaConsultaCompletaSinDuplicarlaYRevierteSiFalla() throws Exception {
        var puente=new Puente(dir);
        puente.crearPaciente("{\"nombre\":\"Paciente ficticio\"}");
        puente.crearPaciente("{\"nombre\":\"Otro ficticio\"}");
        puente.guardarConsulta("""
                {"paciente_id":1,"fecha":"2026-12-01","edad":31,"peso":154,"peso_unidad":"lb","talla":1.7,"laboratorio":{"hemoglobina":13},"medicamentos":[{"medicamento":"Ejemplo inicial"}]}
                """);
        puente.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2026-12-07\",\"motivo\":\"Visita posterior\"}");
        var posterior=JsonParser.parseString(puente.listarConsultas(1)).getAsJsonArray().get(0);
        String datos="""
                {"paciente_id":1,"fecha":"2026-12-01","edad":31,"peso":154,"peso_unidad":"lb","talla":1.7,"motivo":"Motivo corregido","diagnostico":"Diagnóstico ficticio","indicaciones":"Indicaciones corregidas","proxima_cita_fecha":"2026-12-20","laboratorio":{"hemoglobina":12.5},"medicamentos":[{"medicamento":"Ejemplo corregido","dosis":"Dato ficticio"}]}
                """;
        assertFalse(puente.actualizarConsulta(1,datos).contains("error"));
        var hojas=JsonParser.parseString(new Puente(dir).listarConsultas(1)).getAsJsonArray();
        assertEquals(2,hojas.size());
        assertEquals(posterior,hojas.get(0));
        var editada=hojas.get(1).getAsJsonObject();
        assertEquals(1,editada.get("id").getAsInt());
        assertEquals(69.85322498,editada.get("peso").getAsDouble(),0.00001);
        assertEquals("Motivo corregido",editada.get("motivo").getAsString());
        assertEquals("2026-12-20",editada.get("proxima_cita_fecha").getAsString());
        assertEquals(1,editada.getAsJsonArray("laboratorio").size());
        assertEquals(12.5,editada.getAsJsonArray("laboratorio").get(0).getAsJsonObject().get("hemoglobina").getAsDouble());
        assertEquals(1,editada.getAsJsonArray("medicamentos").size());
        assertEquals("Ejemplo corregido",editada.getAsJsonArray("medicamentos").get(0).getAsJsonObject().get("medicamento").getAsString());
        String guardado=puente.listarConsultas(1);
        assertTrue(puente.actualizarConsulta(1,datos.replace("Ejemplo corregido","")).contains("error"));
        assertEquals(guardado,puente.listarConsultas(1));
        assertTrue(puente.actualizarConsulta(1,datos.replace("\"paciente_id\":1","\"paciente_id\":2")).contains("error"));
        assertEquals(guardado,puente.listarConsultas(1));
        assertTrue(puente.actualizarConsulta(999,datos).contains("error"));
    }
}

