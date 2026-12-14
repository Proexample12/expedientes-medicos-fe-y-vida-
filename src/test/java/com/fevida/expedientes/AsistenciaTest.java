package com.fevida.expedientes;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class AsistenciaTest {
    @TempDir Path dir;
    private String estado(Puente puente,String fecha){
        return JsonParser.parseString(puente.agendaMes(fecha.substring(0,7))).getAsJsonArray().get(0).getAsJsonObject().get("estado").getAsString();
    }
    private JsonObject cita(String fecha,String proxima){
        var datos=new JsonObject();
        datos.addProperty("paciente_id",1);datos.addProperty("fecha",fecha);
        datos.addProperty("proxima_cita_fecha",proxima);datos.addProperty("proxima_cita_hora","09:00");
        return datos;
    }
    @Test
    void hoyEsPendienteYUnaConsultaConfirmaLaAtencionAutomaticamente() throws Exception {
        var puente=new Puente(dir);
        String hoy=LocalDate.now().toString();
        puente.crearPaciente("{\"nombre\":\"Paciente ficticio\"}");
        puente.guardarConsulta(cita(LocalDate.now().minusDays(10).toString(),hoy).toString());
        assertEquals("pendiente_atencion",estado(puente,hoy));
        puente.registrarInasistencia(1,hoy,"09:00",true);
        assertEquals("no_se_presento",estado(puente,hoy));
        assertTrue(puente.guardarConsulta("{\"paciente_id\":1,\"fecha\":\""+hoy+"\",\"medicamentos\":[{\"medicamento\":\"\"}]}").contains("error"));
        assertEquals("no_se_presento",estado(puente,hoy));
        assertFalse(puente.guardarConsulta("{\"paciente_id\":1,\"fecha\":\""+hoy+"\",\"motivo\":\"Atención ficticia\"}").contains("error"));
        assertEquals("atendido",estado(new Puente(dir),hoy));
        assertEquals("[]",puente.inasistenciasPaciente(1));
        assertTrue(puente.registrarInasistencia(1,hoy,"09:00",true).contains("error"));
    }
    @Test
    void unaCitaVencidaSinConsultaGeneraNotaYLaConservaAlReprogramar() throws Exception {
        var puente=new Puente(dir);
        String ayer=LocalDate.now().minusDays(1).toString(),manana=LocalDate.now().plusDays(1).toString();
        puente.crearPaciente("{\"nombre\":\"Paciente ficticio\"}");
        puente.crearPaciente("{\"nombre\":\"Otro paciente ficticio\"}");
        var datos=cita(LocalDate.now().minusDays(10).toString(),ayer);
        puente.guardarConsulta(datos.toString());
        puente.guardarConsulta("{\"paciente_id\":2,\"fecha\":\""+ayer+"\"}");
        assertEquals("no_se_presento",estado(puente,ayer));
        var notas=JsonParser.parseString(new Puente(dir).inasistenciasPaciente(1)).getAsJsonArray();
        assertEquals(1,notas.size());
        assertEquals("automatica",notas.get(0).getAsJsonObject().get("origen").getAsString());
        puente.agendaMes(ayer.substring(0,7));
        assertEquals(1,JsonParser.parseString(puente.inasistenciasPaciente(1)).getAsJsonArray().size());
        datos.addProperty("proxima_cita_fecha",manana);
        puente.actualizarConsulta(1,datos.toString());
        assertEquals("pendiente",estado(puente,manana));
        assertEquals(1,JsonParser.parseString(puente.inasistenciasPaciente(1)).getAsJsonArray().size());
        puente.guardarConsulta("{\"paciente_id\":1,\"fecha\":\""+ayer+"\",\"motivo\":\"Atención registrada después\"}");
        assertEquals("[]",puente.inasistenciasPaciente(1));
    }
}

