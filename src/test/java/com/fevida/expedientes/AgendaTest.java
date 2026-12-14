package com.fevida.expedientes;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class AgendaTest {
    @TempDir Path dir;

    @Test
    void calendarioMarcaInasistenciaYConservaNotaAlReprogramar() throws Exception {
        var puente=new Puente(dir);
        String hoy=LocalDate.now().toString();
        puente.crearPaciente("{\"nombre\":\"Paciente de prueba\"}");
        var consulta=new JsonObject();
        consulta.addProperty("paciente_id",1);consulta.addProperty("fecha",hoy);
        consulta.addProperty("motivo","Control ficticio");consulta.addProperty("proxima_cita_fecha",hoy);
        consulta.addProperty("proxima_cita_hora","09:30");
        puente.guardarConsulta(consulta.toString());
        assertEquals(1,JsonParser.parseString(puente.agendaMes(hoy.substring(0,7))).getAsJsonArray().size());
        assertFalse(puente.registrarInasistencia(1,hoy,"09:30",true).contains("error"));
        assertFalse(puente.registrarInasistencia(1,hoy,"09:30",true).contains("error"));
        assertEquals(1,JsonParser.parseString(new Puente(dir).inasistenciasPaciente(1)).getAsJsonArray().size());
        var cita=JsonParser.parseString(puente.agendaMes(hoy.substring(0,7))).getAsJsonArray().get(0).getAsJsonObject();
        assertEquals("no_se_presento",cita.get("estado").getAsString());
        consulta.addProperty("proxima_cita_fecha",LocalDate.now().plusDays(3).toString());
        assertFalse(puente.actualizarConsulta(1,consulta.toString()).contains("error"));
        assertEquals(1,JsonParser.parseString(puente.inasistenciasPaciente(1)).getAsJsonArray().size());
        assertTrue(puente.registrarInasistencia(1,LocalDate.now().plusDays(3).toString(),"09:30",true).contains("error"));
        assertTrue(puente.registrarInasistencia(1,hoy,"10:00",true).contains("error"));
        assertEquals(1,JsonParser.parseString(puente.inasistenciasPaciente(1)).getAsJsonArray().size());
        assertFalse(puente.registrarInasistencia(1,hoy,"09:30",false).contains("error"));
        assertEquals("[]",puente.inasistenciasPaciente(1));
        assertEquals("[]",puente.agendaMes("2020-02"));
        assertTrue(puente.obtenerPaciente(1).contains("Paciente de prueba"));
    }
}

